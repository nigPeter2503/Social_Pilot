package com.socialpilot.app.data.ai.pipeline;

import androidx.annotation.NonNull;
import androidx.room.Dao;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.ForeignKey;
import androidx.room.Ignore;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.PrimaryKey;
import androidx.room.Query;
import java.util.List;

/** AI-owned tables, registered in AppDatabase from version 10. */
@Dao
public interface AgentDao {
    interface Schema {
        AgentDao agentDao();

        /** Read inside the checkpoint transaction. Still rejects old callbacks after a marker expires. */
        boolean ownsAgentRevision(String channelId, long revision);
    }

    @Entity(tableName = "agent_sessions", indices = @Index({"briefId", "updatedAt"}))
    final class Session {
        @PrimaryKey @NonNull public String sessionId = "";
        /** A deleted session keeps only the identifier to reject delayed callbacks. */
        public String briefId;
        public String payload;
        public String parents;
        public String topic;
        public String owner;
        public long updatedAt;
        public long briefRevision;
    }

    @Entity(tableName = "agent_retired")
    final class Retirement {
        @PrimaryKey @NonNull public String channelId = "";
        public long throughRevision;
        /** First disconnect in trusted UTC. Null keeps the marker pending: it is never aged out by guess. */
        public Long firstDisconnectUtcMs;
    }

    /** Metadata only. Displayable text lives in the private checkpoint. Usage lives in the ledger. */
    @Entity(tableName = "agent_steps", primaryKeys = {"sessionId", "channelId", "stepId", "attempt"},
            indices = {@Index({"channelId", "connectionRevision"}), @Index(value = "requestId", unique = true)})
    final class Step {
        @NonNull public String sessionId = "";
        @NonNull public String channelId = "";
        public long connectionRevision;
        @NonNull public String stepId = "";
        public int attempt;
        public String requestId;
        @NonNull public String status = "";
        public String reason;
        public long startedAt;
        public long finishedAt;
        @Ignore public Content content;
    }

    /** Private, bounded display data. Removed automatically with the owning attempt. */
    @Entity(tableName = "agent_step_content",
            primaryKeys = {"sessionId", "channelId", "stepId", "attempt"},
            foreignKeys = @ForeignKey(entity = Step.class,
                    parentColumns = {"sessionId", "channelId", "stepId", "attempt"},
                    childColumns = {"sessionId", "channelId", "stepId", "attempt"},
                    onDelete = ForeignKey.CASCADE))
    final class Content {
        @NonNull public String sessionId = "";
        @NonNull public String channelId = "";
        @NonNull public String stepId = "";
        public int attempt;
        public String input;
        public String output;
    }

    @Query("SELECT * FROM agent_sessions WHERE sessionId=:id") Session session(String id);
    @Query("SELECT * FROM agent_sessions WHERE payload IS NOT NULL ORDER BY updatedAt DESC, rowid DESC")
    List<Session> active();
    @Query("SELECT payload FROM agent_sessions WHERE payload IS NOT NULL") List<String> payloads();
    @Query("SELECT sessionId FROM agent_sessions WHERE briefId=:brief AND payload IS NOT NULL "
            + "ORDER BY updatedAt DESC, rowid DESC")
    List<String> ids(String brief);
    @Query("SELECT throughRevision FROM agent_retired WHERE channelId=:channel") Long through(String channel);
    @Query("SELECT * FROM agent_retired WHERE channelId=:channel") Retirement retired(String channel);
    @Query("SELECT EXISTS(SELECT 1 FROM agent_retired WHERE firstDisconnectUtcMs IS NOT NULL)") boolean hasTimedRetirement();
    @Query("DELETE FROM agent_retired WHERE firstDisconnectUtcMs IS NOT NULL AND firstDisconnectUtcMs<=:cutoff")
    int pruneRetired(long cutoff);
    @Query("SELECT * FROM agent_steps WHERE sessionId=:id ORDER BY startedAt, channelId, attempt")
    List<Step> steps(String id);
    @Insert(onConflict = OnConflictStrategy.REPLACE) void putContent(Content row);
    @Query("SELECT * FROM agent_step_content WHERE sessionId=:id AND channelId=:channel "
            + "AND stepId=:step AND attempt=:attempt")
    Content content(String id, String channel, String step, int attempt);
    @Query("DELETE FROM agent_steps WHERE sessionId=:id") void clear(String id);
    @Query("DELETE FROM agent_steps WHERE channelId=:channel AND connectionRevision<=:revision")
    void clearThrough(String channel, long revision);
    @Insert(onConflict = OnConflictStrategy.REPLACE) void put(Session row);
    @Insert(onConflict = OnConflictStrategy.REPLACE) void retire(Retirement row);
    @Insert(onConflict = OnConflictStrategy.IGNORE) long record(Step step);
    @Query("UPDATE agent_steps SET requestId=COALESCE(requestId,:request),status=:status,reason=:reason,"
            + "finishedAt=:finished WHERE sessionId=:session AND channelId=:channel AND stepId=:step "
            + "AND attempt=:attempt AND status='RUNNING' AND (requestId IS NULL OR requestId=:request)")
    int advance(String session, String channel, String step, int attempt, String request,
                 String status, String reason, long finished);
}
