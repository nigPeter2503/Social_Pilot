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
    public record Binding(Status status, DefaultAnalyticsRepository repository, RoomAnalyticsSource source,
            RegistryProvider registryProvider) {
        public Binding(Status status, DefaultAnalyticsRepository repository, RoomAnalyticsSource source) { this(status, repository, source, null); }
        public Binding(Status status, DefaultAnalyticsRepository repository) { this(status, repository, null, null); }
    }
    public interface Provider {
        Dependencies onDatabase(AppDatabase database);
        default Dependencies onRuntime(AppDatabase database, ChannelRepository channels,
                com.socialpilot.app.data.local.snapshot.RoomSnapshotDao snapshots,
                com.socialpilot.app.data.repository.metrics.MetricCollectionCoordinator collector) {
            return onDatabase(database);
        }
    }
    public record Registry(List<MetricDefinition> definitions, List<Definition> derived,
            Map<ChannelScope, String> followers) {
        public Registry { definitions = List.copyOf(definitions); derived = List.copyOf(derived); followers = Map.copyOf(followers); }
    }
    public interface RegistryProvider {
        Registry forQuery(com.socialpilot.app.domain.contract.analytics.DashboardQuery query);
        /** IO-only discovery for a consumer selecting a canonical metric before creating its query. */
        default Registry forScopes(List<ChannelScope> scopes) { throw new UnsupportedOperationException("Registry discovery not supplied"); }
    }
    /** SP-045 must deliver a DAO on this exact shared database and a frozen-query collector bridge.
     * The bridge aggregates every subject result into normalized query errors, including offline. */
    public record Dependencies(AppDatabase database, SnapshotDao snapshots, RoomAnalyticsSource.Collector collector,
            List<MetricDefinition> registry, List<Definition> derived, Map<ChannelScope, String> followers,
            SnapshotProjectionInputs.Alignment alignment, RegistryProvider registryProvider) {
        public Dependencies(AppDatabase database, SnapshotDao snapshots, RoomAnalyticsSource.Collector collector,
                List<MetricDefinition> registry, List<Definition> derived, Map<ChannelScope, String> followers,
                SnapshotProjectionInputs.Alignment alignment) {
            this(database, snapshots, collector, registry, derived, followers, alignment, null);
        }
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
        RegistryProvider catalog = dependencies.registryProvider() != null ? dependencies.registryProvider() : new RegistryProvider() {
            private Registry value() { return new Registry(dependencies.registry(), dependencies.derived(), dependencies.followers()); }
            public Registry forQuery(com.socialpilot.app.domain.contract.analytics.DashboardQuery query) { return value(); }
            public Registry forScopes(List<ChannelScope> scopes) { return value(); }
        };
        RoomAnalyticsSource.Inputs inputs = new RoomAnalyticsSource.Inputs() {
            private SnapshotProjectionInputs mapper(com.socialpilot.app.domain.contract.analytics.DashboardQuery query) {
                Registry registry = catalog.forQuery(query);
                return new SnapshotProjectionInputs(db, store, posts, Source.API_THAT,
                        registry.definitions(), registry.derived(), registry.followers(), dependencies.alignment(), collector.planner());
            }
            @Override public RoomAnalyticsSource.Captured read(com.socialpilot.app.domain.contract.analytics.DashboardQuery query) {
                return mapper(query).read(query);
            }
            @Override public RoomAnalyticsSource.Captured read(com.socialpilot.app.domain.contract.analytics.DashboardQuery query, String id) {
                return mapper(query).read(query, id);
            }
        };
        var source = new RoomAnalyticsSource(db, EvidenceSource.API_THAT, inputs, dependencies.collector(),
                new ChannelAnalyticsPublication(db, channels));
        return new Binding(Status.READY, DefaultAnalyticsRepository.production(source, staleAfterMillis,
                io, callbacks, System::currentTimeMillis), source, catalog);
    }
}
