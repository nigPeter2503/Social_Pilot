package com.socialpilot.app.data.repository.analytics;

import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.analytics.*;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.publishedpost.PublishedPostRepository;
import com.socialpilot.app.data.local.snapshot.MetricDefinition;
import com.socialpilot.app.data.local.snapshot.SnapshotDao;
import com.socialpilot.app.data.remote.social.FollowerResult.Source;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.domain.analytics.AnalyticsSource.Definition;
import com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.EvidenceSource;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

/** Conditional production composition; an unavailable shared schema never falls back to RAM. */
public final class AnalyticsProductionFactory {
    private AnalyticsProductionFactory() {}
    public enum Status { READY, DEPENDENCIES_UNAVAILABLE }
    public record Binding(Status status, DefaultAnalyticsRepository repository, RoomAnalyticsSource source) {
        public Binding(Status status, DefaultAnalyticsRepository repository) { this(status, repository, null); }
    }
    public interface Provider { Dependencies onDatabase(AppDatabase database); }
    /** SP-045 must deliver a DAO on this exact shared database and a frozen-query collector bridge.
     * The bridge aggregates every subject result into normalized query errors, including offline. */
    public record Dependencies(AppDatabase database, SnapshotDao snapshots, RoomAnalyticsSource.Collector collector,
            List<MetricDefinition> registry, List<Definition> derived, Map<ChannelScope, String> followers,
            SnapshotProjectionInputs.Alignment alignment) {
        public Dependencies {
            registry = List.copyOf(registry); derived = List.copyOf(derived); followers = Map.copyOf(followers);
        }
    }
    public static Binding bind(AppDatabase db, ChannelRepository channels, Dependencies dependencies,
            long staleAfterMillis, Executor io, Executor callbacks) {
        if (dependencies == null
                || dependencies.database() != db
                || !(dependencies.snapshots() instanceof com.socialpilot.app.data.local.snapshot.RoomSnapshotDao store)
                || !store.belongsTo(db, Source.API_THAT)
                || !(dependencies.collector() instanceof Sp045ProjectionCollector collector)
                || !collector.planner().belongsTo(db) || !collector.usesStore(store) || dependencies.alignment() == null)
            return new Binding(Status.DEPENDENCIES_UNAVAILABLE, null);
        var posts = PublishedPostRepository.forProduction(new CommentRoomStore(db).posts);
        var inputs = new SnapshotProjectionInputs(db, dependencies.snapshots(), posts, Source.API_THAT,
                dependencies.registry(), dependencies.derived(), dependencies.followers(), dependencies.alignment(),
                collector.planner());
        var source = new RoomAnalyticsSource(db, EvidenceSource.API_THAT, inputs, dependencies.collector(),
                new ChannelAnalyticsPublication(db, channels));
        return new Binding(Status.READY, DefaultAnalyticsRepository.production(source, staleAfterMillis,
                io, callbacks, System::currentTimeMillis), source);
    }
}
