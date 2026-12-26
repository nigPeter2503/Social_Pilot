package com.socialpilot.app.domain.goal;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.HashSet;

/** Create/edit boundary for count goals. The write port is deliberately not bound to runtime yet. */
public final class GoalRevisionEditor {
    public enum Status { SAVED, INVALID, CONFLICT, STALE_SCOPE }
    public enum Field { GOAL, REVISION, SCOPE, METRIC, BASELINE, TARGET, BASELINE_SOURCE, COHORT, PERIOD }
    public enum Code { REQUIRED, INVALID_NUMBER, NEGATIVE, FRACTIONAL, OUT_OF_LONG_RANGE,
        TARGET_NOT_GREATER, MUST_BE_ZERO, INVALID_METADATA, INVALID_REVISION, INVALID_SCOPE,
        INVALID_PERIOD, INVALID_SOURCE, STALE_SOURCE, PARTIAL_SOURCE }
    public enum WriteOutcome { SAVED, CONFLICT, STALE_SCOPE }

    /** Metadata is supplied by the producer; baseline/target text is the user's current input. */
    public record Input(GoalDefinition metadata, String baseline, String target) {}
    public record FieldError(Field field, Code code, GoalCalculator.Reason sourceReason) {}

    /** Exact module-local mapping for a future adapter; not a new shared analytics DTO. */
    public static final class CountRevision {
        public final GoalDefinition goal;
        public final long baselineValue, targetValue;

        private CountRevision(GoalDefinition metadata, long baseline, long target) {
            baselineValue = baseline;
            targetValue = target;
            goal = new GoalDefinition(metadata.goalId, metadata.revision, metadata.scope,
                    metadata.connectionRevision, metadata.definition, metadata.definitionVersion,
                    metadata.unit, metadata.kind, BigDecimal.valueOf(baseline), metadata.baselineIds,
                    BigDecimal.valueOf(target), metadata.start, metadata.end, metadata.zoneId,
                    metadata.cohort, metadata.createdAt);
        }
    }

    public record Result(Status status, List<FieldError> errors, Input input, CountRevision revision) {
        public Result {
            errors = Collections.unmodifiableList(new ArrayList<>(errors));
        }
    }

    /**
     * Adapter must atomically recheck current scope and expected revision, then insert the new
     * immutable revision. No retry/overwrite is permitted. There is no production implementation
     * until the Room schema/lifecycle decision is supplied by its owner.
     */
    public interface WritePort {
        WriteOutcome saveRevision(CountRevision revision, long expectedPreviousRevision,
                                  String currentScope, long currentConnectionRevision);
    }

    private final WritePort writes;

    public GoalRevisionEditor(WritePort writes) {
        this.writes = Objects.requireNonNull(writes);
    }

    public Result saveRevision(Input input, long expectedPreviousRevision, String currentScope,
            long currentConnectionRevision, Map<String, GoalSample> baselineSources, long now) {
        List<FieldError> errors = new ArrayList<>();
        if (input == null || input.metadata() == null) {
            errors.add(error(Field.GOAL, Code.REQUIRED));
            return new Result(Status.INVALID, errors, input, null);
        }
        Long baseline = count(input.baseline(), Field.BASELINE, errors);
        Long target = count(input.target(), Field.TARGET, errors);
        GoalDefinition metadata = input.metadata();
        if (!text(metadata.scope) || metadata.connectionRevision < 1) {
            errors.add(error(Field.SCOPE, Code.INVALID_SCOPE));
        }
        if (!text(metadata.goalId)) errors.add(error(Field.GOAL, Code.REQUIRED));
        if (expectedPreviousRevision < 0 || expectedPreviousRevision == Long.MAX_VALUE
                || metadata.revision != expectedPreviousRevision + 1) {
            errors.add(error(Field.REVISION, Code.INVALID_REVISION));
        }
        if (!text(metadata.definition) || !text(metadata.definitionVersion) || !text(metadata.unit)
                || metadata.kind == null) errors.add(error(Field.METRIC, Code.INVALID_METADATA));
        if (metadata.start < 0 || metadata.end <= metadata.start || !validZone(metadata.zoneId)) {
            errors.add(error(Field.PERIOD, Code.INVALID_PERIOD));
        }
        boolean invalidCohort = metadata.kind == GoalDefinition.Kind.ENGAGEMENT_INCREASE && metadata.cohort.isEmpty();
        HashSet<String> cohortIds = new HashSet<>();
        for (String id : metadata.cohort) {
            if (!text(id) || !cohortIds.add(id)) invalidCohort = true;
        }
        if (invalidCohort) {
            errors.add(error(Field.COHORT, Code.INVALID_SOURCE));
        }
        HashSet<String> baselineIds = new HashSet<>();
        for (String id : metadata.baselineIds) {
            if (!text(id) || !baselineIds.add(id)) {
                errors.add(error(Field.BASELINE_SOURCE, Code.INVALID_SOURCE));
                break;
            }
        }
        if (baseline != null && target != null && target <= baseline) {
            errors.add(error(Field.TARGET, Code.TARGET_NOT_GREATER));
        }
        if (baseline != null && metadata.kind == GoalDefinition.Kind.ENGAGEMENT_INCREASE && baseline != 0) {
            errors.add(error(Field.BASELINE, Code.MUST_BE_ZERO));
        }
        if (!errors.isEmpty()) return new Result(Status.INVALID, errors, input, null);
        if (!metadata.scope.equals(currentScope) || metadata.connectionRevision != currentConnectionRevision) {
            return new Result(Status.STALE_SCOPE, errors, input, null);
        }
        CountRevision revision = new CountRevision(metadata, baseline, target);
        if (baselineSources == null) {
            errors.add(error(Field.BASELINE_SOURCE, Code.REQUIRED));
            return new Result(Status.INVALID, errors, input, null);
        }
        GoalCalculator.Reason reason = GoalCalculator.validate(revision.goal, currentScope,
                currentConnectionRevision, baselineSources, now);
        if (reason != GoalCalculator.Reason.NONE) {
            Field field = reason == GoalCalculator.Reason.INVALID_INPUT ? Field.GOAL : Field.BASELINE_SOURCE;
            Code code = reason == GoalCalculator.Reason.STALE ? Code.STALE_SOURCE
                    : reason == GoalCalculator.Reason.PARTIAL_COVERAGE ? Code.PARTIAL_SOURCE
                    : reason == GoalCalculator.Reason.INVALID_INPUT ? Code.INVALID_METADATA : Code.INVALID_SOURCE;
            errors.add(new FieldError(field, code, reason));
            return new Result(Status.INVALID, errors, input, null);
        }
        WriteOutcome outcome = Objects.requireNonNull(writes.saveRevision(revision,
                expectedPreviousRevision, currentScope, currentConnectionRevision));
        Status status = outcome == WriteOutcome.SAVED ? Status.SAVED
                : outcome == WriteOutcome.CONFLICT ? Status.CONFLICT : Status.STALE_SCOPE;
        return new Result(status, errors, input, revision);
    }

    private static Long count(String raw, Field field, List<FieldError> errors) {
        if (!text(raw)) {
            errors.add(error(field, Code.REQUIRED));
            return null;
        }
        final BigDecimal value;
        try {
            value = new BigDecimal(raw.trim());
        } catch (NumberFormatException invalid) {
            errors.add(error(field, Code.INVALID_NUMBER));
            return null;
        }
        if (value.signum() < 0) {
            errors.add(error(field, Code.NEGATIVE));
            return null;
        }
        if (value.stripTrailingZeros().scale() > 0) {
            errors.add(error(field, Code.FRACTIONAL));
            return null;
        }
        try {
            return value.longValueExact();
        } catch (ArithmeticException overflow) {
            errors.add(error(field, Code.OUT_OF_LONG_RANGE));
            return null;
        }
    }

    private static boolean validZone(String zone) {
        return text(zone) && (zone.equals("UTC") || zone.contains("/"))
                && java.util.Arrays.asList(java.util.TimeZone.getAvailableIDs()).contains(zone);
    }

    private static boolean text(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private static FieldError error(Field field, Code code) {
        return new FieldError(field, code, null);
    }
}
