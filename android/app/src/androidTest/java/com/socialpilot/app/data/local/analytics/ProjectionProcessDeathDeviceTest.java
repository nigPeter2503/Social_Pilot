package com.socialpilot.app.data.local.analytics;

import android.content.Context;
import android.os.Process;
import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.domain.analytics.AnalyticsSource.*;
import com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.*;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.*;
import com.socialpilot.app.domain.contract.social.Platform;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Invoke seed, force-stop offline, then read in a new process. No provider traffic. */
@RunWith(AndroidJUnit4.class)
public class ProjectionProcessDeathDeviceTest {
    private static final String FILE = "sp046-process-fixture.db";
    private static final ChannelScope SCOPE = new ChannelScope(Platform.FACEBOOK, "process-A", 1);
    private static final Definition FOLLOWER = new Definition("follower-v1", Key.FOLLOWER, Kind.GAUGE, Subject.CHANNEL, "COUNT", List.of());
    private static DashboardQuery query() { return new DashboardQuery(List.of(SCOPE), FOLLOWER.id(), 100, 300, "UTC", new Cohort(List.of()), Grouping.TOPIC, 10); }
    private static RoomAnalyticsSource source(ProjectionCandidateDatabase db, RoomAnalyticsSource.Inputs inputs) {
        return new RoomAnalyticsSource(db, EvidenceSource.MO_PHONG, inputs,
                q -> new RoomAnalyticsSource.Refresh(200L, true, List.of()),
                new ChannelAnalyticsPublication(db, new ChannelRepository(db, null)));
    }
    @Test public void seed() throws Exception {
        Context context = ApplicationProvider.getApplicationContext(); context.deleteDatabase(FILE);
        ProjectionCandidateDatabase db = Room.databaseBuilder(context, ProjectionCandidateDatabase.class, FILE).build();
        try {
            ChannelEntity channel = new ChannelEntity(); channel.channelId = SCOPE.channelId(); channel.platform = "FACEBOOK";
            channel.accountType = "PAGE"; channel.externalAccountId = "fixture"; channel.status = "CONNECTED";
            channel.connectionRevision = 1; channel.credentialRef = "fixture"; channel.credentialRevision = "fixture"; db.channels().save(channel);
            MetricSource p = new MetricSource("snapshot-process", "collection-process", SCOPE, SCOPE.channelId(), FOLLOWER.id(),
                    EvidenceSource.MO_PHONG, "fixture", 150, ObservedAtBasis.COLLECTION, 151, null, null, "v27.0");
            RoomAnalyticsSource source = source(db, q -> new RoomAnalyticsSource.Captured(List.of(FOLLOWER),
                    List.of(new Channel(SCOPE, "fixture", FOLLOWER.id())), List.of(),
                    List.of(new Sample(FOLLOWER, Subject.CHANNEL, 0L, null, p, null)), 151L,
                    List.of("subject-attempt-process"), null, false, List.of()));
            Batch committed = source.refreshProjection(query());
            assertTrue(context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
                    .putString("commit", committed.attempt().attemptId()).putInt("pid", Process.myPid()).commit());
        } finally { db.close(); }
    }
    @Test public void read() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        ProjectionCandidateDatabase db = Room.databaseBuilder(context, ProjectionCandidateDatabase.class, FILE).build();
        try {
            Batch read = source(db, q -> { throw new AssertionError("Read must not capture or allocate an ID"); }).readCached(query());
            var expected = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
            assertNotEquals(expected.getInt("pid", -1), Process.myPid());
            assertEquals(expected.getString("commit", null), read.attempt().attemptId());
            assertEquals(Long.valueOf(0), read.samples().get(0).value());
            assertEquals("snapshot-process", read.samples().get(0).provenance().snapshotId());
            assertEquals("collection-process", read.samples().get(0).provenance().collectionId()); assertTrue(read.attempt().offline());
        } finally { db.close(); context.deleteDatabase(FILE); }
    }
}
