package com.socialpilot.app.domain.goal;

import com.socialpilot.app.domain.contract.analytics.DashboardData;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope;
import com.socialpilot.app.domain.contract.social.AccountType;
import java.math.BigDecimal;
import java.util.*;

/** Opt-in read projection. Producer metadata is required; this does not register a shared DTO. */
public final class GoalReadEnvelope {
    public static final String CONTRACT = "sp048-count-goal/0.1.0";
    public enum Unavailable { NO_PROGRESS, MISSING_METADATA, IDENTITY_MISMATCH, MISSING_SOURCE, SOURCE_MISMATCH, INVALID_COUNT }
    public record Result(GoalReadEnvelope value, Unavailable unavailable) {}
    public record Scope(String scopeKey, ChannelScope channel, AccountType accountType, String externalAccountId) {}
    public record Metadata(String goalId, long revision, String definitionId, String definitionVersion,
                           String unit, Scope scope) {}
    /** Original source record and its producer supplied collection metadata; never a fabricated MetricSource. */
    public record Source(GoalSample sample, Scope scope, String namespace, String snapshotId,
                         String collectionId, String sourceRef, long collectedAt) {}
    public record ProgressExact(String actualDecimal, String rawProgressDecimal, String precision,
                                GoalCalculator.Reason reason, GoalCalculator.Completion completion, long calculatedAt) {}
    public final String contractVersion = CONTRACT;
    public final DashboardData.GoalView goal;
    public final Metadata metadata;
    public final ProgressExact progressExact;
    public final List<Source> baselineSources, actualSources;

    private GoalReadEnvelope(GoalCalculator.Progress p, Metadata metadata, long baseline, long target,
                             List<Source> baselines, List<Source> actuals) {
        GoalDefinition g = p.goal;
        this.metadata = metadata;
        // Legacy progress stays absent: exact values and original provenance are authoritative here.
        goal = new DashboardData.GoalView(g.goalId, g.revision, metadata.scope.channel,
                g.kind == GoalDefinition.Kind.FOLLOWER_LEVEL ? DashboardData.GoalKind.FOLLOWER_LEVEL
                        : DashboardData.GoalKind.ENGAGEMENT_INCREASE,
                g.definition, baseline, snapshotIds(baselines), target, g.start, g.end, g.zoneId, g.cohort, g.createdAt, null);
        progressExact = new ProgressExact(decimal(p.actual), decimal(p.rawProgress), "DECIMAL128",
                p.reason, p.completion, p.calculatedAt);
        baselineSources = Collections.unmodifiableList(new ArrayList<>(baselines));
        actualSources = Collections.unmodifiableList(new ArrayList<>(actuals));
    }

    public static Result map(GoalCalculator.Progress p, Metadata metadata, Map<String, Source> sources) {
        if (p == null) return absent(Unavailable.NO_PROGRESS);
        if (!complete(metadata) || sources == null) return absent(Unavailable.MISSING_METADATA);
        GoalDefinition g = p.goal;
        Scope scope = metadata.scope;
        if (!Objects.equals(metadata.goalId, g.goalId) || metadata.revision != g.revision
                || !Objects.equals(metadata.definitionId, g.definition)
                || !Objects.equals(metadata.definitionVersion, g.definitionVersion) || !Objects.equals(metadata.unit, g.unit)
                || !scope.scopeKey.equals(g.scope) || scope.channel.connectionRevision() != g.connectionRevision)
            return absent(Unavailable.IDENTITY_MISMATCH);
        // Successful/numeric calculations prefix sourceIds with baselineIds. The suffix
        // records actual observations, which can include the very same start-time leaf.
        List<String> actualIds = Collections.emptyList();
        if (!p.sourceIds.isEmpty()) {
            int prefix = g.baselineIds.size();
            if (p.sourceIds.size() < prefix || !p.sourceIds.subList(0, prefix).equals(g.baselineIds))
                return absent(Unavailable.SOURCE_MISMATCH);
            actualIds = p.sourceIds.subList(prefix, p.sourceIds.size());
        }
        List<Source> baselines = new ArrayList<>(), actuals = new ArrayList<>();
        Set<String> ids = new LinkedHashSet<>(g.baselineIds);
        ids.addAll(p.sourceIds);
        for (String id : ids) {
            Source source = sources.get(id);
            if (source == null) return absent(Unavailable.MISSING_SOURCE);
            if (source.sample == null || !complete(source.scope) || !text(source.namespace)
                    || !text(source.snapshotId) || !text(source.collectionId) || !text(source.sourceRef))
                return absent(Unavailable.MISSING_METADATA);
            if (!id.equals(source.sample.id) || !scope.equals(source.scope) || !source.sample.compatible(g)
                    || source.collectedAt < source.sample.at) return absent(Unavailable.SOURCE_MISMATCH);

        }
        for (String id : g.baselineIds) baselines.add(sources.get(id));
        for (String id : new LinkedHashSet<>(actualIds)) actuals.add(sources.get(id));
        try {
            return new Result(new GoalReadEnvelope(p, metadata, g.baseline.longValueExact(),
                    g.target.longValueExact(), baselines, actuals), null);
        } catch (ArithmeticException | NullPointerException invalid) {
            return absent(Unavailable.INVALID_COUNT);
        }
    }
    private static String decimal(BigDecimal value) { return value == null ? null : value.stripTrailingZeros().toPlainString(); }
    private static List<String> snapshotIds(List<Source> sources) {
        List<String> ids = new ArrayList<>();
        for (Source source : sources) ids.add(source.snapshotId);
        return ids;
    }
    private static Result absent(Unavailable reason) { return new Result(null, reason); }
    private static boolean text(String value) { return value != null && !value.trim().isEmpty(); }
    private static boolean complete(Scope s) {
        return s != null && text(s.scopeKey) && s.channel != null && s.accountType != null && text(s.externalAccountId);
    }
    private static boolean complete(Metadata m) {
        return m != null && text(m.goalId) && m.revision > 0 && text(m.definitionId)
                && text(m.definitionVersion) && text(m.unit) && complete(m.scope);
    }
}
