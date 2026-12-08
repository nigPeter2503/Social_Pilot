package com.socialpilot.app.data.local.analytics;

import androidx.room.RoomDatabase;
import com.google.gson.Gson;
import com.socialpilot.app.data.remote.social.FollowerResult.Source;
import com.socialpilot.app.data.remote.social.FollowerRequest;
import com.socialpilot.app.data.remote.social.SnapshotReading;
import com.socialpilot.app.data.remote.social.PostRequest;
import com.socialpilot.app.data.local.snapshot.MetricDefinition;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.data.local.snapshot.RoomPostOwnership;
import com.socialpilot.app.data.repository.metrics.FrozenMetricCollection;
import com.socialpilot.app.data.repository.metrics.MetricJob;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery;
import java.util.*;

/** Persists the immutable request and whole-query UUID before the first collection execution.
 * Candidate seam: never opens a database or activates a production collector. */
public final class DurableProjectionPlanner {
    public interface Schema { ProjectionExecutionQueries analyticsExecutions(); }
    public interface Freeze { FrozenMetricCollection.Request create(DashboardQuery query); }
    public record Plan(String commitId, FrozenMetricCollection.Request request) {}
    private final RoomDatabase db;
    private final ProjectionExecutionQueries rows;
    private final Source source;
    private final Freeze freeze;
    private final Gson json = new Gson();

    public DurableProjectionPlanner(RoomDatabase db, Source source, Freeze freeze) {
        if (!(db instanceof Schema) || !(db instanceof AppDatabase)) throw new IllegalArgumentException("Shared execution schema unavailable");
        if (source != Source.API_THAT && source != Source.MO_PHONG) throw new IllegalArgumentException("namespace");
        this.db = db; this.rows = ((Schema) db).analyticsExecutions();
        this.source = source; this.freeze = Objects.requireNonNull(freeze);
    }

    private String key(DashboardQuery query) { return json.toJson(List.of(source, query)); }

    public Plan prepare(DashboardQuery query) {
        return db.runInTransaction(() -> {
            FrozenMetricCollection.Request request = freeze.create(query);
            if (!query.equals(request.query()) || request.source() != source)
                throw new IllegalStateException("Changed frozen request");
            return persist(request);
        });
    }

    private Plan persist(FrozenMetricCollection.Request request) {
        AppDatabase shared = (AppDatabase) db;
        RoomPostOwnership posts = new RoomPostOwnership(shared, source);
        for (MetricJob job : request.jobs()) {
            var scope = job.scope();
            ChannelEntity row = shared.channels().find(scope.channelId());
            if (row == null || !row.platform.equals(scope.platform().name())
                    || !row.accountType.equals(scope.account().type.name())
                    || !row.externalAccountId.equals(scope.externalAccountId())
                    || row.connectionRevision != scope.connectionRevision() || !"CONNECTED".equals(row.status))
                throw new IllegalStateException("Retired frozen plan scope");
            for (MetricJob.PostTarget target : job.posts()) {
                String local = posts.resolve(scope, target.postId());
                if (local == null || !request.query().cohort().cohortPostIds().contains(local))
                    throw new IllegalStateException("Frozen plan post ownership mismatch");
            }
        }
        Plan plan = new Plan(UUID.randomUUID().toString(), request);
        ProjectionExecution row = new ProjectionExecution();
        row.commitId = plan.commitId(); row.queryKey = key(request.query()); row.payload = json.toJson(plan);
        rows.insert(row);
        return plan;
    }

    /** After-commit hooks freeze the exact collection that already ran. Metadata-only events
     * inherit prior collection identities, so post-window errors/references remain available. */
    public String prepareMaterialization(DashboardQuery query, String previousId, MetricJob committed) {
        return db.runInTransaction(() -> {
            Plan previous = find(query, previousId);
            FrozenMetricCollection.Request base = previous == null ? freeze.create(query) : previous.request();
            if (!base.query().equals(query) || base.source() != source) throw new IllegalStateException("Changed hook query");
            List<MetricJob> jobs = new ArrayList<>();
            Map<String, MetricDefinition> definitions = new LinkedHashMap<>();
            for (MetricDefinition definition : base.definitions()) definitions.put(definition.definitionId(), definition);
            for (MetricJob old : base.jobs()) {
                if (committed == null || !old.scope().equals(committed.scope())) { jobs.add(old); continue; }
                List<MetricJob.PostTarget> posts = new ArrayList<>();
                for (MetricJob.PostTarget post : old.posts()) {
                    boolean replaced = false;
                    for (MetricJob.PostTarget fresh : committed.posts()) if (json.toJson(post).equals(json.toJson(fresh))) replaced = true;
                    if (!replaced) posts.add(post);
                }
                boolean follower = old.follower() && !committed.follower();
                if (follower || !posts.isEmpty()) jobs.add(new MetricJob(old.collectionId(), old.collectionStartedAt(),
                        old.scope(), old.apiVersion(), follower, posts));
            }
            if (committed != null) {
                jobs.add(committed);
                var scope = committed.scope();
                FollowerRequest follower = new FollowerRequest(scope.account(), scope.channelId(), scope.connectionRevision(),
                        scope.externalAccountId(), committed.apiVersion(), committed.collectionId());
                if (committed.follower()) for (MetricDefinition definition : SnapshotReading.expectedDefinitions(follower))
                    pin(definitions, definition);
                for (MetricJob.PostTarget post : committed.posts()) {
                    PostRequest request = new PostRequest(scope.account(), scope.channelId(), scope.connectionRevision(),
                            scope.externalAccountId(), post.postId(), committed.apiVersion(), committed.collectionId(), post.query(), post.period());
                    for (MetricDefinition definition : SnapshotReading.expectedDefinitions(request)) pin(definitions, definition);
                }
            }
            return persist(new FrozenMetricCollection.Request(query, source, jobs, new ArrayList<>(definitions.values()))).commitId();
        });
    }

    private static void pin(Map<String, MetricDefinition> definitions, MetricDefinition definition) {
        MetricDefinition old = definitions.put(definition.definitionId(), definition);
        if (old != null && !old.equals(definition)) throw new IllegalStateException("Changed hook definition");
    }

    public Plan restore(DashboardQuery query, String id) {
        return db.runInTransaction(() -> {
            UUID.fromString(id);
            ProjectionExecution row = rows.byId(id);
            if (row == null || !row.queryKey.equals(key(query))) throw new IllegalStateException("Missing frozen request");
            Plan plan = json.fromJson(row.payload, Plan.class);
            if (!id.equals(plan.commitId()) || !query.equals(plan.request().query()) || plan.request().source() != source)
                throw new IllegalStateException("Frozen request identity mismatch");
            // Re-run canonical validation rather than trusting deserialized registry/jobs.
            FrozenMetricCollection.Request checked = new FrozenMetricCollection.Request(plan.request().query(),
                    plan.request().source(), plan.request().jobs(), plan.request().definitions());
            return new Plan(id, checked);
        });
    }

    public Plan find(DashboardQuery query, String id) {
        if (!db.inTransaction()) throw new IllegalStateException("Shared transaction required");
        return rows.byId(id) == null ? null : restore(query, id);
    }
}
