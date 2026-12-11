package com.socialpilot.app.data.local.analytics;

import com.socialpilot.app.data.local.snapshot.CollectionAttempt;
import com.socialpilot.app.data.repository.metrics.FrozenMetricCollection;
import com.socialpilot.app.data.repository.metrics.MetricCollectionCoordinator;
import com.socialpilot.app.domain.analytics.AnalyticsSource;
import com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.*;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope;
import com.socialpilot.app.domain.contract.social.*;
import java.util.*;

/** Integration candidate only. Planner must persist frozen jobs before returning them.
 * Requires #127 and SP-045 together; does not install schema or open a database. */
public final class Sp045ProjectionCollector implements RoomAnalyticsSource.DurableCollector {
    private final FrozenMetricCollection bridge;
    private final DurableProjectionPlanner planner;
    public Sp045ProjectionCollector(FrozenMetricCollection bridge,
            DurableProjectionPlanner planner) {
        this.bridge = Objects.requireNonNull(bridge);
        this.planner = Objects.requireNonNull(planner);
    }
    public DurableProjectionPlanner planner() { return planner; }
    public boolean usesStore(com.socialpilot.app.data.local.snapshot.SnapshotDao store) {
        return bridge.usesStore(store);
    }
    @Override public String prepare(DashboardQuery query) { return planner.prepare(query).commitId(); }
    @Override public void validate(DashboardQuery query, String executionId) { planner.restore(query, executionId); }

    @Override public String prepareMaterialization(DashboardQuery query, String previousId,
            com.socialpilot.app.data.repository.metrics.MetricJob committed) {
        return planner.prepareMaterialization(query, previousId, committed);
    }

    @Override public RoomAnalyticsSource.Refresh collect(DashboardQuery query, String executionId) throws AnalyticsSource.SourceFailure {
        long attempted = System.currentTimeMillis();
        FrozenMetricCollection.Collected collected;
        // Missing/corrupt execution identity is a storage failure, never a provider refresh outcome.
        FrozenMetricCollection.Request request = planner.restore(query, executionId).request();
        try {
            if (!query.equals(request.query())) throw new IllegalArgumentException("changed frozen query");
            collected = bridge.collect(request, new MetricCollectionCoordinator.Control());
        } catch (RuntimeException failure) {
            List<DashboardError> errors = new ArrayList<>();
            for (ChannelScope scope : query.scopes())
                errors.add(new DashboardError(scope, null, null, LocalFailure.CACHE_READ_FAILED, null));
            if (errors.isEmpty()) throw failure;
            throw new AnalyticsSource.SourceFailure(errors, false);
        }
        List<DashboardError> errors = new ArrayList<>();
        boolean offline = false;
        for (FrozenMetricCollection.SubjectAttempts subject : collected.subjects()) {
            ChannelScope scope = new ChannelScope(subject.scope().platform(), subject.scope().channelId(), subject.scope().connectionRevision());
            Map<String, CollectionAttempt.Outcome> latest = new LinkedHashMap<>();
            for (CollectionAttempt attempt : subject.attempts()) {
                attempted = Math.max(attempted, attempt.completedAt());
                for (CollectionAttempt.Outcome outcome : attempt.outcomes()) latest.put(outcome.operation(), outcome);
            }
            for (CollectionAttempt.Outcome outcome : latest.values()) {
                SocialError error = outcome.error();
                if (error == null && "SUCCESS".equals(outcome.adapterStatus())) continue;
                SocialOperation operation = "FOLLOWER_COUNT".equals(outcome.operation())
                        ? SocialOperation.READ_FOLLOWER_COUNT : SocialOperation.READ_POST_METRICS;
                errors.add(new DashboardError(scope, operation, error,
                        error == null ? LocalFailure.CACHE_READ_FAILED : null, outcome.retryAfterAt()));
                offline |= error != null && error.code == SocialError.Code.NETWORK_ERROR;
            }
        }
        // Admission/cancel/busy can fail without any new persisted subject outcome.
        for (FrozenMetricCollection.JobResult job : collected.results()) {
            if (job.result().state() == MetricCollectionCoordinator.State.COMPLETE) continue;
            ChannelScope scope = new ChannelScope(job.job().scope().platform(), job.job().scope().channelId(), job.job().scope().connectionRevision());
            boolean represented = false;
            for (DashboardError error : errors) if (scope.equals(error.scope())) represented = true;
            if (!represented) errors.add(new DashboardError(scope, job.job().follower() ? SocialOperation.READ_FOLLOWER_COUNT
                    : SocialOperation.READ_POST_METRICS, null, LocalFailure.CACHE_READ_FAILED, job.result().retryAt()));
        }
        return new RoomAnalyticsSource.Refresh(attempted, offline, errors);
    }
}
