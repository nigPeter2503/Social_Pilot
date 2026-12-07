package com.socialpilot.app.core;

import android.content.Context;
import androidx.room.Room;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.work.*;
import androidx.work.testing.TestListenableWorkerBuilder;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.remote.social.DeviceMetricFixture;
import com.socialpilot.app.data.remote.social.FollowerResult;
import com.socialpilot.app.data.repository.metrics.*;
import java.util.Collections;
import org.junit.*;
import static org.junit.Assert.*;

/** Real Room/Worker persistence with a simulated provider; no Meta requests. */
public class MetricRoomWorkerDeviceTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static final String NAME = "sp045-worker-candidate.db";
    private SnapshotCandidateDatabase db;
    private RoomSnapshotDao store;
    private DeviceMetricFixture provider;
    private MetricCollectionCoordinator coordinator;

    private void open() {
        db = Room.databaseBuilder(context, SnapshotCandidateDatabase.class, NAME).build();
        store = new RoomSnapshotDao(db, FollowerResult.Source.MO_PHONG,
                new RoomPostOwnership(db, FollowerResult.Source.MO_PHONG));
        coordinator = new MetricCollectionCoordinator(store, FollowerResult.Source.MO_PHONG, provider,
                System::currentTimeMillis, () -> provider.online);
    }

    @Before public void setup() {
        context.deleteDatabase(NAME); provider = new DeviceMetricFixture(); open(); bind(7, "CONNECTED");
    }
    @After public void close() { if (db != null) db.close(); context.deleteDatabase(NAME); }

    private void bind(long revision, String status) {
        Snapshot.Scope scope = DeviceMetricFixture.SCOPE;
        ChannelEntity row = new ChannelEntity(); row.channelId = scope.channelId(); row.platform = scope.platform().name();
        row.accountType = scope.account().type.name(); row.externalAccountId = scope.externalAccountId();
        row.displayName = "MO_PHONG"; row.status = status; row.connectionRevision = revision;
        row.credentialRef = "CONNECTED".equals(status) ? "MO_PHONG-ref" : null;
        row.credentialRevision = "CONNECTED".equals(status) ? "MO_PHONG-revision" : null;
        db.channels().save(row);
    }

    private ListenableWorker.Result run(MetricJob job) {
        WorkerFactory factory = new WorkerFactory() {
            @Override public ListenableWorker createWorker(Context app, String type, WorkerParameters params) {
                return new MetricCollectionWorker(app, params, coordinator);
            }
        };
        return TestListenableWorkerBuilder.from(context, MetricCollectionWorker.class)
                .setWorkerFactory(factory).setInputData(MetricCollectionWork.encode(job)).build().doWork();
    }

    private MetricJob job() {
        return MetricJob.fresh(System.currentTimeMillis(), DeviceMetricFixture.SCOPE, "v27.0", true, Collections.emptyList());
    }

    @Test public void recreatedWorkerReadsDurableAttemptAndDoesNotRepeatHttp() {
        MetricJob job = job();
        assertEquals("COMPLETE", ((ListenableWorker.Result.Success) run(job)).getOutputData().getString("state"));
        String snapshot = store.read(job.scope(), FollowerResult.Source.MO_PHONG, 0, Long.MAX_VALUE).lastGood().get(0).snapshotId();
        db.close(); open();
        assertEquals("COMPLETE", ((ListenableWorker.Result.Success) run(job)).getOutputData().getString("state"));
        assertEquals(1, provider.calls);
        SnapshotDao.History history = store.read(job.scope(), FollowerResult.Source.MO_PHONG, 0, Long.MAX_VALUE);
        assertEquals(1, history.attempts().size()); assertEquals(snapshot, history.lastGood().get(0).snapshotId());
        assertEquals(job.collectionId(), history.lastAttempt().key().collectionId());
        bind(7, "DISCONNECTED"); store.deleteRetired("FACEBOOK", job.scope().channelId(), 7);
        bind(8, "CONNECTED"); db.close(); open();
        assertEquals("FAILED", ((ListenableWorker.Result.Success) run(job)).getOutputData().getString("state"));
        assertEquals(1, provider.calls);
    }

    @Test public void offlineRetryKeepsCollectionIdentityAcrossRoomReopen() {
        MetricJob job = job(); provider.online = false;
        assertTrue(run(job) instanceof ListenableWorker.Result.Retry);
        SnapshotDao.History history = store.read(job.scope(), FollowerResult.Source.MO_PHONG, 0, Long.MAX_VALUE);
        assertEquals(job.collectionId(), history.lastAttempt().key().collectionId());
        assertTrue(history.lastGood().isEmpty()); assertEquals(0, provider.calls);
        db.close(); open();
        // The durable retry deadline is not bypassed just because the Worker was recreated.
        assertTrue(run(job) instanceof ListenableWorker.Result.Retry);
        assertEquals(1, store.read(job.scope(), FollowerResult.Source.MO_PHONG, 0, Long.MAX_VALUE).attempts().size());
        assertEquals(0, provider.calls);
    }
    @Test public void frozenBridgeCapturesRoomRetainedInputsAndReplaysAfterReopen() {
        MetricJob job = job();
        com.socialpilot.app.domain.contract.analytics.DashboardQuery query = new com.socialpilot.app.domain.contract.analytics.DashboardQuery(
                Collections.singletonList(new com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope(
                        job.scope().platform(), job.scope().channelId(), job.scope().connectionRevision())),
                com.socialpilot.app.data.remote.social.SnapshotReading.expectedDefinitions(new com.socialpilot.app.data.remote.social.FollowerRequest(
                        job.scope().account(), job.scope().channelId(), job.scope().connectionRevision(), job.scope().externalAccountId(), "v27.0", job.collectionId())).get(0).definitionId(),
                0, Long.MAX_VALUE, "Asia/Ho_Chi_Minh", new com.socialpilot.app.domain.contract.analytics.DashboardQuery.Cohort(Collections.emptyList()),
                com.socialpilot.app.domain.contract.analytics.DashboardQuery.Grouping.TOPIC, 10);
        FrozenMetricCollection.Request request = new FrozenMetricCollection.Request(query, FollowerResult.Source.MO_PHONG,
                Collections.singletonList(job), com.socialpilot.app.data.remote.social.SnapshotReading.expectedDefinitions(
                        new com.socialpilot.app.data.remote.social.FollowerRequest(job.scope().account(), job.scope().channelId(), job.scope().connectionRevision(),
                                job.scope().externalAccountId(), "v27.0", job.collectionId())));
        FrozenMetricCollection.Collected first = new FrozenMetricCollection(coordinator).collect(request, new MetricCollectionCoordinator.Control());
        String snapshot = first.inputs().get(0).history().lastGood().get(0).snapshotId();
        String attempt = first.inputs().get(0).history().lastAttempt().attemptId();
        db.close(); open();
        FrozenMetricCollection.Collected replay = new FrozenMetricCollection(coordinator).collect(request, new MetricCollectionCoordinator.Control());
        assertEquals(1, provider.calls);
        assertEquals(snapshot, replay.inputs().get(0).history().lastGood().get(0).snapshotId());
        assertEquals(attempt, replay.inputs().get(0).history().lastAttempt().attemptId());
        assertEquals(Long.valueOf(0), replay.inputs().get(0).history().lastGood().get(0).sample().value());
    }

}
