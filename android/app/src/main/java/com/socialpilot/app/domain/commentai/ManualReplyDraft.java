package com.socialpilot.app.domain.commentai;

/** In-process approval/claim core. Production dispatch is deliberately not bound. */
public final class ManualReplyDraft {
    public enum State { DRAFT, GENERATING, SUGGESTED, EDITED, APPROVED, SENDING, SUCCESS, REJECTED, UNKNOWN, STALE }
    public enum Outcome { SUCCESS, REJECTED, UNKNOWN }
    public interface Gate {
        /** Fresh ownership, credential, REPLY_COMMENT, parent and exact revision check. */
        boolean permits(CommentContext context);
    }
    public interface Transport { Outcome send(CommentContext context, String approvedText); }
    public final CommentContext context;
    private State state = State.DRAFT;
    private String text = "", approved;
    private long generation;

    public ManualReplyDraft(CommentContext context) { this.context = java.util.Objects.requireNonNull(context); }
    public synchronized State state() { return state; }
    public synchronized String text() { return text; }
    public synchronized long generate() { mutable(); approved = null; state = State.GENERATING; return ++generation; }
    public synchronized boolean suggest(long operation, String key, String suggestion) {
        if (state != State.GENERATING || operation != generation || !context.key().equals(key)
                || suggestion == null || suggestion.trim().isEmpty()) return false;
        text = suggestion; state = State.SUGGESTED; return true;
    }
    public synchronized void edit(String value) {
        mutable(); text = java.util.Objects.requireNonNull(value); approved = null;
        generation++; state = State.EDITED;
    }
    public synchronized void approve(String userConfirmedText) {
        mutable();
        if (text.trim().isEmpty() || !text.equals(userConfirmedText)) throw new IllegalStateException("confirmation mismatch");
        approved = text; state = State.APPROVED;
    }
    public synchronized void invalidate() {
        generation++; approved = null;
        if (state != State.SENDING && state != State.SUCCESS && state != State.UNKNOWN) state = State.STALE;
    }
    public synchronized void cancel() {
        generation++; approved = null;
        if (state != State.SENDING && state != State.SUCCESS && state != State.UNKNOWN) state = State.DRAFT;
    }
    /** Gate and fake dispatch linearize under the claim lock. Exceptions after claim are uncertain. */
    public synchronized boolean send(Gate gate, Transport transport) {
        if (state != State.APPROVED || approved == null || context.parent == CommentContext.Parent.UNKNOWN) return false;
        boolean permitted;
        try { permitted = gate.permits(context); } catch (RuntimeException unavailable) { permitted = false; }
        if (!permitted) { approved = null; state = State.STALE; return false; }
        state = State.SENDING;
        Outcome outcome;
        try { outcome = transport.send(context, approved); }
        catch (RuntimeException uncertain) { outcome = Outcome.UNKNOWN; }
        state = outcome == Outcome.SUCCESS ? State.SUCCESS : outcome == Outcome.REJECTED ? State.REJECTED : State.UNKNOWN;
        approved = null;
        return true;
    }
    private void mutable() {
        if (state == State.SENDING || state == State.SUCCESS || state == State.UNKNOWN || state == State.STALE)
            throw new IllegalStateException("terminal/reconciliation required");
    }
}
