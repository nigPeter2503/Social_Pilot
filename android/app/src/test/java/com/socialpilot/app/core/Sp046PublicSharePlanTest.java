package com.socialpilot.app.core;

import com.google.gson.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class Sp046PublicSharePlanTest {
    private Map<String, Boolean> flags() {
        Map<String, Boolean> m = new HashMap<>(); for (String p : Sp046PublicSharePlan.PHASES) m.put(p, false); return m;
    }
    @Test public void oneNewShareVerifyAndEightOriginalExactSlotsUseThreeUrls() {
        assertEquals(Sp046ConfirmedPlan.PHASES.subList(1, 9), Sp046PublicSharePlan.PHASES.subList(1, 9));
        assertEquals(Sp046ConfirmedPlan.url("NEW_VS"), Sp046PublicSharePlan.url("PUBLIC_VS"));
        assertEquals(3, Sp046PublicSharePlan.PHASES.stream().map(Sp046PublicSharePlan::url).distinct().count());
        for (String p : List.of("NEW_VS", "SHARES_OBJECT_D1", "O1", "VS2"))
            assertThrows(IllegalArgumentException.class, () -> Sp046PublicSharePlan.url(p));
    }
    @Test public void failedHistoryCannotBeResetOrTreatedAsPassed() {
        Sp046PublicSharePlan.requireFailedHistory(true, false, true, false, Sp046PublicSharePlan.D1_AT);
        assertThrows(IllegalStateException.class, () -> Sp046PublicSharePlan.requireFailedHistory(true, true, true, false, Sp046PublicSharePlan.D1_AT));
        assertThrows(IllegalStateException.class, () -> Sp046PublicSharePlan.requireFailedHistory(true, false, true, true, Sp046PublicSharePlan.D1_AT));
        assertThrows(IllegalStateException.class, () -> Sp046PublicSharePlan.requireFailedHistory(true, false, false, false, 0));
    }
    @Test public void freshPositiveFeedUiEvidenceIsRequiredWithoutBecomingProviderCount() {
        long now = Sp046PublicSharePlan.D1_AT + 1_000_000;
        Sp046PublicSharePlan.requireUiControl("PUBLIC_FEED", "POST_FEED", 1, now, now);
        for (String action : List.of("MESSENGER_SEND", "STORY", "GROUP")) assertThrows(IllegalStateException.class,
                () -> Sp046PublicSharePlan.requireUiControl(action, "POST_FEED", 1, now, now));
        assertThrows(IllegalStateException.class, () -> Sp046PublicSharePlan.requireUiControl("PUBLIC_FEED", "PHOTO_VIEW", 1, now, now));
        for (long at : new long[]{Sp046PublicSharePlan.D1_AT, now + 1, now - 900_001}) assertThrows(IllegalStateException.class,
                () -> Sp046PublicSharePlan.requireUiControl("PUBLIC_FEED", "POST_FEED", 1, at, now));
        assertThrows(IllegalStateException.class, () -> Sp046PublicSharePlan.requireUiControl("PUBLIC_FEED", "POST_FEED", 0, now, now));
    }
    @Test public void oneOnlyApprovalDoesNotUnlockExistingSlotsAndFailedVerifyCannotRetry() {
        var used = flags(); var passed = flags();
        Sp046PublicSharePlan.requireReady(Sp046PublicSharePlan.APPROVAL, "PUBLIC_VS", false, used, passed, Map.of(), 100_000);
        used.put("PUBLIC_VS", true);
        assertThrows(IllegalStateException.class, () -> Sp046PublicSharePlan.requireReady(Sp046PublicSharePlan.APPROVAL, "PUBLIC_VS", true, used, passed, Map.of(), 100_000));
        passed.put("PUBLIC_VS", true);
        assertThrows(IllegalStateException.class, () -> Sp046PublicSharePlan.requireReady(Sp046PublicSharePlan.APPROVAL, "NEW_VR", false, used, passed, Map.of(), 100_000));
        Sp046PublicSharePlan.requireReady(Sp046PublicSharePlan.APPROVAL, "NEW_VR", true, used, passed, Map.of(), 100_000);
    }
    @Test public void allEightStayOrderedAndT2UsesTheRealMatchingBaseline() {
        var used = flags(); var passed = flags(); Map<String, Long> times = new HashMap<>();
        for (String p : Sp046PublicSharePlan.PHASES) {
            if (p.startsWith("NEW_T2")) assertThrows(IllegalStateException.class,
                    () -> Sp046PublicSharePlan.requireReady(Sp046PublicSharePlan.APPROVAL, p, true, used, passed, times, 159_999));
            long now = p.startsWith("NEW_T2") ? 160_000 : 100_000;
            Sp046PublicSharePlan.requireReady(Sp046PublicSharePlan.APPROVAL, p, true, used, passed, times, now);
            used.put(p, true); passed.put(p, true); times.put(p, now);
        }
        assertThrows(IllegalStateException.class, () -> Sp046PublicSharePlan.requireReady(Sp046PublicSharePlan.APPROVAL, "NEW_T2S", true, used, passed, times, 200_000));
    }
    @Test public void explicitPositiveOnlyCanReachVerificationCommit() {
        String id = "\"id\":\"" + Sp046ConfirmedPlan.POST + "\"";
        var good = Sp046PublicSharePlan.inspectPublicControl(200, "{" + id + ",\"shares\":{\"count\":1}}", false);
        assertTrue(good.get("positiveControlPassed").getAsBoolean()); assertEquals(1, good.get("providerCount").getAsLong());
        for (String suffix : List.of("", ",\"shares\":null", ",\"shares\":{\"count\":0}", ",\"shares\":{\"count\":\"1\"}",
                ",\"shares\":{\"count\":1,\"error\":{\"code\":200}}")) {
            var r = Sp046PublicSharePlan.inspectPublicControl(200, "{" + id + suffix + "}", false);
            assertFalse(r.get("positiveControlPassed").getAsBoolean()); assertFalse(r.has("providerCount"));
            assertFalse(r.get("createsMeasurement").getAsBoolean());
        }
        assertFalse(Sp046PublicSharePlan.inspectPublicControl(403, "{" + id + ",\"shares\":{\"count\":1}}", false).get("positiveControlPassed").getAsBoolean());
        assertFalse(Sp046PublicSharePlan.inspectPublicControl(200, "{\"id\":\"other\",\"shares\":{\"count\":1}}", false).get("positiveControlPassed").getAsBoolean());
    }
}
