package com.socialpilot.app.data.local.reply;

import androidx.sqlite.db.SupportSQLiteDatabase;
import com.socialpilot.app.domain.autoreply.QuotaProtocol;
import com.socialpilot.app.domain.commentai.ReplyDispatchFence;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

import com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher;
import com.socialpilot.app.data.repository.commentai.ReplyCompletion;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;

/** Candidate only. Final checks and transport handoff share the lifecycle scope lock. */
public final class SqlAutoReplyExecutor {
    public enum Result { BLOCKED, SUCCESS, UNKNOWN, STORAGE_UNAVAILABLE }
    public interface Completion { void complete(String verifiedReplyId); }
    /** Supply an ID only after verifying the exact reply and parent; null means uncertainty. */
    public interface Transport extends CandidateReplyDispatcher.Transport {}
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
        final CandidateReplyDispatcher.Prepared prepared;
        final SqlReplyStore.ApprovedReply initial;
        try {
            initial=replies.reservedPayload(reserved);
            // An invalid reservation is still handled through beginDispatch/cancelReserved below.
            prepared=initial==null?null:transport.prepare(initial);
        }catch(Exception unavailable){
            Result reason=Result.BLOCKED;
            synchronized(scopeLock){
                try{cancelReserved(reserved);}catch(RuntimeException storage){reason=Result.STORAGE_UNAVAILABLE;}
            }
            observer.completed(reason);return false;
        }
        SqlReplyStore.Ticket dispatch=null;
        var result=new ReplyCompletion();
        var once=new AtomicBoolean();
        boolean handedOff=false;
        Result blocked=null;
        synchronized(scopeLock){
            try {
                dispatch=prepared==null?null:gate.beginDispatch(reserved);
                if(dispatch==null){cancelReserved(reserved);blocked=Result.BLOCKED;}
                else {
                    var payload=replies.dispatchPayload(dispatch);
                    if(payload!=null&&CandidateReplyDispatcher.same(initial,payload)){
                        if(db.inTransaction())throw new IllegalStateException("Transport inside transaction");
                        try{prepared.start(id->{if(once.compareAndSet(false,true))result.complete(id);});handedOff=true;}
                        catch(RuntimeException uncertain){result.complete(null);}
                    }else result.complete(null);
                }
            }catch(RuntimeException storage){blocked=Result.STORAGE_UNAVAILABLE;}
        }
        if(blocked!=null){observer.completed(blocked);return false;}
        // Register observers only after releasing scopeLock, including synchronous fixture callbacks.
        var ticket=dispatch;
        result.observe(id->observer.completed(settle(ticket,id)));
        return handedOff;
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
