package com.socialpilot.app.core;
import com.socialpilot.app.data.local.AppDatabase;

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

/** Normal production builder/Worker; unknown scopes are rejected before provider IO. */
public class ProductionMetricWiringDeviceTest {
    @Test public void sharedV7KeepsCommentsAndRejectsUnknownScopeWithoutCollecting() {
        SocialPilotApplication app = (SocialPilotApplication) InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getApplicationContext();
        AppContainer container = app.container();
        assertEquals(AppDatabase.VERSION, container.database.getOpenHelper().getWritableDatabase().getVersion());
        assertEquals("socialpilot.db", new java.io.File(container.database.getOpenHelper().getDatabaseName()).getName());
        assertNotNull(container.publishedPosts);
        assertNotNull(container.comments());
        assertTrue(container.database instanceof RoomSnapshotDao.Schema);
        assertNotNull(container.snapshots);
        assertNotNull(container.metrics.coordinator);
        MetricJob job = MetricJob.fresh(System.currentTimeMillis(), DeviceMetricFixture.SCOPE,
                "v27.0", true, Collections.emptyList());
        MetricCollectionWorker worker = TestListenableWorkerBuilder.from(app, MetricCollectionWorker.class)
                .setInputData(MetricCollectionWork.encode(job)).build();
        ListenableWorker.Result result = worker.doWork();
        assertTrue(result instanceof ListenableWorker.Result.Success);
        assertEquals("FAILED", ((ListenableWorker.Result.Success) result).getOutputData().getString("state"));
        assertTrue(((ListenableWorker.Result.Success) result).getOutputData().getBoolean("gap", false));
        assertEquals(job.collectionId(), ((ListenableWorker.Result.Success) result).getOutputData().getString("resultCollection"));
    }
}
