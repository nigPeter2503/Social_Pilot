package com.socialpilot.app.core;

import com.socialpilot.app.data.remote.social.PostRequest;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;

/** Fixed test-only protocol for the separately approved ten GETs; contains no credentials or IO. */
public final class Sp046FacebookPlan {
    public static final List<String> PHASES = List.of("O1","VR","VC","VS","T1R","T1C","T1S","T2R","T2C","T2S");
    public static final String POST = "1427548503779474_122109617565532657";
    private Sp046FacebookPlan() {}
    /** Provider payload is untrusted. An owner read never confers a metric/comment capability. */
    public static boolean exactOwner(int status, JsonObject body, String expectedOwner) {
        if (status != 200 || body == null || body.has("error")) return false;
        JsonElement id = body.get("id"), from = body.get("from");
        if (id == null || !id.isJsonPrimitive() || !id.getAsJsonPrimitive().isString() || !POST.equals(id.getAsString())
                || from == null || !from.isJsonObject()) return false;
        JsonElement owner = from.getAsJsonObject().get("id");
        return owner != null && owner.isJsonPrimitive() && owner.getAsJsonPrimitive().isString()
                && expectedOwner.equals(owner.getAsString());
    }
    public static PostRequest.Query query(String phase) {
        if (!PHASES.contains(phase) || "O1".equals(phase)) throw new IllegalArgumentException("Unapproved metric phase");
        if (phase.endsWith("R")) return PostRequest.Query.FB_REACTIONS;
        if (phase.endsWith("C")) return PostRequest.Query.FB_COMMENTS_TOPLEVEL;
        return PostRequest.Query.FB_SHARES;
    }
    public static String url(String phase) {
        String base = "https://graph.facebook.com/v27.0/" + POST;
        if ("O1".equals(phase)) return base + "?fields=id%2Cfrom%7Bid%7D";
        switch (query(phase)) {
            case FB_REACTIONS: return base + "/reactions?summary=true&limit=1";
            case FB_COMMENTS_TOPLEVEL: return base + "/comments?summary=true&filter=toplevel&limit=1";
            case FB_SHARES: return base + "?fields=id%2Cshares";
            default: throw new IllegalArgumentException("Unapproved query");
        }
    }
}
