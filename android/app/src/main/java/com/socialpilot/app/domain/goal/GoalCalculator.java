package com.socialpilot.app.domain.goal;
import java.math.*;
import java.util.*;

public final class GoalCalculator {
    public enum Reason { NONE, INVALID_INPUT, STALE_SCOPE, MISSING_BASELINE, MISSING_CURRENT,
        ZERO_DENOMINATOR, INCOMPATIBLE_SOURCE, PARTIAL_COVERAGE, STALE, COUNTER_RESET }
    public enum Completion { UNKNOWN, IN_PROGRESS, REACHED, NOT_REACHED }
    public static final class Progress {
        public final GoalDefinition goal;
        public final BigDecimal actual, rawProgress;
        public final Reason reason;
        public final Completion completion;
        public final List<String> sourceIds;
        public final long calculatedAt;
        Progress(GoalDefinition goal, BigDecimal actual, BigDecimal progress, Reason reason, Completion completion,
                List<String> sources, long now) {
            this.goal = goal; this.actual = actual; rawProgress = progress; this.reason = reason; this.completion = completion;
            sourceIds = GoalDefinition.immutable(sources); calculatedAt = now;
        }
    }
    private GoalCalculator() {}
    private static boolean text(String s) { return s != null && !s.trim().isEmpty(); }
    public static Reason validate(GoalDefinition g, String currentScope, long currentRevision,
            Map<String, GoalSample> baselineSources, long now) {
        if (!text(g.goalId) || g.revision < 1 || !text(g.scope) || g.connectionRevision < 1
                || !text(g.definition) || !text(g.definitionVersion) || !text(g.unit) || g.kind == null
                || g.start < 0 || g.end <= g.start || g.createdAt < 0 || g.createdAt > now
                || !Arrays.asList(TimeZone.getAvailableIDs()).contains(g.zoneId)
                || !("UTC".equals(g.zoneId) || g.zoneId.contains("/"))
                || g.target == null || g.target.signum() <= 0
                || new HashSet<>(g.cohort).size() != g.cohort.size()) return Reason.INVALID_INPUT;
        if (!g.scope.equals(currentScope) || currentRevision != g.connectionRevision) return Reason.STALE_SCOPE;
        if (g.baseline == null || g.baselineIds.isEmpty()) return Reason.MISSING_BASELINE;
        if (g.baseline.signum() < 0 || new HashSet<>(g.baselineIds).size() != g.baselineIds.size()) return Reason.INVALID_INPUT;
        if (g.kind == GoalDefinition.Kind.FOLLOWER_LEVEL && g.target.compareTo(g.baseline) <= 0)
            return g.target.compareTo(g.baseline) == 0 ? Reason.ZERO_DENOMINATOR : Reason.INVALID_INPUT;
        if (g.kind == GoalDefinition.Kind.ENGAGEMENT_INCREASE && (g.baseline.signum() != 0 || g.cohort.isEmpty())) return Reason.INVALID_INPUT;
        for (String id : g.baselineIds) {
            GoalSample source = baselineSources.get(id);
            if (source == null || source.value == null) return Reason.MISSING_BASELINE;
            if (source.stale) return Reason.STALE;
            if (!source.fullCoverage) return Reason.PARTIAL_COVERAGE;
            if (!text(id) || !id.equals(source.id) || !source.compatible(g) || source.at > g.start || source.reset)
                return Reason.INCOMPATIBLE_SOURCE;
        }
        if (g.kind == GoalDefinition.Kind.FOLLOWER_LEVEL && (g.baselineIds.size() != 1
                || baselineSources.get(g.baselineIds.get(0)).value.compareTo(g.baseline) != 0)) return Reason.INCOMPATIBLE_SOURCE;
        return Reason.NONE;
    }
    public static Progress calculate(GoalDefinition g, String scope, long revision,
            Map<String, GoalSample> baselines, List<GoalSample> observations, long now) {
        Reason invalid = validate(g, scope, revision, baselines, now);
        if (invalid != Reason.NONE) return unknown(g, invalid, now);
        List<GoalSample> samples = new ArrayList<>(); Set<String> ids = new HashSet<>();
        boolean level = g.kind == GoalDefinition.Kind.FOLLOWER_LEVEL;
        for (GoalSample sample : observations) {
            // LEVEL belongs to the observation time. A DELTA may arrive after its interval closes.
            if (sample.at > now || (level && (sample.at < g.start || sample.at >= g.end))) continue;
            if (!sample.compatible(g) || !text(sample.id) || !ids.add(sample.id)) return unknown(g, Reason.INCOMPATIBLE_SOURCE, now);
            samples.add(sample);
        }
        Collections.sort(samples, (a, b) -> {
            int order = level ? Long.compare(a.at, b.at) : Long.compare(a.actualStart, b.actualStart);
            return order == 0 ? a.id.compareTo(b.id) : order;
        });
        if (samples.isEmpty()) return unknown(g, Reason.MISSING_CURRENT, now);
        List<String> used = new ArrayList<>(g.baselineIds);
        BigDecimal actual = BigDecimal.ZERO; Reason reason = Reason.NONE;
        long coveredUntil = g.start;
        if (level) samples = Collections.singletonList(samples.get(samples.size() - 1));
        for (GoalSample s : samples) {
            used.add(s.id);
            if (s.value == null) return unknown(g, Reason.MISSING_CURRENT, now);
            if (s.reset) return unknown(g, Reason.COUNTER_RESET, now);
            if (s.value.signum() < 0) return unknown(g, Reason.INCOMPATIBLE_SOURCE, now);
            if (s.stale) reason = Reason.STALE;
            else if (!s.fullCoverage && reason == Reason.NONE) reason = Reason.PARTIAL_COVERAGE;
            if (level) actual = s.value;
            else {
                if (s.actualStart < g.start || s.actualEnd > g.end || s.actualEnd <= s.actualStart
                        || s.actualEnd > s.at || s.actualStart < coveredUntil) return unknown(g, Reason.INCOMPATIBLE_SOURCE, now);
                if (s.actualStart != coveredUntil && reason == Reason.NONE) reason = Reason.PARTIAL_COVERAGE;
                coveredUntil = s.actualEnd; actual = actual.add(s.value);
            }
        }
        if (!level && coveredUntil < Math.min(now, g.end)
                && reason == Reason.NONE) reason = Reason.PARTIAL_COVERAGE;
        BigDecimal denominator = g.target.subtract(g.baseline);
        if (denominator.signum() == 0) return unknown(g, Reason.ZERO_DENOMINATOR, now);
        BigDecimal progress = actual.subtract(g.baseline).multiply(new BigDecimal("100")).divide(denominator, MathContext.DECIMAL128);
        // Completion uses exact actual/target comparison, never a rounded percentage.
        Completion completion = reason != Reason.NONE ? Completion.UNKNOWN : actual.compareTo(g.target) >= 0
                ? Completion.REACHED : now >= g.end ? Completion.NOT_REACHED : Completion.IN_PROGRESS;
        return new Progress(g, actual, progress, reason, completion, used, now);
    }
    private static Progress unknown(GoalDefinition goal, Reason reason, long now) {
        return new Progress(goal, null, null, reason, Completion.UNKNOWN, Collections.emptyList(), now);
    }
}
