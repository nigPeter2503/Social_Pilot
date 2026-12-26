package com.socialpilot.app.domain.goal;

import com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope;
import com.socialpilot.app.domain.contract.social.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class GoalReadEnvelopeTest {
    private final GoalReadEnvelope.Scope scope = new GoalReadEnvelope.Scope("opaque|a", new ChannelScope(Platform.FACEBOOK,"channel",1),AccountType.PAGE,"account");
    private GoalDefinition goal(String baseline, String target) {
        return new GoalDefinition("goal",1,scope.scopeKey(),1,"followers","v1","COUNT",GoalDefinition.Kind.FOLLOWER_LEVEL,
                new BigDecimal(baseline),Arrays.asList("base"),new BigDecimal(target),1000,2000,"UTC",Collections.emptyList(),1000);
    }
    private GoalSample sample(GoalDefinition g,String id,String value,long at,boolean stale,boolean full,boolean reset) {
        return new GoalSample(id,g.scope,1,g.definition,g.definitionVersion,g.unit,g.kind,value==null?null:new BigDecimal(value),at,at,at,full,stale,reset,g.cohort);
    }
    private GoalReadEnvelope.Metadata metadata(GoalDefinition g) {
        return new GoalReadEnvelope.Metadata(g.goalId,g.revision,g.definition,g.definitionVersion,g.unit,scope);
    }
    private GoalReadEnvelope.Source ref(GoalSample sample) {
        return new GoalReadEnvelope.Source(sample,scope,"producer","snapshot-"+sample.id,"collection-"+sample.id,"redacted-ref",sample.at+10);
    }
    private GoalReadEnvelope.Result read(GoalDefinition g,String value,boolean stale,boolean full,boolean reset) {
        GoalSample base=sample(g,"base",g.baseline.toPlainString(),1000,false,true,false);
        GoalSample actual=sample(g,"actual",value,1500,stale,full,reset);
        Map<String,GoalReadEnvelope.Source> refs=new HashMap<>();refs.put("base",ref(base));refs.put("actual",ref(actual));
        GoalCalculator.Progress p=GoalCalculator.calculate(g,g.scope,1,Collections.singletonMap("base",base),Arrays.asList(actual),1600);
        return GoalReadEnvelope.map(p,metadata(g),refs);
    }
    @Test public void exactOraclePreservesZeroNegativeOver100AndFractionWithoutDouble() {
        GoalDefinition g=goal("100","120");
        for(String[] row:new String[][]{{"100","0"},{"95","-25"},{"125","125"},{"119.9999999999999999999","99.9999999999999999995"}}){
            GoalReadEnvelope e=read(g,row[0],false,true,false).value();
            assertEquals(row[0],e.progressExact.actualDecimal());assertEquals(row[1],e.progressExact.rawProgressDecimal());
            assertEquals("DECIMAL128",e.progressExact.precision());assertNull(e.goal.progress());
            assertEquals(row[0].equals("125")?GoalCalculator.Completion.REACHED:GoalCalculator.Completion.IN_PROGRESS,e.progressExact.completion());
        }
        assertEquals("33.33333333333333333333333333333333",read(goal("0","3"),"1",false,true,false).value().progressExact.rawProgressDecimal());
        assertEquals("9223372036854775806.125",read(goal("0","9223372036854775807"),"9223372036854775806.125",false,true,false).value().progressExact.actualDecimal());
    }
    @Test public void nullStalePartialResetNeverBecomeCompleted() {
        GoalDefinition g=goal("100","120");
        assertNull(read(g,null,false,true,false).value().progressExact.actualDecimal());
        assertNull(read(g,null,false,true,false).value().progressExact.rawProgressDecimal());
        for(boolean[] flags:new boolean[][]{{true,true,false},{false,false,false},{false,true,true}})
            assertEquals(GoalCalculator.Completion.UNKNOWN,read(g,"125",flags[0],flags[1],flags[2]).value().progressExact.completion());
    }
    @Test public void checkedReadRequiresMetadataSourcesAndCurrentObservation() {
        GoalDefinition g=goal("100","120");GoalSample b=sample(g,"base","100",1000,false,true,false),a=sample(g,"actual","125",1500,false,true,false);
        GoalCalculator.Progress p=GoalCalculator.calculate(g,g.scope,1,Collections.singletonMap("base",b),Arrays.asList(a),1600);
        Map<String,GoalReadEnvelope.Source> refs=new HashMap<>();refs.put("base",ref(b));refs.put("actual",ref(a));
        GoalObservation observer=new GoalObservation();GoalObservation.Ticket ticket=observer.select(g);assertTrue(observer.deliver(ticket,g,p));
        GoalReadEnvelope e=observer.envelope(metadata(g),refs).value();
        assertSame(a,e.actualSources.get(0).sample());assertEquals(1510,e.actualSources.get(0).collectedAt());
        assertEquals(Arrays.asList("snapshot-base"),e.goal.baselineSnapshotIds());
        assertEquals("base",e.baselineSources.get(0).sample().id);
        refs.clear();assertEquals(1,e.actualSources.size());assertEquals(1000,e.baselineSources.get(0).sample().at);
        assertThrows(UnsupportedOperationException.class,()->e.actualSources.clear());
        assertEquals(GoalReadEnvelope.Unavailable.MISSING_METADATA,observer.envelope(null,refs).unavailable());
        assertEquals(GoalReadEnvelope.Unavailable.MISSING_SOURCE,observer.envelope(metadata(g),refs).unavailable());
        assertEquals(GoalReadEnvelope.Unavailable.IDENTITY_MISMATCH,observer.envelope(new GoalReadEnvelope.Metadata("goal",2,"followers","v1","COUNT",scope),refs).unavailable());
        refs.put("base",ref(b));refs.put("actual",new GoalReadEnvelope.Source(a,new GoalReadEnvelope.Scope("other",scope.channel(),AccountType.PAGE,"account"),"producer","s","c","ref",1510));
        assertEquals(GoalReadEnvelope.Unavailable.SOURCE_MISMATCH,observer.envelope(metadata(g),refs).unavailable());
        observer.cancel();assertEquals(GoalReadEnvelope.Unavailable.NO_PROGRESS,observer.envelope(metadata(g),refs).unavailable());assertFalse(observer.deliver(ticket,g,p));
    }

    @Test public void sameStartReadingCanBeBothBaselineAndActualWithoutLosingItsRole() {
        GoalDefinition g=goal("100","120");
        GoalSample base=sample(g,"base","100",1000,false,true,false);
        GoalReadEnvelope.Source source=ref(base);
        GoalCalculator.Progress p=GoalCalculator.calculate(g,g.scope,1,Map.of("base",base),List.of(base),1600);
        GoalReadEnvelope e=GoalReadEnvelope.map(p,metadata(g),Map.of("base",source)).value();
        assertEquals("100",e.progressExact.actualDecimal());
        assertEquals("0",e.progressExact.rawProgressDecimal());
        assertEquals(GoalCalculator.Completion.IN_PROGRESS,e.progressExact.completion());
        assertEquals(List.of(source),e.baselineSources);
        assertEquals(List.of(source),e.actualSources);
        assertSame(e.baselineSources.get(0),e.actualSources.get(0));
    }
    @Test public void unusedBaselineIsNotActualAndUnknownNeverInventsActualReferences() {
        GoalDefinition g=goal("100","120");GoalSample base=sample(g,"base","100",1000,false,true,false);
        GoalSample actual=sample(g,"actual","110",1500,false,true,false);
        var sources=Map.of("base",ref(base),"actual",ref(actual));
        var p=GoalCalculator.calculate(g,g.scope,1,Map.of("base",base),List.of(actual),1600);
        var e=GoalReadEnvelope.map(p,metadata(g),sources).value();
        assertEquals(List.of(sources.get("base")),e.baselineSources);
        assertEquals(List.of(sources.get("actual")),e.actualSources);
        var absent=GoalReadEnvelope.map(GoalCalculator.calculate(g,g.scope,1,Map.of("base",base),List.of(),1600),metadata(g),sources).value();
        assertEquals(GoalCalculator.Completion.UNKNOWN,absent.progressExact.completion());
        assertEquals(List.of(sources.get("base")),absent.baselineSources);assertTrue(absent.actualSources.isEmpty());
        for(boolean reset:new boolean[]{false,true}) {
            GoalSample missing=sample(g,"attempt",reset?"125":null,1500,false,true,reset);
            var unknown=GoalReadEnvelope.map(GoalCalculator.calculate(g,g.scope,1,Map.of("base",base),List.of(missing),1600),metadata(g),sources).value();
            assertEquals(GoalCalculator.Completion.UNKNOWN,unknown.progressExact.completion());
            assertTrue(unknown.actualSources.isEmpty());
        }
    }

}
