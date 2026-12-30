package com.socialpilot.app.core;

import com.socialpilot.app.data.local.snapshot.Snapshot;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.repository.metrics.ChannelMetricProvider;
import com.socialpilot.app.data.repository.metrics.MetricJob;
import java.util.List;
import java.util.Objects;

/** IO entry points for explicit consumer actions. Construction schedules nothing. */
public final class MetricCollectionEntryPoints {
    private final ChannelRepository channels;
    private final ChannelMetricProvider provider;
    private final MetricCollectionWork work;
    public MetricCollectionEntryPoints(ChannelRepository channels,ChannelMetricProvider provider,MetricCollectionWork work){
        this.channels=Objects.requireNonNull(channels);this.provider=Objects.requireNonNull(provider);this.work=Objects.requireNonNull(work);
    }
    /** Null means unavailable; caller shows permission/scope state rather than empty data. */
    public MetricCollectionWork.Ticket manualRefresh(Snapshot.Scope scope,boolean follower,List<MetricJob.PostTarget> posts){
        var targets=List.copyOf(posts);
        var plan=provider.prepare(scope,targets);
        if(plan==null||follower&&!plan.follower()||plan.posts().size()!=targets.size()
                ||!follower&&targets.isEmpty()||targets.size()+(follower?1:0)>MetricJob.MAX_TARGETS)return null;
        synchronized(channels){
            return provider.isCurrent(plan)?work.manualRefresh(scope,plan.version(),follower,targets):null;
        }
    }
    /** Current channel permission must admit this operation before unique daily work is scheduled. */
    public androidx.work.Operation scheduleDailyFollower(Snapshot.Scope scope){
        var plan=provider.prepare(scope,List.of());
        if(plan==null||!plan.follower())return null;
        synchronized(channels){
            return provider.isCurrent(plan)?work.scheduleDailyFollower(scope,plan.version()):null;
        }
    }

    public com.socialpilot.app.domain.contract.Cancelable verifyInitialFollower(Snapshot.Scope scope,Runnable verified){
        return provider.verifyInitialFollower(scope,result->{if(result.verified())verified.run();});
    }

    /** Explicit consumer seam. Media is mandatory caller metadata, never inferred from PublishedPost.
     * Null means unavailable/already attempted. Verification produces no sample or reuse authority. */
    public com.socialpilot.app.domain.contract.Cancelable verifyPost(
            com.socialpilot.app.data.remote.social.PostRequest request,
            com.socialpilot.app.data.repository.metrics.PublishedPostMetricBindings.MediaType media,
            ChannelMetricProvider.PostVerificationCallback callback){
        return provider.verifyInitialPost(request,Objects.requireNonNull(media),callback);
    }

    public static Snapshot.Scope scopeOf(ChannelRepository.Snapshot channel) {
        if(channel.info.platform != com.socialpilot.app.domain.contract.social.Platform.FACEBOOK
                && channel.info.platform != com.socialpilot.app.domain.contract.social.Platform.INSTAGRAM)
            throw new IllegalArgumentException("Unsupported metric platform");
        var account = channel.info.platform == com.socialpilot.app.domain.contract.social.Platform.FACEBOOK
                ? com.socialpilot.app.data.remote.social.FollowerRequest.Account.FACEBOOK_PAGE
                : com.socialpilot.app.data.remote.social.FollowerRequest.Account.INSTAGRAM_PROFESSIONAL;
        return new Snapshot.Scope(channel.info.platform,account,channel.scope.channelId,
                channel.info.externalAccountId,channel.scope.connectionRevision);
    }

    /** IO, exact current revision. Caller supplies persisted owned post IDs, never network-discovered targets. */
    public int refreshChannel(Snapshot.Scope scope,List<String> nativePosts) {
        return refreshChannel(scope,nativePosts,ignored->{}).queued();
    }
    public record Dispatch(int queued,boolean verifying) {}
    /** A follower probe completion reports the total queued by this channel refresh. */
    public Dispatch refreshChannel(Snapshot.Scope scope,List<String> nativePosts,java.util.function.IntConsumer completed) {
        int queued=0;
        var targets=new java.util.ArrayList<MetricJob.PostTarget>();
        for(String post:List.copyOf(nativePosts)) for(var query:com.socialpilot.app.data.remote.social.PostRequest.Query.values()) {
            // Filter before ownership/journal/channel access, not by throwing across all platforms.
            if(scope.platform()==com.socialpilot.app.domain.contract.social.Platform.FACEBOOK&&!query.name().startsWith("FB_")
                    ||scope.platform()==com.socialpilot.app.domain.contract.social.Platform.INSTAGRAM&&!query.name().startsWith("IG_"))continue;
            targets.add(new MetricJob.PostTarget(post,query,null));
        }
        var plan=provider.prepare(scope,targets);
        if(plan==null)return new Dispatch(0,false);
        synchronized(channels) {
            if(!provider.isCurrent(plan))return new Dispatch(0,false);
            if(plan.follower()){work.manualRefresh(scope,plan.version(),true,List.of());queued++;}
            for(int start=0;start<plan.posts().size();start+=MetricJob.MAX_TARGETS){
                work.manualRefresh(scope,plan.version(),false,plan.posts().subList(start,Math.min(start+MetricJob.MAX_TARGETS,plan.posts().size())));queued++;
            }
        }
        final int alreadyQueued = queued;
        boolean verifying=false;
        if(!plan.follower())verifying=provider.retryInitialFollower(scope,result->{
            int followerQueued = result.verified() && manualRefresh(scope, true, List.of()) != null ? 1 : 0;
            completed.accept(alreadyQueued + followerQueued);
        })!=null;
        return new Dispatch(queued,verifying);
    }
}
