package com.socialpilot.app.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Transaction;
import com.socialpilot.app.data.local.publishedpost.PublishedPostInput;
import com.socialpilot.app.data.local.publishedpost.PublishedPostRepository;
import com.socialpilot.app.domain.contract.social.PublishRequest;
import com.socialpilot.app.domain.contract.social.PublishResult;
import com.socialpilot.app.domain.contract.social.SocialError;
import java.util.UUID;
import java.util.List;

@Dao
public abstract class PublishJobDao {
    public enum Decision { CREATED, EXISTING, REQUEST_CONFLICT, APPROVAL_REQUIRED, CONNECTION_CHANGED, RETRY_UNAVAILABLE }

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

    @Query("SELECT * FROM publish_request_keys WHERE jobId = :jobId")
    protected abstract List<PublishRequestKeyEntity> requestKeysForJob(String jobId);

    @Query("DELETE FROM publish_jobs WHERE jobId = :jobId")
    protected abstract void deleteJob(String jobId);

    @Query("SELECT * FROM publish_jobs WHERE jobId = :jobId")
    public abstract PublishJobEntity job(String jobId);

    /** Only remove jobs that never obtained a dispatch claim. Request keys cascade with the job. */
    @Query("DELETE FROM publish_jobs WHERE channelId = :channelId AND connectionRevision <= :revision "
            + "AND state IN ('QUEUED', 'REJECTED') AND dispatchId IS NULL AND containerId IS NULL "
            + "AND postId IS NULL AND permalink IS NULL AND localPostId IS NULL")
    public abstract void deleteUnsentJobs(String channelId, long revision);

    @Query("SELECT j.* FROM publish_jobs j JOIN channels c ON c.channelId = j.channelId "
            + "AND c.connectionRevision = j.connectionRevision WHERE j.briefId = :briefId "
            + "AND j.channelId = :channelId AND c.status != 'DISCONNECTED'")
    public abstract LiveData<List<PublishJobEntity>> observeJobs(String briefId, String channelId);

    /** Read-only journal for the stable brief/account identity across reconnects. */
    @Query("SELECT * FROM publish_jobs WHERE briefId = :briefId AND channelId = :channelId "
            + "ORDER BY createdAt DESC, jobId DESC")
    public abstract LiveData<List<PublishJobEntity>> observeHistory(String briefId, String channelId);

    @Query("SELECT jobId FROM publish_jobs WHERE state IN ('QUEUED', 'DISPATCHING', 'PUBLISHED_URL_PENDING')")
    public abstract List<String> unfinishedJobIds();

    @Query("UPDATE publish_jobs SET state = 'REJECTED', errorCode = :reason "
            + "WHERE jobId = :jobId AND state = 'QUEUED'")
    public abstract void rejectBeforeSend(String jobId, String reason);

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

    @Query("UPDATE publish_jobs SET state = 'DISPATCHING', dispatchId = :dispatchId, containerId = :containerId, "
            + "preparedInstagramContainerId = NULL, instagramStepAttempts = 0, instagramRetryAtMillis = 0 "
            + "WHERE jobId = :jobId AND state = 'QUEUED'")
    protected abstract int markDispatching(String jobId, String dispatchId, String containerId);

    @Query("UPDATE publish_jobs SET preparedInstagramContainerId = :containerId, "
            + "instagramStepAttempts = 0, instagramRetryAtMillis = 0 "
            + "WHERE jobId = :jobId AND state = 'QUEUED' AND preparedInstagramContainerId IS NULL")
    protected abstract int savePreparedInstagramContainer(String jobId, String containerId);

    /** Records a container before publish. A prepared container alone is never a dispatch claim. */
    @Transaction
    public boolean prepareInstagramDispatch(String jobId, String containerId, long now) {
        if (containerId == null || !containerId.matches("[0-9]{5,30}")) return false;
        PublishJobEntity job = job(jobId);
        if (job == null || !"QUEUED".equals(job.state)
                || !job.briefId.equals(approvedBrief(job.channelId, job.approvedVersionId))
                || !currentConnection(job.channelId, job.connectionRevision, now)
                || !"INSTAGRAM".equals(activeRevisionPlatform(job.channelId, job.connectionRevision))) return false;
        return containerId.equals(job.preparedInstagramContainerId)
                || savePreparedInstagramContainer(jobId, containerId) == 1;
    }

    @Query("SELECT platform FROM channels WHERE channelId = :channelId AND connectionRevision = :revision "
            + "AND status != 'DISCONNECTED'")
    protected abstract String activeRevisionPlatform(String channelId, long revision);

    @Query("UPDATE publish_jobs SET state = :state, postId = :postId, permalink = :permalink, "
            + "errorCode = :errorCode, nextAction = :nextAction WHERE jobId = :jobId")
    protected abstract void writeOutcome(String jobId, String state, String postId, String permalink,
            String errorCode, String nextAction);

    @Query("UPDATE publish_jobs SET state = 'SUCCESS', permalink = :permalink, localPostId = :localPostId, "
            + "errorCode = NULL, nextAction = NULL WHERE jobId = :jobId")
    protected abstract void writeSuccess(String jobId, String permalink, String localPostId);

    /** Only the winning worker may send. Call just before the first request that can create a post. */
    @Transaction
    public PublishRequest claimForDispatch(String jobId, String containerId, long now) {
        PublishJobEntity job = job(jobId);
        if (job == null || !"QUEUED".equals(job.state)
                || !job.briefId.equals(approvedBrief(job.channelId, job.approvedVersionId))
                || !currentConnection(job.channelId, job.connectionRevision, now)) return null;
        String platform = activeRevisionPlatform(job.channelId, job.connectionRevision);
        if ("INSTAGRAM".equals(platform)) {
            if (containerId == null || !containerId.equals(job.preparedInstagramContainerId)) return null;
        } else if (!"FACEBOOK".equals(platform) || containerId != null) {
            return null;
        }
        String dispatchId = UUID.randomUUID().toString();
        return markDispatching(jobId, dispatchId, containerId) == 1
                ? new PublishRequest(dispatchId, job.channelId, job.connectionRevision, job.approvedVersionId)
                : null;
    }

    /** Call after confirming the worker that held this dispatch has stopped. Only read-only recovery follows. */
    @Transaction
    public boolean markInterrupted(String jobId, String dispatchId) {
        PublishJobEntity job = job(jobId);
        if (job == null || !"DISPATCHING".equals(job.state) || !dispatchId.equals(job.dispatchId)) return false;
        return recordResult(jobId, PublishResult.unknown(
                new PublishRequest(dispatchId, job.channelId, job.connectionRevision, job.approvedVersionId)));
    }

    /** Accepts results only for the current stored dispatch and preserves known provider post IDs. */
    @Transaction
    public boolean recordResult(String jobId, PublishResult result) {
        PublishJobEntity job = job(jobId);
        if (!matchesDispatch(job, result)
                || !allowsResult(job, result)) return false;

        SocialError error = result.error;
        writeOutcome(jobId, result.outcome.name(), result.postId, result.postUrl,
                error == null ? null : error.code.name(), error == null ? null : error.nextAction.name());
        return true;
    }

    private static boolean allowsResult(PublishJobEntity job, PublishResult result) {
        switch (result.outcome) {
            case UNKNOWN:
            case REJECTED:
                return "DISPATCHING".equals(job.state);
            case PUBLISHED_URL_PENDING:
                return "DISPATCHING".equals(job.state) || "UNKNOWN".equals(job.state);
            case SUCCESS:
                return false; // Completion must also persist the shared post.
            default:
                return false;
        }
    }

    /**
     * The post repository must use the same Room database as this DAO. Ownership is verified by
     * the provider adapter off the transaction before calling this method.
     */
    @Transaction
    public String complete(String jobId, PublishResult result, PublishedPostInput verifiedPost,
            PublishedPostRepository posts) {
        PublishJobEntity job = job(jobId);
        if (result.outcome != PublishResult.Outcome.SUCCESS || !matchesDispatch(job, result)
                || !"PUBLISHED_URL_PENDING".equals(job.state) || !result.postId.equals(job.postId)
                || !job.channelId.equals(verifiedPost.scope.channelId)
                || job.connectionRevision != verifiedPost.scope.connectionRevision
                || !result.postId.equals(verifiedPost.externalPostId)
                || verifiedPost.permalink != null && !result.postUrl.equals(verifiedPost.permalink)) return null;

        PublishedPostRepository.WriteResult saved = posts.upsert(verifiedPost);
        if (saved.status != PublishedPostRepository.Status.COMMITTED) return null;
        String localPostId = saved.entries.get(0).post.id;
        writeSuccess(jobId, result.postUrl, localPostId);
        return localPostId;
    }

    private boolean matchesDispatch(PublishJobEntity job, PublishResult result) {
        return job != null && result.requestId.equals(job.dispatchId)
                && job.channelId.equals(result.channelId) && job.connectionRevision == result.connectionRevision
                && activeRevisionPlatform(job.channelId, job.connectionRevision) != null;
    }

    /** Persists the identity before WorkManager is scheduled. Safe to call again after a restart. */
    @Transaction
    public Admission admit(PublishRequest request, long now) {
        return admit(request, now, null);
    }

    @Transaction
    public Admission retryBeforeDispatch(PublishRequest request, long now, String rejectedJobId) {
        if (rejectedJobId == null) return new Admission(Decision.RETRY_UNAVAILABLE, null);
        return admit(request, now, rejectedJobId);
    }

    private Admission admit(PublishRequest request, long now, String rejectedJobId) {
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
        if (rejectedJobId != null) {
            if (existing == null || !rejectedJobId.equals(existing.jobId)
                    || existing.connectionRevision != request.connectionRevision
                    || !existing.canRetryBeforeDispatch()) {
                return new Admission(Decision.RETRY_UNAVAILABLE, null);
            }
            return replaceUnsentJob(existing, request, briefId, now);
        }
        if (existing != null) {
            if (existing.connectionRevision < request.connectionRevision && existing.wasRejectedBeforeDispatch()) {
                return replaceUnsentJob(existing, request, briefId, now);
            }
            insertRequestKey(new PublishRequestKeyEntity(request.requestId, existing.jobId,
                    request.connectionRevision));
            return new Admission(Decision.EXISTING, existing.jobId);
        }
        return createJob(request, briefId, now);
    }

    private Admission replaceUnsentJob(PublishJobEntity existing, PublishRequest request, String briefId, long now) {
        // Use a fresh job ID so old work cannot claim the new job or suppress its schedule via KEEP.
        List<PublishRequestKeyEntity> previousKeys = requestKeysForJob(existing.jobId);
        deleteJob(existing.jobId);
        Admission replacement = createJob(request, briefId, now);
        for (PublishRequestKeyEntity key : previousKeys) {
            insertRequestKey(new PublishRequestKeyEntity(key.requestId, replacement.jobId, key.connectionRevision));
        }
        return replacement;
    }

    private Admission createJob(PublishRequest request, String briefId, long now) {
        String jobId = UUID.randomUUID().toString();
        insertJob(new PublishJobEntity(jobId, request.channelId, briefId, request.approvedVersionId,
                request.connectionRevision, now, "QUEUED", null, null, null, null, null, null, null));
        insertRequestKey(new PublishRequestKeyEntity(request.requestId, jobId, request.connectionRevision));
        return new Admission(Decision.CREATED, jobId);
    }
}
