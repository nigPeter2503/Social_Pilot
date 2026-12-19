package com.socialpilot.app.core;

import com.socialpilot.app.core.Sp046ObservedPolicyProposal.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class Sp046ObservedPolicyProposalTest {
    private final Scope scope = new Scope("channel", "page", 1, "v27.0", "a".repeat(64));
    private final Context context = new Context(scope, "local-post", "page_post");
    private Observation sample(Kind kind, Long value, long at) {
        return new Observation(kind, scope, kind == Kind.FOLLOWER ? "channel" : "local-post",
                Sp046ObservedPolicyProposal.rawDefinition(kind, "v27.0"), value, value == null ? "PROVIDER_OMITTED" : null,
                at, at, "COLLECTION", "MO_PHONG", "fixture-snapshot-" + kind + at, "fixture-collection-" + at, "MO_PHONG_ONLY");
    }
    private List<Observation> counters(long at) {
        return List.of(sample(Kind.REACTION, 2L, at), sample(Kind.COMMENT_TOPLEVEL, 3L, at + 1000), sample(Kind.SHARE, 5L, at + 2000));
    }
    @Test public void newNamesBoundedWindowAndNoClaimOfProviderAtomicity() {
        var value = Sp046ObservedPolicyProposal.calculate(context, counters(1000), sample(Kind.FOLLOWER, 20L, 5000));
        assertEquals(Long.valueOf(10), value.observedEngagement()); assertEquals(50.0, value.perCurrentFollowerPercent(), 0);
        assertEquals(new Window(1000, 3000), value.engagementObservationWindow());
        assertEquals(new Window(1000, 5000), value.rateObservationWindow());
        assertFalse(value.providerAtomicSnapshot()); assertFalse(Sp046ObservedPolicyProposal.PRODUCTION_ENABLED);
        assertTrue(value.rateDefinitionId().contains("current-page-follower"));
        assertEquals("PROPOSED_NOT_ACCEPTED_NOT_PRODUCTION", value.acceptance());
        assertEquals(2000, value.inputs().get(1).observedAt());
    }
    @Test public void rateCanExceed100AndDoesNotUseDeltaFollowerOrImpressions() {
        var value = Sp046ObservedPolicyProposal.calculate(context, counters(1000), sample(Kind.FOLLOWER, 2L, 3000));
        assertEquals(500.0, value.perCurrentFollowerPercent(), 0); assertNull(value.rateReason());
    }
    @Test public void explicitZeroIsValidForEngagementButZeroFollowerIsNullRate() {
        var zero = List.of(sample(Kind.REACTION, 0L, 1000), sample(Kind.COMMENT_TOPLEVEL, 0L, 1001), sample(Kind.SHARE, 0L, 1002));
        var value = Sp046ObservedPolicyProposal.calculate(context, zero, sample(Kind.FOLLOWER, 0L, 1003));
        assertEquals(Long.valueOf(0), value.observedEngagement()); assertNull(value.perCurrentFollowerPercent());
        assertEquals(Reason.ZERO_DENOMINATOR, value.rateReason());
    }
    @Test public void missingOmittedOrUnobservedFollowerNeverBecomesZeroPercent() {
        var list = new ArrayList<>(counters(1000)); list.set(2, sample(Kind.SHARE, null, 3000));
        var missing = Sp046ObservedPolicyProposal.calculate(context, list, sample(Kind.FOLLOWER, 20L, 4000));
        assertNull(missing.observedEngagement()); assertEquals(Reason.MISSING_COMPONENT, missing.engagementReason());
        for (Observation follower : Arrays.asList(null, sample(Kind.FOLLOWER, null, 4000))) {
            var x = Sp046ObservedPolicyProposal.calculate(context, counters(1000), follower);
            assertEquals(Long.valueOf(10), x.observedEngagement()); assertNull(x.perCurrentFollowerPercent()); assertEquals(Reason.MISSING_COMPONENT, x.rateReason());
        }
    }
    @Test public void maximumSpanIsExplicitAndHistoricalFollowerCannotBeJoined() {
        assertNotNull(Sp046ObservedPolicyProposal.calculate(context, counters(1000), sample(Kind.FOLLOWER, 1L, 31000)).perCurrentFollowerPercent());
        assertEquals(Reason.OBSERVATION_WINDOW_EXCEEDED,
                Sp046ObservedPolicyProposal.calculate(context, counters(1000), sample(Kind.FOLLOWER, 1L, 31001)).rateReason());
        var spread = List.of(sample(Kind.REACTION, 0L, 1000), sample(Kind.COMMENT_TOPLEVEL, 0L, 2000), sample(Kind.SHARE, 1L, 31001));
        assertEquals(Reason.OBSERVATION_WINDOW_EXCEEDED, Sp046ObservedPolicyProposal.calculate(context, spread, null).engagementReason());
    }
    @Test public void scopeRevisionGrantSourceDefinitionAndDuplicateCannotBeMixed() {
        var original = sample(Kind.SHARE, 5L, 3000);
        var other = new Scope("channel", "page", 2, "v27.0", "a".repeat(64));
        for (Observation bad : List.of(
                new Observation(original.kind(), other, original.entityId(), original.definitionId(), 5L, null, 3000, 3000, "COLLECTION", "MO_PHONG", "s", "c", "ref"),
                new Observation(original.kind(), scope, original.entityId(), "wrong", 5L, null, 3000, 3000, "COLLECTION", "MO_PHONG", "s", "c", "ref"),
                new Observation(original.kind(), scope, original.entityId(), original.definitionId(), 5L, null, 3000, 3000, "COLLECTION", "API_THAT", "s", "c", "ref"),
                sample(Kind.REACTION, 5L, 3000))) {
            var list = new ArrayList<>(counters(1000)); list.set(2, bad);
            assertNull(Sp046ObservedPolicyProposal.calculate(context, list, null).observedEngagement());
        }
    }
    @Test public void exactLongOverflowCannotReturnWrappedCount() {
        var list = List.of(sample(Kind.REACTION, Long.MAX_VALUE, 1000), sample(Kind.COMMENT_TOPLEVEL, 1L, 1001), sample(Kind.SHARE, 1L, 1002));
        var value = Sp046ObservedPolicyProposal.calculate(context, list, sample(Kind.FOLLOWER, 1L, 1003));
        assertNull(value.observedEngagement()); assertEquals(Reason.COUNT_OVERFLOW, value.engagementReason());
    }
    @Test public void netChangeUsesTwoOrderedObservationWindowsWithoutChangingInputs() {
        var a = Sp046ObservedPolicyProposal.calculate(context, counters(1000), null);
        var b = Sp046ObservedPolicyProposal.calculate(context, counters(70000), null);
        assertEquals(0, Sp046ObservedPolicyProposal.netObservedChange(a,b));
        assertThrows(IllegalArgumentException.class, () -> Sp046ObservedPolicyProposal.netObservedChange(b,a));
    }
    @Test public void aggregateOnlyPayloadParserRejectsMissingNullStringsErrorsWrongIdAndRows() {
        String body = "{\"id\":\"page_post\",\"reactions\":{\"data\":[],\"summary\":{\"total_count\":2}},\"comments\":{\"data\":[],\"summary\":{\"total_count\":3}},\"shares\":{\"count\":5}}";
        assertEquals(new BundleCounts(2,3,5), Sp046ObservedPolicyProposal.parseBundle(200,body,"page_post"));
        for (String bad : List.of(body.replace("page_post","other"), body.replace("\"count\":5","\"count\":null"),
                body.replace("\"count\":5","\"count\":\"5\""), body.replace("\"data\":[]","\"data\":[{}]"),
                body.replace("\"count\":5","\"count\":5,\"error\":{\"code\":200}")))
            assertThrows(RuntimeException.class, () -> Sp046ObservedPolicyProposal.parseBundle(200,bad,"page_post"));
        assertThrows(RuntimeException.class, () -> Sp046ObservedPolicyProposal.parseBundle(403,body,"page_post"));
    }
    @Test public void followerParserRequiresExactPageAndExplicitNonNegativeInteger() {
        assertEquals(1, Sp046ObservedPolicyProposal.parseFollower(200,"{\"id\":\"page\",\"followers_count\":1}","page"));
        for (String value : List.of("null","\"1\"","-1","1.1"))
            assertThrows(RuntimeException.class, () -> Sp046ObservedPolicyProposal.parseFollower(200,"{\"id\":\"page\",\"followers_count\":"+value+"}","page"));
    }
}
