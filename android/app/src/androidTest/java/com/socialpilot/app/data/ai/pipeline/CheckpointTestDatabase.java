package com.socialpilot.app.data.ai.pipeline;

import androidx.annotation.NonNull;
import androidx.room.Dao;
import androidx.room.Database;
import androidx.room.Entity;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.PrimaryKey;
import androidx.room.Query;
import androidx.room.RoomDatabase;
import java.util.List;

/** A private file for instrumentation fixtures only. */
@Database(entities = {CheckpointTestDatabase.SessionRow.class, CheckpointTestDatabase.RetiredRow.class},
        version = 1, exportSchema = false)
public abstract class CheckpointTestDatabase extends RoomDatabase {
    public abstract CheckpointDao checkpoints();

    @Entity(tableName = "checkpoint_session")
    public static final class SessionRow {
        @PrimaryKey @NonNull public final String sessionId;
        /** Null is a deletion marker. */
        public final String payload;

        public SessionRow(@NonNull String sessionId, String payload) {
            this.sessionId = sessionId;
            this.payload = payload;
        }
    }

    @Entity(tableName = "checkpoint_retired_channel")
    public static final class RetiredRow {
        @PrimaryKey @NonNull public final String channelId;
        public final long revision;

        public RetiredRow(@NonNull String channelId, long revision) {
            this.channelId = channelId;
            this.revision = revision;
        }
    }

    @Dao
    public interface CheckpointDao {
        @Query("SELECT * FROM checkpoint_session WHERE sessionId = :sessionId")
        SessionRow session(String sessionId);

        @Query("SELECT * FROM checkpoint_session WHERE payload IS NOT NULL ORDER BY sessionId")
        List<SessionRow> active();

        @Insert(onConflict = OnConflictStrategy.REPLACE)
        void put(SessionRow row);

        @Query("SELECT revision FROM checkpoint_retired_channel WHERE channelId = :channelId")
        Long retired(String channelId);

        @Insert(onConflict = OnConflictStrategy.REPLACE)
        void putRetirement(RetiredRow row);
    }
}
