package com.socialpilot.app.domain.report;

import com.google.gson.*;
import java.util.*;

/** Only validated structured claims enter the renderer; wording is supplied by Android resources. */
public final class WeeklyReportPresentation {
    public record Claim(String id, String value, String reason, String definition, String unit,
                        long start, long end, List<String> sources) {}
    public record Section(String kind, String code, String rowId) {}
    public final List<Claim> claims;
    public final List<Section> sections;
    private WeeklyReportPresentation(List<Claim> claims, List<Section> sections) {
        this.claims = Collections.unmodifiableList(claims); this.sections = Collections.unmodifiableList(sections);
    }
    public static WeeklyReportPresentation from(WeeklyReportEnvelope envelope) {
        WeeklyReportValidator.validate(envelope.validatedJson, envelope.source);
        List<Claim> claims = new ArrayList<>();
        envelope.source.rows.forEach((id, row) -> claims.add(new Claim(id,
                row.value == null ? null : row.value.toPlainString(), row.reason, row.metric.definition,
                row.metric.unit, row.actualStart, row.actualEnd, row.sourceIds)));
        JsonObject root = JsonParser.parseString(envelope.validatedJson).getAsJsonObject();
        List<Section> sections = new ArrayList<>();
        for (String kind : new String[]{"interpretations", "hypotheses", "actions"})
            for (JsonElement element : root.getAsJsonArray(kind)) {
                JsonObject item = element.getAsJsonObject();
                sections.add(new Section(kind, item.get("code").getAsString(), item.get("rowId").getAsString()));
            }
        return new WeeklyReportPresentation(claims, sections);
    }
}
