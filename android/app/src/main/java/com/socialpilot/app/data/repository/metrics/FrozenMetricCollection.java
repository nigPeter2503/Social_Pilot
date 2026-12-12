package com.socialpilot.app.data.repository.metrics;

import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope;
import com.socialpilot.app.domain.contract.social.ConnectionStatus;
import java.util.*;

/** IO-only SP-045 seam. The caller freezes and persists jobs before retrying this request.
 * This collects subjects, then captures retained inputs. It does not commit a projection.
 * SP-046 must re-read these inputs inside its shared Room materialization transaction. */
public final class FrozenMetricCollection {
    public record Request(DashboardQuery query, FollowerResult.Source source,
            List<MetricJob> jobs, List<MetricDefinition> definitions) {
        public Request {
            Objects.requireNonNull(query);
            if (source != FollowerResult.Source.API_THAT && source != FollowerResult.Source.MO_PHONG)
                throw new IllegalArgumentException("namespace");
            jobs = Collections.unmodifiableList(new ArrayList<>(jobs));
            definitions = Collections.unmodifiableList(new ArrayList<>(definitions));
            Map<String, MetricDefinition> registry = new HashMap<>();
            for (MetricDefinition definition : definitions)
                if (registry.put(definition.definitionId(), definition) != null)
                    throw new IllegalArgumentException("duplicate definition");
            if (!registry.containsKey(query.metricDefinitionId())) throw new IllegalArgumentException("query definition");
            Set<ChannelScope> scopes = new HashSet<>();
            Set<List<Object>> targets = new HashSet<>();
            for (MetricJob job : jobs) {
                ChannelScope scope = scope(job);
                if (!query.scopes().contains(scope)) throw new IllegalArgumentException("unrequested scope");
                scopes.add(scope);
                if (job.follower()) {
                    for (MetricDefinition definition : SnapshotReading.expectedDefinitions(job.followerRequest()))
                        pin(registry, definition);
                    if (!targets.add(Arrays.asList(scope, "FOLLOWER_COUNT"))) throw new IllegalArgumentException("duplicate target");
                }
                for (MetricJob.PostTarget post : job.posts()) {
                    // Business periods remain explicit frozen inputs, independent of history bounds.
                    PostRequest.Period period = post.period();
                    if (!targets.add(Arrays.asList(scope, post.postId(), post.query(),
                            period == null ? null : period.start, period == null ? null : period.end)))
                        throw new IllegalArgumentException("duplicate target period");
                    for (MetricDefinition definition : SnapshotReading.expectedDefinitions(job.postRequest(post)))
                        pin(registry, definition);
                }
            }
            if (!scopes.equals(new HashSet<>(query.scopes()))) throw new IllegalArgumentException("missing scope jobs");
        }
        private static void pin(Map<String, MetricDefinition> registry, MetricDefinition expected) {
            if (!expected.equals(registry.get(expected.definitionId()))) throw new IllegalArgumentException("unpinned metric semantics");
        }
    }

    public record JobResult(MetricJob job, MetricCollectionCoordinator.Result result) {}
    public record ScopedInputs(Snapshot.Scope scope, SnapshotDao.History history) {}
    public record SubjectAttempts(Snapshot.Scope scope, Snapshot.Key key, List<CollectionAttempt> attempts) {
        public SubjectAttempts { attempts = Collections.unmodifiableList(new ArrayList<>(attempts)); }
    }
    /** History retains sample timestamps/provenance and subject attempt IDs, including last-good.
     * Job results describe admission/retry/cancel failures even when no subject attempt was written. */
    public record Collected(Request request, List<JobResult> results, List<ScopedInputs> inputs,
            List<SubjectAttempts> subjects) {
        public Collected {
            results = Collections.unmodifiableList(new ArrayList<>(results));
            inputs = Collections.unmodifiableList(new ArrayList<>(inputs));
            subjects = Collections.unmodifiableList(new ArrayList<>(subjects));
        }
    }

    private final MetricCollectionCoordinator coordinator;
    private final SnapshotDao snapshots;
    public boolean usesStore(SnapshotDao store) { return snapshots == store; }
    public FrozenMetricCollection(MetricCollectionCoordinator coordinator) {
        this.coordinator = Objects.requireNonNull(coordinator);
        this.snapshots = coordinator.snapshotStore();
    }

    public Collected collect(Request request, MetricCollectionCoordinator.Control control) {
        if (request.source() != coordinator.source()) throw new IllegalArgumentException("coordinator namespace");
        // Validate the entire frozen batch before the first provider request. The writer repeats
        // current scope/ownership checks within every sample+attempt transaction.
        snapshots.transaction(tx -> {
            for (MetricJob job : request.jobs()) {
                if (!job.scope().matches(tx.channel(job.scope().channelId()))
                        || tx.channel(job.scope().channelId()).connectionStatus != ConnectionStatus.CONNECTED)
                    throw new IllegalStateException("retired query scope");
                for (MetricJob.PostTarget post : job.posts()) {
                    String local = tx.localPostId(job.scope(), post.postId());
                    if (local == null || !request.query().cohort().cohortPostIds().contains(local))
                        throw new IllegalStateException("post outside frozen local cohort");
                }
            }
            return null;
        });
        List<JobResult> results = new ArrayList<>();
        for (MetricJob job : request.jobs()) {
            results.add(new JobResult(job, coordinator.run(job, 0, control)));
            if (Thread.currentThread().isInterrupted()) break;
        }
        return snapshots.transaction(tx -> new Collected(request, results, capture(request), subjects(request, tx)));
    }

    // Refresh attempts may complete after requestedEnd. Preserve their exact identities separately
    // without widening the historical sample window or substituting an attempt for a query commit.
    private List<SubjectAttempts> subjects(Request request, SnapshotDao.Transaction tx) {
        List<SubjectAttempts> subjects = new ArrayList<>();
        Set<Snapshot.Key> seen = new HashSet<>();
        for (MetricJob job : request.jobs()) {
            if (job.follower()) addSubject(subjects, seen, tx, job, Snapshot.Subject.CHANNEL, job.scope().channelId());
            for (MetricJob.PostTarget post : job.posts()) {
                String local = tx.localPostId(job.scope(), post.postId());
                if (local != null) addSubject(subjects, seen, tx, job, Snapshot.Subject.POST, local);
            }
        }
        return subjects;
    }

    private void addSubject(List<SubjectAttempts> subjects, Set<Snapshot.Key> seen, SnapshotDao.Transaction tx,
            MetricJob job, Snapshot.Subject type, String local) {
        Snapshot.Key key = new Snapshot.Key(job.scope().channelId(), type, local, job.collectionId());
        if (seen.add(key)) subjects.add(new SubjectAttempts(job.scope(), key, tx.attemptsForCollection(key)));
    }

    /** Use this inside SP-046's shared transaction at commit; never freeze stale pre-commit refs. */
    public List<ScopedInputs> capture(Request request) {
        if (request.source() != coordinator.source()) throw new IllegalArgumentException("coordinator namespace");
        return snapshots.transaction(tx -> {
            Map<ChannelScope, Snapshot.Scope> scopes = new LinkedHashMap<>();
            for (MetricJob job : request.jobs()) scopes.put(scope(job), job.scope());
            List<ScopedInputs> inputs = new ArrayList<>();
            for (Snapshot.Scope scope : scopes.values()) inputs.add(new ScopedInputs(scope,
                    snapshots.read(scope, request.source(), request.query().requestedStart(), request.query().requestedEnd())));
            return Collections.unmodifiableList(inputs);
        });
    }

    private static ChannelScope scope(MetricJob job) {
        return new ChannelScope(job.scope().platform(), job.scope().channelId(), job.scope().connectionRevision());
    }
}
