package com.socialpilot.app.data.local.snapshot;

import androidx.sqlite.db.SupportSQLiteDatabase;

/** Additive DDL proposal with NO assigned source/target version. The schema owner wraps this
 * in an approved Migration after choosing integration order; never run it on production open. */
public final class SnapshotSchema {
    private SnapshotSchema() {}

    public static void createTables(SupportSQLiteDatabase db) {
        db.execSQL("CREATE TABLE metric_definitions (definitionId TEXT NOT NULL PRIMARY KEY, payload TEXT NOT NULL)");
        db.execSQL("CREATE TABLE snapshots (snapshotId TEXT NOT NULL PRIMARY KEY, channelId TEXT NOT NULL,"
                + " connectionRevision INTEGER NOT NULL, source TEXT NOT NULL, subjectType TEXT NOT NULL,"
                + " subjectId TEXT NOT NULL, collectionId TEXT NOT NULL, payload TEXT NOT NULL,"
                + " FOREIGN KEY(channelId) REFERENCES channels(channelId) ON UPDATE NO ACTION ON DELETE CASCADE)");
        db.execSQL("CREATE UNIQUE INDEX index_snapshots_source_channelId_subjectType_subjectId_collectionId"
                + " ON snapshots(source, channelId, subjectType, subjectId, collectionId)");
        db.execSQL("CREATE INDEX index_snapshots_channelId_connectionRevision_source ON snapshots(channelId, connectionRevision, source)");
        db.execSQL("CREATE TABLE metric_samples (snapshotId TEXT NOT NULL, definitionId TEXT NOT NULL,"
                + " periodKey TEXT NOT NULL, observedAt INTEGER NOT NULL, payload TEXT NOT NULL,"
                + " PRIMARY KEY(snapshotId, definitionId, periodKey),"
                + " FOREIGN KEY(snapshotId) REFERENCES snapshots(snapshotId) ON UPDATE NO ACTION ON DELETE CASCADE,"
                + " FOREIGN KEY(definitionId) REFERENCES metric_definitions(definitionId) ON UPDATE NO ACTION ON DELETE NO ACTION)");
        db.execSQL("CREATE INDEX index_metric_samples_definitionId ON metric_samples(definitionId)");
        db.execSQL("CREATE INDEX index_metric_samples_snapshotId_observedAt ON metric_samples(snapshotId, observedAt)");
        db.execSQL("CREATE TABLE metric_collection_attempts (source TEXT NOT NULL, channelId TEXT NOT NULL,"
                + " connectionRevision INTEGER NOT NULL, subjectType TEXT NOT NULL, subjectId TEXT NOT NULL,"
                + " collectionId TEXT NOT NULL, attemptId TEXT NOT NULL, completedAt INTEGER NOT NULL, payload TEXT NOT NULL,"
                + " PRIMARY KEY(source, channelId, subjectType, subjectId, collectionId, attemptId),"
                + " FOREIGN KEY(channelId) REFERENCES channels(channelId) ON UPDATE NO ACTION ON DELETE CASCADE)");
        db.execSQL("CREATE INDEX index_metric_collection_attempts_channelId_connectionRevision_source_completedAt"
                + " ON metric_collection_attempts(channelId, connectionRevision, source, completedAt)");
    }
}
