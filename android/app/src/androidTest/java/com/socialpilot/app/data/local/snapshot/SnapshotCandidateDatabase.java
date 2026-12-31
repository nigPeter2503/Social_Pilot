package com.socialpilot.app.data.local.snapshot;

import androidx.room.Database;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.socialpilot.app.data.local.*;
import com.socialpilot.app.data.local.commentsync.CommentTables;

/** Historical snapshot fixture with its own version sequence, separate from AppDatabase. */
@Database(entities = {DraftEntity.class, ChannelEntity.class, ChannelSecretCleanup.class,
        BriefEntity.class, BriefSourceEntity.class, BriefTargetEntity.class,
        ContentVersionEntity.class, VersionApprovalEntity.class,
        CommentTables.Post.class, CommentTables.Comment.class, CommentTables.QueryState.class,
        CommentTables.Membership.class, PublishJobEntity.class, PublishRequestKeyEntity.class,
        SnapshotRows.Definition.class,
        SnapshotRows.Header.class, SnapshotRows.Sample.class, SnapshotRows.Attempt.class},
        version = 8, exportSchema = true)
public abstract class SnapshotCandidateDatabase extends AppDatabase implements RoomSnapshotDao.Schema {
    public static final Migration PROPOSED_6_7 = new Migration(6, 7) {
        @Override public void migrate(SupportSQLiteDatabase db) { SnapshotSchema.createTables(db); }
    };
    public static final Migration FIXTURE_7_8 = new Migration(7, 8) {
        @Override public void migrate(SupportSQLiteDatabase db) { AppDatabase.MIGRATION_8_9.migrate(db); }
    };
    @Override public ChannelDao snapshotChannels() { return channels(); }
    @Override public abstract SnapshotRoomQueries snapshotQueries();

    @Override public final com.socialpilot.app.data.local.analytics.ProjectionQueries analyticsProjections() { throw new UnsupportedOperationException("Historical fixture excludes this port"); }

    @Override public final com.socialpilot.app.data.local.analytics.ProjectionExecutionQueries analyticsExecutions() { throw new UnsupportedOperationException("Historical fixture excludes this port"); }

    @Override public final com.socialpilot.app.data.ai.pipeline.AgentDao agentDao() { throw new UnsupportedOperationException("Historical fixture excludes this port"); }

    @Override public final com.socialpilot.app.data.local.VersionMediaDao versionMedia() { throw new UnsupportedOperationException("Historical fixture excludes this port"); }
    @Override public final com.socialpilot.app.data.local.goal.GoalDao goalRecords() { throw new UnsupportedOperationException("Historical fixture excludes this port" ); }
    @Override public final com.socialpilot.app.data.local.report.ReportDao reportRecords() { throw new UnsupportedOperationException("Historical fixture excludes this port" ); }
}
