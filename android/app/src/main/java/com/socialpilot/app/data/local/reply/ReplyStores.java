package com.socialpilot.app.data.local.reply;

import androidx.sqlite.db.SupportSQLiteDatabase;
import com.socialpilot.app.data.local.feature.FeatureSql;
import com.socialpilot.app.domain.autoreply.QuotaProtocol;
import com.socialpilot.app.domain.commentai.ReplyDispatchFence;
import com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher;
import com.socialpilot.app.data.repository.commentai.ReplyReadbackVerifier;
import java.time.Instant;
import java.util.ArrayList;
import javax.crypto.SecretKey;

/** Integration candidate for the pinned SP-043 and SP-044 stores. */
public final class ReplyStores {
    public final ReplyBinding binding;
    public final SqlReplyStore replies;
    public final SqlQuotaStore quota;
    private final SupportSQLiteDatabase db;

    public ReplyStores(SupportSQLiteDatabase db, SecretKey key,
                       SqlReplyStore.Authority authority, SqlQuotaStore.Authority quotas) {
        this.db = db;
        binding = new ReplyBinding(db, key);
        replies = new SqlReplyStore(db, authority, protector(binding));
        quota = new SqlQuotaStore(db, quotas);
    }

    public SqlAutoReplyConfig autoConfigs(SqlAutoReplyConfig.Authority authority) {
        return new SqlAutoReplyConfig(db,authority,binding.scopeLock);
    }

    public SqlAutoReplyAdmission autoGate(SqlAutoReplyConfig configs, SqlAutoReplyAdmission.Context context) {
        return new SqlAutoReplyAdmission(db, configs, quota, context, replies, binding.scopeLock);
    }

    public CandidateReplyDispatcher manualDispatcher(CandidateReplyDispatcher.Transport transport,
                                                     ReplyReadbackVerifier readback) {
        return new CandidateReplyDispatcher(replies,binding.scopeLock,transport,readback,
                new CandidateReplyDispatcher.Settlement() {
                    public SqlReplyStore.Ticket finish(SqlReplyStore.Ticket ticket,String replyId) {
                        return settleDispatched(ticket,replyId);
                    }
                    public boolean cancelBeforeStart(CandidateReplyDispatcher.BeforeStart proof) {
                        binding.atomic(() -> {
                            replies.revokeBeforeStart(proof);
                            if (!quota.settle(proof.ticket.attemptId(),
                                    QuotaProtocol.Outcome.DEFINITELY_NOT_DISPATCHED, true))
                                throw new FeatureSql.Conflict();
                        });
                        return true;
                    }
                    public void cancelReserved(SqlReplyStore.Ticket ticket) {
                        cancelBeforeDispatch(ticket);
                    }
                });
    }

    /** Runtime supplies both verified UTC readings from its durable clock authority. */
    public void pruneMarkers(Instant trustedNow, Instant previousTrustedNow) {
        if (trustedNow == null || previousTrustedNow == null || trustedNow.isBefore(previousTrustedNow))
            throw new IllegalStateException("Trusted monotonic UTC required");
        binding.prune(trustedNow);
    }

    /** Null trusted UTC invalidates immediately and leaves private cleanup pending. */
    public boolean retire(String channel, long throughRevision, Instant originalDisconnect,
                          SqlAutoReplyAdmission gate) {
        if (gate != null && (!gate.usesDatabase(db) || gate.scopeLock() != binding.scopeLock))
            throw new IllegalArgumentException("Retirement must share the database and scope lock");
        boolean[] complete = {false};
        binding.atomic(() -> {
            // The shared lock and transaction prove these claims have not reached handoff.
            // Collect only reservations belonging to this retired scope before invalidation.
            var undispatched = new ArrayList<String>();
            try (var rows = db.query("SELECT a.attemptId FROM reply_attempts a "
                    + "JOIN reply_claims c ON c.currentAttemptId=a.attemptId AND c.actionKey=a.actionKey "
                    + "JOIN reply_attempt_payload p ON p.attemptId=a.attemptId "
                    + "JOIN reply_drafts d ON d.draftId=p.draftId "
                    + "JOIN quota_reservations q ON q.attemptId=a.attemptId "
                    + "WHERE d.channelId=? AND d.connectionRevision<=? "
                    + "AND c.state='RESERVED' AND a.state='RESERVED' AND q.state='RESERVED'",
                    new Object[]{channel, throughRevision})) {
                while (rows.moveToNext()) undispatched.add(rows.getString(0));
            }
            replies.invalidateRetired(channel, throughRevision);
            for (String attempt : undispatched) {
                if (!quota.settle(attempt, QuotaProtocol.Outcome.DEFINITELY_NOT_DISPATCHED, true))
                    throw new FeatureSql.Conflict();
            }
            quota.recoverUnknown();
            if (originalDisconnect == null || originalDisconnect.toEpochMilli() < 0) return;
            long disconnectedAt = originalDisconnect.toEpochMilli();
            var actions = new ArrayList<String>();
            try (var rows = db.query("SELECT DISTINCT a.actionKey FROM reply_attempts a "
                    + "JOIN reply_claims c ON c.currentAttemptId=a.attemptId AND c.actionKey=a.actionKey "
                    + "JOIN reply_drafts d ON d.draftId=a.draftId "
                    + "WHERE d.channelId=? AND d.connectionRevision<=?",
                    new Object[]{channel, throughRevision})) {
                while (rows.moveToNext()) actions.add(rows.getString(0));
            }
            for (String action : actions) binding.remember(action, disconnectedAt);
            if (gate == null) replies.deleteRetired(channel, throughRevision);
            else gate.deleteRetired(channel, throughRevision);
            complete[0] = true;
        });
        return complete[0];
    }

    static SqlReplyStore.Protector protector(ReplyBinding binding) {
        return action -> {
            var keys = binding.protect(action.canonicalJson(), action.namespace(),
                    action.platform().name(), action.accountType().name(),
                    action.canonicalAccountId(), action.nativeCommentId());
            return new SqlReplyStore.ProtectedIdentity(keys.actionKey(), keys.targetKey());
        };
    }

    public static QuotaProtocol.Bucket bucket(QuotaProtocol.Owner owner, QuotaProtocol.Owner pinned,
                                              Instant trustedNow, boolean verified) {
        if (owner == null || pinned == null || !ReplyBinding.ZONE.equals(owner.zoneId())) return null;
        return QuotaProtocol.resolve(owner, pinned, trustedNow, verified).bucket();
    }

    public void recover(long deadGeneration) {
        binding.atomic(() -> {
            replies.interruptPending(deadGeneration);
            quota.recoverUnknown();
        });
    }

    /** Caller verifies the exact provider reply before passing a confirmed ID. */
    public void settleAuto(SqlReplyStore.Ticket dispatched, String confirmedReplyId) {
        settleDispatched(dispatched,confirmedReplyId);
    }

    public SqlReplyStore.Ticket settleDispatched(SqlReplyStore.Ticket dispatched, String confirmedReplyId) {
        SqlReplyStore.Ticket[] result = {null};
        binding.atomic(() -> {
            boolean success = confirmedReplyId != null && !confirmedReplyId.trim().isEmpty();
            var terminal = success ? replies.confirm(dispatched, confirmedReplyId)
                    : replies.transition(dispatched, ReplyDispatchFence.Event.LOST_RESULT);
            var outcome = success ? QuotaProtocol.Outcome.SUCCESS : QuotaProtocol.Outcome.UNCERTAIN;
            if (terminal == null || !quota.settle(dispatched.attemptId(), outcome, false))
                throw new FeatureSql.Conflict();
            result[0] = terminal;
        });
        return result[0];
    }

    /** REVOKE requires the original RESERVED state and CAS before handoff. */
    public void cancelBeforeDispatch(SqlReplyStore.Ticket reserved) {
        binding.atomic(() -> {
            if (replies.transition(reserved, ReplyDispatchFence.Event.REVOKE) == null
                    || !quota.settle(reserved.attemptId(),
                    QuotaProtocol.Outcome.DEFINITELY_NOT_DISPATCHED, true))
                throw new FeatureSql.Conflict();
        });
    }
}
