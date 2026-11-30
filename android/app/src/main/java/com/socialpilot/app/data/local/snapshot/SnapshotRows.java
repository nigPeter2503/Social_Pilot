package com.socialpilot.app.data.local.snapshot;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;
import com.socialpilot.app.data.local.ChannelEntity;

/** Candidate tables. Register these in the shared database only in an assigned schema slot. */
public final class SnapshotRows {
    private SnapshotRows() {}

    @Entity(tableName = "metric_definitions")
    public static class Definition {
        @PrimaryKey @NonNull public String definitionId = "";
        @NonNull public String payload = "";
    }

    @Entity(tableName = "snapshots", foreignKeys = @ForeignKey(entity = ChannelEntity.class,
            parentColumns = "channelId", childColumns = "channelId", onDelete = ForeignKey.CASCADE),
            indices = {@Index(value = {"source", "channelId", "subjectType", "subjectId", "collectionId"}, unique = true),
                    @Index(value = {"channelId", "connectionRevision", "source"})})
    public static class Header {
        @PrimaryKey @NonNull public String snapshotId = "";
        @NonNull public String channelId = "";
        public long connectionRevision;
        @NonNull public String source = "";
        @NonNull public String subjectType = "";
        @NonNull public String subjectId = "";
        @NonNull public String collectionId = "";
        @NonNull public String payload = "";
    }

    @Entity(tableName = "metric_samples", primaryKeys = {"snapshotId", "definitionId", "periodKey"},
            foreignKeys = {@ForeignKey(entity = Header.class, parentColumns = "snapshotId",
                    childColumns = "snapshotId", onDelete = ForeignKey.CASCADE),
                    @ForeignKey(entity = Definition.class, parentColumns = "definitionId", childColumns = "definitionId")},
            indices = {@Index("definitionId"), @Index(value = {"snapshotId", "observedAt"})})
    public static class Sample {
        @NonNull public String snapshotId = "";
        @NonNull public String definitionId = "";
        // "NONE" or a JSON tuple of two non-null bounds: SQLite NULL cannot bypass uniqueness.
        @NonNull public String periodKey = "";
        public long observedAt;
        @NonNull public String payload = "";
    }

    @Entity(tableName = "metric_collection_attempts",
            primaryKeys = {"source", "channelId", "subjectType", "subjectId", "collectionId", "attemptId"},
            foreignKeys = @ForeignKey(entity = ChannelEntity.class, parentColumns = "channelId",
                    childColumns = "channelId", onDelete = ForeignKey.CASCADE),
            indices = @Index(value = {"channelId", "connectionRevision", "source", "completedAt"}))
    public static class Attempt {
        @NonNull public String source = "";
        @NonNull public String channelId = "";
        public long connectionRevision;
        @NonNull public String subjectType = "";
        @NonNull public String subjectId = "";
        @NonNull public String collectionId = "";
        @NonNull public String attemptId = "";
        public long completedAt;
        @NonNull public String payload = "";
    }
}
