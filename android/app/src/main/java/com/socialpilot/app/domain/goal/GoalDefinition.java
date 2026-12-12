package com.socialpilot.app.domain.goal;
import java.math.BigDecimal;
import java.util.*;

/** Draft write-side v0.1; deliberately independent of analytics read DTOs. */
public final class GoalDefinition {
    public enum Kind { FOLLOWER_LEVEL, ENGAGEMENT_INCREASE }
    public final String goalId, scope, definition, definitionVersion, unit, zoneId;
    public final long revision, connectionRevision, start, end, createdAt;
    public final Kind kind;
    public final BigDecimal baseline, target;
    public final List<String> baselineIds, cohort;
    public GoalDefinition(String id, long revision, String scope, long connectionRevision,
            String definition, String definitionVersion, String unit, Kind kind,
            BigDecimal baseline, List<String> baselineIds, BigDecimal target,
            long start, long end, String zoneId, List<String> cohort, long createdAt) {
        goalId = id; this.revision = revision; this.scope = scope; this.connectionRevision = connectionRevision;
        this.definition = definition; this.definitionVersion = definitionVersion; this.unit = unit;
        this.kind = kind; this.baseline = baseline; this.target = target;
        this.baselineIds = immutable(baselineIds); this.cohort = immutable(cohort);
        this.start = start; this.end = end; this.zoneId = zoneId; this.createdAt = createdAt;
    }
    static List<String> immutable(List<String> values) {
        return Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(values)));
    }
    public boolean sameRevision(GoalDefinition other) {
        return other != null && Objects.equals(goalId, other.goalId) && revision == other.revision
                && Objects.equals(scope, other.scope) && connectionRevision == other.connectionRevision
                && Objects.equals(definition, other.definition) && Objects.equals(definitionVersion, other.definitionVersion)
                && Objects.equals(unit, other.unit) && kind == other.kind && Objects.equals(baseline, other.baseline)
                && baselineIds.equals(other.baselineIds) && Objects.equals(target, other.target)
                && start == other.start && end == other.end && Objects.equals(zoneId, other.zoneId)
                && cohort.equals(other.cohort) && createdAt == other.createdAt;
    }
}
