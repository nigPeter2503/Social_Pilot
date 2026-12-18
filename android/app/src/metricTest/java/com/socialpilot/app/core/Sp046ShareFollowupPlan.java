package com.socialpilot.app.core;

import java.util.List;
import java.util.Map;

/** Separate opt-in continuation. Never resets or relabels the failed original VS receipt. */
public final class Sp046ShareFollowupPlan {
    public static final String APPROVAL = "SP046_VS2_20261211_ONE_PLUS_SIX";
    public static final String LOCAL_POST = "60566544-6472-4283-a303-1b5b13f885fa";
    public static final List<String> PHASES = List.of("VS2", "T1R", "T1C", "T1S", "T2R", "T2C", "T2S");
    private Sp046ShareFollowupPlan() {}

    public static String originalPhase(String phase) {
        if (!PHASES.contains(phase)) throw new IllegalArgumentException("Unapproved follow-up phase");
        return "VS2".equals(phase) ? "VS" : phase;
    }

    public static void requireReady(String approval, String phase, Map<String, Boolean> used, Map<String, Boolean> passed) {
        if (!APPROVAL.equals(approval)) throw new IllegalStateException("Explicit VS2 approval required");
        originalPhase(phase);
        for (String old : List.of("O1", "VR", "VC", "VS")) {
            if (!Boolean.TRUE.equals(used.get(old))) throw new IllegalStateException("Prior receipt missing");
            if (Boolean.TRUE.equals(passed.get(old)) != !"VS".equals(old))
                throw new IllegalStateException("Prior success/failure receipt changed");
        }
        int next = PHASES.indexOf(phase);
        for (int i = 0; i < PHASES.size(); i++) {
            String candidate = PHASES.get(i);
            boolean consumed = Boolean.TRUE.equals(used.get(candidate));
            boolean success = Boolean.TRUE.equals(passed.get(candidate));
            if (i < next ? !consumed || !success : consumed || success)
                throw new IllegalStateException("Follow-up order, retry or failed phase");
        }
    }
}
