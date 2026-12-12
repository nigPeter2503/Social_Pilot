package com.socialpilot.app.data.local.analytics;

import androidx.room.InvalidationTracker;
import androidx.room.RoomDatabase;
import com.google.gson.*;
import com.socialpilot.app.domain.analytics.AnalyticsSource;
import com.socialpilot.app.domain.contract.Cancelable;
import com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.*;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope;
import com.socialpilot.app.domain.contract.social.SocialError;
import com.socialpilot.app.data.repository.metrics.MetricJob;
import java.util.*;

/** Uses the caller's shared Room database; never opens a file or installs a schema. IO only. */
public final class RoomAnalyticsSource implements AnalyticsSource {
    public interface Schema { ProjectionQueries analyticsProjections(); }
    /** Implement using the same ChannelRepository monitor as save/disconnect/requireReconnect. */
    public interface Publication {
        boolean run(List<ChannelScope> scopes, Runnable action);
    }
    /** Executes inside the encompassing Room transaction, including all scopes and local posts. */
    public interface Inputs {
        Captured read(DashboardQuery query);
        default Captured read(DashboardQuery query, String executionId) { return read(query); }
    }
    /** SP-045 owns all network, collection identities and retry policy; no provider code here. */
    public interface Collector { Refresh collect(DashboardQuery query) throws SourceFailure; }
    public interface DurableCollector extends Collector {
        void validate(DashboardQuery query, String executionId);
        String prepare(DashboardQuery query);
        /** Null when the committed job has no target relevant to this query. */
        String prepareMaterialization(DashboardQuery query, String previousId, MetricJob committed);
        Refresh collect(DashboardQuery query, String executionId) throws SourceFailure;
        @Override default Refresh collect(DashboardQuery query) throws SourceFailure {
            return collect(query, prepare(query));
        }
    }
    public record Refresh(Long attemptedAt, boolean offline, List<DashboardError> errors) {
        public Refresh { errors = List.copyOf(errors); }
    }
    public record Captured(List<Definition> definitions, List<Channel> channels,
            List<com.socialpilot.app.domain.contract.analytics.DashboardData.PostMetadata> posts,
            List<Sample> samples, Long lastSuccessAt, List<String> inputReferences,
            Long lastAttemptAt, boolean offline, List<DashboardError> errors) {
        public Captured {
            definitions = List.copyOf(definitions); channels = List.copyOf(channels);
            posts = List.copyOf(posts); samples = List.copyOf(samples);
            inputReferences = List.copyOf(inputReferences);
            errors = List.copyOf(errors);
        }
    }
    private record Stored(DashboardQuery query, Batch batch, List<String> inputReferences) {}
    private final RoomDatabase db;
    private final ProjectionQueries queries;
    private final EvidenceSource namespace;
    private final Inputs inputs;
    private final Collector collector;
    private final Publication publication;
    private final Gson json = new GsonBuilder().registerTypeAdapter(SocialError.class,
            (JsonDeserializer<SocialError>) (value, type, context) -> {
                JsonObject object = value.getAsJsonObject();
                return new SocialError(SocialError.Code.valueOf(object.get("code").getAsString()),
                        SocialError.NextAction.valueOf(object.get("nextAction").getAsString()));
            }).create();

    public RoomAnalyticsSource(RoomDatabase db, EvidenceSource namespace, Inputs inputs,
            Collector collector, Publication publication) {
        if (!(db instanceof Schema)) throw new IllegalArgumentException("Projection schema unavailable");
        if (namespace != EvidenceSource.API_THAT && namespace != EvidenceSource.MO_PHONG)
            throw new IllegalArgumentException("Projection namespace");
        this.db = db; this.queries = ((Schema) db).analyticsProjections();
        this.namespace = namespace; this.inputs = Objects.requireNonNull(inputs);
        this.collector = Objects.requireNonNull(collector); this.publication = Objects.requireNonNull(publication);
    }

    private String key(DashboardQuery query) { return json.toJson(List.of(namespace, query)); }

    @Override public void prepareCached(DashboardQuery query) throws SourceFailure {
        try {
            if (!publication.run(query.scopes(), () -> db.runInTransaction(() -> {
                if (queries.latest(key(query)) == null) {
                    try { commit(query, UUID.randomUUID().toString(), new Refresh(null, false, List.of()), true); }
                    catch (SourceFailure failure) { throw new IllegalStateException("Cannot register cached query"); }
                }
            }))) throw new IllegalStateException("Retired query registration");
        } catch (RuntimeException failure) { throw failure(LocalFailure.CACHE_WRITE_FAILED); }
    }

    @Override public Batch readCached(DashboardQuery query) throws SourceFailure {
        try {
            Batch[] result = new Batch[1];
            if (!publication.run(query.scopes(), () -> result[0] = db.runInTransaction(
                    () -> decode(queries.latest(key(query)), query).batch())))
                throw new IllegalStateException("Retired projection scope");
            return result[0];
        } catch (RuntimeException failure) { throw failure(LocalFailure.CACHE_READ_FAILED); }
    }

    @Override public Batch refreshProjection(DashboardQuery query) throws SourceFailure {
        if (collector instanceof DurableCollector durable) {
            try { return resumeProjection(query, durable.prepare(query)); }
            catch (RuntimeException failure) { throw failure(LocalFailure.CACHE_WRITE_FAILED); }
        }
        // Query execution ID is independent of every collection/subject execution ID.
        String commitId = UUID.randomUUID().toString();
        long attemptedAt = System.currentTimeMillis();
        Refresh refresh;
        try { refresh = collector.collect(query); }
        catch (SourceFailure failure) { refresh = new Refresh(attemptedAt, failure.offline, failure.errors); }
        return commit(query, commitId, refresh);
    }

    /** Redelivery uses the UUID and immutable request persisted before any provider IO. */
    public Batch resumeProjection(DashboardQuery query, String executionId) throws SourceFailure {
        if (!(collector instanceof DurableCollector durable)) throw failure(LocalFailure.CACHE_WRITE_FAILED);
        try {
            // Completed replay performs no collection and never inserts a newer sequence.
            if (db.runInTransaction(() -> queries.byId(executionId)) != null)
                return commit(query, executionId, new Refresh(null, false, List.of()));
            durable.validate(query, executionId);
            Refresh refresh;
            try { refresh = durable.collect(query, executionId); }
            catch (SourceFailure failure) { refresh = new Refresh(System.currentTimeMillis(), failure.offline, failure.errors); }
            return commit(query, executionId, refresh);
        } catch (RuntimeException failure) { throw failure(LocalFailure.CACHE_WRITE_FAILED); }
    }

    /** SP-045 delivery/recovery entry point. Persist the UUID in its durable request before delivery.
     * Replaying an older commit returns that commit and never promotes it over a newer commit. */
    public Batch commit(DashboardQuery query, String commitId, Refresh refresh) throws SourceFailure {
        return commit(query, commitId, refresh, false);
    }

    private Batch commit(DashboardQuery query, String commitId, Refresh refresh, boolean cacheRegistration) throws SourceFailure {
        try {
            UUID.fromString(commitId);
            Batch[] result = new Batch[1];
            boolean current = publication.run(query.scopes(), () -> result[0] = db.runInTransaction(() -> {
                ProjectionCommit replay = queries.byId(commitId);
                if (replay != null) return decode(replay, query).batch();
                if (!cacheRegistration && collector instanceof DurableCollector durable) durable.validate(query, commitId);
                Captured captured = !cacheRegistration && collector instanceof DurableCollector
                        ? inputs.read(query, commitId) : inputs.read(query);
                List<DashboardError> errors = mergeErrors(captured.errors(), refresh.errors());
                Batch batch = new Batch(true, namespace, captured.definitions(), captured.channels(),
                        captured.posts(), captured.samples(), new Attempt(commitId, captured.lastSuccessAt(),
                        latest(captured.lastAttemptAt(), refresh.attemptedAt()), errors.isEmpty() ? SyncState.IDLE : SyncState.ERROR,
                        refresh.offline() || captured.offline(), errors));
                validate(query, batch);
                ProjectionCommit row = new ProjectionCommit();
                row.commitId = commitId; row.queryKey = key(query);
                row.payload = json.toJson(new Stored(query, batch, captured.inputReferences()));
                queries.insert(row);
                return batch;
            }));
            if (!current) throw new IllegalStateException("Retired projection scope");
            return result[0];
        } catch (RuntimeException failure) { throw failure(LocalFailure.CACHE_WRITE_FAILED); }
    }

    private Stored decode(ProjectionCommit row, DashboardQuery query) {
        if (row == null || !row.queryKey.equals(key(query))) throw new IllegalStateException("No committed query");
        Stored stored = json.fromJson(row.payload, Stored.class);
        if (!stored.query().equals(query) || stored.batch().source() != namespace
                || !stored.batch().attempt().attemptId().equals(row.commitId))
            throw new IllegalStateException("Projection identity mismatch");
        validate(query, stored.batch());
        return stored;
    }

    private void validate(DashboardQuery query, Batch batch) {
        Set<ChannelScope> scopes = new HashSet<>();
        for (Channel channel : batch.channels()) if (!scopes.add(channel.scope()))
            throw new IllegalStateException("Duplicate projection scope");
        if (!scopes.equals(new HashSet<>(query.scopes()))) throw new IllegalStateException("Incomplete query scopes");
        Map<String, Definition> registry = new HashMap<>();
        for (Definition definition : batch.definitions())
            if (registry.put(definition.id(), definition) != null) throw new IllegalStateException("Duplicate registry");
        if (!registry.containsKey(query.metricDefinitionId())) throw new IllegalStateException("Unknown metric");
        for (Sample sample : batch.samples()) {
            var p = sample.provenance();
            if (!scopes.contains(p.scope()) || p.source() != namespace
                    || !sample.definition().equals(registry.get(p.definitionId())))
                throw new IllegalStateException("Projection input identity mismatch");
        }
        for (var post : batch.posts()) if (!scopes.contains(post.scope()) || !query.cohort().cohortPostIds().contains(post.postId()))
            throw new IllegalStateException("Projection post ownership mismatch");
        for (DashboardError error : batch.attempt().errors()) if (error.scope() != null && !scopes.contains(error.scope()))
            throw new IllegalStateException("Error scope mismatch");
    }

    private List<DashboardError> mergeErrors(List<DashboardError> captured, List<DashboardError> collected) {
        // Preserve the larger multiset: collector summaries must not double-count durable outcomes.
        List<DashboardError> result = new ArrayList<>(captured);
        Map<String, Integer> counts = new HashMap<>();
        for (DashboardError error : captured) {
            String key = json.toJson(error);
            Integer count = counts.get(key);
            counts.put(key, count == null ? 1 : count + 1);
        }
        for (DashboardError error : collected) {
            String key = json.toJson(error);
            Integer count = counts.get(key);
            if (count != null && count > 0) counts.put(key, count - 1); else result.add(error);
        }
        return result;
    }
    private static Long latest(Long a, Long b) {
        if (a == null) return b;
        if (b == null) return a;
        return Math.max(a, b);
    }

    /** Collection/metadata adapters invoke this after their source transaction has committed. */
    public void materializeAffected(ChannelScope scope) throws SourceFailure {
        materializeAffected(scope, null);
    }

    public void materializeAffected(ChannelScope scope, MetricJob committed) throws SourceFailure {
        if (db.inTransaction()) throw new IllegalStateException("After-commit hook required");
        if (committed != null && (!scope.channelId().equals(committed.scope().channelId())
                || scope.platform() != committed.scope().platform()
                || scope.connectionRevision() != committed.scope().connectionRevision()))
            throw new IllegalArgumentException("Committed job scope mismatch");
        Map<String, ProjectionCommit> registered = db.runInTransaction(() -> {
            Map<String, ProjectionCommit> result = new LinkedHashMap<>();
            for (ProjectionCommit row : queries.all()) {
                Stored stored = json.fromJson(row.payload, Stored.class);
                if (stored.batch().source() == namespace && stored.query().scopes().contains(scope))
                    result.put(row.queryKey, row);
            }
            return result;
        });
        SourceFailure firstFailure = null;
        for (ProjectionCommit previous : registered.values()) {
            DashboardQuery query = json.fromJson(previous.payload, Stored.class).query();
            try {
                String id = collector instanceof DurableCollector durable
                        ? durable.prepareMaterialization(query, previous.commitId, committed) : UUID.randomUUID().toString();
                if (id == null) continue; // No target from this job belongs to this registered query.
                commit(query, id, new Refresh(null, false, List.of()));
            } catch (SourceFailure failed) {
                if (firstFailure == null) firstFailure = failed;
            } catch (RuntimeException failed) {
                if (firstFailure == null) firstFailure = failure(LocalFailure.CACHE_WRITE_FAILED);
            }
        }
        if (firstFailure != null) throw firstFailure;
    }

    /** Call inside the SAME transaction as Snapshot cleanup. Every namespace and multi-channel
     * projection referencing the retired query scope is removed; Room notifies after commit. */
    public void materializePostMetadata() throws SourceFailure {
        Set<ChannelScope> scopes = db.runInTransaction(() -> {
            Set<ChannelScope> selected = new LinkedHashSet<>();
            for (ProjectionCommit row : queries.all())
                selected.addAll(json.fromJson(row.payload, Stored.class).query().scopes());
            return selected;
        });
        for (ChannelScope scope : scopes) materializeAffected(scope);
    }

    public void retireInputs(ChannelScope scope, Runnable cleanup) {
        retireShared(db, scope, cleanup);
    }

    /** Also runs before a UI consumer has supplied its reviewed query registry. */
    public static void retireShared(RoomDatabase db, ChannelScope scope, Runnable cleanup) {
        ProjectionQueries queries = ((Schema) db).analyticsProjections();
        Gson json = new Gson();
        db.runInTransaction(() -> {
            for (ProjectionCommit row : queries.all()) {
                Stored stored = json.fromJson(row.payload, Stored.class);
                if (stored.query().scopes().contains(scope)) queries.delete(row.commitId);
            }
            if (db instanceof DurableProjectionPlanner.Schema schema) {
                ProjectionExecutionQueries executions = schema.analyticsExecutions();
                for (ProjectionExecution row : executions.all()) {
                    DurableProjectionPlanner.Plan plan = json.fromJson(row.payload, DurableProjectionPlanner.Plan.class);
                    if (plan.request().query().scopes().contains(scope)) executions.delete(row.commitId);
                }
            }
            cleanup.run();
        });
    }

    /** Periodic retention is conservative: skip deletion while any immutable payload uses this
     * exact reference. Caller checks and deletes under the same encompassing Room transaction. */
    public boolean retainsInput(String reference) {
        if (!db.inTransaction()) throw new IllegalStateException("Shared retention transaction required");
        for (ProjectionCommit row : queries.all()) {
            Stored stored = json.fromJson(row.payload, Stored.class);
            if (stored.inputReferences().contains(reference)) return true;
        }
        return false;
    }

    @Override public Cancelable watch(Runnable invalidated) {
        // Room's invalidation tracker dispatches only after transaction completion, including Channel writes.
        InvalidationTracker.Observer observer = new InvalidationTracker.Observer("analytics_projection_commits", "channels") {
            @Override public void onInvalidated(Set<String> tables) { invalidated.run(); }
        };
        db.getInvalidationTracker().addObserver(observer);
        return () -> db.getInvalidationTracker().removeObserver(observer);
    }

    @Override public boolean withCurrentScopes(List<ChannelScope> scopes, Runnable action) {
        return publication.run(scopes, action);
    }

    private static SourceFailure failure(LocalFailure code) {
        return new SourceFailure(List.of(new DashboardError(null, null, null, code, null)), false);
    }
}
