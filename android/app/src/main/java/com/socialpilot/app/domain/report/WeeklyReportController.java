package com.socialpilot.app.domain.report;

import java.util.Objects;

/** Serial UI session. Callbacks are delivered on the same executor as user commands. */
public final class WeeklyReportController implements AutoCloseable {
    public enum Status { IDLE, LOADING, READY, UNAVAILABLE, ERROR, CANCELLED }
    public record Selection(String channelId, long revision, long monday, String zone, String language) {
        public Selection {
            if (channelId == null || channelId.trim().isEmpty() || revision < 1) throw new IllegalArgumentException("channel");
            new WeeklySource.Query("validation", "validation", "validation", channelId, revision, language, monday, zone);
        }
    }
    public record State(Status status, Selection selection, WeeklyReportEnvelope report, String reason) {}
    public interface Completion { void finish(WeeklyReportEnvelope report, String error); }
    public interface Backend {
        void generate(Selection selection, Completion callback);
        void cancel();
    }
    public interface Observer { void changed(State state); }
    private final Backend backend;
    private final Observer observer;
    private long generation;
    private boolean closed;
    private State state = new State(Status.IDLE, null, null, null);
    public WeeklyReportController(Backend backend, Observer observer) {
        this.backend = Objects.requireNonNull(backend); this.observer = Objects.requireNonNull(observer);
    }
    public State state() { return state; }
    public void select(Selection selection) {
        requireOpen(); generation++; backend.cancel();
        publish(new State(Status.IDLE, selection, null, null));
    }
    public void generate() {
        requireOpen();
        Selection selected = state.selection();
        if (selected == null) { publish(new State(Status.UNAVAILABLE, null, null, "SELECT_CHANNEL")); return; }
        long operation = ++generation;
        backend.cancel(); publish(new State(Status.LOADING, selected, null, null));
        try {
            backend.generate(selected, (report, error) -> {
                if (closed || operation != generation) return;
                if (report != null && matches(report, selected) && report.validatedJson != null && report.error == null) {
                    try {
                        WeeklyReportValidator.validate(report.validatedJson, report.source);
                        publish(new State(Status.READY, selected, report, null));
                    } catch (IllegalArgumentException invalid) { publish(new State(Status.ERROR, selected, null, "INVALID_REPORT")); }
                } else publish(new State(error != null && error.endsWith("UNAVAILABLE") ? Status.UNAVAILABLE : Status.ERROR,
                        selected, null, error == null ? "STALE_CONTEXT" : error));
            });
        } catch (RuntimeException failure) {
            if (!closed && operation == generation) publish(new State(Status.ERROR, selected, null, "REPORT_FAILED"));
        }
    }
    private static boolean matches(WeeklyReportEnvelope report, Selection selection) {
        var q = report.source.query;
        return q.channelId.equals(selection.channelId()) && q.revision == selection.revision()
                && q.start == selection.monday() && q.zone.equals(selection.zone()) && q.language.equals(selection.language());
    }
    public void cancel() {
        if (closed) return;
        generation++; backend.cancel(); publish(new State(Status.CANCELLED, state.selection(), null, null));
    }
    private void publish(State next) { state = next; observer.changed(next); }
    private void requireOpen() { if (closed) throw new IllegalStateException("closed"); }
    @Override public void close() { if (!closed) { generation++; closed = true; backend.cancel(); } }
}
