package com.socialpilot.app.data.local.snapshot;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;
import java.util.List;

/** Room SQL adapter, distinct from the SnapshotDao storage port. All inserts abort on conflict. */
@Dao
public interface SnapshotRoomQueries {
    @Query("SELECT * FROM metric_definitions WHERE definitionId = :id")
    SnapshotRows.Definition definition(String id);
    @Insert void insertDefinition(SnapshotRows.Definition row);

    @Query("SELECT * FROM snapshots WHERE source = :source AND channelId = :channel AND subjectType = :type AND subjectId = :subject AND collectionId = :collection")
    SnapshotRows.Header header(String source, String channel, String type, String subject, String collection);
    @Query("SELECT * FROM snapshots WHERE source = :source AND channelId = :channel AND connectionRevision = :revision ORDER BY snapshotId")
    List<SnapshotRows.Header> headers(String source, String channel, long revision);
    @Insert void insertHeader(SnapshotRows.Header row);
    @Update void updateHeader(SnapshotRows.Header row);
    @Query("SELECT * FROM metric_samples WHERE snapshotId = :id ORDER BY definitionId, periodKey")
    List<SnapshotRows.Sample> samples(String id);
    @Insert void insertSample(SnapshotRows.Sample row);
    @Update void updateSample(SnapshotRows.Sample row);

    @Query("SELECT * FROM metric_collection_attempts WHERE source = :source AND channelId = :channel AND subjectType = :type AND subjectId = :subject AND collectionId = :collection ORDER BY completedAt, attemptId")
    List<SnapshotRows.Attempt> collectionAttempts(String source, String channel, String type, String subject, String collection);
    @Query("SELECT * FROM metric_collection_attempts WHERE source = :source AND channelId = :channel AND connectionRevision = :revision AND completedAt <= :through ORDER BY completedAt, attemptId, subjectType, subjectId, collectionId")
    List<SnapshotRows.Attempt> attempts(String source, String channel, long revision, long through);
    @Insert void insertAttempt(SnapshotRows.Attempt row);

    @Query("DELETE FROM snapshots WHERE channelId = :channel AND connectionRevision = :revision")
    void deleteSnapshots(String channel, long revision);
    @Query("DELETE FROM metric_collection_attempts WHERE channelId = :channel AND connectionRevision = :revision")
    void deleteAttempts(String channel, long revision);
}
