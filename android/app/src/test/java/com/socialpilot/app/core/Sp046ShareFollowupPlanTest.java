package com.socialpilot.app.core;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public final class Sp046ShareFollowupPlanTest {
    private Map<String, Boolean> used() { return new HashMap<>(Map.of("O1", true, "VR", true, "VC", true, "VS", true)); }
    private Map<String, Boolean> passed() { return new HashMap<>(Map.of("O1", true, "VR", true, "VC", true, "VS", false)); }
    @Test public void oneNewPhaseAndSixOriginalSlotsKeepExactUrls() {
        assertEquals(List.of("VS2", "T1R", "T1C", "T1S", "T2R", "T2C", "T2S"), Sp046ShareFollowupPlan.PHASES);
        assertEquals(Sp046FacebookPlan.url("VS"), Sp046FacebookPlan.url(Sp046ShareFollowupPlan.originalPhase("VS2")));
        for (String phase : Sp046ShareFollowupPlan.PHASES.subList(1, 7))
            assertEquals(phase, Sp046ShareFollowupPlan.originalPhase(phase));
        assertThrows(IllegalArgumentException.class, () -> Sp046ShareFollowupPlan.originalPhase("VS"));
        assertThrows(IllegalArgumentException.class, () -> Sp046ShareFollowupPlan.originalPhase("O1"));
    }
    @Test public void explicitApprovalAndPriorFailureAreRequired() {
        Sp046ShareFollowupPlan.requireReady(Sp046ShareFollowupPlan.APPROVAL, "VS2", used(), passed());
        assertThrows(IllegalStateException.class, () -> Sp046ShareFollowupPlan.requireReady("", "VS2", used(), passed()));
        var changed = passed(); changed.put("VS", true);
        assertThrows(IllegalStateException.class, () -> Sp046ShareFollowupPlan.requireReady(Sp046ShareFollowupPlan.APPROVAL, "VS2", used(), changed));
        var missing = used(); missing.put("VS", false);
        assertThrows(IllegalStateException.class, () -> Sp046ShareFollowupPlan.requireReady(Sp046ShareFollowupPlan.APPROVAL, "VS2", missing, passed()));
    }
    @Test public void failedOrConsumedVs2CannotBeRetriedOrUnlockCollections() {
        var used = used(); used.put("VS2", true);
        assertThrows(IllegalStateException.class, () -> Sp046ShareFollowupPlan.requireReady(Sp046ShareFollowupPlan.APPROVAL, "VS2", used, passed()));
        assertThrows(IllegalStateException.class, () -> Sp046ShareFollowupPlan.requireReady(Sp046ShareFollowupPlan.APPROVAL, "T1R", used, passed()));
        assertThrows(IllegalStateException.class, () -> Sp046ShareFollowupPlan.requireReady(Sp046ShareFollowupPlan.APPROVAL, "T1R", used(), passed()));
    }
    @Test public void successfulVs2UnlocksOnlyTheNextUnusedPhaseWithoutChangingVs() {
        var used = used(); var passed = passed();
        for (String phase : Sp046ShareFollowupPlan.PHASES) {
            Sp046ShareFollowupPlan.requireReady(Sp046ShareFollowupPlan.APPROVAL, phase, used, passed);
            used.put(phase, true); passed.put(phase, true);
            assertFalse(passed.get("VS"));
        }
        assertThrows(IllegalStateException.class, () -> Sp046ShareFollowupPlan.requireReady(Sp046ShareFollowupPlan.APPROVAL, "T2S", used, passed));
    }
}
