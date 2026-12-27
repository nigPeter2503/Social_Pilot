package com.socialpilot.app.domain.report;

/** Frozen module read boundary, including original leaf tuples and null gateway IDs. */
public final class WeeklyReportEnvelope {
    public static final String CONTRACT = "sp050-weekly-report/0.1.0";
    public record Trace(String reportId, String logicalRequestId, String gatewayRequestId) {}
    public final String contractVersion = CONTRACT;
    public final String frozenKey;
    public final WeeklyLeafIdentity.Scope scope;
    public final WeeklySource source;
    public final Trace trace;
    public final String validatedJson, error;

    private WeeklyReportEnvelope(WeeklySource source, Trace trace, String json, String error) {
        this.source = source; scope = source.typedScope; frozenKey = source.key(); this.trace = trace;
        validatedJson = json; this.error = error;
    }
    public static WeeklyReportEnvelope map(WeeklySource source, Trace trace, String json, String error) {
        requireTyped(source);
        if (trace == null || !source.query.reportId.equals(trace.reportId)
                || !source.query.requestId.equals(trace.logicalRequestId) || json != null && error != null)
            throw new IllegalArgumentException("Trace/output mismatch");
        if (json != null) WeeklyReportValidator.validate(json, source);
        return new WeeklyReportEnvelope(source, trace, json, error);
    }
    public static void requireTyped(WeeklySource source) {
        if (source == null || source.typedScope == null) throw new IllegalArgumentException("Typed frozen source unavailable");
    }
}
