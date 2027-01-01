package com.socialpilot.app.core;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.os.SystemClock;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.work.*;
import androidx.work.testing.*;
import com.socialpilot.app.data.local.snapshot.Snapshot;
import com.socialpilot.app.data.local.snapshot.SnapshotDao;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.metrics.MetricCollectionCoordinator;
import com.socialpilot.app.data.repository.metrics.MetricJob;
import com.socialpilot.app.data.repository.metrics.MetricProvider;
import com.socialpilot.app.domain.contract.Cancelable;
import com.socialpilot.app.domain.contract.social.*;
import java.io.FileInputStream;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.*;
import static org.junit.Assert.*;
import static com.socialpilot.app.data.remote.social.DeviceMetricFixture.SCOPE;

public class MetricWorkDeviceTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationContext();

    @Test public void newlyAdmittedRevisionRetiresRememberedDailyWork() throws Exception {
        var fixture=new DeviceMetricFixture(System::currentTimeMillis);
        WorkManagerTestInitHelper.initializeTestWorkManager(context,new Configuration.Builder().setExecutor(new SynchronousExecutor()).build());
        var work=new MetricCollectionWork(context,fixture.coordinator,System::currentTimeMillis);
        var next=new Snapshot.Scope(SCOPE.platform(),SCOPE.account(),SCOPE.channelId(),SCOPE.externalAccountId(),8);
        try {
            work.scheduleDailyFollower(SCOPE,"v27.0").getResult().get(10,TimeUnit.SECONDS);
            var manager=WorkManager.getInstance(context);
            var old=manager.getWorkInfosForUniqueWork("daily/sp045/7/"+SCOPE.channelId()).get().get(0).getId();
            work.scheduleDailyFollower(next,"v27.0").getResult().get(10,TimeUnit.SECONDS);
            assertEquals(WorkInfo.State.CANCELLED,manager.getWorkInfoById(old).get().getState());
            assertEquals(1,manager.getWorkInfosForUniqueWork("daily/sp045/8/"+SCOPE.channelId()).get().size());
        } finally {work.cancel(SCOPE.channelId(),7).getResult().get(10,TimeUnit.SECONDS);
            work.cancel(SCOPE.channelId(),8).getResult().get(10,TimeUnit.SECONDS);work.forgetDaily(SCOPE.channelId(),7);work.forgetDaily(SCOPE.channelId(),8);
            WorkManagerTestInitHelper.closeWorkDatabase();}
    }

    @Test public void dailyDispatchReusesDurableIdentityAndNextSlotCreatesFreshCollection() throws Exception {
        java.util.concurrent.atomic.AtomicLong time = new java.util.concurrent.atomic.AtomicLong(System.currentTimeMillis());
        DeviceMetricFixture fixture = new DeviceMetricFixture(time::get);
        WorkManagerTestInitHelper.initializeTestWorkManager(context, new Configuration.Builder()
                .setWorkerFactory(factory(fixture.coordinator)).setExecutor(new SynchronousExecutor()).build());
        MetricCollectionWork work = new MetricCollectionWork(context, fixture.coordinator, time::get);
        String tag = "sp045/7/" + SCOPE.channelId();
        try {
            work.forgetDaily(SCOPE.channelId(), 7);
            WorkManager manager = WorkManager.getInstance(context);
            work.scheduleDailyFollower(SCOPE, "v27.0").getResult().get(10, TimeUnit.SECONDS);
            work.scheduleDailyFollower(SCOPE, "v27.0").getResult().get(10, TimeUnit.SECONDS);
            assertEquals(1, manager.getWorkInfosForUniqueWork("daily/" + tag).get().size());
            UUID periodicId = manager.getWorkInfosForUniqueWork("daily/" + tag).get().get(0).getId();
            MetricJob template = MetricJob.fresh(time.get(), SCOPE, "v27.0", true, Collections.emptyList());
            long anchor = time.get();
            work.dispatchDaily(template, anchor);
            new MetricCollectionWork(context, fixture.coordinator, time::get).dispatchDaily(template, anchor);
            assertEquals(2, manager.getWorkInfosByTag(tag).get().size());
            time.addAndGet(TimeUnit.DAYS.toMillis(1));
            work.dispatchDaily(template, anchor);
            assertEquals(3, manager.getWorkInfosByTag(tag).get().size());
            TestDriver driver = WorkManagerTestInitHelper.getTestDriver(context);
            java.util.List<WorkInfo> collections = manager.getWorkInfosForUniqueWork(tag).get();
            // WorkManager does not promise chain order here. Open every constraint before awaiting
            // any terminal state, otherwise a BLOCKED successor can hide its still-constrained parent.
            for (WorkInfo info : collections) {
                assertNotEquals(periodicId, info.getId());
                driver.setAllConstraintsMet(info.getId());
            }
            for (WorkInfo info : collections) finished(manager, info.getId());
            assertEquals(2, fixture.calls);
            assertEquals(2, fixture.dao.read(SCOPE, FollowerResult.Source.MO_PHONG, 0, Long.MAX_VALUE).snapshots().size());
            work.cancel(SCOPE.channelId(), 7).getResult().get(10, TimeUnit.SECONDS);
            assertEquals(WorkInfo.State.CANCELLED, manager.getWorkInfoById(periodicId).get().getState());
        } finally {
            work.forgetDaily(SCOPE.channelId(), 7);
            WorkManagerTestInitHelper.closeWorkDatabase();
        }
    }

    private static WorkerFactory factory(MetricCollectionCoordinator coordinator) {
        return new WorkerFactory() {
            @Override public ListenableWorker createWorker(Context app, String name, WorkerParameters params) {
                return name.equals(MetricCollectionWorker.class.getName()) ? new MetricCollectionWorker(app, params, coordinator) : null;
            }
        };
    }

    @Test public void recreatedWorkersReuseInputAndOnlyRetryWhenDue() {
        java.util.concurrent.atomic.AtomicLong time = new java.util.concurrent.atomic.AtomicLong(1_795_060_800_000L);
        DeviceMetricFixture fixture = new DeviceMetricFixture(time::get);
        MetricJob job = MetricJob.fresh(time.get(), SCOPE, "v27.0", true, Collections.emptyList());
        Data input = MetricCollectionWork.encode(job);
        UUID id = UUID.randomUUID();
        fixture.online = false;
        for (int start = 0; start <= 2; start++) {
            MetricCollectionWorker worker = TestListenableWorkerBuilder.from(context, MetricCollectionWorker.class)
                    .setInputData(input).setId(id).setWorkerFactory(factory(fixture.coordinator)).setRunAttemptCount(start).build();
            ListenableWorker.Result result = worker.doWork();
            if (start < 2) assertEquals(ListenableWorker.Result.retry(), result);
            else assertTrue(result instanceof ListenableWorker.Result.Success);
            assertEquals(start == 2 ? 1 : 0, fixture.calls);
            fixture.online = true;
            time.addAndGet(15_000);
        }
        com.socialpilot.app.data.local.snapshot.SnapshotDao.History history =
                fixture.dao.read(SCOPE, FollowerResult.Source.MO_PHONG, job.collectionStartedAt(), time.get());
        assertEquals(2, history.attempts().size());
        assertNotEquals(history.attempts().get(0).attemptId(), history.lastAttempt().attemptId());
        assertEquals(1, history.snapshots().size());
        assertEquals(job.collectionId(), history.lastAttempt().key().collectionId());
        assertEquals(job.collectionStartedAt(), history.lastAttempt().collectionStartedAt());
        assertEquals(job.collectionStartedAt() + 30_000, history.snapshots().get(0).collectedAt());
    }

    @Test public void driverQueuesTwoManualCollectionsAndRunsWorkerOnlyWhenConnected() throws Exception {
        DeviceMetricFixture fixture = new DeviceMetricFixture();
        WorkManagerTestInitHelper.initializeTestWorkManager(context, new Configuration.Builder()
                .setWorkerFactory(factory(fixture.coordinator)).setExecutor(new SynchronousExecutor()).build());
        try {
            WorkManager wm = WorkManager.getInstance(context);
            TestDriver driver = WorkManagerTestInitHelper.getTestDriver(context);
            MetricCollectionWork work = new MetricCollectionWork(context, fixture.coordinator, System::currentTimeMillis);
            MetricCollectionWork.Ticket a = work.manualRefresh(SCOPE, "v27.0", true, Collections.emptyList());
            a.enqueue().getResult().get(10, TimeUnit.SECONDS);
            MetricCollectionWork.Ticket b = work.manualRefresh(SCOPE, "v27.0", true, Collections.emptyList());
            b.enqueue().getResult().get(10, TimeUnit.SECONDS);
            assertEquals(WorkInfo.State.ENQUEUED, wm.getWorkInfoById(a.workId()).get().getState());
            assertEquals(WorkInfo.State.BLOCKED, wm.getWorkInfoById(b.workId()).get().getState());
            assertEquals(0, fixture.calls);
            driver.setAllConstraintsMet(a.workId());
            assertEquals(a.job().collectionId(), finished(wm, a.workId()).getString("resultCollection"));
            driver.setAllConstraintsMet(b.workId());
            assertEquals(b.job().collectionId(), finished(wm, b.workId()).getString("resultCollection"));
            assertNotEquals(a.job().collectionId(), b.job().collectionId());
            assertEquals(2, fixture.calls);
            assertEquals(2, fixture.dao.read(SCOPE, FollowerResult.Source.MO_PHONG, 0, Long.MAX_VALUE).snapshots().size());
        } finally { WorkManagerTestInitHelper.closeWorkDatabase(); }
    }

    private static void bind(DeviceMetricFixture fixture, Snapshot.Scope scope, ConnectionStatus status) {
        fixture.dao.bind(new ChannelInfo(scope.channelId(), scope.platform(), scope.externalAccountId(),
                AccountType.PAGE, "MO_PHONG", status, scope.connectionRevision(),
                status == ConnectionStatus.DISCONNECTED ? null : "mock-ref"));
    }

    private static MetricCollectionWork.Ticket queue(MetricCollectionWork work, Snapshot.Scope scope) throws Exception {
        MetricCollectionWork.Ticket ticket = work.manualRefresh(scope, "v27.0", true, Collections.emptyList());
        ticket.enqueue().getResult().get(10, TimeUnit.SECONDS);
        return ticket;
    }

    @Test public void disconnectCancelsRunningAndBlockedRevisionWhileOtherWorkSurvives() throws Exception {
        DeviceMetricFixture fixture = new DeviceMetricFixture();
        Snapshot.Scope b = new Snapshot.Scope(SCOPE.platform(), SCOPE.account(), "MO_PHONG-B", "MO_PHONG-page-B", 7);
        bind(fixture, b, ConnectionStatus.CONNECTED);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch cancelled = new CountDownLatch(1);
        MetricProvider provider = new MetricProvider() {
            @Override public Cancelable read(FollowerRequest r, FollowerMetricAdapter.ResultCallback cb) {
                if (r.channelId.equals(SCOPE.channelId()) && r.connectionRevision == SCOPE.connectionRevision()) {
                    started.countDown();
                    return cancelled::countDown;
                }
                return fixture.read(r, cb);
            }
            @Override public Cancelable read(PostRequest r, PostMetricAdapter.ResultCallback cb) {
                throw new AssertionError("unexpected post");
            }
        };
        MetricCollectionCoordinator coordinator = new MetricCollectionCoordinator(fixture.dao,
                FollowerResult.Source.MO_PHONG, provider, System::currentTimeMillis, () -> true);
        ExecutorService workers = Executors.newFixedThreadPool(2);
        WorkManagerTestInitHelper.initializeTestWorkManager(context, new Configuration.Builder()
                .setWorkerFactory(factory(coordinator)).setExecutor(workers).build());
        try {
            WorkManager wm = WorkManager.getInstance(context);
            TestDriver driver = WorkManagerTestInitHelper.getTestDriver(context);
            MetricCollectionWork work = new MetricCollectionWork(context, coordinator, System::currentTimeMillis);
            MetricCollectionWork.Ticket seed = queue(work, b);
            driver.setAllConstraintsMet(seed.workId());
            assertEquals("COMPLETE", finished(wm, seed.workId()).getString("state"));
            SnapshotDao.History cacheB = coordinator.cached(seed.job(), 0, Long.MAX_VALUE).history();
            assertEquals(1, cacheB.snapshots().size());
            assertEquals(1, cacheB.attempts().size());
            assertEquals(Long.valueOf(0), cacheB.lastGood().get(0).sample().value());

            MetricCollectionWork.Ticket running = queue(work, SCOPE);
            MetricCollectionWork.Ticket waiting = queue(work, SCOPE);
            MetricCollectionWork.Ticket other = queue(work, b);
            driver.setAllConstraintsMet(running.workId());
            assertTrue(started.await(5, TimeUnit.SECONDS));
            assertEquals(WorkInfo.State.RUNNING, wm.getWorkInfoById(running.workId()).get().getState());
            assertEquals(WorkInfo.State.BLOCKED, wm.getWorkInfoById(waiting.workId()).get().getState());
            Snapshot.Scope invalid = new Snapshot.Scope(SCOPE.platform(), SCOPE.account(), SCOPE.channelId(), SCOPE.externalAccountId(), 8);
            bind(fixture, invalid, ConnectionStatus.DISCONNECTED);
            Snapshot.Scope next = new Snapshot.Scope(SCOPE.platform(), SCOPE.account(), SCOPE.channelId(), SCOPE.externalAccountId(), 9);
            bind(fixture, next, ConnectionStatus.CONNECTED);
            MetricCollectionWork.Ticket fresh = queue(work, next);
            work.cancel(SCOPE.channelId(), SCOPE.connectionRevision()).getResult().get(10, TimeUnit.SECONDS);
            assertTrue(cancelled.await(5, TimeUnit.SECONDS));
            WorkInfo stopped = wm.getWorkInfoById(running.workId()).get();
            // The interrupted Worker can return its domain result before the tag operation completes.
            assertTrue(stopped.getState() == WorkInfo.State.CANCELLED || (stopped.getState() == WorkInfo.State.SUCCEEDED
                    && "CANCELLED".equals(stopped.getOutputData().getString("state"))));
            assertEquals(WorkInfo.State.CANCELLED, wm.getWorkInfoById(waiting.workId()).get().getState());
            assertEquals(cacheB, coordinator.cached(seed.job(), 0, Long.MAX_VALUE).history());
            driver.setAllConstraintsMet(other.workId());
            assertEquals("COMPLETE", finished(wm, other.workId()).getString("state"));
            driver.setAllConstraintsMet(fresh.workId());
            assertEquals("COMPLETE", finished(wm, fresh.workId()).getString("state"));
            assertEquals(2, coordinator.cached(other.job(), 0, Long.MAX_VALUE).history().snapshots().size());
            assertEquals(1, coordinator.cached(fresh.job(), 0, Long.MAX_VALUE).history().snapshots().size());
            report("A7 running=" + stopped.getState() + " domain=" + stopped.getOutputData().getString("state")
                    + " queued=CANCELLED; B7 snapshots=2; A9 snapshots=1");
        } finally {
            workers.shutdownNow();
            WorkManagerTestInitHelper.closeWorkDatabase();
        }
    }

    @Test public void restoresPostTargetsAndVerifiedPeriodFromWorkData() {
        Snapshot.Scope scope = new Snapshot.Scope(com.socialpilot.app.domain.contract.social.Platform.LINKEDIN,
                FollowerRequest.Account.LINKEDIN_MEMBER, "fixture", "urn:li:person:fixture", 4);
        PostRequest.Period period = new PostRequest.Period("2026-11-01", "2026-11-08", "UTC", "MO_PHONG");
        MetricJob job = MetricJob.fresh(17, scope, "202610", false, Collections.singletonList(
                new MetricJob.PostTarget("urn:li:share:0007", PostRequest.Query.MEMBER_COMMENT, period)));
        MetricJob copy = MetricCollectionWork.decode(MetricCollectionWork.encode(job));
        assertEquals(job.collectionId(), copy.collectionId());
        assertEquals(17, copy.collectionStartedAt());
        assertEquals(scope, copy.scope());
        assertFalse(copy.follower());
        assertEquals("urn:li:share:0007", copy.posts().get(0).postId());
        assertEquals(PostRequest.Query.MEMBER_COMMENT, copy.posts().get(0).query());
        assertEquals(period.end, copy.posts().get(0).period().end);
    }

    /** Invoke separately in two processes with -e sp045Phase queue/resume on an offline disposable AVD. */
    @Test public void offlineProcessRestart() throws Exception {
        String phase = InstrumentationRegistry.getArguments().getString("sp045Phase");
        Assume.assumeTrue("requires two externally controlled processes", phase != null);
        boolean disconnect = "true".equals(InstrumentationRegistry.getArguments().getString("sp045Disconnect"));
        MetricDeviceRunner.FixtureApplication app = (MetricDeviceRunner.FixtureApplication) context;
        WorkManager wm = WorkManager.getInstance(context);
        SharedPreferences marker = context.getSharedPreferences(disconnect ? "MO_PHONG-disconnect-restart"
                : "MO_PHONG-device-restart", Context.MODE_PRIVATE);
        ConnectivityManager network = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        assertNull("device must start offline", network.getActiveNetwork());
        if ("queue".equals(phase)) {
            MetricCollectionWork.Ticket t = app.container().metrics.manualRefresh(SCOPE, "v27.0", true, Collections.emptyList());
            t.enqueue().getResult().get(10, TimeUnit.SECONDS);
            assertEquals(WorkInfo.State.ENQUEUED, wm.getWorkInfoById(t.workId()).get().getState());
            assertEquals(0, app.fixture.calls);
            if (disconnect) {
                // Simulate death after invalidation and before the tag cancellation can run.
                Snapshot.Scope invalid = new Snapshot.Scope(SCOPE.platform(), SCOPE.account(), SCOPE.channelId(), SCOPE.externalAccountId(), 8);
                bind(app.fixture, invalid, ConnectionStatus.DISCONNECTED);
                assertTrue(marker.edit().putLong("invalidRevision", invalid.connectionRevision()).commit());
            }
            assertTrue(marker.edit().putString("work", t.workId().toString()).putString("id", t.job().collectionId())
                    .putLong("started", t.job().collectionStartedAt()).putInt("pid", Process.myPid()).commit());
            report("queued pid=" + Process.myPid() + " work=" + t.workId() + " collection=" + t.job().collectionId()
                    + " started=" + t.job().collectionStartedAt() + " calls=0");
        } else {
            assertEquals("resume", phase);
            assertNotEquals(marker.getInt("pid", -1), Process.myPid());
            UUID id = UUID.fromString(marker.getString("work", null));
            assertEquals(WorkInfo.State.ENQUEUED, wm.getWorkInfoById(id).get().getState());
            assertEquals(0, app.fixture.calls);
            if (disconnect) {
                long invalidRevision = marker.getLong("invalidRevision", -1);
                assertEquals(8, invalidRevision);
                Snapshot.Scope next = new Snapshot.Scope(SCOPE.platform(), SCOPE.account(), SCOPE.channelId(),
                        SCOPE.externalAccountId(), invalidRevision + 1);
                bind(app.fixture, next, ConnectionStatus.CONNECTED);
                shell("svc wifi enable");
                shell("svc data enable");
                Data stale = finished(wm, id);
                assertEquals("FAILED", stale.getString("state"));
                assertArrayEquals(new String[]{"CHANNEL_DISCONNECTED/RECONNECT"}, stale.getStringArray("errors"));
                assertEquals(marker.getString("id", null), stale.getString("resultCollection"));
                assertEquals(0, app.fixture.calls);
                SnapshotDao.History history = app.fixture.dao.read(next, FollowerResult.Source.MO_PHONG, 0, Long.MAX_VALUE);
                assertTrue(history.snapshots().isEmpty());
                assertTrue(history.attempts().isEmpty());
                MetricCollectionWork.Ticket fresh = queue(app.container().metrics, next);
                assertEquals("COMPLETE", finished(wm, fresh.workId()).getString("state"));
                assertEquals(1, app.fixture.calls);
                assertEquals(fresh.job().collectionId(), app.fixture.dao.read(next, FollowerResult.Source.MO_PHONG,
                        0, Long.MAX_VALUE).lastAttempt().key().collectionId());
                report("reconnected pid=" + Process.myPid() + " rejectedWork=" + id + " oldCalls=0 freshCalls=1");
                return;
            }
            shell("svc wifi enable");
            shell("svc data enable");
            Data data = finished(wm, id);
            assertEquals("COMPLETE", data.getString("state"));
            assertEquals(marker.getString("id", null), data.getString("resultCollection"));
            assertEquals(marker.getLong("started", -1), data.getLong("resultStarted", -2));
            Snapshot snap = app.fixture.dao.read(SCOPE, FollowerResult.Source.MO_PHONG, 0, Long.MAX_VALUE).snapshots().get(0);
            assertEquals(data.getString("resultCollection"), snap.key().collectionId());
            assertEquals(data.getLong("resultStarted", -1), snap.collectionStartedAt());
            assertEquals(1, app.fixture.calls);
            report("resumed pid=" + Process.myPid() + " work=" + id + " collection=" + snap.key().collectionId()
                    + " started=" + snap.collectionStartedAt() + " calls=1 snapshot=" + snap.snapshotId());
        }
    }
    private static Data finished(WorkManager wm, UUID id) throws Exception {
        long deadline = SystemClock.elapsedRealtime() + 90_000;
        WorkInfo info;
        do {
            info = wm.getWorkInfoById(id).get(5, TimeUnit.SECONDS);
            if (info.getState().isFinished()) break;
            SystemClock.sleep(100);
        } while (SystemClock.elapsedRealtime() < deadline);
        assertEquals(WorkInfo.State.SUCCEEDED, info.getState());
        return info.getOutputData();
    }
    private static void shell(String command) throws Exception {
        ParcelFileDescriptor fd = InstrumentationRegistry.getInstrumentation().getUiAutomation().executeShellCommand(command);
        try (FileInputStream in = new ParcelFileDescriptor.AutoCloseInputStream(fd)) { while (in.read() != -1) { } }
    }
    private static void report(String line) {
        Bundle b = new Bundle();
        b.putString("stream", line + "\n");
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
    }
}
