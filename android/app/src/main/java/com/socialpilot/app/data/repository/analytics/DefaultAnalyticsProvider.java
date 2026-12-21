package com.socialpilot.app.data.repository.analytics;

import com.google.gson.Gson;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.data.local.analytics.*;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.publishedpost.*;
import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.repository.metrics.*;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope;
import com.socialpilot.app.domain.contract.social.*;
import java.util.*;

/** Lazy production composition. Construction neither opens Room nor schedules collection.
 * Registry selection is IO-only. Canonical definitions confer no provider capability or alignment proof. */
public final class DefaultAnalyticsProvider implements AnalyticsProductionFactory.Provider {
    public static final SnapshotProjectionInputs.Alignment UNVERIFIED_ALIGNMENT = (snapshot, sample) -> null;
    @Override public AnalyticsProductionFactory.Dependencies onDatabase(AppDatabase database) {
        throw new IllegalStateException("Production runtime ports required");
    }

    @Override public AnalyticsProductionFactory.Dependencies onRuntime(AppDatabase db, ChannelRepository channels,
            RoomSnapshotDao snapshots, MetricCollectionCoordinator coordinator) {
        if (snapshots == null || coordinator == null || !snapshots.belongsTo(db, FollowerResult.Source.API_THAT))
            return null;
        var bridge = new FrozenMetricCollection(coordinator);
        if (!bridge.usesStore(snapshots) || coordinator.source() != FollowerResult.Source.API_THAT) return null;
        Catalog catalog = new Catalog(db);
        DurableProjectionPlanner planner = new DurableProjectionPlanner(db, FollowerResult.Source.API_THAT, catalog::freeze);
        var collector = new Sp045ProjectionCollector(bridge, planner);
        // Without independent reviewed alignment evidence, preserve null. Never infer it from a URL,
        // equal timestamps, matching lifetime labels, metadata readback or a successful metric response.
        return new AnalyticsProductionFactory.Dependencies(db, snapshots, collector,
                List.of(), List.of(), Map.of(), UNVERIFIED_ALIGNMENT, catalog);
    }

    static final class Catalog implements AnalyticsProductionFactory.RegistryProvider {
        private static final Set<String> KEYS = Set.of("FOLLOWER_COUNT", "REACTION_COUNT", "COMMENT_COUNT",
                "SHARE_COUNT", "IMPRESSION_COUNT", "REACH_COUNT");
        private final AppDatabase db;
        private final PublishedPostRepository posts;
        private final Gson json = new Gson();
        Catalog(AppDatabase db) {
            this.db = db;
            posts = PublishedPostRepository.forProduction(new CommentRoomStore(db).posts);
        }

        private ChannelEntity channel(ChannelScope scope) {
            ChannelEntity row = db.channels().find(scope.channelId());
            if (row == null || !scope.platform().name().equals(row.platform)
                    || scope.connectionRevision() != row.connectionRevision || !"CONNECTED".equals(row.status)
                    || row.graphApiVersion == null || !row.graphApiVersion.matches("v[0-9]+\\.[0-9]+")
                    || row.effectiveExpiresAtMillis != null && row.effectiveExpiresAtMillis <= System.currentTimeMillis())
                throw new IllegalStateException("Current versioned Channel required");
            account(row); // Default connector policy supports only the app's FB Page / IG Professional.
            return row;
        }

        private FollowerRequest.Account account(ChannelEntity row) {
            if ("FACEBOOK".equals(row.platform) && "PAGE".equals(row.accountType)) return FollowerRequest.Account.FACEBOOK_PAGE;
            if ("INSTAGRAM".equals(row.platform) && "PROFESSIONAL".equals(row.accountType)) return FollowerRequest.Account.INSTAGRAM_PROFESSIONAL;
            throw new IllegalStateException("No default policy for this account type");
        }

        private FollowerRequest follower(ChannelEntity row) {
            return new FollowerRequest(account(row), row.channelId, row.connectionRevision,
                    row.externalAccountId, row.graphApiVersion, "registry");
        }

        private Map<PostRequest.Query, List<MetricDefinition>> operations(ChannelEntity row) {
            Map<PostRequest.Query, List<MetricDefinition>> result = new LinkedHashMap<>();
            String prefix = "FACEBOOK".equals(row.platform) ? "FB_" : "IG_";
            for (PostRequest.Query query : PostRequest.Query.values()) {
                if (!query.name().startsWith(prefix)) continue;
                var target = new PostRequest(account(row), row.channelId, row.connectionRevision,
                        row.externalAccountId, "registry-post", row.graphApiVersion, "registry", query, null);
                List<MetricDefinition> definitions = SnapshotReading.expectedDefinitions(target);
                boolean supported = !definitions.isEmpty();
                for (MetricDefinition definition : definitions) supported &= KEYS.contains(definition.metricKey());
                // Likes/views/other unknown shapes must not silently become reactions/impressions.
                if (supported) result.put(query, definitions);
            }
            return result;
        }

        private void add(Map<String, MetricDefinition> definitions, MetricDefinition value) {
            MetricDefinition previous = definitions.get(value.definitionId());
            if (previous == null) definitions.put(value.definitionId(), value);
            if (previous != null && !previous.equals(value)) throw new IllegalStateException("Definition identity changed");
        }

        @Override public AnalyticsProductionFactory.Registry forQuery(DashboardQuery query) {
            return registry(query.scopes(), query.metricDefinitionId());
        }

        @Override public AnalyticsProductionFactory.Registry forScopes(List<ChannelScope> scopes) {
            List<ChannelScope> selected = List.copyOf(scopes);
            return db.runInTransaction(() -> registry(selected, null));
        }

        private AnalyticsProductionFactory.Registry registry(List<ChannelScope> scopes, String requestedDefinition) {
            if (!db.inTransaction()) throw new IllegalStateException("Registry requires shared read transaction");
            Map<String, MetricDefinition> definitions = new LinkedHashMap<>();
            Map<String, com.socialpilot.app.domain.analytics.AnalyticsSource.Definition> derived = new LinkedHashMap<>();
            Map<ChannelScope, String> followers = new LinkedHashMap<>();
            for (ChannelScope scope : scopes) {
                ChannelEntity row = channel(scope);
                MetricDefinition follower = SnapshotReading.expectedDefinitions(follower(row)).get(0);
                add(definitions, follower); followers.put(scope, follower.definitionId());
                var operations = operations(row);
                for (List<MetricDefinition> operation : operations.values())
                    for (MetricDefinition definition : operation) add(definitions, definition);
                if ("FACEBOOK".equals(row.platform)) for (var formula : EngagementDefinitions.facebook(operations)) {
                    add(definitions, formula.descriptor());
                    derived.put(formula.definition().id(), formula.definition());
                }
            }
            // Retained older definitions remain readable, but never redefine a canonical ID.
            Set<String> checked = new HashSet<>();
            for (String id : new ArrayList<>(definitions.keySet())) retained(id, definitions, checked);
            if (requestedDefinition != null) {
                retained(requestedDefinition, definitions, checked);
                if (!definitions.containsKey(requestedDefinition)) throw new IllegalStateException("Unknown metric definition");
            }
            return new AnalyticsProductionFactory.Registry(new ArrayList<>(definitions.values()), new ArrayList<>(derived.values()), followers);
        }

        private void retained(String id, Map<String, MetricDefinition> definitions, Set<String> checked) {
            if (!checked.add(id)) return;
            SnapshotRows.Definition stored = db.snapshotQueries().definition(id);
            if (stored == null) return;
            MetricDefinition value = json.fromJson(stored.payload, MetricDefinition.class);
            if (!id.equals(value.definitionId()) || !KEYS.contains(value.metricKey())
                    && !(EngagementDefinitions.AGGREGATION.equals(value.aggregation()) && definitions.containsKey(id)))
                throw new IllegalStateException("Unrecognized stored definition");
            add(definitions, value);
            for (String component : value.componentDefinitionIds()) retained(component, definitions, checked);
        }

        FrozenMetricCollection.Request freeze(DashboardQuery query) {
            AnalyticsProductionFactory.Registry registry = forQuery(query);
            Set<String> selectedDefinitions = new HashSet<>();
            select(query.metricDefinitionId(), registry.definitions(), selectedDefinitions, new HashSet<>());
            boolean derivedQuery = !selectedDefinitions.contains(query.metricDefinitionId());
            boolean currentFormula = false;
            for (var definition : registry.derived()) currentFormula |= definition.id().equals(query.metricDefinitionId());
            if (derivedQuery && !currentFormula)
                throw new IllegalStateException("No current local formula policy");
            // An unverified denominator cannot justify collecting other subjects first.
            if (derivedQuery) for (MetricDefinition definition : registry.definitions())
                if (selectedDefinitions.contains(definition.definitionId()) && "UNVERIFIED".equals(definition.measurementKind()))
                    throw new IllegalStateException("Derived collection requires verified component definitions");
            List<MetricJob> jobs = new ArrayList<>();
            boolean currentDefinition = false;
            long started = System.currentTimeMillis();
            for (ChannelScope selected : query.scopes()) {
                ChannelEntity row = channel(selected);
                var scope = new Snapshot.Scope(selected.platform(), account(row), row.channelId,
                        row.externalAccountId, row.connectionRevision);
                String followerId = SnapshotReading.expectedDefinitions(follower(row)).get(0).definitionId();
                currentDefinition |= followerId.equals(query.metricDefinitionId());
                List<MetricJob.PostTarget> targets = new ArrayList<>();
                List<PostRequest.Query> selectedOperations = new ArrayList<>();
                for (var entry : operations(row).entrySet()) {
                    boolean relevant = false;
                    for (MetricDefinition definition : entry.getValue()) relevant |= selectedDefinitions.contains(definition.definitionId());
                    if (!relevant) continue;
                    currentDefinition = true;
                    selectedOperations.add(entry.getKey());
                }
                if (selectedOperations.size() > MetricJob.MAX_TARGETS) throw new IllegalStateException("Component group too large");
                if (!selectedOperations.isEmpty()) for (String localId : query.cohort().cohortPostIds()) {
                    var owned = posts.lookupByLocalId(new PublishedPostScope(selected.platform(),
                            account(row).type, row.channelId, row.connectionRevision, row.externalAccountId), localId);
                    if (owned.status == PublishedPostRepository.Status.MISSING || owned.status == PublishedPostRepository.Status.SCOPE_MISMATCH) continue;
                    if (owned.status != PublishedPostRepository.Status.FOUND) throw new IllegalStateException("Current owned cohort required");
                    for (PostRequest.Query operation : selectedOperations)
                        targets.add(new MetricJob.PostTarget(owned.post.externalPostId, operation, null));
                }
                boolean follower = true;
                do {
                    int count = Math.min(targets.size(), MetricJob.MAX_TARGETS - (follower ? 1 : 0));
                    // Keep every component for one post in the same collection; this is necessary
                    // for compatibility, but still supplies no measurement-window alignment proof.
                    while (count > 0 && count < targets.size() && targets.get(count - 1).postId().equals(targets.get(count).postId())) count--;
                    if (count == 0 && !targets.isEmpty() && !follower) throw new IllegalStateException("Component group cannot fit");
                    jobs.add(MetricJob.fresh(started, scope, row.graphApiVersion, follower, new ArrayList<>(targets.subList(0, count))));
                    targets.subList(0, count).clear(); follower = false;
                } while (!targets.isEmpty());
            }
            if (!currentDefinition || jobs.isEmpty()) throw new IllegalStateException("Definition has no current collection policy");
            return new FrozenMetricCollection.Request(query, FollowerResult.Source.API_THAT, jobs, registry.definitions());
        }

        private void select(String id, List<MetricDefinition> definitions, Set<String> selected, Set<String> visiting) {
            if (!visiting.add(id)) throw new IllegalStateException("Cyclic component definition");
            for (MetricDefinition definition : definitions) if (definition.definitionId().equals(id)) {
                if (definition.componentDefinitionIds().isEmpty()) selected.add(id);
                else for (String component : definition.componentDefinitionIds()) select(component, definitions, selected, visiting);
                visiting.remove(id);
                return;
            }
            throw new IllegalStateException("Unknown component definition");
        }
    }
}
