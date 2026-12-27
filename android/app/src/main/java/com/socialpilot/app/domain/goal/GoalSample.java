package com.socialpilot.app.domain.goal;
import java.math.BigDecimal;
import java.util.*;

/** Level observation or non-overlapping validated delta interval supplied by an unbound port. */
public final class GoalSample {
    public final String id, scope, definition, version, unit;
    public final long connectionRevision, at, actualStart, actualEnd;
    public final BigDecimal value;
    public final GoalDefinition.Kind kind;
    public final boolean fullCoverage, stale, reset;
    public final List<String> cohort;
    public GoalSample(String id, String scope, long revision, String definition, String version,
            String unit, GoalDefinition.Kind kind, BigDecimal value, long at, long start, long end,
            boolean full, boolean stale, boolean reset, List<String> cohort) {
        this.id = id; this.scope = scope; connectionRevision = revision; this.definition = definition;
        this.version = version; this.unit = unit; this.kind = kind; this.value = value;
        this.at = at; actualStart = start; actualEnd = end; fullCoverage = full; this.stale = stale;
        this.reset = reset; this.cohort = GoalDefinition.immutable(cohort);
    }
    public boolean compatible(GoalDefinition g) {
        return Objects.equals(scope, g.scope) && connectionRevision == g.connectionRevision
                && Objects.equals(definition, g.definition) && Objects.equals(version, g.definitionVersion)
                && Objects.equals(unit, g.unit) && kind == g.kind && cohort.equals(g.cohort);
    }
}
