package com.socialpilot.app.core;

import com.google.gson.*;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public final class Sp046ResolvePlanTest {
    private JsonObject body() {
        return JsonParser.parseString("{\"data\":[{\"id\":\"1427548503779474_1234567\",\"from\":{\"id\":\"1427548503779474\"},"
                + "\"permalink_url\":\"" + Sp046ResolvePlan.USER_LINK + "\",\"created_time\":\"2026-12-11T15:00:00+0000\",\"shares\":{\"count\":3}}]}").getAsJsonObject();
    }
    private JsonObject row(JsonObject body) { return body.getAsJsonArray("data").get(0).getAsJsonObject(); }
    private JsonObject inspect(JsonObject body) { return Sp046ResolvePlan.inspect(200, body.toString(), false); }
    @Test public void exactOwnerPfbidAndCountResolveWithoutGrantOrMeasurement() {
        var result = inspect(body()); assertTrue(result.get("resolved").getAsBoolean());
        assertEquals("POSITIVE", result.get("shareCountShape").getAsString());
        assertFalse(result.get("createsRootGrantOrMeasurement").getAsBoolean()); assertFalse(result.has("count"));
    }
    @Test public void numericPermalinkPreservesOnlySafeCandidateAndRequiresUserConfirmation() {
        var body = body(); row(body).addProperty("permalink_url", "https://www.facebook.com/1427548503779474/posts/1234567?access_token=private&cursor=private");
        var result = inspect(body); assertFalse(result.get("resolved").getAsBoolean());
        assertEquals("NUMERIC_PERMALINK_REQUIRES_USER_CONFIRMATION", result.get("reason").getAsString());
        assertEquals("1427548503779474_1234567", result.get("candidatePostId").getAsString());
        assertFalse(result.toString().contains("private")); assertFalse(result.toString().contains("cursor"));
    }
    @Test public void absentAndNullSharesNeverResolveOrBecomeZero() {
        for (JsonElement shares : new JsonElement[]{null, JsonNull.INSTANCE, new JsonObject(), JsonParser.parseString("{\"count\":null}"), JsonParser.parseString("{\"count\":\"3\"}")}) {
            var body = body(); if (shares == null) row(body).remove("shares"); else row(body).add("shares", shares);
            assertFalse(inspect(body).get("resolved").getAsBoolean());
            assertEquals("SHARE_COUNT_ABSENT_NULL_OR_INVALID", inspect(body).get("reason").getAsString());
        }
        var zero = body(); row(zero).getAsJsonObject("shares").addProperty("count", 0);
        assertEquals("EXPLICIT_ZERO", inspect(zero).get("shareCountShape").getAsString());
    }
    @Test public void wrongOwnerWrongPfbidAndUnexpectedAliasStop() {
        var wrong = body(); row(wrong).getAsJsonObject("from").addProperty("id", "other");
        assertEquals("OWNER_MISMATCH", inspect(wrong).get("reason").getAsString());
        wrong = body(); row(wrong).addProperty("permalink_url", Sp046ResolvePlan.USER_LINK.replace(Sp046ResolvePlan.PFBID, "pfbid000000000000000000"));
        assertEquals("PFBID_MISMATCH", inspect(wrong).get("reason").getAsString());
        wrong = body(); row(wrong).addProperty("permalink_url", Sp046ResolvePlan.USER_LINK.replace(Sp046ResolvePlan.PUBLIC_PAGE, "999999999"));
        assertEquals("PUBLIC_PAGE_ALIAS_MISMATCH", inspect(wrong).get("reason").getAsString());
    }
    @Test public void emptyMultipleProviderErrorAndOversizedBodyStopWithoutRawContent() {
        assertFalse(inspect(JsonParser.parseString("{\"data\":[]}").getAsJsonObject()).get("resolved").getAsBoolean());
        var multiple = body(); multiple.getAsJsonArray("data").add(row(body())); assertFalse(inspect(multiple).get("resolved").getAsBoolean());
        var error = Sp046ResolvePlan.inspect(403, "{\"error\":{\"code\":200,\"message\":\"private-text\"}}", false);
        assertEquals(200, error.get("providerCode").getAsInt()); assertFalse(error.toString().contains("private-text"));
        assertEquals("BODY_OVER_LIMIT", Sp046ResolvePlan.inspect(200, "private", true).get("reason").getAsString());
    }
    @Test public void onlyOneFreshDiscoveryCanFollowFiveImmutableReceipts() {
        Map<String, Boolean> used = new HashMap<>(Map.of("O1", true, "VR", true, "VC", true, "VS", true, "VS2", true));
        Map<String, Boolean> passed = new HashMap<>(Map.of("O1", true, "VR", true, "VC", true, "VS", false, "VS2", false));
        Sp046ResolvePlan.requireFresh(Sp046ResolvePlan.APPROVAL, used, passed);
        assertThrows(IllegalStateException.class, () -> Sp046ResolvePlan.requireFresh("", used, passed));
        used.put(Sp046ResolvePlan.PHASE, true);
        assertThrows(IllegalStateException.class, () -> Sp046ResolvePlan.requireFresh(Sp046ResolvePlan.APPROVAL, used, passed));
    }
}
