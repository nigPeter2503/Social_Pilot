package com.socialpilot.app.data.repository.goal;

import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.remote.social.FollowerRequest;
import com.socialpilot.app.data.remote.social.FollowerResult.Source;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope;
import com.socialpilot.app.domain.contract.social.*;
import com.socialpilot.app.domain.goal.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** Synthetic producer fixtures; no Room, HTTP or live source authorization. */
public class Sp046GoalSourceMapperTest {
    private final GoalReadEnvelope.Scope scope = new GoalReadEnvelope.Scope("opaque|scope",
            new ChannelScope(Platform.FACEBOOK,"channel",7),AccountType.PAGE,"account");
    private final MetricDefinition definition = new MetricDefinition("opaque-definition-v99", "FOLLOWER_COUNT", "COUNT",
            "CHANNEL", "GAUGE", "LATEST", "followers_count", null, null, false, List.of());
    private final Sp046GoalSourceMapper.Registry registry = new Sp046GoalSourceMapper.Registry(definition,"reviewed-version");
    private final Sp046GoalSourceMapper.Quality good = new Sp046GoalSourceMapper.Quality(true,false,false);
    private GoalDefinition goal(List<String> ids) {
        return new GoalDefinition("g",1,scope.scopeKey(),7,definition.definitionId(),"reviewed-version","COUNT",
                GoalDefinition.Kind.FOLLOWER_LEVEL,new BigDecimal("100"),ids,new BigDecimal("120"),1000,2000,"UTC",List.of(),1000);
    }
    private MetricSample raw(Long value, long at) {
        return new MetricSample(definition,value,value==null?"PROVIDER_OMITTED":null,at,"COLLECTION",at,
                null,null,null,null,null,"v25.0",Source.MO_PHONG,"redacted/source");
    }
    private Snapshot snapshot(MetricSample r, String id) {
        return new Snapshot(id,new Snapshot.Key("channel",Snapshot.Subject.CHANNEL,"channel","collection-"+id),
                new Snapshot.Scope(Platform.FACEBOOK,FollowerRequest.Account.FACEBOOK_PAGE,"channel","account",7),
                Source.MO_PHONG,r.collectedAt(),r.collectedAt(),List.of(r));
    }
    private Sp046GoalSourceMapper.Result map(GoalDefinition g, MetricSample r, Sp046GoalSourceMapper.Quality q) {
        return Sp046GoalSourceMapper.map(g,scope,snapshot(r,"s"),r,registry,q);
    }
    @Test public void snapshotToCalculatorToEnvelopePreservesIdentityPrecisionAndEvidence() {
        GoalDefinition seed=goal(List.of()); MetricSample b=raw(100L,1000),a=raw(125L,1500);
        var bm=Sp046GoalSourceMapper.map(seed,scope,snapshot(b,"base"),b,registry,good).value();
        var am=Sp046GoalSourceMapper.map(seed,scope,snapshot(a,"actual"),a,registry,good).value();
        GoalDefinition g=goal(List.of(bm.source().sample().id));
        var progress=GoalCalculator.calculate(g,g.scope,7,Map.of(bm.source().sample().id,bm.source().sample()),List.of(am.source().sample()),1600);
        var envelope=GoalReadEnvelope.map(progress,new GoalReadEnvelope.Metadata("g",1,g.definition,g.definitionVersion,g.unit,scope),
                Map.of(bm.source().sample().id,bm.source(),am.source().sample().id,am.source())).value();
        assertEquals("125",envelope.progressExact.actualDecimal());
        assertEquals("125",envelope.progressExact.rawProgressDecimal());
        assertEquals(GoalCalculator.Completion.REACHED,envelope.progressExact.completion());
        assertEquals(List.of("base"),envelope.goal.baselineSnapshotIds());
        assertSame(a,am.raw()); assertEquals("MO_PHONG",am.source().namespace());
        assertEquals(am.source().sample().id,Sp046GoalSourceMapper.map(g,scope,snapshot(a,"actual"),a,registry,good).value().source().sample().id);
        assertNotEquals(bm.source().sample().id,am.source().sample().id);
        assertEquals(new BigDecimal(Long.MAX_VALUE),map(seed,raw(Long.MAX_VALUE,1500),good).value().source().sample().value);
    }
    @Test public void missingZeroAndQualityArePreservedWithoutDefaults() {
        GoalDefinition g=goal(List.of());
        assertEquals(BigDecimal.ZERO,map(g,raw(0L,1500),good).value().source().sample().value);
        var missing=map(g,raw(null,1500),good).value();
        assertNull(missing.source().sample().value); assertEquals("PROVIDER_OMITTED",missing.raw().missingReason());
        var quality=map(g,raw(125L,1500),new Sp046GoalSourceMapper.Quality(false,true,true)).value().source().sample();
        assertFalse(quality.fullCoverage); assertTrue(quality.stale); assertTrue(quality.reset);
        assertEquals(Sp046GoalSourceMapper.Unavailable.MISSING_METADATA,map(g,raw(1L,1500),new Sp046GoalSourceMapper.Quality(null,false,false)).unavailable());
    }
    @Test public void wrongAccountRevisionRegistryAndEvidenceAreRejected() {
        GoalDefinition g=goal(List.of()); MetricSample r=raw(1L,1500); Snapshot s=snapshot(r,"s");
        var wrongAccount=new GoalReadEnvelope.Scope(scope.scopeKey(),scope.channel(),AccountType.PAGE,"other");
        var wrongRevision=new GoalReadEnvelope.Scope(scope.scopeKey(),new ChannelScope(Platform.FACEBOOK,"channel",8),AccountType.PAGE,"account");
        for(var wrong:List.of(wrongAccount,wrongRevision))
            assertEquals(Sp046GoalSourceMapper.Unavailable.SCOPE_MISMATCH,Sp046GoalSourceMapper.map(g,wrong,s,r,registry,good).unavailable());
        assertEquals(Sp046GoalSourceMapper.Unavailable.DEFINITION_MISMATCH,Sp046GoalSourceMapper.map(g,scope,s,r,new Sp046GoalSourceMapper.Registry(definition,"99"),good).unavailable());
        assertEquals(Sp046GoalSourceMapper.Unavailable.MISSING_METADATA,Sp046GoalSourceMapper.map(g,scope,s,r,null,good).unavailable());
        assertEquals(Sp046GoalSourceMapper.Unavailable.SOURCE_MISMATCH,Sp046GoalSourceMapper.map(g,scope,s,raw(2L,1500),registry,good).unavailable());
        var duplicate=new Snapshot(s.snapshotId(),s.key(),s.scope(),s.source(),1500,1500,List.of(r,r));
        assertEquals(Sp046GoalSourceMapper.Unavailable.SOURCE_MISMATCH,Sp046GoalSourceMapper.map(g,scope,duplicate,r,registry,good).unavailable());
        assertEquals(Sp046GoalSourceMapper.Unavailable.INVALID_COUNT,map(g,raw(-1L,1500),good).unavailable());
        var badTime=new Snapshot(s.snapshotId(),s.key(),s.scope(),s.source(),1600,1600,List.of(r));
        assertEquals(Sp046GoalSourceMapper.Unavailable.INVALID_TIME,Sp046GoalSourceMapper.map(g,scope,badTime,r,registry,good).unavailable());
    }
    @Test public void observedCountsCannotMasqueradeAsEngagementDelta() {
        var g=new GoalDefinition("g",1,scope.scopeKey(),7,definition.definitionId(),"reviewed-version","COUNT",
                GoalDefinition.Kind.ENGAGEMENT_INCREASE,BigDecimal.ZERO,List.of("base"),BigDecimal.TEN,1000,2000,"UTC",List.of("post"),1000);
        assertEquals(Sp046GoalSourceMapper.Unavailable.DELTA_EVIDENCE_REQUIRED,map(g,raw(10L,1500),good).unavailable());
    }
}
