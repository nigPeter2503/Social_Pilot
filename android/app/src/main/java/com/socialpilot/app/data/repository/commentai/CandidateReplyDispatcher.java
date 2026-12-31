package com.socialpilot.app.data.repository.commentai;

import com.socialpilot.app.data.local.reply.SqlReplyStore;
import com.socialpilot.app.domain.commentai.ReplyActionIdentity;
import com.socialpilot.app.domain.commentai.ReplyDispatchFence;
import java.util.Objects;


import java.util.concurrent.atomic.AtomicBoolean;

/** Candidate IO boundary. The lifecycle owner must use scopeLock for both dispatch and revoke. */
public final class CandidateReplyDispatcher {
    public enum Outcome { SUCCESS, UNKNOWN, BLOCKED }
    public interface Completion { void complete(String verifiedReplyId); }
    /** Preparation may resolve credentials, but MUST NOT send. Called outside scopeLock/transaction. */
    public interface Transport { Prepared prepare(SqlReplyStore.ApprovedReply payload) throws Exception; }
    /** One nonblocking enqueue/handoff only, under scopeLock after durable DISPATCHING and ticket check.
     * No credential lookup, waiting for HTTP/readback, or ChannelRepository calls in start().
     * Once handed off, cancellation cannot establish that a request did not leave the device. */
    public interface Prepared { void start(Completion completion); default boolean allowed(){return true;} }
    /** Only the dispatcher can attest that start has never been called for this ticket. */
    public static final class BeforeStart {
        public final SqlReplyStore.Ticket ticket;
        private BeforeStart(SqlReplyStore.Ticket ticket) { this.ticket = ticket; }
    }
    public interface Settlement {
        default boolean cancelBeforeStart(BeforeStart proof) { return false; }
        SqlReplyStore.Ticket finish(SqlReplyStore.Ticket dispatch, String replyId);
        void cancelReserved(SqlReplyStore.Ticket reserved);
    }
    private final SqlReplyStore store;
    private final Object scopeLock;
    private final Transport transport;
    private final ReplyReadbackVerifier readback;
    private final Settlement settlement;

    public CandidateReplyDispatcher(SqlReplyStore store, Object scopeLock, Transport transport) {
        this(store,scopeLock,transport,null);
    }
    public CandidateReplyDispatcher(SqlReplyStore store, Object scopeLock, Transport transport, ReplyReadbackVerifier readback) {
        this(store,scopeLock,transport,readback,null);
    }
    public CandidateReplyDispatcher(SqlReplyStore store, Object scopeLock, Transport transport,
                                    ReplyReadbackVerifier readback, Settlement settlement) {
        this.store = Objects.requireNonNull(store);
        this.scopeLock = Objects.requireNonNull(scopeLock);
        this.transport = Objects.requireNonNull(transport);
        this.readback = readback;
        this.settlement = settlement == null ? new Settlement() {
            public SqlReplyStore.Ticket finish(SqlReplyStore.Ticket dispatch,String replyId) {
                return replyId != null && !replyId.isBlank() ? store.confirm(dispatch,replyId)
                        : store.transition(dispatch,ReplyDispatchFence.Event.LOST_RESULT);
            }
            public void cancelReserved(SqlReplyStore.Ticket reserved) {
                store.transition(reserved,ReplyDispatchFence.Event.REVOKE);
            }
        } : settlement;
    }

    public Outcome send(String draftId, long approvedVersion, String attemptId,
                        ReplyActionIdentity identity, SqlReplyStore.Reservation reservation) {
        return sendResult(draftId,approvedVersion,attemptId,identity,reservation).outcome();
    }
    public ReplySendResult sendResult(String draftId,long approvedVersion,String attemptId,
                                     ReplyActionIdentity identity,SqlReplyStore.Reservation reservation) {
        // Capture credentials before taking the lifecycle lock. Nothing is sent during preparation.
        var initial = store.approvedPayload(draftId,approvedVersion);
        if(initial==null)return ReplySendResult.of(Outcome.BLOCKED);
        final Prepared prepared;
        try { prepared=transport.prepare(initial); }
        catch(Exception unavailable){return ReplySendResult.of(Outcome.BLOCKED);}
        if(prepared==null)return ReplySendResult.of(Outcome.BLOCKED);
        final SqlReplyStore.Ticket dispatch;
        final SqlReplyStore.ApprovedReply payload;
        var result=new ReplyCompletion();
        var once=new AtomicBoolean();
        synchronized (scopeLock) {
            var reserved=store.reserveAfterUserApproval(draftId,approvedVersion,attemptId,identity,reservation);
            if(reserved==null)return ReplySendResult.of(Outcome.BLOCKED);
            dispatch=store.transition(reserved,ReplyDispatchFence.Event.DISPATCH);
            if(dispatch==null){
                try {settlement.cancelReserved(reserved);}
                catch(RuntimeException unavailable){return ReplySendResult.of(Outcome.UNKNOWN);}
                return ReplySendResult.of(Outcome.BLOCKED);
            }
            payload=store.dispatchPayload(dispatch);
            if(payload==null || !same(initial,payload))result.complete(null);
            else {
                boolean allowed;
                try { allowed=prepared.allowed(); }
                catch(RuntimeException unavailable) { allowed=false; }
                if (!allowed) {
                    try {
                        if (settlement.cancelBeforeStart(new BeforeStart(dispatch)))
                            return ReplySendResult.of(Outcome.BLOCKED);
                    } catch(RuntimeException persistenceFailure) {
                        return ReplySendResult.of(Outcome.UNKNOWN);
                    }
                    return ReplySendResult.of(Outcome.UNKNOWN);
                }
                // Linearization point: revoke cannot interleave between this ticket check and enqueue.
                try { prepared.start(id->{if(once.compareAndSet(false,true))result.complete(id);}); }
                catch(RuntimeException uncertain){result.complete(null);}
            }
        }
        String replyId=null;
        try {replyId=result.await();}
        catch(InterruptedException cancelled){Thread.currentThread().interrupt();}

        SqlReplyStore.Ticket terminal;
        try {synchronized(scopeLock){terminal=settlement.finish(dispatch,replyId);}}
        catch(RuntimeException persistenceFailure){return new ReplySendResult(Outcome.UNKNOWN,replyId,ReplyReadbackVerifier.Status.NOT_CHECKED);}
        if(replyId==null||replyId.isBlank()||terminal==null)
            return new ReplySendResult(Outcome.UNKNOWN,replyId,ReplyReadbackVerifier.Status.NOT_CHECKED);
        var verification=readback==null?ReplyReadbackVerifier.Status.NOT_CHECKED:readback.verify(payload,replyId);
        try {synchronized(scopeLock){store.verification(terminal,verification.name());}}
        catch(RuntimeException persistenceFailure){verification=ReplyReadbackVerifier.Status.NOT_CHECKED;}
        return new ReplySendResult(Outcome.SUCCESS,replyId,verification);
    }

    public static boolean same(SqlReplyStore.ApprovedReply left,SqlReplyStore.ApprovedReply right){
        return left!=null&&right!=null&&left.context().key().equals(right.context().key())
                &&left.exactText().equals(right.exactText());
    }
}
