package com.socialpilot.app.core;

import com.google.gson.JsonObject;
import okhttp3.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class MetricMediaMetadataTest {
    private static final String VALID = "{\"id\":\"18111630677338097\",\"owner\":{\"id\":\"17841459976957663\"},\"media_type\":\"IMAGE\"}";

    @Test public void exactReadUsesOnlyApprovedUrlAndDoesNotExportCredential() throws Exception {
        OkHttpClient fake = new OkHttpClient.Builder().addInterceptor(chain -> {
            assertEquals(MetricMediaMetadata.URL, chain.request().url().toString());
            assertEquals("GET", chain.request().method());
            assertEquals("Bearer fake-only", chain.request().header("Authorization"));
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").body(ResponseBody.create(VALID, MediaType.get("application/json"))).build();
        }).build();
        JsonObject result = MetricMediaMetadata.read(fake, "fake-only");
        assertEquals("EXACT_MEDIA_OWNER_TYPE_READBACK", result.get("status").getAsString());
        assertEquals("MISSING_OR_UNRECOGNIZED", result.get("mediaProductTypeReason").getAsString());
        assertFalse(result.toString().contains("fake-only"));
    }

    @Test public void rejectsRedirectPermissionAndMissingBodyWithoutExportingBody() {
        for (int code : new int[]{302, 400, 401, 403, 429, 500}) {
            JsonObject result = MetricMediaMetadata.decode(code, "private-provider-error");
            assertEquals("METADATA_REJECTED_STOP", result.get("status").getAsString());
            assertFalse(result.toString().contains("private-provider-error"));
        }
        assertEquals("METADATA_REJECTED_STOP", MetricMediaMetadata.decode(200, null).get("status").getAsString());
    }

    @Test public void rejectsWrongIdentityMissingTypeOrErrorEnvelope() {
        for (String body : new String[]{VALID.replace("18111630677338097", "999"),
                VALID.replace("17841459976957663", "999"), VALID.replace("IMAGE", "UNKNOWN"),
                VALID.replace(",\"media_type\":\"IMAGE\"", ""), "{\"error\":{}}", "{}", "[]"})
            assertEquals("METADATA_REJECTED_STOP", MetricMediaMetadata.decode(200, body).get("status").getAsString());
    }

    @Test public void acceptsEveryDocumentedTypeAndSanitizesProduct() {
        for (String type : new String[]{"IMAGE", "VIDEO", "CAROUSEL_ALBUM"}) {
            String body = VALID.replace("IMAGE", type).replace("\"media_type\"", "\"media_product_type\":\"FEED\",\"media_type\"");
            JsonObject result = MetricMediaMetadata.decode(200, body);
            assertEquals(type, result.get("mediaType").getAsString());
            assertEquals("FEED", result.get("mediaProductType").getAsString());
        }
    }
}
