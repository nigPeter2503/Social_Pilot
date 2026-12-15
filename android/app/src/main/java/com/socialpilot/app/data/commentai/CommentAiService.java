package com.socialpilot.app.data.commentai;

import com.socialpilot.app.data.ai.AiGateway;
import java.util.UUID;
import com.socialpilot.app.domain.commentai.*;
import com.socialpilot.app.domain.contract.ai.*;

/** One consumer session. Caller runs start on IO and marshals snapshots to its UI. */
public final class CommentAiService implements AutoCloseable {
    public interface Current { boolean matches(CommentContext context); }
    public interface Listener { void finished(CommentResponse response, String error); }
    private final String sessionId = UUID.randomUUID().toString();
    private final AiGateway gateway;
    private final Current current;
    private long generation;
    private AiGateway.Submission active;
    private boolean closed;

    public CommentAiService(AiGateway gateway, Current current) { this.gateway = gateway; this.current = current; }

    public synchronized void start(CommentContext context, boolean reply, Listener listener) {
        if (closed) throw new IllegalStateException("closed");
        cancel();
        final long operation = generation;
        if (!deliver(operation, context)) { listener.finished(null, "STALE_CONTEXT"); return; }
        AiTaskType task = reply ? AiTaskType.COMMENT_REPLY : AiTaskType.COMMENT_CLASSIFICATION;
        try {
            AiGateway.Submission submission = gateway.submit(new AiGateway.Call(sessionId, context.channelId,
                    context.connectionRevision, task.name(), task, CommentResponse.prompt(context, reply), 256),
                    new AiGateway.Callback() {
                        @Override public void onEvent(AiEvent event) { /* Partial stream is never a suggestion. */ }
                        @Override public void onFinished(AiGateway.Finished result) {
                            synchronized (CommentAiService.this) {
                                if (!deliver(operation, context)) return;
                                if (result.ledgerWriteFailed || result.budgetStopped
                                        || result.terminal.type != AiEvent.Type.COMPLETED || result.terminal.partial) {
                                    listener.finished(null, result.ledgerWriteFailed ? "LEDGER_WRITE_FAILED"
                                            : result.budgetStopped ? "BUDGET_STOPPED" : "PROVIDER_" + result.terminal.type);
                                    return;
                                }
                                CommentResponse parsed;
                                try { parsed = CommentResponse.parse(result.text, context, reply); }
                                catch (IllegalArgumentException invalid) { listener.finished(null, "MALFORMED"); return; }
                                listener.finished(parsed, null);
                            }
                        }
                    });
            if (deliver(operation, context)) {
                active = submission;
                if (!submission.accepted()) listener.finished(null, submission.rejection.name());
            } else submission.cancel();
        } catch (RuntimeException admission) {
            if (deliver(operation, context)) listener.finished(null, "ADMISSION_EXCEPTION");
        }
    }
    private boolean deliver(long operation, CommentContext context) {
        if (closed || operation != generation) return false;
        try { return current.matches(context) && gateway.canDeliver(context.channelId, context.connectionRevision); }
        catch (RuntimeException unavailable) { return false; }
    }
    /** Call for selection/draft changes, disconnect and consumer detach. */
    public synchronized void cancel() {
        generation++;
        AiGateway.Submission previous = active; active = null;
        if (previous != null) previous.cancel();
    }
    @Override public synchronized void close() { closed = true; cancel(); }
}
