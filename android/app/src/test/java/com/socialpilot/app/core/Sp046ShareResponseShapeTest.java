package com.socialpilot.app.core;

import com.google.gson.JsonObject;
import org.junit.Test;
import static org.junit.Assert.*;

public final class Sp046ShareResponseShapeTest {
    private JsonObject inspect(String body) { return Sp046ShareResponseShape.inspect(200, body, false, "synthetic-post"); }

    @Test public void omittedShapesRemainDistinctFromExplicitZero() {
        assertEquals("ABSENT", inspect("{\"id\":\"synthetic-post\"}").get("shares").getAsString());
        assertEquals("NULL", inspect("{\"id\":\"synthetic-post\",\"shares\":null}").get("shares").getAsString());
        assertEquals("ABSENT", inspect("{\"shares\":{}}").get("count").getAsString());
        assertEquals("NULL", inspect("{\"shares\":{\"count\":null}}").get("count").getAsString());
        assertEquals("ZERO", inspect("{\"shares\":{\"count\":0}}").get("count").getAsString());
    }

    @Test public void invalidCountsAndEnvelopeAreReportedWithoutRawValues() {
        assertEquals("WRONG_TYPE", inspect("{\"shares\":[]}").get("shares").getAsString());
        assertEquals("WRONG_TYPE", inspect("{\"shares\":{\"count\":\"0\"}}").get("count").getAsString());
        assertEquals("NEGATIVE", inspect("{\"shares\":{\"count\":-1}}").get("count").getAsString());
        assertEquals("INVALID_INTEGER", inspect("{\"shares\":{\"count\":0.5}}").get("count").getAsString());
        assertEquals("INVALID_INTEGER", inspect("{\"shares\":{\"count\":9223372036854775808}}").get("count").getAsString());
        assertEquals("NOT_OBJECT", inspect("[]").get("payload").getAsString());
        assertEquals("INVALID_JSON", inspect("{").get("payload").getAsString());
    }

    @Test public void providerTextHeadersIdsCountsAndCursorsNeverEscape() {
        String raw = "{\"id\":\"private-id\",\"shares\":{\"count\":12345},\"error\":{\"message\":\"private-message\"},"
                + "\"access_token\":\"private-token\",\"paging\":{\"cursors\":{\"after\":\"private-cursor\"}}}";
        String safe = inspect(raw).toString();
        assertEquals("MISMATCH", inspect(raw).get("id").getAsString());
        assertTrue(inspect(raw).get("errorPresent").getAsBoolean());
        assertFalse(safe.contains("private")); assertFalse(safe.contains("12345"));
        assertFalse(safe.contains("access_token")); assertFalse(safe.contains("paging"));
    }

    @Test public void oversizedPayloadIsNotParsedAndExactIdentityIsOnlyABooleanLabel() {
        JsonObject large = Sp046ShareResponseShape.inspect(403, "private", true, "synthetic-post");
        assertEquals(403, large.get("httpStatus").getAsInt());
        assertEquals("OVER_LIMIT", large.get("payload").getAsString()); assertEquals(2, large.size());
        assertEquals("MATCH", inspect("{\"id\":\"synthetic-post\"}").get("id").getAsString());
        assertEquals("MISMATCH", inspect("{\"id\":12}").get("id").getAsString());
    }
}
