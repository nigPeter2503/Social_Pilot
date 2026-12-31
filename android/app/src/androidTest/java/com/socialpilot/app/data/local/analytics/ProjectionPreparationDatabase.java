package com.socialpilot.app.data.local.analytics;

import androidx.room.Database;
import com.socialpilot.app.data.local.*;
import com.socialpilot.app.data.local.commentsync.CommentTables;
import com.socialpilot.app.data.local.snapshot.*;

/** Private fresh-only candidate v1: existing #127 v5 roots plus shared Snapshot/plan/projection.
 * This is never an AppDatabase/8 export or a runtime file. Main-v7 integration remains gated. */
@Database(entities = {DraftEntity.class, ChannelEntity.class, ChannelSecretCleanup.class,
        BriefEntity.class, BriefSourceEntity.class, BriefTargetEntity.class,
        ContentVersionEntity.class, VersionApprovalEntity.class,
        CommentTables.Post.class, CommentTables.Comment.class, CommentTables.QueryState.class,
        CommentTables.Membership.class, SnapshotRows.Definition.class, SnapshotRows.Header.class,
        SnapshotRows.Sample.class, SnapshotRows.Attempt.class, ProjectionCommit.class,
        ProjectionExecution.class}, version = 1, exportSchema = true)
public abstract class ProjectionPreparationDatabase extends AppDatabase implements
        RoomAnalyticsSource.Schema, DurableProjectionPlanner.Schema, RoomSnapshotDao.Schema {
    @Override public ChannelDao snapshotChannels() { return channels(); }
    @Override public abstract SnapshotRoomQueries snapshotQueries();
    @Override public abstract ProjectionQueries analyticsProjections();
    @Override public abstract ProjectionExecutionQueries analyticsExecutions();

    @Override public final com.socialpilot.app.data.local.PublishJobDao publishJobs() { throw new UnsupportedOperationException("Historical fixture excludes this port"); }

    @Override public final com.socialpilot.app.data.ai.pipeline.AgentDao agentDao() { throw new UnsupportedOperationException("Historical fixture excludes this port"); }

    @Override public final com.socialpilot.app.data.local.VersionMediaDao versionMedia() { throw new UnsupportedOperationException("Historical fixture excludes this port"); }
    @Override public final com.socialpilot.app.data.local.goal.GoalDao goalRecords() { throw new UnsupportedOperationException("Historical fixture excludes this port" ); }
    @Override public final com.socialpilot.app.data.local.report.ReportDao reportRecords() { throw new UnsupportedOperationException("Historical fixture excludes this port" ); }
}
