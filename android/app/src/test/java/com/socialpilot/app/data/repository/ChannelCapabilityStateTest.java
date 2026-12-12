package com.socialpilot.app.data.repository;

import com.socialpilot.app.domain.contract.social.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ChannelCapabilityStateTest {
    @Test public void legacyEmptyPreservesAbsentAfterRoundtrip() {
        ChannelCapabilityState state = new ChannelCapabilityState("[]");
        state.postEvidence = "[{\"decisionRef\":\"proof-A\"}]";
        ChannelCapabilityState restored = new ChannelCapabilityState(state.encode());
        assertTrue(restored.capabilities.isEmpty());
        assertEquals(state.postEvidence, restored.postEvidence);
    }
    @Test public void explicitUnverifiedIsNotAbsent() {
        ChannelCapabilityState state = new ChannelCapabilityState("[]");
        state.capabilities.add(new ChannelCapability(SocialOperation.READ_POST_METRICS,
                CapabilityAvailability.UNVERIFIED, "NOT_CHECKED", null));
        assertEquals(1, new ChannelCapabilityState(state.encode()).capabilities.size());
    }
    @Test public void unrelatedDecisionKeepsIndependentJournal() {
        ChannelCapabilityState state = new ChannelCapabilityState("[]");
        state.postEvidence = "[{\"decisionRef\":\"proof-A\"}]";
        state.capabilities.add(new ChannelCapability(SocialOperation.READ_COMMENTS,
                CapabilityAvailability.AVAILABLE, "MO_PHONG", "2026-12-09T00:00:00Z"));
        assertEquals(state.postEvidence, new ChannelCapabilityState(state.encode()).postEvidence);
    }
    @Test(expected = RuntimeException.class) public void unknownFormatFailsClosed() {
        new ChannelCapabilityState("{\"formatVersion\":2,\"capabilities\":[],\"postMetricEvidence\":[]}");
    }
    @Test(expected = RuntimeException.class) public void missingJournalDoesNotBecomeEmpty() {
        new ChannelCapabilityState("{\"formatVersion\":1,\"capabilities\":[]}");
    }
    @Test(expected = RuntimeException.class) public void invalidCapabilityIsRejected() {
        new ChannelCapabilityState("[{\"operation\":\"READ_POST_METRICS\",\"availability\":\"AVAILABLE\"}]");
    }
}
