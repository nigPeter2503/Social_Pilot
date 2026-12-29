package com.socialpilot.app.core;
import com.socialpilot.app.data.local.AppDatabase;

import static org.junit.Assert.*;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.work.ListenableWorker;
import androidx.work.testing.TestListenableWorkerBuilder;
import com.socialpilot.app.SocialPilotApplication;
import org.junit.Test;

/** Must run with the normal application/runner, never CommentDeviceRunner's fixture application. */
public final class ProductionCommentWiringDeviceTest {
    @Test public void applicationProvidesProductionRepositoryToWorker() {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationContext();
        assertTrue(app instanceof SocialPilotApplication);
        AppContainer container = ((SocialPilotApplication) app).container();
        assertNotNull(container.publishedPosts);
        assertSame(container.comments(), ((CommentSyncWorker.Provider) app).comments());
        assertEquals("socialpilot.db", new java.io.File(container.database.getOpenHelper()
                .getWritableDatabase().getPath()).getName());
        assertEquals(AppDatabase.VERSION, container.database.getOpenHelper().getWritableDatabase().getVersion());
        CommentSyncWorker worker = TestListenableWorkerBuilder.from(app, CommentSyncWorker.class).build();
        ListenableWorker.Result outcome = worker.doWork();
        assertTrue(outcome instanceof ListenableWorker.Result.Failure);
        assertEquals("INVALID_WORK", ((ListenableWorker.Result.Failure) outcome).getOutputData().getString("state"));
    }
}
