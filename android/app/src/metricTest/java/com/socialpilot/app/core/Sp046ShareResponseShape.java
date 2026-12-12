package com.socialpilot.app.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.math.BigDecimal;

/** Test-only wire diagnostics. Emits fixed shape labels, never provider text, counts or headers. */
public final class Sp046ShareResponseShape {
    public static final long MAX_BYTES = 65_536;
    private Sp046ShareResponseShape() {}

    public static JsonObject inspect(int httpStatus, String body, boolean oversized, String expectedPost) {
        JsonObject out = new JsonObject();
        out.addProperty("httpStatus", httpStatus);
        out.addProperty("payload", "UNREADABLE");
        if (oversized) { out.addProperty("payload", "OVER_LIMIT"); return out; }
        try {
            JsonElement parsed = JsonParser.parseString(body);
            if (!parsed.isJsonObject()) { out.addProperty("payload", "NOT_OBJECT"); return out; }
            JsonObject root = parsed.getAsJsonObject();
            out.addProperty("payload", "OBJECT");
            JsonElement id = root.get("id");
            out.addProperty("id", id == null ? "ABSENT" : id.isJsonPrimitive()
                    && id.getAsJsonPrimitive().isString() && expectedPost.equals(id.getAsString()) ? "MATCH" : "MISMATCH");
            out.addProperty("errorPresent", root.has("error"));
            JsonElement shares = root.get("shares");
            String shape = shape(shares);
            out.addProperty("shares", shape);
            if (shares != null && shares.isJsonObject()) {
                JsonElement count = shares.getAsJsonObject().get("count");
                out.addProperty("count", countShape(count));
            }
        } catch (RuntimeException ignored) { out.addProperty("payload", "INVALID_JSON"); }
        return out;
    }

    private static String shape(JsonElement value) {
        return value == null ? "ABSENT" : value.isJsonNull() ? "NULL" : value.isJsonObject() ? "OBJECT" : "WRONG_TYPE";
    }

    private static String countShape(JsonElement value) {
        if (value == null || value.isJsonNull()) return shape(value);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return "WRONG_TYPE";
        try {
            long count = new BigDecimal(value.getAsString()).longValueExact();
            return count < 0 ? "NEGATIVE" : count == 0 ? "ZERO" : "POSITIVE";
        } catch (ArithmeticException | NumberFormatException ignored) { return "INVALID_INTEGER"; }
    }
}
