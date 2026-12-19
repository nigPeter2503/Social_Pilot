package com.socialpilot.app.core;

import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public final class Sp046ConfirmedPlanTest {
    private void ready(String phase, Map<String, Boolean> used, Map<String, Boolean> passed,
            Map<String, Long> times, long now) {
        Sp046ConfirmedPlan.requireReady(Sp046ConfirmedPlan.APPROVAL, phase, used, passed, times, now);
    }
    @Test public void threeExactUrlsEachHaveThreePhasesAndShareRunsFirst() {
        assertEquals("NEW_VS", Sp046ConfirmedPlan.PHASES.get(0));
        Map<String, Integer> urls = new HashMap<>();
        for (String phase : Sp046ConfirmedPlan.PHASES) urls.merge(Sp046ConfirmedPlan.url(phase), 1, Integer::sum);
        assertEquals(3, urls.size()); for (int count : urls.values()) assertEquals(3, count);
        assertEquals("https://graph.facebook.com/v27.0/1427548503779474_122117042619532657?fields=id%2Cshares",
                Sp046ConfirmedPlan.url("NEW_VS"));
        for (String phase : new String[]{"VS", "O1", "RESOLVE_L1", "NEW_O1", "NEW_VS2"})
            assertThrows(IllegalArgumentException.class, () -> Sp046ConfirmedPlan.url(phase));
    }
    @Test public void failedShareDoesNotUnlockReactionOrRetry() {
        var used = new HashMap<String, Boolean>(); var passed = new HashMap<String, Boolean>();
        ready("NEW_VS", used, passed, Map.of(), 100_000);
        used.put("NEW_VS", true); passed.put("NEW_VS", false);
        assertThrows(IllegalStateException.class, () -> ready("NEW_VR", used, passed, Map.of(), 100_000));
        assertThrows(IllegalStateException.class, () -> ready("NEW_VS", used, passed, Map.of(), 100_000));
    }
    @Test public void fullOrderRequiresAllPriorSuccessAndOneMinutePerMatchingMetric() {
        var used = new HashMap<String, Boolean>(); var passed = new HashMap<String, Boolean>();
        var times = new HashMap<String, Long>();
        for (String phase : Sp046ConfirmedPlan.PHASES) {
            long now = phase.startsWith("NEW_T2") ? 160_000 : 100_000;
            if (phase.startsWith("NEW_T2")) assertThrows(IllegalStateException.class,
                    () -> ready(phase, used, passed, times, 159_999));
            ready(phase, used, passed, times, now);
            used.put(phase, true); passed.put(phase, true); times.put(phase, now);
        }
        assertThrows(IllegalStateException.class, () -> ready("NEW_T2S", used, passed, times, 200_000));
    }
    @Test public void approvalAndCurrentUnusedPhaseCannotBeInferredFromOldReceipts() {
        assertThrows(IllegalStateException.class, () -> Sp046ConfirmedPlan.requireReady(
                Sp046ResolvePlan.APPROVAL, "NEW_VS", Map.of(), Map.of(), Map.of(), 100_000));
        assertThrows(IllegalStateException.class, () -> ready("NEW_VR", Map.of(), Map.of(), Map.of(), 100_000));
        assertThrows(IllegalStateException.class, () -> ready("NEW_VS", Map.of(), Map.of("NEW_VS", true), Map.of(), 100_000));
    }
    @Test public void failedHistoricalReceiptsAndFrozenOldSlotsAreNotReset() {
        var used = new HashMap<String, Boolean>(); var passed = new HashMap<String, Boolean>();
        for (String p : new String[]{"O1", "VR", "VC", "VS", "VS2", "RESOLVE_L1"}) {
            used.put(p, true); passed.put(p, p.equals("O1") || p.equals("VR") || p.equals("VC"));
        }
        Sp046ConfirmedPlan.requireHistory(used, passed);
        passed.put("RESOLVE_L1", true);
        assertThrows(IllegalStateException.class, () -> Sp046ConfirmedPlan.requireHistory(used, passed));
        passed.put("RESOLVE_L1", false); used.put("T1R", true);
        assertThrows(IllegalStateException.class, () -> Sp046ConfirmedPlan.requireHistory(used, passed));
    }
}
