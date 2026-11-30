package com.socialpilot.app.data.local.snapshot;

import androidx.room.Database;
import com.socialpilot.app.data.local.*;

/** TEST ONLY: current v4 roots plus candidate tables. This is not a production version/slot. */
@Database(entities = {DraftEntity.class, ChannelEntity.class, ChannelSecretCleanup.class,
        BriefEntity.class, BriefSourceEntity.class, BriefTargetEntity.class,
        ContentVersionEntity.class, VersionApprovalEntity.class, SnapshotRows.Definition.class,
        SnapshotRows.Header.class, SnapshotRows.Sample.class, SnapshotRows.Attempt.class},
        version = 4, exportSchema = false)
public abstract class SnapshotCandidateDatabase extends AppDatabase implements RoomSnapshotDao.Schema {
    @Override public ChannelDao snapshotChannels() { return channels(); }
    @Override public abstract SnapshotRoomQueries snapshotQueries();
}
