package com.socialpilot.app.data.local.analytics;

import androidx.room.Database;
import com.socialpilot.app.data.local.*;
import com.socialpilot.app.data.local.commentsync.CommentTables;

/** Test-only full v5 roots plus projection proposal. Version 6 is NOT an assigned production slot. */
@Database(entities = {DraftEntity.class, ChannelEntity.class, ChannelSecretCleanup.class,
        BriefEntity.class, BriefSourceEntity.class, BriefTargetEntity.class,
        ContentVersionEntity.class, VersionApprovalEntity.class,
        CommentTables.Post.class, CommentTables.Comment.class, CommentTables.QueryState.class,
        CommentTables.Membership.class, ProjectionCommit.class}, version = 6, exportSchema = true)
public abstract class ProjectionCandidateDatabase extends AppDatabase implements RoomAnalyticsSource.Schema {
    @Override public abstract ProjectionQueries analyticsProjections();
    public static final androidx.room.migration.Migration PROPOSED_5_6 = new androidx.room.migration.Migration(5, 6) {
        @Override public void migrate(androidx.sqlite.db.SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS analytics_projection_commits (sequence INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, commitId TEXT NOT NULL, queryKey TEXT NOT NULL, payload TEXT NOT NULL)");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_analytics_projection_commits_commitId ON analytics_projection_commits(commitId)");
            db.execSQL("CREATE INDEX IF NOT EXISTS index_analytics_projection_commits_queryKey_sequence ON analytics_projection_commits(queryKey, sequence)");
        }
    };

    @Override public final com.socialpilot.app.data.local.PublishJobDao publishJobs() { throw new UnsupportedOperationException("Historical fixture excludes this port"); }

    @Override public final com.socialpilot.app.data.local.snapshot.SnapshotRoomQueries snapshotQueries() { throw new UnsupportedOperationException("Historical fixture excludes this port"); }

    @Override public final com.socialpilot.app.data.local.analytics.ProjectionExecutionQueries analyticsExecutions() { throw new UnsupportedOperationException("Historical fixture excludes this port"); }

    @Override public final com.socialpilot.app.data.ai.pipeline.AgentDao agentDao() { throw new UnsupportedOperationException("Historical fixture excludes this port"); }

    @Override public final com.socialpilot.app.data.local.VersionMediaDao versionMedia() { throw new UnsupportedOperationException("Historical fixture excludes this port"); }
    @Override public final com.socialpilot.app.data.local.goal.GoalDao goalRecords() { throw new UnsupportedOperationException("Historical fixture excludes this port" ); }
    @Override public final com.socialpilot.app.data.local.report.ReportDao reportRecords() { throw new UnsupportedOperationException("Historical fixture excludes this port" ); }
}
