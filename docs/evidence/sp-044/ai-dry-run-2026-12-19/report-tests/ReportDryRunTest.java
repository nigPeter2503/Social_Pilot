package com.socialpilot.app.testing;

import com.google.gson.*;
import com.socialpilot.app.data.report.WeeklyReportService;
import com.socialpilot.app.domain.report.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import static com.socialpilot.app.testing.DryRunSupport.*;
import static org.junit.Assert.*;

public final class ReportDryRunTest {
    @Test public void reportsKeepSourceReasonsCitationsAndRejectInventedFields() throws Exception {
        var cases = new JsonArray();
        var fake = new DryRunSupport();
        var service = new WeeklyReportService(fake.gateway(), source -> true);
        for (var e : read("prepared-inputs.json").getAsJsonArray("cases")) {
            var row = e.getAsJsonObject();
            if (!str(row, "group").equals("report")) continue;
            String language = str(row, "language"), id = str(row, "id");
            boolean sparse = str(row, "expected").equals("SPARSE");
            WeeklySource source = WeeklyReportTest.fixture(language, sparse);
            String output = WeeklyReportTest.output(source);
            fake.next(output, 1400, 120, 20);
            var response = new AtomicReference<String>();
            var error = new AtomicReference<String>();
            service.start(source, (json, failure) -> { response.set(json); error.set(failure); });
            var actual = fake.finish();
            assertNull(error.get());
            assertEquals(output, response.get());
            assertEquals(sparse ? "PARTIAL" : "NONE", source.rows.get("engagement").reason);
            assertFalse(source.rows.get("engagement").sourceIds.isEmpty());
            if (sparse) {
                assertNull(source.rows.get("rate").value);
                assertEquals("MISSING_DENOMINATOR_OR_NUMERATOR", source.rows.get("rate").reason);
            } else {
                assertEquals(0, source.rows.get("rate").value.compareTo(new java.math.BigDecimal("50")));
            }
            var archived = JsonParser.parseString(response.get()).getAsJsonObject();
            var fabricated = archived.deepCopy();
            fabricated.getAsJsonArray("claims").get(0).getAsJsonObject().addProperty("value", 999);
            assertThrows(IllegalArgumentException.class, () -> WeeklyReportValidator.validate(fabricated.toString(), source));
            assertThrows(IllegalArgumentException.class, () -> WeeklyReportValidator.validate(
                    "{\"language\":\"en\"," + output.substring(1), source));
            actual.addProperty("id", id);
            actual.addProperty("language", language);
            actual.addProperty("actual", sparse ? "SPARSE" : "FULL");
            actual.addProperty("rejectedUnsupportedNumber", true);
            actual.addProperty("rejectedDuplicateField", true);
            actual.add("validatedClaims", archived.get("claims"));
            actual.addProperty("verdict", "PASS");
            cases.add(actual);
        }
        assertEquals(2, fake.fakeCalls());
        var result = new JsonObject();
        result.add("cases", cases);
        result.addProperty("fakeCalls", fake.fakeCalls());
        write("reports-observed.json", result);
    }
}
