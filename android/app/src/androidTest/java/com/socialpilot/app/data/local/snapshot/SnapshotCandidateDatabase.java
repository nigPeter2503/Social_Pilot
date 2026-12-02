package com.socialpilot.app.data.local.snapshot;

import androidx.room.Database;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.socialpilot.app.data.local.*;
import com.socialpilot.app.data.local.commentsync.CommentTables;

/** TEST ONLY: v5 roots plus proposed 5->6 migration. No production slot is assigned. */
@Database(entities = {DraftEntity.class, ChannelEntity.class, ChannelSecretCleanup.class,
        BriefEntity.class, BriefSourceEntity.class, BriefTargetEntity.class,
        ContentVersionEntity.class, VersionApprovalEntity.class,
        CommentTables.Post.class, CommentTables.Comment.class, CommentTables.QueryState.class,
        CommentTables.Membership.class, SnapshotRows.Definition.class,
        SnapshotRows.Header.class, SnapshotRows.Sample.class, SnapshotRows.Attempt.class},
        version = 6, exportSchema = true)
public abstract class SnapshotCandidateDatabase extends AppDatabase implements RoomSnapshotDao.Schema {
    public static final Migration PROPOSED_5_6 = new Migration(5, 6) {
        @Override public void migrate(SupportSQLiteDatabase db) { SnapshotSchema.createTables(db); }
    };
    @Override public ChannelDao snapshotChannels() { return channels(); }
    @Override public abstract SnapshotRoomQueries snapshotQueries();
}
