package com.socialpilot.app.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "publish_request_keys", indices = @Index("jobId"),
        foreignKeys = @ForeignKey(entity = PublishJobEntity.class, parentColumns = "jobId",
                childColumns = "jobId", onDelete = ForeignKey.CASCADE))
public final class PublishRequestKeyEntity {
    @PrimaryKey @NonNull public final String requestId;
    @NonNull public final String jobId;
    public final long connectionRevision;

    public PublishRequestKeyEntity(@NonNull String requestId, @NonNull String jobId, long connectionRevision) {
        this.requestId = requestId;
        this.jobId = jobId;
        this.connectionRevision = connectionRevision;
    }
}
