package com.socialpilot.app.data.local;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Transaction;
import com.socialpilot.app.domain.contract.social.PublishRequest;
import java.util.UUID;

@Dao
public abstract class PublishJobDao {
    public enum Decision { CREATED, EXISTING, REQUEST_CONFLICT, APPROVAL_REQUIRED, CONNECTION_CHANGED }

    public static final class Admission {
        public final Decision decision;
        public final String jobId;

        private Admission(Decision decision, String jobId) {
            this.decision = decision;
            this.jobId = jobId;
        }
    }

    @Query("SELECT * FROM publish_request_keys WHERE requestId = :requestId")
    protected abstract PublishRequestKeyEntity requestKey(String requestId);

    @Query("SELECT * FROM publish_jobs WHERE jobId = :jobId")
    public abstract PublishJobEntity job(String jobId);

    @Query("SELECT * FROM publish_jobs WHERE channelId = :channelId AND briefId = :briefId "
            + "AND approvedVersionId = :versionId")
    protected abstract PublishJobEntity existing(String channelId, String briefId, String versionId);

    @Query("SELECT v.briefId FROM content_versions v JOIN brief_targets t "
            + "ON t.briefId = v.briefId AND t.channelId = v.channelId "
            + "WHERE v.versionId = :versionId AND v.channelId = :channelId "
            + "AND t.currentVersionId = v.versionId AND t.approvedVersionId = v.versionId")
    protected abstract String approvedBrief(String channelId, String versionId);

    @Query("SELECT EXISTS(SELECT 1 FROM channels WHERE channelId = :channelId "
            + "AND connectionRevision = :revision AND status = 'CONNECTED' AND credentialRef IS NOT NULL "
            + "AND (effectiveExpiresAtMillis IS NULL OR effectiveExpiresAtMillis > :now) "
            + "AND ((platform = 'FACEBOOK' AND accountType = 'PAGE') "
            + "OR (platform = 'INSTAGRAM' AND accountType = 'PROFESSIONAL')))")
    protected abstract boolean currentConnection(String channelId, long revision, long now);

    @Insert protected abstract void insertJob(PublishJobEntity job);
    @Insert protected abstract void insertRequestKey(PublishRequestKeyEntity key);

    @Query("UPDATE publish_jobs SET state = 'DISPATCHING' WHERE jobId = :jobId AND state = 'QUEUED'")
    protected abstract int markDispatching(String jobId);

    /** Only the winning worker may send. Call just before the first request that can create a post. */
    @Transaction
    public boolean claimForDispatch(String jobId, long now) {
        PublishJobEntity job = job(jobId);
        return job != null && job.briefId.equals(approvedBrief(job.channelId, job.approvedVersionId))
                && currentConnection(job.channelId, job.connectionRevision, now)
                && markDispatching(jobId) == 1;
    }

    /** Persists the identity before WorkManager is scheduled. Safe to call again after a restart. */
    @Transaction
    public Admission admit(PublishRequest request, long now) {
        PublishRequestKeyEntity key = requestKey(request.requestId);
        if (key != null) {
            PublishJobEntity job = job(key.jobId);
            boolean sameRequest = job.channelId.equals(request.channelId)
                    && job.approvedVersionId.equals(request.approvedVersionId)
                    && key.connectionRevision == request.connectionRevision;
            return sameRequest ? new Admission(Decision.EXISTING, job.jobId)
                    : new Admission(Decision.REQUEST_CONFLICT, null);
        }
        String briefId = approvedBrief(request.channelId, request.approvedVersionId);
        if (briefId == null) return new Admission(Decision.APPROVAL_REQUIRED, null);
        if (!currentConnection(request.channelId, request.connectionRevision, now)) {
            return new Admission(Decision.CONNECTION_CHANGED, null);
        }
        PublishJobEntity existing = existing(request.channelId, briefId, request.approvedVersionId);
        if (existing != null) {
            insertRequestKey(new PublishRequestKeyEntity(request.requestId, existing.jobId,
                    request.connectionRevision));
            return new Admission(Decision.EXISTING, existing.jobId);
        }
        String jobId = UUID.randomUUID().toString();
        insertJob(new PublishJobEntity(jobId, request.channelId, briefId, request.approvedVersionId,
                request.connectionRevision, now, "QUEUED"));
        insertRequestKey(new PublishRequestKeyEntity(request.requestId, jobId, request.connectionRevision));
        return new Admission(Decision.CREATED, jobId);
    }
}
