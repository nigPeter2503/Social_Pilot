package com.socialpilot.app.data.local.reply;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;
import androidx.room.ForeignKey;
import androidx.room.Index;

/** Room's structural model for the shared SQL stores. No second reply repository. */
public final class ReplyTables {
    /** One app-wide raw clock observation. Empty is not proof of first installation. */
    @Entity(tableName="trusted_utc")
    public static class TrustedUtc {
        @PrimaryKey public int id;
        public long utcMs;
        public long elapsedRealtimeMs;
        public long rttMs;
        public Integer bootCount;
    }
    private ReplyTables() {}

    @Entity(tableName="reply_drafts", primaryKeys="draftId")
    public static class Draft {
        @NonNull public String draftId="";
        @NonNull public String channelId="";
        public long connectionRevision;
        @NonNull public String contextJson="";
        public long contentRevision;
        public long generation;
        @NonNull public String text="";
    }

    @Entity(tableName="reply_approvals", primaryKeys={"draftId","approvedVersion"},
            foreignKeys=@ForeignKey(entity=Draft.class,parentColumns="draftId",childColumns="draftId",onDelete=ForeignKey.CASCADE))
    public static class Approval {
        @NonNull public String draftId="";
        public long approvedVersion;
        public long generation;
        @NonNull public String exactText="";
        @NonNull public String approvedHash="";
        @NonNull public String contextJson="";
    }

    @Entity(tableName="reply_attempts", primaryKeys="attemptId", indices={
            @Index(value={"draftId","approvedVersion"},unique=true),
            @Index(value={"actionKey","attemptId"},unique=true)})
    public static class Attempt {
        @NonNull public String attemptId="";
        @NonNull public String actionKey="";
        @NonNull public String targetKey="";
        @NonNull public String draftId="";
        public long approvedVersion;
        public long generation;
        public long connectionRevision;
        public String approvedHash;
        @NonNull public String state="";
    }

    @Entity(tableName="reply_attempt_payload",primaryKeys="attemptId",foreignKeys={
            @ForeignKey(entity=Attempt.class,parentColumns="attemptId",childColumns="attemptId"),
            @ForeignKey(entity=Approval.class,parentColumns={"draftId","approvedVersion"},
                    childColumns={"draftId","approvedVersion"},onDelete=ForeignKey.CASCADE)},
            indices=@Index({"draftId","approvedVersion"}))
    public static class Payload {
        @NonNull public String attemptId="";
        @NonNull public String draftId="";
        public long approvedVersion;
    }

    @Entity(tableName="reply_claims",primaryKeys="actionKey",indices={
            @Index(value="targetKey",unique=true),@Index({"actionKey","currentAttemptId"})},
            foreignKeys=@ForeignKey(entity=Attempt.class,parentColumns={"actionKey","attemptId"},
                    childColumns={"actionKey","currentAttemptId"}))
    public static class Claim {
        @NonNull public String actionKey="";
        @NonNull public String targetKey="";
        @NonNull public String currentAttemptId="";
        public long casVersion;
        @NonNull public String state="";
    }

    @Entity(tableName="reply_receipts",primaryKeys="attemptId",indices=@Index("draftId"),
            foreignKeys=@ForeignKey(entity=Draft.class,parentColumns="draftId",childColumns="draftId",onDelete=ForeignKey.CASCADE))
    public static class Receipt {
        @NonNull public String attemptId="";
        @NonNull public String draftId="";
        @NonNull public String replyId="";
        @NonNull public String verification="";
    }

    @Entity(tableName="quota_buckets",primaryKeys={"namespace","platform","accountType","accountId","localDate","zoneId"})
    public static class Bucket {
        @NonNull public String namespace="";
        @NonNull public String platform="";
        @NonNull public String accountType="";
        @NonNull public String accountId="";
        @NonNull public String localDate="";
        @NonNull public String zoneId="";
        @ColumnInfo(defaultValue="0") public long used;
        @ColumnInfo(defaultValue="0") public long reserved;
    }

    @Entity(tableName="quota_reservations",primaryKeys="attemptId",foreignKeys={
            @ForeignKey(entity=Attempt.class,parentColumns="attemptId",childColumns="attemptId"),
            @ForeignKey(entity=Bucket.class,parentColumns={"namespace","platform","accountType","accountId","localDate","zoneId"},
                    childColumns={"namespace","platform","accountType","accountId","localDate","zoneId"})},
            indices=@Index({"namespace","platform","accountType","accountId","localDate","zoneId"}))
    public static class Reservation {
        @NonNull public String attemptId="";
        @NonNull public String namespace="";
        @NonNull public String platform="";
        @NonNull public String accountType="";
        @NonNull public String accountId="";
        @NonNull public String localDate="";
        @NonNull public String zoneId="";
        @NonNull public String state="";
    }

    @Entity(tableName="auto_reply_configs",primaryKeys={"channelId","connectionRevision"})
    public static class Config {
        @NonNull public String channelId="";
        public long connectionRevision;
        @NonNull public String scope="";
        public long version;
        @NonNull public String payload="";
    }

    @Entity(tableName="auto_reply_attempts",primaryKeys="attemptId",
            foreignKeys=@ForeignKey(entity=Attempt.class,parentColumns="attemptId",childColumns="attemptId"))
    public static class AutoAttempt {
        @NonNull public String attemptId="";
        @NonNull public String channelId="";
        public long connectionRevision;
        public long configVersion;
        @NonNull public String decisionJson="";
    }

    @Entity(tableName="retired_reply_markers",primaryKeys="actionKey")
    public static class Marker {
        @NonNull public String actionKey="";
        @NonNull public String state="";
        public long disconnectedAtMs;
    }

    @Entity(tableName="reply_cleanup_pending",primaryKeys={"channelId","throughRevision"})
    public static class Cleanup {
        @NonNull public String channelId="";
        public long throughRevision;
        public Long firstDisconnectUtcMs;
        @NonNull public String phase="";
    }

    /** Non-content linkage survives draft deletion; captured in the invalidation transaction. */
    @Entity(tableName="reply_cleanup_attempts",primaryKeys={"channelId","throughRevision","attemptId"},
            foreignKeys=@ForeignKey(entity=Cleanup.class,parentColumns={"channelId","throughRevision"},
                    childColumns={"channelId","throughRevision"},onDelete=ForeignKey.CASCADE))
    public static class CleanupAttempt {
        @NonNull public String channelId="";
        public long throughRevision;
        @NonNull public String attemptId="";
        @NonNull public String actionKey="";
    }
}
