package com.socialpilot.app.core;

import androidx.test.platform.app.InstrumentationRegistry;
import androidx.work.ListenableWorker;
import androidx.work.testing.TestListenableWorkerBuilder;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.local.snapshot.RoomSnapshotDao;
import com.socialpilot.app.data.remote.social.DeviceMetricFixture;
import com.socialpilot.app.data.repository.metrics.MetricJob;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

/** Normal production builder/Worker; the unassigned Snapshot slot must stay closed. */
public class ProductionMetricWiringDeviceTest {
    @Test public void sharedV6KeepsCommentsAndReportsUnavailableSnapshotWithoutCollecting() {
        SocialPilotApplication app = (SocialPilotApplication) InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getApplicationContext();
        AppContainer container = app.container();
        assertEquals(6, container.database.getOpenHelper().getWritableDatabase().getVersion());
        assertEquals("socialpilot.db", new java.io.File(container.database.getOpenHelper().getDatabaseName()).getName());
        assertNotNull(container.publishedPosts);
        assertNotNull(container.comments());
        assertFalse(container.database instanceof RoomSnapshotDao.Schema);
        assertNull(container.snapshots);
        MetricJob job = MetricJob.fresh(System.currentTimeMillis(), DeviceMetricFixture.SCOPE,
                "v27.0", true, Collections.emptyList());
        MetricCollectionWorker worker = TestListenableWorkerBuilder.from(app, MetricCollectionWorker.class)
                .setInputData(MetricCollectionWork.encode(job)).build();
        ListenableWorker.Result result = worker.doWork();
        assertTrue(result instanceof ListenableWorker.Result.Success);
        assertEquals("DEPENDENCIES_UNAVAILABLE", ((ListenableWorker.Result.Success) result).getOutputData().getString("state"));
        assertEquals(job.collectionId(), ((ListenableWorker.Result.Success) result).getOutputData().getString("resultCollection"));
        assertThrows(IllegalStateException.class, () -> container.metrics.scheduleDailyFollower(job.scope(), job.apiVersion()));
    }
}
