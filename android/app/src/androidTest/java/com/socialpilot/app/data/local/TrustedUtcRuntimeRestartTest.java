package com.socialpilot.app.data.local;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.remote.social.BackendReplyClock;
import com.socialpilot.app.data.remote.social.BackendReplyClock.Status;
import com.socialpilot.app.data.security.AndroidReplyKeyStore;
import com.socialpilot.app.data.security.ReplyKeyLifecycle;
import java.security.KeyStore;
import java.time.Instant;
import java.util.Arrays;
import org.junit.Test;

/**
 * Run with {@code -e utcPhase seed}, force-stop, {@code stopped}, {@code adb reboot}, then {@code rebooted}.
 * Real uptime, boot count, Room file and Keystore. The backend answers with the device wall clock, no network.
 */
public final class TrustedUtcRuntimeRestartTest {
    private static final String ALIAS = "qa.utc.restart", DATABASE = ALIAS + ".db";
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

    @Test public void highWaterAndKeySurviveAStopButAReallyRebootedClockStaysClosed() throws Exception {
        String phase = InstrumentationRegistry.getArguments().getString("utcPhase", "");
        assumeTrue("Explicit QA phase required", context.getPackageName().startsWith("com.socialpilot.app.qa.")
                && Arrays.asList("seed", "stopped", "rebooted").contains(phase));
        var journal = context.getSharedPreferences(ALIAS, Context.MODE_PRIVATE);
        var platform = KeyStore.getInstance("AndroidKeyStore");
        platform.load(null);
        if (phase.equals("seed")) clean(platform);
        AppDatabase room = AppDatabase.open(context, DATABASE);
        try {
            var device = TrustedUtcStore.device(context);
            var db = room.getOpenHelper().getWritableDatabase();
            var runtime = new TrustedUtcRuntime(db, id -> new BackendReplyClock.Reading(
                    BackendReplyClock.PROPOSED_CONTRACT, id, Instant.now(), device.elapsedRealtimeNanos()), device,
                    new AndroidReplyKeyStore(ALIAS, journal), new TrustedUtcStore.Limits(2_000, 86_400_000), "qa");
            assertEquals(ReplyKeyLifecycle.Status.AVAILABLE, runtime.openKey().status());
            Instant saved = runtime.highWater().load();
            assertNotNull(saved);
            if (phase.equals("seed")) return;
            assertEquals(phase.equals("stopped") ? Status.VERIFIED : Status.RECONCILIATION_REQUIRED,
                    runtime.clock().refresh().status());
            Instant now = runtime.highWater().load();
            assertTrue(phase.equals("stopped") ? now.isAfter(saved) : now.equals(saved));
        } finally {
            room.close();
            if (phase.equals("rebooted")) clean(platform);
        }
    }

    private void clean(KeyStore platform) throws Exception {
        context.deleteDatabase(DATABASE);
        platform.deleteEntry(ALIAS);
        assertTrue(context.getSharedPreferences(ALIAS, Context.MODE_PRIVATE).edit().clear().commit());
    }
}
