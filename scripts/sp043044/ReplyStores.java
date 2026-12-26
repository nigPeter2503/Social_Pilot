package com.socialpilot.app.data.local.reply;

import androidx.sqlite.db.SupportSQLiteDatabase;
import com.socialpilot.app.data.local.feature.FeatureSql;
import com.socialpilot.app.domain.autoreply.QuotaProtocol;
import com.socialpilot.app.domain.commentai.ReplyDispatchFence;
import java.time.Instant;
import javax.crypto.SecretKey;

/** Integration candidate for the pinned SP-043 and SP-044 stores. */
public final class ReplyStores {
    public final ReplyBinding binding;
    public final SqlReplyStore replies;
    public final SqlQuotaStore quota;

    public ReplyStores(SupportSQLiteDatabase db, SecretKey key,
                       SqlReplyStore.Authority authority, SqlQuotaStore.Authority quotas) {
        binding = new ReplyBinding(db, key);
        replies = new SqlReplyStore(db, authority, protector(binding));
        quota = new SqlQuotaStore(db, quotas);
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
        binding.atomic(() -> {
            boolean success = confirmedReplyId != null && !confirmedReplyId.trim().isEmpty();
            var terminal = success ? replies.confirm(dispatched, confirmedReplyId)
                    : replies.transition(dispatched, ReplyDispatchFence.Event.LOST_RESULT);
            var outcome = success ? QuotaProtocol.Outcome.SUCCESS : QuotaProtocol.Outcome.UNCERTAIN;
            if (terminal == null || !quota.settle(dispatched.attemptId(), outcome, false))
                throw new FeatureSql.Conflict();
        });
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
