package com.socialpilot.app.core;

import com.google.gson.*;
import com.socialpilot.app.data.remote.social.PostRequest;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Test-only: one new positive-control verify, then optionally eight untouched approved slots. */
public final class Sp046PublicSharePlan {
    public static final String APPROVAL = "SP046_PUBLIC_SHARE_RESUME_20261212_ONE_PLUS8";
    public static final String FIRST = "PUBLIC_VS";
    public static final long D1_AT = 1797060381836L;
    public static final long MAX_UI_AGE = 900_000;
    public static final List<String> PHASES = List.of(FIRST, "NEW_VR", "NEW_VC",
            "NEW_T1R", "NEW_T1C", "NEW_T1S", "NEW_T2R", "NEW_T2C", "NEW_T2S");
    private Sp046PublicSharePlan() {}

    public static String originalPhase(String phase) {
        if (!PHASES.contains(phase)) throw new IllegalArgumentException("Unapproved public-share phase");
        return FIRST.equals(phase) ? "VS" : Sp046ConfirmedPlan.originalPhase(phase);
    }
    public static String url(String phase) {
        originalPhase(phase);
        return Sp046ConfirmedPlan.url(FIRST.equals(phase) ? "NEW_VS" : phase);
    }
    public static PostRequest.Query query(String phase) {
        originalPhase(phase);
        return Sp046ConfirmedPlan.query(FIRST.equals(phase) ? "NEW_VS" : phase);
    }
    public static void requireFailedHistory(boolean newVsUsed, boolean newVsPassed,
            boolean d1Used, boolean d1Passed, long d1ReceivedAt) {
        if (!newVsUsed || newVsPassed || !d1Used || d1Passed || d1ReceivedAt != D1_AT)
            throw new IllegalStateException("Failed NEW_VS and D1 receipts must remain unchanged");
    }
    public static void requireUiControl(String action, String context, long count, long checkedAt, long now) {
        if (!"PUBLIC_FEED".equals(action) || !"POST_FEED".equals(context) || count <= 0
                || checkedAt <= D1_AT || checkedAt > now || now - checkedAt > MAX_UI_AGE)
            throw new IllegalStateException("Fresh observed positive original-feed counter required; not a provider sample");
    }
    public static void requireReady(String approval, String phase, boolean releaseExisting,
            Map<String, Boolean> used, Map<String, Boolean> passed, Map<String, Long> times, long now) {
        if (!APPROVAL.equals(approval)) throw new IllegalStateException("Separate public-share approval required");
        originalPhase(phase); int next = PHASES.indexOf(phase);
        if (next > 0 && !releaseExisting) throw new IllegalStateException("Eight existing slots are still frozen");
        for (int i = 0; i < PHASES.size(); i++) {
            String p = PHASES.get(i);
            if (!used.containsKey(p) || !passed.containsKey(p) || used.get(p) == null || passed.get(p) == null
                    || (i < next ? !used.get(p) || !passed.get(p) : used.get(p) || passed.get(p)))
                throw new IllegalStateException("Receipt missing, out of order, failed or already consumed; no retry");
        }
        if (next >= 6) {
            Long baseline = times.get(PHASES.get(next - 3));
            if (baseline == null || baseline < 0 || baseline > now || now - baseline < 60_000)
                throw new IllegalStateException("Real T2 must be later than its matching T1");
        }
    }
    public static JsonObject inspectPublicControl(int status, String text, boolean oversized) {
        JsonObject shape = Sp046ShareResponseShape.inspect(status, text, oversized, Sp046ConfirmedPlan.POST);
        boolean positive = false;
        try {
            JsonElement body = JsonParser.parseString(text);
            positive = !oversized && status == 200 && "MATCH".equals(shape.get("id").getAsString())
                    && !containsError(body, 0) && "POSITIVE".equals(shape.get("count").getAsString());
            if (positive) shape.addProperty("providerCount", new BigDecimal(body.getAsJsonObject()
                    .getAsJsonObject("shares").get("count").getAsString()).longValueExact());
        } catch (RuntimeException ignored) { positive = false; }
        shape.addProperty("positiveControlPassed", positive);
        shape.addProperty("createsMeasurement", false);
        return shape;
    }
    private static boolean containsError(JsonElement value, int depth) {
        if (depth > 16) return true;
        if (value.isJsonObject()) {
            if (value.getAsJsonObject().has("error")) return true;
            for (var e : value.getAsJsonObject().entrySet()) if (containsError(e.getValue(), depth + 1)) return true;
        } else if (value.isJsonArray()) for (JsonElement e : value.getAsJsonArray()) if (containsError(e, depth + 1)) return true;
        return false;
    }
}
