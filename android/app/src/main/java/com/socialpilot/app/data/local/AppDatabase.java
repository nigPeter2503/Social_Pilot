package com.socialpilot.app.data.local;

import android.content.Context;
import com.socialpilot.app.data.local.report.*;
import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.commentsync.CommentSyncDao;
import com.socialpilot.app.data.local.commentsync.CommentTables;
import com.socialpilot.app.data.local.snapshot.RoomSnapshotDao;
import com.socialpilot.app.data.local.snapshot.SnapshotRows;
import com.socialpilot.app.data.local.snapshot.SnapshotRoomQueries;
import com.socialpilot.app.data.local.snapshot.SnapshotSchema;
import com.socialpilot.app.data.local.analytics.*;
import com.socialpilot.app.data.ai.pipeline.AgentDao;
import com.socialpilot.app.data.local.reply.ReplyTables;
import com.socialpilot.app.data.local.reply.ReplySchema;
import com.socialpilot.app.data.local.goal.GoalTables;
import com.socialpilot.app.data.local.goal.GoalDao;
import com.socialpilot.app.data.local.goal.GoalSchema;
import com.socialpilot.app.data.local.goal.GoalMigration;

@Database(entities = {DraftEntity.class, ChannelEntity.class, ChannelSecretCleanup.class,
        BriefEntity.class, BriefSourceEntity.class, BriefTargetEntity.class,
        ContentVersionEntity.class, VersionApprovalEntity.class,
        CommentTables.Post.class, CommentTables.Comment.class, CommentTables.QueryState.class,
        CommentTables.Membership.class, PublishJobEntity.class, PublishRequestKeyEntity.class,
        SnapshotRows.Definition.class, SnapshotRows.Header.class, SnapshotRows.Sample.class,
        SnapshotRows.Attempt.class, ProjectionCommit.class, ProjectionExecution.class,
        AgentDao.Session.class, AgentDao.Step.class, AgentDao.Content.class, AgentDao.Retirement.class,
        VersionMediaEntity.class, ReplyTables.Draft.class, ReplyTables.Approval.class,
        ReplyTables.Attempt.class, ReplyTables.Payload.class, ReplyTables.Claim.class,
        ReplyTables.Receipt.class, ReplyTables.Bucket.class, ReplyTables.Reservation.class,
        ReplyTables.Config.class, ReplyTables.AutoAttempt.class, ReplyTables.Marker.class,
        ReplyTables.Cleanup.class, ReplyTables.CleanupAttempt.class, ReplyTables.TrustedUtc.class,
        GoalTables.Revision.class, GoalTables.Head.class, GoalTables.BaselineRef.class,
        GoalTables.Cache.class, GoalTables.CacheRef.class,
        ReportTables.Revision.class, ReportTables.Source.class, ReportTables.Claim.class, ReportTables.Link.class},
        version = AppDatabase.VERSION, exportSchema = true)
public abstract class AppDatabase extends RoomDatabase implements CommentRoomStore.Schema, RoomSnapshotDao.Schema,
        RoomAnalyticsSource.Schema, DurableProjectionPlanner.Schema, AgentDao.Schema {
    public static final String FILE_NAME = "socialpilot.db";
    public static final int VERSION = 14;

    public static AppDatabase open(Context context) { return open(context, FILE_NAME); }

    /** Shared production migration chain; named files also allow isolated device verification. */
    public static AppDatabase open(Context context, String name) {
        return builder(context, name).build();
    }

    public static RoomDatabase.Builder<AppDatabase> builder(Context context, String name) {
        return Room.databaseBuilder(context, AppDatabase.class, name)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5,
                        MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10,
                        MIGRATION_10_11, MIGRATION_11_12, GoalMigration.MIGRATION_12_13, ReportMigration.MIGRATION_13_14)
                .addCallback(new RoomDatabase.Callback() {
                    @Override public void onCreate(@NonNull SupportSQLiteDatabase db) {
                        ReplySchema.installConstraints(db);
                        GoalSchema.installRoomMetadata(db);
                        ReportMigration.install(db);
                    }
                });
    }
    public static final Migration MIGRATION_11_12 = new Migration(11, 12) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            ReplySchema.migrate11To12(db);
        }
    };
    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE channels (channelId TEXT NOT NULL PRIMARY KEY, platform TEXT NOT NULL,"
                    + " accountType TEXT NOT NULL, externalAccountId TEXT NOT NULL, displayName TEXT NOT NULL,"
                    + " status TEXT NOT NULL, sessionId TEXT NOT NULL, tokenType TEXT NOT NULL,"
                    + " scopesJson TEXT NOT NULL, capabilitiesJson TEXT NOT NULL, connectionRevision INTEGER NOT NULL,"
                    + " selected INTEGER NOT NULL, credentialRef TEXT, credentialRevision TEXT,"
                    + " linkedPageId TEXT, graphApiVersion TEXT, tokenExpiresAtMillis INTEGER,"
                    + " dataAccessExpiresAtMillis INTEGER, effectiveExpiresAtMillis INTEGER)");
            db.execSQL("CREATE UNIQUE INDEX index_channels_platform_accountType_externalAccountId"
                    + " ON channels (platform, accountType, externalAccountId)");
            db.execSQL("CREATE TABLE channel_secret_cleanup (credentialRef TEXT NOT NULL PRIMARY KEY)");
        }
    };

    public static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS briefs (briefId TEXT NOT NULL PRIMARY KEY, "
                    + "legacyDraftId INTEGER, topic TEXT NOT NULL, goal TEXT NOT NULL, "
                    + "audience TEXT NOT NULL, tone TEXT NOT NULL, contentLanguage TEXT NOT NULL, "
                    + "createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)");
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_briefs_legacyDraftId "
                    + "ON briefs (legacyDraftId)");
            database.execSQL("CREATE TABLE IF NOT EXISTS brief_sources (sourceId TEXT NOT NULL PRIMARY KEY, "
                    + "briefId TEXT NOT NULL, kind TEXT NOT NULL, value TEXT NOT NULL, "
                    + "position INTEGER NOT NULL, FOREIGN KEY(briefId) REFERENCES briefs(briefId) "
                    + "ON UPDATE NO ACTION ON DELETE CASCADE)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_brief_sources_briefId "
                    + "ON brief_sources (briefId)");
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_brief_sources_briefId_position "
                    + "ON brief_sources (briefId, position)");
            database.execSQL("CREATE TABLE IF NOT EXISTS brief_targets (briefId TEXT NOT NULL, "
                    + "channelId TEXT NOT NULL, platform TEXT NOT NULL, "
                    + "PRIMARY KEY(briefId, channelId), FOREIGN KEY(briefId) REFERENCES briefs(briefId) "
                    + "ON UPDATE NO ACTION ON DELETE CASCADE)");
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_brief_targets_briefId_platform "
                    + "ON brief_targets (briefId, platform)");
        }
    };

    public static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE brief_targets ADD COLUMN currentVersionId TEXT");
            database.execSQL("ALTER TABLE brief_targets ADD COLUMN approvedVersionId TEXT");
            database.execSQL("CREATE TABLE IF NOT EXISTS content_versions ("
                    + "versionId TEXT NOT NULL PRIMARY KEY, briefId TEXT NOT NULL, "
                    + "channelId TEXT NOT NULL, parentVersionId TEXT, text TEXT NOT NULL, "
                    + "imageReference TEXT, briefUpdatedAt INTEGER NOT NULL, "
                    + "createdAt INTEGER NOT NULL, FOREIGN KEY(briefId, channelId) "
                    + "REFERENCES brief_targets(briefId, channelId) "
                    + "ON UPDATE NO ACTION ON DELETE CASCADE)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_content_versions_briefId_channelId "
                    + "ON content_versions (briefId, channelId)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_content_versions_briefId_channelId_createdAt "
                    + "ON content_versions (briefId, channelId, createdAt)");
            database.execSQL("CREATE TABLE IF NOT EXISTS version_approvals ("
                    + "versionId TEXT NOT NULL PRIMARY KEY, approvedAt INTEGER NOT NULL, "
                    + "FOREIGN KEY(versionId) REFERENCES content_versions(versionId) "
                    + "ON UPDATE NO ACTION ON DELETE CASCADE)");
        }
    };

    public static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS published_posts (id TEXT NOT NULL PRIMARY KEY, "
                    + "channelId TEXT NOT NULL, externalPostId TEXT NOT NULL, payload TEXT NOT NULL, "
                    + "FOREIGN KEY(channelId) REFERENCES channels(channelId) ON UPDATE NO ACTION ON DELETE NO ACTION)");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_published_posts_channelId_externalPostId "
                    + "ON published_posts(channelId, externalPostId)");
            db.execSQL("CREATE TABLE IF NOT EXISTS comments (platform TEXT NOT NULL, channelId TEXT NOT NULL, "
                    + "commentId TEXT NOT NULL, localPostId TEXT NOT NULL, revision INTEGER NOT NULL, "
                    + "handled INTEGER NOT NULL, createdAt INTEGER, payload TEXT NOT NULL, "
                    + "PRIMARY KEY(platform, channelId, commentId), FOREIGN KEY(localPostId) "
                    + "REFERENCES published_posts(id) ON UPDATE NO ACTION ON DELETE NO ACTION)");
            db.execSQL("CREATE INDEX IF NOT EXISTS index_comments_localPostId ON comments(localPostId)");
            db.execSQL("CREATE INDEX IF NOT EXISTS index_comments_channelId_revision ON comments(channelId, revision)");
            db.execSQL("CREATE TABLE IF NOT EXISTS comment_queries (fingerprint TEXT NOT NULL PRIMARY KEY, "
                    + "localPostId TEXT NOT NULL, channelId TEXT NOT NULL, revision INTEGER NOT NULL, "
                    + "definition TEXT NOT NULL, checkpoint TEXT, attempt TEXT, rateLimitedUntil INTEGER, "
                    + "FOREIGN KEY(localPostId) REFERENCES published_posts(id) ON UPDATE NO ACTION ON DELETE NO ACTION)");
            db.execSQL("CREATE INDEX IF NOT EXISTS index_comment_queries_localPostId ON comment_queries(localPostId)");
            db.execSQL("CREATE INDEX IF NOT EXISTS index_comment_queries_channelId_revision "
                    + "ON comment_queries(channelId, revision)");
            db.execSQL("CREATE TABLE IF NOT EXISTS comment_membership (fingerprint TEXT NOT NULL, "
                    + "commentId TEXT NOT NULL, PRIMARY KEY(fingerprint, commentId), FOREIGN KEY(fingerprint) "
                    + "REFERENCES comment_queries(fingerprint) ON UPDATE NO ACTION ON DELETE CASCADE)");
        }
    };

    public static final Migration MIGRATION_5_6 = new Migration(5, 6) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE publish_jobs (jobId TEXT NOT NULL PRIMARY KEY, "
                    + "channelId TEXT NOT NULL, briefId TEXT NOT NULL, approvedVersionId TEXT NOT NULL, "
                    + "connectionRevision INTEGER NOT NULL, createdAt INTEGER NOT NULL, state TEXT NOT NULL, "
                    + "dispatchId TEXT, containerId TEXT, postId TEXT, permalink TEXT, errorCode TEXT, "
                    + "nextAction TEXT, localPostId TEXT)");
            db.execSQL("CREATE UNIQUE INDEX index_publish_jobs_channelId_briefId_approvedVersionId "
                    + "ON publish_jobs(channelId, briefId, approvedVersionId)");
            db.execSQL("CREATE TABLE publish_request_keys (requestId TEXT NOT NULL PRIMARY KEY, "
                    + "jobId TEXT NOT NULL, connectionRevision INTEGER NOT NULL, "
                    + "FOREIGN KEY(jobId) REFERENCES publish_jobs(jobId) ON UPDATE NO ACTION ON DELETE CASCADE)");
            db.execSQL("CREATE INDEX index_publish_request_keys_jobId ON publish_request_keys(jobId)");
        }
    };

    /** SP-012 ACK: #119 owns 6->7; projection 7->8 follows main's production v7 SHA. */
    public static final Migration MIGRATION_6_7 = new Migration(6, 7) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            SnapshotSchema.createTables(db);
        }
    };

    @Override public ChannelDao snapshotChannels() { return channels(); }
    @Override public abstract SnapshotRoomQueries snapshotQueries();
    public static final Migration MIGRATION_7_8 = new Migration(7, 8) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE analytics_projection_commits (sequence INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, commitId TEXT NOT NULL, queryKey TEXT NOT NULL, payload TEXT NOT NULL)");
            db.execSQL("CREATE UNIQUE INDEX index_analytics_projection_commits_commitId ON analytics_projection_commits(commitId)");
            db.execSQL("CREATE INDEX index_analytics_projection_commits_queryKey_sequence ON analytics_projection_commits(queryKey, sequence)");
            db.execSQL("CREATE TABLE analytics_projection_executions (commitId TEXT NOT NULL PRIMARY KEY, queryKey TEXT NOT NULL, payload TEXT NOT NULL)");
            db.execSQL("CREATE INDEX index_analytics_projection_executions_queryKey ON analytics_projection_executions(queryKey)");
        }
    };
    public static final Migration MIGRATION_8_9 = new Migration(8, 9) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE publish_jobs ADD COLUMN preparedInstagramContainerId TEXT");
            db.execSQL("ALTER TABLE publish_jobs ADD COLUMN instagramStepAttempts INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE publish_jobs ADD COLUMN instagramRetryAtMillis INTEGER NOT NULL DEFAULT 0");
        }
    };

    /** SP-033/034: private agent checkpoints and history. Adds tables only, existing rows are untouched. */
    public static final Migration MIGRATION_9_10 = new Migration(9, 10) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE agent_sessions (sessionId TEXT NOT NULL PRIMARY KEY, briefId TEXT, "
                    + "payload TEXT, parents TEXT, topic TEXT, owner TEXT, updatedAt INTEGER NOT NULL, "
                    + "briefRevision INTEGER NOT NULL)");
            db.execSQL("CREATE INDEX index_agent_sessions_briefId_updatedAt ON agent_sessions(briefId, updatedAt)");
            db.execSQL("CREATE TABLE agent_steps (sessionId TEXT NOT NULL, channelId TEXT NOT NULL, "
                    + "connectionRevision INTEGER NOT NULL, stepId TEXT NOT NULL, attempt INTEGER NOT NULL, "
                    + "requestId TEXT, status TEXT NOT NULL, reason TEXT, startedAt INTEGER NOT NULL, "
                    + "finishedAt INTEGER NOT NULL, PRIMARY KEY(sessionId, channelId, stepId, attempt))");
            db.execSQL("CREATE INDEX index_agent_steps_channelId_connectionRevision "
                    + "ON agent_steps(channelId, connectionRevision)");
            db.execSQL("CREATE UNIQUE INDEX index_agent_steps_requestId ON agent_steps(requestId)");
            db.execSQL("CREATE TABLE agent_step_content (sessionId TEXT NOT NULL, channelId TEXT NOT NULL, "
                    + "stepId TEXT NOT NULL, attempt INTEGER NOT NULL, input TEXT, output TEXT, "
                    + "PRIMARY KEY(sessionId, channelId, stepId, attempt), "
                    + "FOREIGN KEY(sessionId, channelId, stepId, attempt) "
                    + "REFERENCES agent_steps(sessionId, channelId, stepId, attempt) "
                    + "ON UPDATE NO ACTION ON DELETE CASCADE)");
            db.execSQL("CREATE TABLE agent_retired (channelId TEXT NOT NULL PRIMARY KEY, "
                    + "throughRevision INTEGER NOT NULL, firstDisconnectUtcMs INTEGER)");
        }
    };

    /** SP-039: image facts and description per version. Older versions stay without a row. */
    public static final Migration MIGRATION_10_11 = new Migration(10, 11) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE version_media (versionId TEXT NOT NULL PRIMARY KEY, "
                    + "imageReference TEXT NOT NULL, sha256 TEXT NOT NULL, mimeType TEXT NOT NULL, "
                    + "width INTEGER NOT NULL, height INTEGER NOT NULL, byteSize INTEGER NOT NULL, altText TEXT, "
                    + "FOREIGN KEY(versionId) REFERENCES content_versions(versionId) "
                    + "ON UPDATE NO ACTION ON DELETE CASCADE)");
        }
    };

    public abstract VersionMediaDao versionMedia();
    public abstract ReportDao reportRecords();
    public abstract GoalDao goalRecords();
    @Override public abstract AgentDao agentDao();
    @Override public boolean ownsAgentRevision(String channelId, long revision) {
        return channels().isActiveRevision(channelId, revision);
    }
    @Override public abstract ProjectionQueries analyticsProjections();
    @Override public abstract ProjectionExecutionQueries analyticsExecutions();
    @Override public abstract CommentSyncDao commentSync();
    public abstract PublishJobDao publishJobs();
    public abstract DraftDao drafts();
    public abstract ChannelDao channels();
    public abstract BriefDao briefs();
    public abstract EditorDao editor();
}
