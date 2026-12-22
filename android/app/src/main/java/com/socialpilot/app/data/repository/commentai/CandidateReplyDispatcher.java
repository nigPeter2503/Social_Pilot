package com.socialpilot.app.data.repository.commentai;

import com.socialpilot.app.data.local.reply.SqlReplyStore;
import com.socialpilot.app.domain.commentai.ReplyActionIdentity;
import com.socialpilot.app.domain.commentai.ReplyDispatchFence;
import java.util.Objects;

/** Candidate IO boundary. The lifecycle owner must use scopeLock for both dispatch and revoke. */
public final class CandidateReplyDispatcher {
    public enum Outcome { SUCCESS, UNKNOWN, BLOCKED }
    public interface Transport {
        /** A nonblank ID confirms provider acceptance. Exceptions and missing IDs are uncertain. */
        String send(SqlReplyStore.ApprovedReply payload) throws Exception;
    }
    public interface Settlement {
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
        synchronized (scopeLock) {
            var reserved = store.reserve(draftId, approvedVersion, attemptId, identity, reservation);
            if (reserved == null) return ReplySendResult.of(Outcome.BLOCKED);
            var dispatch = store.transition(reserved, ReplyDispatchFence.Event.DISPATCH);
            if (dispatch == null) {
                try { settlement.cancelReserved(reserved); }
                catch(RuntimeException unavailable) { return ReplySendResult.of(Outcome.UNKNOWN); }
                return ReplySendResult.of(Outcome.BLOCKED);
            }
            var payload = store.dispatchPayload(dispatch);
            String replyId = null;
            if (payload != null) {
                try {
                    replyId = transport.send(payload);
                } catch (Exception uncertain) {
                    // Never expose network errors, credentials or response bodies.
                }
            }
            boolean confirmed = replyId != null && !replyId.isBlank();
            SqlReplyStore.Ticket terminal;
            try { terminal = settlement.finish(dispatch,replyId); }
            catch(RuntimeException persistenceFailure) { return new ReplySendResult(Outcome.UNKNOWN,replyId,ReplyReadbackVerifier.Status.NOT_CHECKED); }
            if(!confirmed||terminal==null)return new ReplySendResult(Outcome.UNKNOWN,replyId,ReplyReadbackVerifier.Status.NOT_CHECKED);
            var verification=readback==null?ReplyReadbackVerifier.Status.NOT_CHECKED:readback.verify(payload,replyId);
            try { store.verification(terminal,verification.name()); }
            catch(RuntimeException persistenceFailure) { verification=ReplyReadbackVerifier.Status.NOT_CHECKED; }
            return new ReplySendResult(Outcome.SUCCESS,replyId,verification);
        }
    }
}
