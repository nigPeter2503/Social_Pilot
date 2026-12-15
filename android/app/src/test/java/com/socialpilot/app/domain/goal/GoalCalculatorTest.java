package com.socialpilot.app.domain.goal;
import static org.junit.Assert.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.Test;

public class GoalCalculatorTest {
    private static final long START = 1796576400000L, END = START + 604800000L;
    private final Map<String, GoalSample> baselines = new HashMap<>();
    private GoalDefinition goal(GoalDefinition.Kind kind, String baseline, String target, long revision, String scope) {
        GoalDefinition g = new GoalDefinition("goal1", revision, scope, 1, "fixture-metric", "v1", "COUNT", kind,
                baseline == null ? null : new BigDecimal(baseline), Collections.singletonList("base"), new BigDecimal(target),
                START, END, "Asia/Ho_Chi_Minh", kind == GoalDefinition.Kind.FOLLOWER_LEVEL ? Collections.emptyList() : Collections.singletonList("post1"), START);
        baselines.put("base", sample(g, "base", baseline, START, START, START, true, false, false)); return g;
    }
    private GoalSample sample(GoalDefinition g, String id, String value, long at, long start, long end, boolean full, boolean stale, boolean reset) {
        return new GoalSample(id, g.scope, g.connectionRevision, g.definition, g.definitionVersion, g.unit, g.kind,
                value == null ? null : new BigDecimal(value), at, start, end, full, stale, reset, g.cohort);
    }
    private GoalCalculator.Progress progress(GoalDefinition g, String value, boolean full, boolean stale, boolean reset, long now) {
        return GoalCalculator.calculate(g, g.scope, 1, baselines, Collections.singletonList(sample(g, "actual", value, START + 1000, START, START + 1000, full, stale, reset)), now);
    }
    @Test public void followerHandComputedOracleIsUnclamped() {
        GoalDefinition g = goal(GoalDefinition.Kind.FOLLOWER_LEVEL, "100", "120", 1, "a");
        for (String[] row : new String[][]{{"110","50"},{"95","-25"},{"125","125"}}) {
            GoalCalculator.Progress p = progress(g,row[0],true,false,false,START+2000);
            assertEquals(0,new BigDecimal(row[1]).compareTo(p.rawProgress));
            assertEquals(row[0].equals("125")?GoalCalculator.Completion.REACHED:GoalCalculator.Completion.IN_PROGRESS,p.completion);
        }
        assertEquals(GoalCalculator.Completion.NOT_REACHED,progress(g,"110",true,false,false,END).completion);
        assertEquals(GoalCalculator.Completion.IN_PROGRESS,progress(g,"119.9999999999999999999",true,false,false,START+2000).completion);
    }
    @Test public void engagementOracleAndCoverageRemainSeparate() {
        GoalDefinition g=goal(GoalDefinition.Kind.ENGAGEMENT_INCREASE,"0","60",1,"a");
        GoalCalculator.Progress p=progress(g,"30",true,false,false,START+1000);
        assertEquals(0,new BigDecimal("50").compareTo(p.rawProgress));
        assertEquals(GoalCalculator.Completion.UNKNOWN,progress(g,"70",false,false,false,START+1000).completion);
        assertEquals(GoalCalculator.Reason.PARTIAL_COVERAGE,progress(g,"70",true,false,false,START+2000).reason);
    }
    @Test public void invalidInputsSaveZeroGoalsInFakeRepository() {
        List<GoalDefinition> saved=new ArrayList<>();
        for(String target:Arrays.asList("100","99","0","-1")) {
            GoalDefinition g=goal(GoalDefinition.Kind.FOLLOWER_LEVEL,"100",target,1,"a");
            if(GoalCalculator.validate(g,"a",1,baselines,START)==GoalCalculator.Reason.NONE)saved.add(g);
        }
        assertTrue(saved.isEmpty());
        GoalDefinition g=goal(GoalDefinition.Kind.FOLLOWER_LEVEL,null,"120",1,"a");
        assertEquals(GoalCalculator.Reason.MISSING_BASELINE,progress(g,"110",true,false,false,START+1000).reason);
        g=goal(GoalDefinition.Kind.FOLLOWER_LEVEL,"100","100",1,"a");
        assertEquals(GoalCalculator.Reason.ZERO_DENOMINATOR,progress(g,"110",true,false,false,START+1000).reason);
    }
    @Test public void missingStaleResetAndScopeNeverBecomeReached() {
        GoalDefinition g=goal(GoalDefinition.Kind.FOLLOWER_LEVEL,"100","120",1,"a");
        assertEquals(GoalCalculator.Reason.MISSING_CURRENT,progress(g,null,true,false,false,START+2000).reason);
        assertEquals(GoalCalculator.Reason.STALE,progress(g,"125",true,true,false,START+2000).reason);
        assertEquals(GoalCalculator.Completion.UNKNOWN,progress(g,"125",true,true,false,START+2000).completion);
        assertEquals(GoalCalculator.Reason.COUNTER_RESET,progress(g,"5",true,false,true,START+2000).reason);
        assertEquals(GoalCalculator.Reason.STALE_SCOPE,GoalCalculator.calculate(g,"b",2,baselines,Collections.emptyList(),START).reason);
        baselines.clear(); assertEquals(GoalCalculator.Reason.MISSING_BASELINE,progress(g,"125",true,false,false,START+2000).reason);
    }
    @Test public void halfOpenWindowExcludesExactEndAndLaterSamplesAndSortsSources() {
        GoalDefinition g=goal(GoalDefinition.Kind.FOLLOWER_LEVEL,"100","120",1,"a");
        List<GoalSample> s=Arrays.asList(sample(g,"after","999",END+1,END+1,END+1,true,false,false),
                sample(g,"end","999",END,END,END,true,false,false),sample(g,"inside","110",END-1,END-1,END-1,true,false,false));
        GoalCalculator.Progress p=GoalCalculator.calculate(g,"a",1,baselines,s,END+2);
        assertEquals(new BigDecimal("110"),p.actual); assertEquals(Arrays.asList("base","inside"),p.sourceIds);
        assertEquals(GoalCalculator.Completion.NOT_REACHED,p.completion);
    }
    @Test public void incompatibleDefinitionUnitCohortAndOverlappingDeltaAreRejected() {
        GoalDefinition g=goal(GoalDefinition.Kind.ENGAGEMENT_INCREASE,"0","60",1,"a");
        GoalSample bad=new GoalSample("wrong","a",1,"other","v1","PERCENT",g.kind,new BigDecimal("500"),START+1000,START,START+1000,true,false,false,g.cohort);
        assertEquals(GoalCalculator.Reason.INCOMPATIBLE_SOURCE,GoalCalculator.calculate(g,"a",1,baselines,Collections.singletonList(bad),START+1000).reason);
        List<GoalSample> overlap=Arrays.asList(sample(g,"a","30",START+1000,START,START+1000,true,false,false),sample(g,"b","30",START+1500,START+500,START+1500,true,false,false));
        assertEquals(GoalCalculator.Reason.INCOMPATIBLE_SOURCE,GoalCalculator.calculate(g,"a",1,baselines,overlap,START+1500).reason);
    }
    @Test public void newRevisionSecondScopeCancelAndReconnectDropOldCallbacks() {
        GoalDefinition g=goal(GoalDefinition.Kind.FOLLOWER_LEVEL,"100","120",1,"a");
        GoalCalculator.Progress result=progress(g,"125",true,false,false,START+2000);
        GoalObservation observer=new GoalObservation(); GoalObservation.Ticket a=observer.select(g);
        GoalDefinition newer=goal(GoalDefinition.Kind.FOLLOWER_LEVEL,"100","130",2,"a");GoalObservation.Ticket b=observer.select(newer);
        assertFalse(observer.deliver(b,newer,result));
        GoalCalculator.Progress newerResult=progress(newer,"125",true,false,false,START+2000);
        assertTrue(observer.deliver(b,newer,newerResult)); assertFalse(observer.deliver(a,g,result));
        GoalDefinition other=goal(GoalDefinition.Kind.FOLLOWER_LEVEL,"100","120",1,"b");
        assertFalse(observer.deliver(b,other,result));
        GoalDefinition reconnected=new GoalDefinition(newer.goalId,newer.revision,newer.scope,2,newer.definition,newer.definitionVersion,newer.unit,newer.kind,
                newer.baseline,newer.baselineIds,newer.target,newer.start,newer.end,newer.zoneId,newer.cohort,newer.createdAt);
        assertFalse(observer.deliver(b,reconnected,newerResult));
        GoalDefinition secondGoal=new GoalDefinition("goal2",newer.revision,newer.scope,1,newer.definition,newer.definitionVersion,newer.unit,newer.kind,
                newer.baseline,newer.baselineIds,newer.target,newer.start,newer.end,newer.zoneId,newer.cohort,newer.createdAt);
        assertFalse(observer.deliver(b,secondGoal,newerResult)); observer.cancel(); assertFalse(observer.deliver(b,newer,result));assertNull(observer.value());
    }

    private GoalDefinition period() {
        GoalDefinition g = new GoalDefinition("goal", 1, "a", 1, "engagement", "v1", "COUNT",
                GoalDefinition.Kind.ENGAGEMENT_INCREASE, BigDecimal.ZERO, Collections.singletonList("base"),
                BigDecimal.valueOf(60), 1000, 2000, "UTC", Collections.singletonList("post1"), 1000);
        baselines.put("base", sample(g, "base", "0", 1000, 1000, 1000, true, false, false));
        return g;
    }

    private GoalCalculator.Progress finish(GoalDefinition g, GoalSample... samples) {
        return GoalCalculator.calculate(g, "a", 1, baselines, Arrays.asList(samples), 2001);
    }

    private void reachesAt(long at) {
        GoalDefinition g = period();
        GoalCalculator.Progress p = finish(g, sample(g, "all", "60", at, 1000, 2000, true, false, false));
        assertEquals(p.reason.name(), GoalCalculator.Completion.REACHED, p.completion);
        assertEquals(Arrays.asList("base", "all"), p.sourceIds);
    }

    @Test public void finalDeltaAtEnd() { reachesAt(2000); }
    @Test public void finalDeltaRecordedLate() { reachesAt(2001); }

    @Test public void exactShortfallAndGapAreDifferent() {
        GoalDefinition g = period();
        assertEquals(GoalCalculator.Completion.NOT_REACHED,
                finish(g, sample(g, "all", "59", 2000, 1000, 2000, true, false, false)).completion);
        GoalSample first = sample(g, "first", "30", 2001, 1000, 1500, true, false, false);
        GoalSample last = sample(g, "last", "30", 2000, 1501, 2000, true, false, false);
        GoalCalculator.Progress p = finish(g, last, first);
        assertEquals(GoalCalculator.Completion.UNKNOWN, p.completion);
        assertEquals(GoalCalculator.Reason.PARTIAL_COVERAGE, p.reason);
    }

    @Test public void contributionOrderIsIndependentOfArrival() {
        GoalDefinition g = period();
        GoalSample first = sample(g, "z", "20", 2001, 1000, 1500, true, false, false);
        GoalSample last = sample(g, "a", "40", 2000, 1500, 2000, true, false, false);
        for (GoalCalculator.Progress p : Arrays.asList(finish(g, first, last), finish(g, last, first))) {
            assertEquals(GoalCalculator.Completion.REACHED, p.completion);
            assertEquals(BigDecimal.valueOf(60), p.actual);
            assertEquals(Arrays.asList("base", "z", "a"), p.sourceIds);
        }
        assertEquals(GoalCalculator.Reason.INCOMPATIBLE_SOURCE, finish(g, first, first).reason);
    }

    @Test public void invalidIntervalsAndMismatchedProvenanceNeverContribute() {
        GoalDefinition g = period();
        for (long[] row : new long[][]{{1999,1000,2000}, {2001,999,2000}, {2001,1000,2001},
                {2001,2000,2001}, {2000,1500,1500}}) {
            assertEquals(GoalCalculator.Reason.INCOMPATIBLE_SOURCE,
                    finish(g, sample(g, "x", "60", row[0], row[1], row[2], true, false, false)).reason);
        }
        assertEquals(GoalCalculator.Reason.MISSING_CURRENT,
                finish(g, sample(g, "x", "60", 2002, 1000, 2000, true, false, false)).reason);
        for (int i = 0; i < 6; i++) {
            GoalSample wrong = new GoalSample("x", i == 0 ? "b" : g.scope, i == 1 ? 2 : 1,
                    i == 2 ? "other" : g.definition, i == 3 ? "v2" : g.definitionVersion,
                    i == 4 ? "other" : g.unit, g.kind, g.target, 2001, 1000, 2000, true, false, false,
                    i == 5 ? Collections.singletonList("post2") : g.cohort);
            assertEquals(GoalCalculator.Reason.INCOMPATIBLE_SOURCE, finish(g, wrong).reason);
        }
    }

    @Test public void unreliableFinalDeltaKeepsReason() {
        GoalDefinition g = period();
        for (GoalCalculator.Reason reason : Arrays.asList(GoalCalculator.Reason.STALE,
                GoalCalculator.Reason.PARTIAL_COVERAGE, GoalCalculator.Reason.COUNTER_RESET)) {
            GoalCalculator.Progress p = finish(g, sample(g, "all", "60", 2001, 1000, 2000,
                    reason != GoalCalculator.Reason.PARTIAL_COVERAGE, reason == GoalCalculator.Reason.STALE,
                    reason == GoalCalculator.Reason.COUNTER_RESET));
            assertEquals(reason, p.reason);
            assertEquals(GoalCalculator.Completion.UNKNOWN, p.completion);
        }
    }
}
