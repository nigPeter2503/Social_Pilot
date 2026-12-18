package com.socialpilot.app.core;

import com.socialpilot.app.core.Sp046ObservedPolicyProposal.*;
import com.socialpilot.app.core.Sp046ObservedConsumerDraft.Status;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** MO_PHONG; expected values from the consumer semantics, never production/API acceptance. */
public class Sp046ObservedConsumerDraftTest {
    private final Scope scope=new Scope("channel","page",1,"v27.0","a".repeat(64));
    private final Context context=new Context(scope,"local","native");
    private Observation input(Kind kind,Long value,long at) {
        return new Observation(kind,scope,kind==Kind.FOLLOWER?"channel":"local",Sp046ObservedPolicyProposal.rawDefinition(kind,"v27.0"),
                value,value==null?"PROVIDER_OMITTED":null,at,at,"COLLECTION","MO_PHONG","s-"+kind,"c-"+kind,"MO_PHONG_ONLY");
    }
    private List<Observation> counters(long reaction,long comment,long share) {
        return List.of(input(Kind.REACTION,reaction,1000),input(Kind.COMMENT_TOPLEVEL,comment,2000),input(Kind.SHARE,share,3000));
    }
    @Test public void defaultOffCannotExposeProposalAsLegacyContract() {
        assertTrue(Sp046ObservedConsumerDraft.preview(false,context,counters(2,3,5),input(Kind.FOLLOWER,20L,4000)).isEmpty());
        assertFalse(Sp046ObservedConsumerDraft.PRODUCTION_ENABLED);
    }
    @Test public void independentlyNamedAndLabelledMetricsCarryFullOriginalProvenance() {
        var inputs=counters(2,3,5);var follower=input(Kind.FOLLOWER,20L,5000);
        var value=Sp046ObservedConsumerDraft.preview(true,context,inputs,follower).orElseThrow();
        assertEquals("0.2.0",value.contractVersion());assertEquals(Status.AVAILABLE,value.status());
        assertEquals(10L,value.engagement().value());assertEquals(50.0,value.rate().value());
        assertEquals("Tổng tương tác quan sát",value.engagement().labelVi());assertEquals("PERCENT",value.rate().unit());
        assertEquals(new Window(1000,5000),value.rate().observationWindow());assertEquals(4,value.rate().provenance().size());
        assertEquals(2000,value.rate().provenance().get(1).observedAt());assertEquals("COLLECTION",value.observedAtBasis());
        assertFalse(value.providerAtomicSnapshot());assertEquals("DRAFT_CONSUMER_SEMANTICS_ACK_ONLY",value.contractDecision());
        assertThrows(UnsupportedOperationException.class,()->value.rate().provenance().clear());
    }
    @Test public void explicitZeroAndAbove100RemainValues() {
        var zero=Sp046ObservedConsumerDraft.preview(true,context,counters(0,0,0),input(Kind.FOLLOWER,2L,4000)).orElseThrow();
        assertEquals(0L,zero.engagement().value());assertEquals(0.0,zero.rate().value());
        var high=Sp046ObservedConsumerDraft.preview(true,context,counters(1,1,1),input(Kind.FOLLOWER,2L,4000)).orElseThrow();
        assertEquals(150.0,high.rate().value());assertNull(high.rate().nullReason());
    }
    @Test public void zeroOrMissingFollowerIsPartialAndNeverZeroPercent() {
        for(Observation follower:Arrays.asList(null,input(Kind.FOLLOWER,0L,4000))) {
            var value=Sp046ObservedConsumerDraft.preview(true,context,counters(2,3,5),follower).orElseThrow();
            assertEquals(Status.PARTIAL,value.status());assertEquals(10L,value.engagement().value());assertNull(value.rate().value());
            assertEquals(follower==null?Reason.MISSING_COMPONENT:Reason.ZERO_DENOMINATOR,value.rate().nullReason());
        }
    }
    @Test public void missingCounterAndOutsideWindowStayUnavailableOrPartial() {
        var missing=List.of(input(Kind.REACTION,2L,1000),input(Kind.COMMENT_TOPLEVEL,3L,2000),input(Kind.SHARE,null,3000));
        var value=Sp046ObservedConsumerDraft.preview(true,context,missing,input(Kind.FOLLOWER,20L,4000)).orElseThrow();
        assertEquals(Status.UNAVAILABLE,value.status());assertNull(value.engagement().value());assertNull(value.rate().value());
        assertEquals(Reason.MISSING_COMPONENT,value.rate().nullReason());
        var late=Sp046ObservedConsumerDraft.preview(true,context,counters(2,3,5),input(Kind.FOLLOWER,20L,31001)).orElseThrow();
        assertEquals(Status.PARTIAL,late.status());assertEquals(Reason.OBSERVATION_WINDOW_EXCEEDED,late.rate().nullReason());
    }
    @Test public void invalidMetricStateCannotBeRenderedAsAvailable() {
        assertThrows(IllegalArgumentException.class,()->new Sp046ObservedConsumerDraft.Metric("id",1,"PERCENT","vi","en",0.0,
                Reason.MISSING_COMPONENT,Status.AVAILABLE,new Window(0,0),List.of()));
    }
}
