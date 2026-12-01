package com.socialpilot.app.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;
import com.socialpilot.app.domain.contract.social.SocialError;

/** Stores job identity without retaining credentials, caption or a signed image URL. */
@Entity(tableName = "publish_jobs", indices = @Index(
        value = {"channelId", "briefId", "approvedVersionId"}, unique = true))
public final class PublishJobEntity {
    @PrimaryKey @NonNull public final String jobId;
    @NonNull public final String channelId;
    @NonNull public final String briefId;
    @NonNull public final String approvedVersionId;
    public final long connectionRevision;
    public final long createdAt;
    @NonNull public final String state;
    public final String dispatchId;
    public final String containerId;
    public final String postId;
    public final String permalink;
    public final String errorCode;
    public final String nextAction;
    public final String localPostId;

    public boolean wasRejectedBeforeDispatch() {
        return "REJECTED".equals(state) && dispatchId == null && containerId == null
                && postId == null && permalink == null && localPostId == null;
    }

    public boolean canRetryBeforeDispatch() {
        return wasRejectedBeforeDispatch() && (SocialError.Code.NETWORK_ERROR.name().equals(errorCode)
                || SocialError.Code.AUTH_REQUIRED.name().equals(errorCode)
                || SocialError.Code.PERMISSION_REQUIRED.name().equals(errorCode));
    }

    public PublishJobEntity(@NonNull String jobId, @NonNull String channelId, @NonNull String briefId,
            @NonNull String approvedVersionId, long connectionRevision, long createdAt,
            @NonNull String state, String dispatchId, String containerId, String postId,
            String permalink, String errorCode, String nextAction, String localPostId) {
        this.jobId = jobId;
        this.channelId = channelId;
        this.briefId = briefId;
        this.approvedVersionId = approvedVersionId;
        this.connectionRevision = connectionRevision;
        this.createdAt = createdAt;
        this.state = state;
        this.dispatchId = dispatchId;
        this.containerId = containerId;
        this.postId = postId;
        this.permalink = permalink;
        this.errorCode = errorCode;
        this.nextAction = nextAction;
        this.localPostId = localPostId;
    }
}
