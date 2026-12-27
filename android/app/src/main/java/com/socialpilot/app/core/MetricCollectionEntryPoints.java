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
    /** Explicit opt-in only, after admission. No subscription is enabled by AppContainer startup. */
    public androidx.work.Operation scheduleDailyFollower(Snapshot.Scope scope){
        synchronized(channels){
            String version=provider.collectionVersion(scope,true,List.of());
            return version==null?null:work.scheduleDailyFollower(scope,version);
        }
    }
}
