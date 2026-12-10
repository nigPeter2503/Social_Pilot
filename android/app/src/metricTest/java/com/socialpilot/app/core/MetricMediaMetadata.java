package com.socialpilot.app.core;

import com.google.gson.*;
import java.io.IOException;
import java.util.Arrays;
import okhttp3.*;

/** Isolated evidence reader, never a production ownership/capability write. */
public final class MetricMediaMetadata {
    public static final String URL = "https://graph.facebook.com/v27.0/18111630677338097?fields=id%2Cowner%7Bid%7D%2Cmedia_type%2Cmedia_product_type";
    private MetricMediaMetadata() {}

    public static JsonObject read(OkHttpClient client, String credential) throws IOException {
        Request request = new Request.Builder().url(URL)
                .header("Authorization", "Bearer " + credential).get().build();
        try (Response response = client.newCall(request).execute()) {
            return decode(response.code(), response.body() == null ? null : response.body().string());
        }
    }

    static JsonObject decode(int code, String body) {
        JsonObject result = new JsonObject();
        result.addProperty("httpStatus", code);
        result.addProperty("status", "METADATA_REJECTED_STOP");
        if (code < 200 || code >= 300) {
            result.addProperty("reason", "PROVIDER_HTTP_FAILURE"); return result;
        }
        try {
            JsonObject data = JsonParser.parseString(body).getAsJsonObject();
            if (data.has("error")) throw new IllegalArgumentException();
            String id = string(data, "id"), owner = string(data.getAsJsonObject("owner"), "id");
            String type = string(data, "media_type");
            if (!"18111630677338097".equals(id) || !"17841459976957663".equals(owner)
                    || !Arrays.asList("IMAGE", "VIDEO", "CAROUSEL_ALBUM").contains(type))
                throw new IllegalArgumentException();
            result.addProperty("mediaId", id); result.addProperty("ownerId", owner);
            result.addProperty("mediaType", type);
            String product = data.has("media_product_type") ? string(data, "media_product_type") : null;
            // Export only a small enum-like field; never arbitrary provider body/error text.
            if (product != null && product.matches("[A-Z_]{1,40}")) result.addProperty("mediaProductType", product);
            else result.addProperty("mediaProductTypeReason", "MISSING_OR_UNRECOGNIZED");
            result.addProperty("status", "EXACT_MEDIA_OWNER_TYPE_READBACK");
        } catch (RuntimeException malformed) {
            result.addProperty("reason", "MISSING_INVALID_OR_MISMATCHED_METADATA");
        }
        return result;
    }

    private static String string(JsonObject object, String field) {
        JsonElement value = object.get(field);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException();
        return value.getAsString();
    }
}
