package com.socialpilot.app.core;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.work.*;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.local.AppDatabase;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import static org.junit.Assert.*;

/** Three separate process invocations: seed (ordinary), inspect (isolated), cleanup (ordinary). QA only. */
public final class MetricStartupIsolationDeviceTest {
    private static final String TAG = "sp045-isolation-marker";
    private Context qa() {
        assertEquals("true", InstrumentationRegistry.getArguments().getString("sp045QaIsolation"));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("com.socialpilot.app", context.getPackageName());
        return context;
    }
    @Test public void seed() throws Exception {
        Context context = qa();
        var app = (SocialPilotApplication) context.getApplicationContext();
        app.container().io.submit(() -> {}).get(10, TimeUnit.SECONDS);
        AppDatabase db = AppDatabase.open(context);
        try {
            db.getOpenHelper().getWritableDatabase().execSQL("INSERT INTO publish_jobs (jobId,channelId,briefId,approvedVersionId,connectionRevision,createdAt,state)"
                    + " VALUES ('sp045-isolation','qa-missing','qa-brief','qa-version',1,1,'QUEUED')");
        } finally { db.close(); }
        WorkManager.getInstance(context).enqueue(new OneTimeWorkRequest.Builder(Marker.class).addTag(TAG)
                .setInitialDelay(1, TimeUnit.DAYS).build()).getResult().get(10, TimeUnit.SECONDS);
        int unfinished = 0;
        for (WorkInfo work : WorkManager.getInstance(context).getWorkInfosByTag(TAG).get())
            if (!work.getState().isFinished()) unfinished++;
        // Canceled historical records remain until normal WorkManager retention; never prune them for a PASS.
        assertEquals(1, unfinished);
    }
    @Test public void inspect() throws Exception {
        Context context = qa();
        assertEquals(MetricLiveRunner.IsolatedApplication.class, context.getApplicationContext().getClass());
        assertTrue(WorkManager.getInstance(context).getWorkInfosByTag(TAG).get().isEmpty());
        var inventory = MetricInventory.read(context);
        assertEquals(1, inventory.get("pendingPublishJobs").getAsInt());
        assertFalse(context.getSharedPreferences(TAG, 0).getBoolean("ran", false));
    }
    @Test public void cleanup() throws Exception {
        Context context = qa();
        WorkManager.getInstance(context).cancelAllWorkByTag(TAG).getResult().get(10, TimeUnit.SECONDS);
        AppDatabase db = AppDatabase.open(context);
        try {
            db.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM publish_jobs WHERE jobId='sp045-isolation'");
        } finally { db.close(); }
    }
    public static final class Marker extends Worker {
        public Marker(@NonNull Context context, @NonNull WorkerParameters params) { super(context, params); }
        @NonNull @Override public Result doWork() {
            getApplicationContext().getSharedPreferences(TAG, 0).edit().putBoolean("ran", true).commit();
            return Result.failure();
        }
    }
}
