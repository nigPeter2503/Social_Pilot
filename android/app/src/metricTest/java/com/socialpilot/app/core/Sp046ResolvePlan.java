package com.socialpilot.app.core;

import com.google.gson.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import okhttp3.HttpUrl;

/** Read-only, test-only discovery. No raw provider text, numeric counts or cursors escape. */
public final class Sp046ResolvePlan {
    public static final String APPROVAL = "SP046_RESOLVE_L1_20261211_ONE";
    public static final String PHASE = "RESOLVE_L1";
    public static final String PAGE = "1427548503779474";
    public static final String PUBLIC_PAGE = "61595979737773";
    public static final String PFBID = "pfbid0ksiaWjsF5JFcbeiAxb6pdgEbtvdBfcAAyLoCVM9ACWH8smqMJU5CTAx9oFqu13cql";
    public static final String USER_LINK = "https://www.facebook.com/permalink.php?story_fbid=" + PFBID + "&id=" + PUBLIC_PAGE;
    public static final String URL = "https://graph.facebook.com/v27.0/" + PAGE
            + "/published_posts?fields=id%2Cfrom%7Bid%7D%2Cpermalink_url%2Ccreated_time%2Cshares&limit=1";
    public static final long MAX_BYTES = 65_536;
    private Sp046ResolvePlan() {}

    public static void requireFresh(String approval, Map<String, Boolean> used, Map<String, Boolean> passed) {
        if (!APPROVAL.equals(approval)) throw new IllegalStateException("Exact discovery approval required");
        for (String phase : List.of("O1", "VR", "VC", "VS", "VS2")) {
            boolean expectedPass = List.of("O1", "VR", "VC").contains(phase);
            if (!Boolean.TRUE.equals(used.get(phase)) || Boolean.TRUE.equals(passed.get(phase)) != expectedPass)
                throw new IllegalStateException("Historical receipt changed");
        }
        for (String phase : List.of(PHASE, "T1R", "T1C", "T1S", "T2R", "T2C", "T2S"))
            if (Boolean.TRUE.equals(used.get(phase)) || Boolean.TRUE.equals(passed.get(phase)))
                throw new IllegalStateException("No repeat or prior collection permitted");
    }

    public static JsonObject inspect(int status, String text, boolean oversized) {
        JsonObject out = new JsonObject();
        out.addProperty("httpStatus", status); out.addProperty("resolved", false);
        out.addProperty("createsRootGrantOrMeasurement", false);
        if (oversized) return stop(out, "BODY_OVER_LIMIT");
        try {
            JsonElement parsed = JsonParser.parseString(text);
            if (!parsed.isJsonObject()) return stop(out, "INVALID_ENVELOPE");
            JsonObject body = parsed.getAsJsonObject();
            out.addProperty("errorPresent", body.has("error"));
            if (status != 200 || body.has("error")) {
                if (body.has("error") && body.get("error").isJsonObject()) {
                    JsonElement code = body.getAsJsonObject("error").get("code");
                    Long number = count(code); if (number != null) out.addProperty("providerCode", number);
                }
                return stop(out, "HTTP_OR_PROVIDER_ERROR");
            }
            if (!body.has("data") || !body.get("data").isJsonArray()) return stop(out, "INVALID_ENVELOPE");
            JsonArray data = body.getAsJsonArray("data"); out.addProperty("rowCount", data.size());
            if (data.size() != 1 || !data.get(0).isJsonObject()) return stop(out, "EXACTLY_ONE_POST_REQUIRED");
            JsonObject row = data.get(0).getAsJsonObject();
            String id = string(row.get("id"));
            if (id == null || !id.matches(PAGE + "_[0-9]{5,30}")) return stop(out, "NUMERIC_POST_ID_MISMATCH");
            out.addProperty("candidatePostId", id);
            if (!row.has("from") || !row.get("from").isJsonObject()
                    || !PAGE.equals(string(row.getAsJsonObject("from").get("id")))) return stop(out, "OWNER_MISMATCH");
            out.addProperty("ownerId", PAGE);
            JsonElement shares = row.get("shares");
            out.addProperty("shares", shares == null ? "ABSENT" : shares.isJsonNull() ? "NULL" : shares.isJsonObject() ? "OBJECT" : "WRONG_TYPE");
            Long value = shares != null && shares.isJsonObject() ? count(shares.getAsJsonObject().get("count")) : null;
            out.addProperty("shareCountShape", value == null ? "ABSENT_NULL_OR_INVALID" : value == 0 ? "EXPLICIT_ZERO" : "POSITIVE");
            String created = string(row.get("created_time"));
            if (created != null) {
                try { out.addProperty("createdTime", createdAt(created).toString()); }
                catch (RuntimeException ignored) { return stop(out, "CREATED_TIME_INVALID"); }
            } else return stop(out, "CREATED_TIME_MISSING");
            String rawLink = string(row.get("permalink_url"));
            HttpUrl link = rawLink == null ? null : HttpUrl.parse(rawLink);
            if (link == null || !"https".equals(link.scheme()) || !List.of("facebook.com", "www.facebook.com", "m.facebook.com").contains(link.host())
                    || !link.username().isEmpty() || !link.password().isEmpty() || link.port() != 443) return stop(out, "INVALID_PERMALINK");
            String token = null, alias = null;
            if ("/permalink.php".equals(link.encodedPath())) { token = link.queryParameter("story_fbid"); alias = link.queryParameter("id"); }
            else {
                List<String> parts = link.pathSegments();
                for (int i = 0; i + 1 < parts.size(); i++) if ("posts".equals(parts.get(i))) token = parts.get(i + 1);
            }
            boolean pfbidMatch = PFBID.equals(token);
            boolean numericMatch = id.substring(PAGE.length() + 1).equals(token) || id.equals(token);
            out.addProperty("permalinkPfbidMatches", pfbidMatch);
            out.addProperty("numericPermalinkMatchesCandidate", numericMatch);
            if (alias != null && !PAGE.equals(alias) && !PUBLIC_PAGE.equals(alias)) return stop(out, "PUBLIC_PAGE_ALIAS_MISMATCH");
            if (pfbidMatch) out.addProperty("permalink", USER_LINK);
            else if (numericMatch) out.addProperty("candidateCanonicalLink", "https://www.facebook.com/" + PAGE + "/posts/" + id.substring(PAGE.length() + 1));
            if (value == null) return stop(out, "SHARE_COUNT_ABSENT_NULL_OR_INVALID");
            if (!pfbidMatch) return stop(out, numericMatch ? "NUMERIC_PERMALINK_REQUIRES_USER_CONFIRMATION" : "PFBID_MISMATCH");
            out.addProperty("resolved", true); out.addProperty("reason", "EXACT_OWNER_PFBID_AND_SHARE_PRESCREEN");
            return out;
        } catch (RuntimeException ignored) { return stop(out, "INVALID_JSON_OR_SHAPE"); }
    }

    private static JsonObject stop(JsonObject out, String reason) { out.addProperty("reason", reason); return out; }
    private static String string(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : null;
    }
    private static Long count(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return null;
        try { long n = new BigDecimal(value.getAsString()).longValueExact(); return n < 0 ? null : n; }
        catch (ArithmeticException | NumberFormatException ignored) { return null; }
    }
    private static Instant createdAt(String value) {
        try { return OffsetDateTime.parse(value).toInstant(); }
        catch (RuntimeException ignored) { return OffsetDateTime.parse(value, DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssZ")).toInstant(); }
    }
}
