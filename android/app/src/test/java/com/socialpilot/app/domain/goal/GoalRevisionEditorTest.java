package com.socialpilot.app.domain.goal;

import static org.junit.Assert.*;
import static com.socialpilot.app.domain.goal.GoalRevisionEditor.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/** Recording write intent only: this is not a Room/persistence implementation. */
public class GoalRevisionEditorTest {
    private static final long START = 1796576400000L, END = START + 604800000L;
    private final List<CountRevision> intents = new ArrayList<>();
    private final Map<String, GoalSample> sources = new HashMap<>();
    private WriteOutcome outcome = WriteOutcome.SAVED;
    private long expectedSeen;
    private final GoalRevisionEditor editor = new GoalRevisionEditor((revision, expected, scope, connection) -> {
        assertEquals(revision.goal.scope, scope);
        assertEquals(revision.goal.connectionRevision, connection);
        intents.add(revision);
        expectedSeen = expected;
        return outcome;
    });

    private GoalDefinition metadata(GoalDefinition.Kind kind, long revision) {
        return new GoalDefinition("goal-1", revision, "producer-scope", 3,
                "producer-definition", "producer-v2", "COUNT", kind, null,
                Collections.singletonList("baseline-source"), null, START, END,
                "Asia/Ho_Chi_Minh", kind == GoalDefinition.Kind.ENGAGEMENT_INCREASE
                        ? Arrays.asList("post-b", "post-a") : Collections.emptyList(), START);
    }

    private GoalSample source(GoalDefinition g, String value, boolean full, boolean stale, boolean reset) {
        return new GoalSample("baseline-source", g.scope, g.connectionRevision, g.definition,
                g.definitionVersion, g.unit, g.kind, new BigDecimal(value), START, START, START,
                full, stale, reset, g.cohort);
    }

    private Input input(GoalDefinition.Kind kind, String baseline, String target, long revision) {
        GoalDefinition g = metadata(kind, revision);
        sources.put("baseline-source", source(g, baseline == null ? "100" : baseline, true, false, false));
        return new Input(g, baseline, target);
    }

    private Result save(Input input, long previous) {
        return editor.saveRevision(input, previous, "producer-scope", 3, sources, START + 1000);
    }

    private void error(Result result, Field field, Code code) {
        assertEquals(Status.INVALID, result.status());
        assertTrue(result.errors().stream().anyMatch(e -> e.field() == field && e.code() == code));
        assertNull(result.revision());
    }

    @Test public void validCountsAndIntegralDecimalRepresentationsUseExactMapping() {
        for (String value : Arrays.asList("120", "120.0", " 120.000 ", "1.20E2")) {
            Input input = input(GoalDefinition.Kind.FOLLOWER_LEVEL, "100.0", value, 1);
            Result result = save(input, 0);
            assertEquals(Status.SAVED, result.status());
            assertSame(input, result.input());
            assertEquals(100, result.revision().baselineValue);
            assertEquals(120, result.revision().targetValue);
            assertEquals(0, expectedSeen);
        }
        assertEquals(4, intents.size());
    }

    @Test public void zeroBaselineAndMaximumLongAreValidForBothKinds() {
        for (GoalDefinition.Kind kind : GoalDefinition.Kind.values()) {
            Result result = save(input(kind, "0.0", Long.MAX_VALUE + ".0", 1), 0);
            assertEquals(Status.SAVED, result.status());
            assertEquals(Long.MAX_VALUE, result.revision().targetValue);
            assertEquals(0, result.revision().baselineValue);
        }
        assertEquals(2, intents.size());
    }

    @Test public void missingMalformedNegativeFractionalAndOverflowNeverReachWritePort() {
        String[] raw = {null, "", "abc", "NaN", "-1", "100.5", "9223372036854775808", "1e100000"};
        Code[] codes = {Code.REQUIRED, Code.REQUIRED, Code.INVALID_NUMBER, Code.INVALID_NUMBER,
                Code.NEGATIVE, Code.FRACTIONAL, Code.OUT_OF_LONG_RANGE, Code.OUT_OF_LONG_RANGE};
        for (GoalDefinition.Kind kind : GoalDefinition.Kind.values()) {
            for (int i = 0; i < raw.length; i++) {
                Input valid = input(kind, "0", "120", 1);
                error(save(new Input(valid.metadata(), raw[i], "120"), 0), Field.BASELINE, codes[i]);
                error(save(new Input(valid.metadata(), "0", raw[i]), 0), Field.TARGET, codes[i]);
            }
        }
        assertTrue(intents.isEmpty());
        assertEquals(Status.INVALID, save(null, 0).status());
    }

    @Test public void equalAndLowerTargetsAreFieldErrorsWithoutOverflow() {
        for (String target : Arrays.asList("100", "99", "0")) {
            error(save(input(GoalDefinition.Kind.FOLLOWER_LEVEL, "100", target, 1), 0),
                    Field.TARGET, Code.TARGET_NOT_GREATER);
        }
        error(save(input(GoalDefinition.Kind.FOLLOWER_LEVEL, Long.toString(Long.MAX_VALUE),
                Long.toString(Long.MAX_VALUE), 1), 0), Field.TARGET, Code.TARGET_NOT_GREATER);
        error(save(input(GoalDefinition.Kind.ENGAGEMENT_INCREASE, "0", "0", 1), 0),
                Field.TARGET, Code.TARGET_NOT_GREATER);
        assertTrue(intents.isEmpty());
    }

    @Test public void engagementRequiresZeroAndPreservesFixedCohort() {
        error(save(input(GoalDefinition.Kind.ENGAGEMENT_INCREASE, "1", "60", 1), 0),
                Field.BASELINE, Code.MUST_BE_ZERO);
        Result result = save(input(GoalDefinition.Kind.ENGAGEMENT_INCREASE, "0", "60", 1), 0);
        assertEquals(Status.SAVED, result.status());
        assertEquals(Arrays.asList("post-b", "post-a"), result.revision().goal.cohort);
        assertEquals(1, intents.size());
    }

    @Test public void mappingRetainsEveryProducerMetadataFieldAcrossCreateAndEdit() {
        for (long revision : new long[]{1, 2}) {
            Input input = input(GoalDefinition.Kind.ENGAGEMENT_INCREASE, "0", "60", revision);
            GoalDefinition original = input.metadata();
            GoalDefinition mapped = save(input, revision - 1).revision().goal;
            assertEquals(original.goalId, mapped.goalId);
            assertEquals(original.revision, mapped.revision);
            assertEquals(original.scope, mapped.scope);
            assertEquals(original.connectionRevision, mapped.connectionRevision);
            assertEquals(original.definition, mapped.definition);
            assertEquals(original.definitionVersion, mapped.definitionVersion);
            assertEquals(original.unit, mapped.unit);
            assertEquals(original.kind, mapped.kind);
            assertEquals(original.baselineIds, mapped.baselineIds);
            assertEquals(original.cohort, mapped.cohort);
            assertEquals(original.start, mapped.start);
            assertEquals(original.end, mapped.end);
            assertEquals(original.zoneId, mapped.zoneId);
            assertEquals(original.createdAt, mapped.createdAt);
            assertEquals(revision - 1, expectedSeen);
        }
        assertEquals(2, intents.size());
    }

    @Test public void invalidEditRetainsInputAndPreviousGoalWithoutAnotherWriteIntent() {
        Result first = save(input(GoalDefinition.Kind.FOLLOWER_LEVEL, "100", "120", 1), 0);
        CountRevision previous = first.revision();
        Input edit = input(GoalDefinition.Kind.FOLLOWER_LEVEL, "100", "120.5", 2);
        Result invalid = save(edit, 1);
        error(invalid, Field.TARGET, Code.FRACTIONAL);
        assertSame(edit, invalid.input());
        assertSame(previous, intents.get(0));
        assertEquals(120, previous.targetValue);
        assertEquals(1, previous.goal.revision);
        assertEquals(1, intents.size());
    }

    @Test public void conflictAndScopeRaceAreReturnedOnceWithOriginalInput() {
        Input input = input(GoalDefinition.Kind.FOLLOWER_LEVEL, "100", "130", 2);
        for (WriteOutcome next : Arrays.asList(WriteOutcome.CONFLICT, WriteOutcome.STALE_SCOPE)) {
            outcome = next;
            Result result = save(input, 1);
            assertEquals(next == WriteOutcome.CONFLICT ? Status.CONFLICT : Status.STALE_SCOPE, result.status());
            assertSame(input, result.input());
        }
        assertEquals(2, intents.size());
        assertEquals(1, expectedSeen);
    }

    @Test public void staleOrInvalidScopeIsRejectedBeforeWrite() {
        Input input = input(GoalDefinition.Kind.FOLLOWER_LEVEL, "100", "120", 1);
        assertEquals(Status.STALE_SCOPE, editor.saveRevision(input, 0, "other-scope", 3, sources, START).status());
        assertEquals(Status.STALE_SCOPE, editor.saveRevision(input, 0, "producer-scope", 4, sources, START).status());
        GoalDefinition g = input.metadata();
        GoalDefinition invalid = new GoalDefinition(g.goalId, 1, "", 0, g.definition, g.definitionVersion,
                g.unit, g.kind, null, g.baselineIds, null, g.start, g.end, g.zoneId, g.cohort, g.createdAt);
        error(save(new Input(invalid, "100", "120"), 0), Field.SCOPE, Code.INVALID_SCOPE);
        assertTrue(intents.isEmpty());
    }

    @Test public void baselineSourcesAreRequiredFreshCompatibleAndExact() {
        Input input = input(GoalDefinition.Kind.FOLLOWER_LEVEL, "100", "120", 1);
        sources.clear();
        error(save(input, 0), Field.BASELINE_SOURCE, Code.INVALID_SOURCE);
        sources.put("baseline-source", source(input.metadata(), "99", true, false, false));
        error(save(input, 0), Field.BASELINE_SOURCE, Code.INVALID_SOURCE);
        sources.put("baseline-source", source(input.metadata(), "100", false, false, false));
        Result partial = save(input, 0);
        error(partial, Field.BASELINE_SOURCE, Code.PARTIAL_SOURCE);
        assertEquals(GoalCalculator.Reason.PARTIAL_COVERAGE, partial.errors().get(0).sourceReason());
        sources.put("baseline-source", source(input.metadata(), "100", true, true, false));
        error(save(input, 0), Field.BASELINE_SOURCE, Code.STALE_SOURCE);
        sources.put("baseline-source", source(input.metadata(), "100", true, false, true));
        error(save(input, 0), Field.BASELINE_SOURCE, Code.INVALID_SOURCE);
        GoalDefinition other = metadata(GoalDefinition.Kind.ENGAGEMENT_INCREASE, 1);
        sources.put("baseline-source", source(other, "100", true, false, false));
        error(save(input, 0), Field.BASELINE_SOURCE, Code.INVALID_SOURCE);
        assertTrue(intents.isEmpty());
    }

    @Test public void invalidRevisionOrPeriodNeverProducesWriteIntent() {
        Input input = input(GoalDefinition.Kind.FOLLOWER_LEVEL, "100", "120", 2);
        error(save(input, 0), Field.REVISION, Code.INVALID_REVISION);
        error(save(input, Long.MAX_VALUE), Field.REVISION, Code.INVALID_REVISION);
        GoalDefinition g = input.metadata();
        GoalDefinition invalid = new GoalDefinition(g.goalId, 2, g.scope, 3, g.definition, g.definitionVersion,
                g.unit, g.kind, null, g.baselineIds, null, END, START, "GMT+07", g.cohort, g.createdAt);
        error(save(new Input(invalid, "100", "120"), 1), Field.PERIOD, Code.INVALID_PERIOD);
        assertTrue(intents.isEmpty());
    }

    @Test public void missingMetricVersionOrUnitIsNeverInferred() {
        Input input = input(GoalDefinition.Kind.FOLLOWER_LEVEL, "100", "120", 1);
        GoalDefinition g = input.metadata();
        for (String[] fields : new String[][]{{null, "COUNT"}, {"producer-v2", null}}) {
            GoalDefinition missing = new GoalDefinition(g.goalId, 1, g.scope, 3, g.definition,
                    fields[0], fields[1], g.kind, null, g.baselineIds, null,
                    g.start, g.end, g.zoneId, g.cohort, g.createdAt);
            error(save(new Input(missing, "100", "120"), 0), Field.METRIC, Code.INVALID_METADATA);
        }
        assertTrue(intents.isEmpty());
    }

    @Test public void missingOrDuplicateCohortAndInvalidSourceIdsHaveFieldErrors() {
        Input input = input(GoalDefinition.Kind.ENGAGEMENT_INCREASE, "0", "60", 1);
        GoalDefinition g = input.metadata();
        for (List<String> cohort : Arrays.asList(Collections.<String>emptyList(),
                Arrays.asList("post-a", "post-a"), Collections.singletonList(""))) {
            GoalDefinition bad = new GoalDefinition(g.goalId, 1, g.scope, 3, g.definition,
                    g.definitionVersion, g.unit, g.kind, null, g.baselineIds, null,
                    g.start, g.end, g.zoneId, cohort, g.createdAt);
            error(save(new Input(bad, "0", "60"), 0), Field.COHORT, Code.INVALID_SOURCE);
        }
        GoalDefinition bad = new GoalDefinition(g.goalId, 1, g.scope, 3, g.definition,
                g.definitionVersion, g.unit, g.kind, null, Collections.singletonList(""), null,
                g.start, g.end, g.zoneId, g.cohort, g.createdAt);
        error(save(new Input(bad, "0", "60"), 0), Field.BASELINE_SOURCE, Code.INVALID_SOURCE);
        assertTrue(intents.isEmpty());
    }
}
