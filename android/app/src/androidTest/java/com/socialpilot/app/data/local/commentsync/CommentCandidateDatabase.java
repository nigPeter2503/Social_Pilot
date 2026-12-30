package com.socialpilot.app.data.local.commentsync;

import androidx.room.Database;
import com.socialpilot.app.data.local.*;

/** Instrumentation-only registration. Its version is private to this test database. */
@Database(entities = {DraftEntity.class, ChannelEntity.class, ChannelSecretCleanup.class,
        BriefEntity.class, BriefSourceEntity.class, BriefTargetEntity.class,
        ContentVersionEntity.class, VersionApprovalEntity.class,
        CommentTables.Post.class, CommentTables.Comment.class, CommentTables.QueryState.class,
        CommentTables.Membership.class}, version = 1, exportSchema = false)
public abstract class CommentCandidateDatabase extends AppDatabase implements CommentRoomStore.Schema {
    @Override public abstract CommentSyncDao commentSync();

    @Override public final PublishJobDao publishJobs() {
        throw new UnsupportedOperationException("Comment fixture has no publish queue");
    }

    @Override public final com.socialpilot.app.data.local.snapshot.SnapshotRoomQueries snapshotQueries() {
        throw new UnsupportedOperationException("Historical comment fixture has no Snapshot tables");
    }

    @Override public final com.socialpilot.app.data.local.analytics.ProjectionQueries analyticsProjections() { throw new UnsupportedOperationException("Historical fixture excludes this port"); }

    @Override public final com.socialpilot.app.data.local.analytics.ProjectionExecutionQueries analyticsExecutions() { throw new UnsupportedOperationException("Historical fixture excludes this port"); }

    @Override public final com.socialpilot.app.data.ai.pipeline.AgentDao agentDao() { throw new UnsupportedOperationException("Historical fixture excludes this port"); }

    @Override public final com.socialpilot.app.data.local.VersionMediaDao versionMedia() { throw new UnsupportedOperationException("Historical fixture excludes this port"); }
    @Override public final com.socialpilot.app.data.local.goal.GoalDao goalRecords() { throw new UnsupportedOperationException("Historical fixture excludes this port" ); }
    @Override public final com.socialpilot.app.data.local.report.ReportDao reportRecords() { throw new UnsupportedOperationException("Historical fixture excludes this port" ); }
}
