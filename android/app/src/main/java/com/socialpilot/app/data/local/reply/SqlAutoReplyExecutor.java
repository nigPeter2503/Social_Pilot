package com.socialpilot.app.data.local.reply;

import androidx.sqlite.db.SupportSQLiteDatabase;
import com.socialpilot.app.domain.autoreply.QuotaProtocol;
import com.socialpilot.app.domain.commentai.ReplyDispatchFence;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;

/** Candidate only. Final checks and transport handoff share the lifecycle scope lock. */
public final class SqlAutoReplyExecutor {
    public enum Result { BLOCKED, SUCCESS, UNKNOWN, STORAGE_UNAVAILABLE }
    public interface Completion { void complete(String verifiedReplyId); }
    /** Supply an ID only after verifying the exact reply and parent; null means uncertainty. */
    public interface Transport { void send(SqlReplyStore.ApprovedReply approved, Completion result); }
    public interface Observer { void completed(Result result); }
    private final SupportSQLiteDatabase db;
    private final SqlAutoReplyAdmission gate;
    private final SqlReplyStore replies;
    private final SqlQuotaStore quota;
    private final Transport transport;
    private final Object scopeLock;

    public SqlAutoReplyExecutor(SupportSQLiteDatabase db, SqlAutoReplyAdmission gate,
                                SqlReplyStore replies, SqlQuotaStore quota, Transport transport) {
        this.db = Objects.requireNonNull(db);
        this.gate = Objects.requireNonNull(gate);
        this.replies = Objects.requireNonNull(replies);
        this.quota = Objects.requireNonNull(quota);
        this.transport = Objects.requireNonNull(transport);
        scopeLock = gate.scopeLock();
        if (!gate.usesDatabase(db) || !replies.usesDatabase(db) || !quota.usesDatabase(db))
            throw new IllegalArgumentException("One shared SQLite connection required");
    }

    public boolean execute(SqlReplyStore.Ticket reserved, Observer observer) {
        Objects.requireNonNull(reserved);
        Objects.requireNonNull(observer);
        synchronized (scopeLock) {
            final SqlReplyStore.Ticket dispatch;
            try {
                dispatch = gate.beginDispatch(reserved);
                if (dispatch == null) {
                    cancelReserved(reserved);
                    observer.completed(Result.BLOCKED);
                    return false;
                }
            } catch (RuntimeException storage) {
                observer.completed(Result.STORAGE_UNAVAILABLE);
                return false;
            }
            AtomicBoolean once = new AtomicBoolean();
            Completion finish = replyId -> {
                if (!once.compareAndSet(false, true)) return;
                observer.completed(settle(dispatch, replyId));
            };
            try {
                var payload = replies.dispatchPayload(dispatch);
                if (payload == null) {
                    finish.complete(null);
                    return false;
                }
                if (db.inTransaction()) throw new IllegalStateException("Transport inside transaction");
                transport.send(payload, finish);
                return true;
            } catch (RuntimeException uncertain) {
                finish.complete(null);
                return false;
            }
        }
    }

    private void cancelReserved(SqlReplyStore.Ticket reserved) {
        transaction(db, () -> {
            var revoked = replies.transition(reserved, ReplyDispatchFence.Event.REVOKE);
            if (revoked != null && !quota.settle(reserved.attemptId(),
                    QuotaProtocol.Outcome.DEFINITELY_NOT_DISPATCHED, true)) throw new Conflict();
            return null;
        });
    }

    private Result settle(SqlReplyStore.Ticket dispatch, String replyId) {
        synchronized (scopeLock) {
            boolean success = replyId != null && !replyId.isBlank();
            try {
                boolean changed = transaction(db, () -> {
                    var terminal = success ? replies.confirm(dispatch, replyId)
                            : replies.transition(dispatch, ReplyDispatchFence.Event.LOST_RESULT);
                    if (terminal == null) return false;
                    if (!quota.settle(dispatch.attemptId(), success ? QuotaProtocol.Outcome.SUCCESS
                            : QuotaProtocol.Outcome.UNCERTAIN, false)) throw new Conflict();
                    return true;
                });
                return changed && success ? Result.SUCCESS : Result.UNKNOWN;
            } catch (RuntimeException storage) {
                return Result.STORAGE_UNAVAILABLE;
            }
        }
    }
}
