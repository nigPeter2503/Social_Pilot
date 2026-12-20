package com.socialpilot.app.core;

import com.google.gson.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Opt-in diagnostics only: never grants a capability or promotes a count to a measurement. */
public final class Sp046SharesObjectPlan {
    public static final String APPROVAL = "SP046_SHARES_OBJECT_D1_20261212_ONE";
    public static final String PHASE = "SHARES_OBJECT_D1";
    public static final String PAGE = Sp046ResolvePlan.PAGE;
    public static final String POST = Sp046ConfirmedPlan.POST;
    public static final String URL = "https://graph.facebook.com/v27.0/" + POST
            + "?fields=id%2Cfrom%7Bid%7D%2Cparent_id%2Cattachments.limit(1)%7Btype%2Ctarget%7Bid%7D%7D%2Cshares";
    public static final long MAX_BYTES = 65_536;
    private Sp046SharesObjectPlan() {}

    public static void requireReady(String approval, boolean alreadyUsed,
            Map<String, Boolean> used, Map<String, Boolean> passed) {
        if (!APPROVAL.equals(approval) || alreadyUsed) throw new IllegalStateException("Separate one-request approval; no retry");
        for (String phase : Sp046ConfirmedPlan.PHASES) {
            if (!used.containsKey(phase) || !passed.containsKey(phase)
                    || used.get(phase) == null || passed.get(phase) == null
                    || used.get(phase) != "NEW_VS".equals(phase) || passed.get(phase))
                throw new IllegalStateException("Confirmed history changed; eight phases stay frozen");
        }
    }

    public static JsonObject inspect(int status, String text, boolean oversized) {
        JsonObject out = new JsonObject();
        out.addProperty("httpStatus", status); out.addProperty("phasePassed", false);
        out.addProperty("automaticResume", false); out.addProperty("measurementCreated", false);
        if (oversized) return stop(out, "BODY_OVER_LIMIT");
        try {
            JsonElement parsed = JsonParser.parseString(text);
            if (!parsed.isJsonObject()) return stop(out, "INVALID_ENVELOPE");
            JsonObject body = parsed.getAsJsonObject();
            if (status != 200 || containsError(body, 0)) {
                if (body.has("error") && body.get("error").isJsonObject()) {
                    Long code = count(body.getAsJsonObject("error").get("code"));
                    if (code != null) out.addProperty("providerCode", code);
                }
                return stop(out, "HTTP_OR_PROVIDER_ERROR");
            }
            if (!POST.equals(string(body.get("id")))) return stop(out, "POST_MISMATCH");
            if (!body.has("from") || !body.get("from").isJsonObject()
                    || !PAGE.equals(string(body.getAsJsonObject("from").get("id")))) return stop(out, "OWNER_MISSING_OR_MISMATCH");
            out.addProperty("postId", POST); out.addProperty("ownerId", PAGE);
            JsonElement parent = body.get("parent_id");
            out.addProperty("parentState", state(parent));
            String parentId = string(parent);
            if (parentId != null && parentId.matches("[0-9]{5,30}_[0-9]{5,30}")) out.addProperty("candidateParentId", parentId);
            JsonElement attachments = body.get("attachments"); out.addProperty("attachmentsState", state(attachments));
            if (attachments != null && attachments.isJsonObject()) {
                JsonElement data = attachments.getAsJsonObject().get("data");
                if (data != null && data.isJsonArray()) {
                    JsonArray rows = data.getAsJsonArray(); out.addProperty("returnedAttachmentCount", rows.size());
                    if (rows.size() > 1) return stop(out, "ATTACHMENT_LIMIT_MISMATCH");
                    if (rows.size() == 1 && rows.get(0).isJsonObject()) {
                        JsonObject row = rows.get(0).getAsJsonObject(); String type = string(row.get("type"));
                        out.addProperty("attachmentType", List.of("photo", "video_inline", "video_autoplay", "video", "album", "share", "link").contains(type == null ? "" : type) ? type : "OTHER_OR_MISSING");
                        if (row.has("target") && row.get("target").isJsonObject()) {
                            String target = string(row.getAsJsonObject("target").get("id"));
                            if (target != null && target.matches("[0-9]{5,30}(?:_[0-9]{5,30})?")) out.addProperty("candidateAttachmentTargetId", target);
                        }
                    }
                }
            }
            JsonElement shares = body.get("shares"); out.addProperty("sharesState", state(shares));
            if (shares == null || shares.isJsonNull()) return stop(out, "PROVIDER_OMITTED");
            if (!shares.isJsonObject()) return stop(out, "INVALID_SHARE_SHAPE");
            JsonElement rawCount = shares.getAsJsonObject().get("count"); out.addProperty("countState", state(rawCount));
            if (rawCount == null || rawCount.isJsonNull()) return stop(out, "PROVIDER_OMITTED");
            Long value = count(rawCount); if (value == null) return stop(out, "INVALID_SHARE_COUNT");
            out.addProperty("diagnosticShareCount", value); out.addProperty("phasePassed", true);
            return stop(out, "EXACT_OBJECT_EXPLICIT_COUNT_DIAGNOSTIC_ONLY");
        } catch (RuntimeException ignored) { return stop(out, "INVALID_JSON_OR_SHAPE"); }
    }

    private static String state(JsonElement value) {
        return value == null ? "ABSENT" : value.isJsonNull() ? "NULL" : value.isJsonObject() ? "OBJECT"
                : value.isJsonArray() ? "ARRAY" : value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? "STRING" : "SCALAR";
    }
    private static boolean containsError(JsonElement value, int depth) {
        // A nested field-expansion refusal must stop too; excessive nesting fails closed.
        if (depth > 16) return true;
        if (value.isJsonObject()) {
            if (value.getAsJsonObject().has("error")) return true;
            for (var entry : value.getAsJsonObject().entrySet()) if (containsError(entry.getValue(), depth + 1)) return true;
        } else if (value.isJsonArray()) {
            for (JsonElement entry : value.getAsJsonArray()) if (containsError(entry, depth + 1)) return true;
        }
        return false;
    }
    private static String string(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : null;
    }
    private static Long count(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return null;
        try { long n = new BigDecimal(value.getAsString()).longValueExact(); return n < 0 ? null : n; }
        catch (ArithmeticException | NumberFormatException ignored) { return null; }
    }
    private static JsonObject stop(JsonObject out, String reason) { out.addProperty("reason", reason); return out; }
}
