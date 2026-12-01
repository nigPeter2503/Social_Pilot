package com.socialpilot.app.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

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

    public PublishJobEntity(@NonNull String jobId, @NonNull String channelId, @NonNull String briefId,
            @NonNull String approvedVersionId, long connectionRevision, long createdAt,
            @NonNull String state) {
        this.jobId = jobId;
        this.channelId = channelId;
        this.briefId = briefId;
        this.approvedVersionId = approvedVersionId;
        this.connectionRevision = connectionRevision;
        this.createdAt = createdAt;
        this.state = state;
    }
}
