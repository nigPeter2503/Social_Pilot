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
        synchronized(channels){
            String version=provider.collectionVersion(scope,follower,targets);
            return version==null?null:work.manualRefresh(scope,version,follower,targets);
        }
    }
    /** Current channel permission must admit this operation before unique daily work is scheduled. */
    public androidx.work.Operation scheduleDailyFollower(Snapshot.Scope scope){
        synchronized(channels){
            String version=provider.collectionVersion(scope,true,List.of());
            return version==null?null:work.scheduleDailyFollower(scope,version);
        }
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
        int queued=0;
        synchronized(channels) {
            if(manualRefresh(scope,true,List.of())!=null)queued++;
            var targets=new java.util.ArrayList<MetricJob.PostTarget>();
            for(String post:List.copyOf(nativePosts)) for(var query:com.socialpilot.app.data.remote.social.PostRequest.Query.values()) {
                var target=new MetricJob.PostTarget(post,query,null);
                try {
                    if(provider.collectionVersion(scope,false,List.of(target))!=null)targets.add(target);
                } catch(IllegalArgumentException unsupported){ /* This operation needs another platform or explicit period. */ }
            }
            for(int start=0;start<targets.size();start+=MetricJob.MAX_TARGETS)
                if(manualRefresh(scope,false,targets.subList(start,Math.min(start+MetricJob.MAX_TARGETS,targets.size())))!=null)queued++;
        }
        return queued;
    }
}
