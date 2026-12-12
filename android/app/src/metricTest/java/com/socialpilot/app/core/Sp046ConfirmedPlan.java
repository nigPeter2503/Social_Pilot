package com.socialpilot.app.core;

import com.socialpilot.app.data.remote.social.PostRequest;
import java.util.List;
import java.util.Map;

/** Separate nine-request authority for the user-confirmed numeric target. No IO or budget reset. */
public final class Sp046ConfirmedPlan {
    public static final String APPROVAL = "SP046_CONFIRMED9_20261211";
    public static final String POST = "1427548503779474_122117042619532657";
    public static final String LOCAL_POST = "abbd6400-7e2c-414a-9158-568b230f9f76";
    public static final List<String> PHASES = List.of("NEW_VS", "NEW_VR", "NEW_VC",
            "NEW_T1R", "NEW_T1C", "NEW_T1S", "NEW_T2R", "NEW_T2C", "NEW_T2S");
    private Sp046ConfirmedPlan() {}

    public static String originalPhase(String phase) {
        if (!PHASES.contains(phase)) throw new IllegalArgumentException("Unapproved confirmed phase");
        return phase.substring(4);
    }
    public static PostRequest.Query query(String phase) {
        return Sp046FacebookPlan.query(originalPhase(phase));
    }
    public static String url(String phase) {
        return Sp046FacebookPlan.url(originalPhase(phase)).replace(Sp046FacebookPlan.POST, POST);
    }
    public static void requireHistory(Map<String, Boolean> used, Map<String, Boolean> passed) {
        for (String phase : List.of("O1", "VR", "VC", "VS", "VS2", "RESOLVE_L1")) {
            boolean expected = List.of("O1", "VR", "VC").contains(phase);
            if (!Boolean.TRUE.equals(used.get(phase)) || Boolean.TRUE.equals(passed.get(phase)) != expected)
                throw new IllegalStateException("Historical receipt changed");
        }
        for (String phase : List.of("T1R", "T1C", "T1S", "T2R", "T2C", "T2S"))
            if (Boolean.TRUE.equals(used.get(phase)) || Boolean.TRUE.equals(passed.get(phase)))
                throw new IllegalStateException("Old collection slots remain frozen");
    }
    public static void requireReady(String approval, String phase, Map<String, Boolean> used,
            Map<String, Boolean> passed, Map<String, Long> received, long now) {
        if (!APPROVAL.equals(approval)) throw new IllegalStateException("Explicit confirmed-nine approval required");
        originalPhase(phase);
        int next = PHASES.indexOf(phase);
        for (int i = 0; i < PHASES.size(); i++) {
            String candidate = PHASES.get(i);
            boolean consumed = Boolean.TRUE.equals(used.get(candidate));
            boolean success = Boolean.TRUE.equals(passed.get(candidate));
            if (i < next ? !consumed || !success : consumed || success)
                throw new IllegalStateException("Order, retry or previous failure");
        }
        if (next >= 6) {
            Long baseline = received.get(PHASES.get(next - 3));
            if (baseline == null || baseline < 0 || baseline > now || now - baseline < 60_000)
                throw new IllegalStateException("Real T2 must be later than matching T1");
        }
    }
}
