package com.socialpilot.app.data.local;

import static org.junit.Assert.*;

import android.content.Context;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.remote.social.BackendReplyClock;
import com.socialpilot.app.data.remote.social.BackendReplyClock.Status;
import java.time.Instant;
import java.util.UUID;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Real Room 12 file, controlled device clocks, no network. */
public final class TrustedUtcStoreDeviceTest {
    private static final long T0 = Instant.parse("2026-12-28T00:00:00Z").toEpochMilli();
    private static final long HOUR = 3_600_000, RTT = 100;
    private static final TrustedUtcStore.Limits LIMITS = new TrustedUtcStore.Limits(2_000, 24 * HOUR);
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final String name = "trusted-utc-" + UUID.randomUUID() + ".db";
    private AppDatabase room;
    private SupportSQLiteDatabase db;
    private long elapsedMs = 50_000, wallMs = T0, backendMs = T0;
    private Integer boot = 7;
    private boolean key;
    private int calls;

    @Before public void open() { room = AppDatabase.open(context, name); db = room.getOpenHelper().getWritableDatabase(); }
    @After public void close() { room.close(); context.deleteDatabase(name); }

    private BackendReplyClock clock(TrustedUtcStore.Limits limits) {
        var device = new TrustedUtcStore.Device() {
            @Override public long elapsedRealtimeNanos() { return elapsedMs * 1_000_000; }
            @Override public long wallMs() { return wallMs; }
            @Override public Integer bootCount() { return boot; }
        };
        return new TrustedUtcStore(db, id -> {
            calls++;
            elapsedMs += RTT;
            return new BackendReplyClock.Reading(BackendReplyClock.PROPOSED_CONTRACT, id, Instant.ofEpochMilli(backendMs),
                    elapsedMs * 1_000_000);
        }, device, () -> key, limits).clock();
    }
    private Status refresh() { return clock(LIMITS).refresh().status(); }
    private void assertRefusedWithoutChange(String reason) {
        String saved = row();
        var used = new int[1];
        assertEquals(reason, Status.RECONCILIATION_REQUIRED, clock(LIMITS).withTrustedTime(utc -> used[0]++));
        assertEquals("No consumer may run: " + reason, 0, used[0]);
        assertEquals("The high-water must stay: " + reason, saved, row());
    }
    private void pass(long ms) { elapsedMs += ms; wallMs += ms; backendMs += ms; }
    private String row() {
        try (var c = db.query("SELECT utcMs-" + T0 + ",elapsedRealtimeMs,rttMs,bootCount FROM trusted_utc")) {
            if (!c.moveToFirst()) return "empty";
            return c.getLong(0) + "/" + c.getLong(1) + "/" + c.getLong(2) + "/" + (c.isNull(3) ? "null" : c.getString(3));
        }
    }

    @Test public void firstInstallSavesTheWholeSampleAndSurvivesReopen() {
        assertEquals(Status.VERIFIED, refresh());
        assertEquals("0/50100/100/7", row());
        room.close(); open();
        pass(HOUR);
        assertEquals(Status.VERIFIED, refresh());
        assertEquals(HOUR + "/3650200/100/7", row());
    }

    @Test public void anyTimedReplyHistoryWithoutHighWaterStaysClosed() {
        db.execSQL("PRAGMA foreign_keys=OFF");
        for (String insert : new String[]{
                "reply_attempts VALUES('a','key','target','d',1,1,1,'h','UNKNOWN')",
                "reply_claims VALUES('key','target','a',1,'UNKNOWN')",
                "reply_receipts VALUES('a','d','r','NOT_CHECKED')",
                "auto_reply_attempts VALUES('a','c',1,1,'{}')",
                "quota_buckets VALUES('n','FACEBOOK','PAGE','o','2026-12-28','Asia/Ho_Chi_Minh',0,0)",
                "quota_reservations VALUES('a','n','FACEBOOK','PAGE','o','2026-12-28','Asia/Ho_Chi_Minh','USED')",
                "retired_reply_markers VALUES('key','UNKNOWN',1)",
                "reply_cleanup_pending VALUES('c',1,1,'TTL_PENDING')",
                "agent_retired VALUES('c',1,1)"}) {
            db.execSQL("INSERT INTO " + insert);
            assertEquals(insert, Status.STORAGE_UNAVAILABLE, refresh());
            db.execSQL("DELETE FROM " + insert.substring(0, insert.indexOf(' ')));
        }
        key = true;
        assertEquals(Status.STORAGE_UNAVAILABLE, refresh());
        assertEquals("No request may leave before continuity is known", 0, calls);
        assertEquals("empty", row());
        key = false;
        assertEquals(Status.VERIFIED, refresh());
    }

    @Test public void draftsAndUntimedDisconnectsDoNotBlockAFirstInstall() {
        db.execSQL("INSERT INTO reply_drafts VALUES('d','c',1,'{}',1,1,'typed offline')");
        db.execSQL("INSERT INTO reply_cleanup_pending VALUES('c',1,NULL,'INVALIDATED')");
        db.execSQL("INSERT INTO agent_retired VALUES('c',1,NULL)");
        assertEquals(Status.VERIFIED, refresh());
    }

    @Test public void sameBootAcceptsOnlyTimeThatMatchesTheMonotonicClock() {
        assertEquals(Status.VERIFIED, refresh());
        pass(HOUR); backendMs += 2_000;
        assertEquals(Status.VERIFIED, refresh());
        String saved = row();
        pass(HOUR); backendMs += 2_500;
        assertEquals(Status.RECONCILIATION_REQUIRED, refresh());
        backendMs -= 5_000;
        assertEquals("Slow backend time is refused too", Status.RECONCILIATION_REQUIRED, refresh());
        wallMs = backendMs + 90 * 24 * HOUR;
        backendMs = wallMs;
        assertEquals("Device time never approves a jump", Status.RECONCILIATION_REQUIRED, refresh());
        assertEquals(saved, row());
    }

    @Test public void rollbackNeverLowersTheHighWater() {
        assertEquals(Status.VERIFIED, refresh());
        String saved = row();
        backendMs -= 1;
        assertEquals(Status.ROLLBACK, refresh());
        assertEquals(saved, row());
    }

    @Test public void rebootAlwaysNeedsReconciliation() {
        assertEquals(Status.VERIFIED, refresh());
        boot = 8; elapsedMs = 90_000; wallMs += 48 * HOUR; backendMs = wallMs + 24 * HOUR;
        assertRefusedWithoutChange("device and backend time jumped ahead together");
        backendMs = wallMs;
        assertRefusedWithoutChange("device time equal to backend time is not independent proof");
        elapsedMs = 50_100; wallMs = backendMs = T0 + RTT;
        assertRefusedWithoutChange("deltas match by chance but the boot differs");
    }

    @Test public void unknownBootAlwaysNeedsReconciliation() {
        boot = null;
        assertEquals(Status.VERIFIED, refresh());
        assertEquals("0/50100/100/null", row());
        elapsedMs = 51_000; wallMs = T0 + 48 * HOUR; backendMs = T0 + 1_000;
        assertRefusedWithoutChange("uptime passed the stored mark and the drift is zero");
        elapsedMs = 10_000; wallMs = backendMs = T0 + HOUR;
        assertRefusedWithoutChange("uptime went back");
        boot = 7; elapsedMs = 51_000; wallMs = backendMs = T0 + 1_000;
        assertRefusedWithoutChange("the stored sample has no boot count");
    }

    @Test public void aBootCountThatDisappearsNeedsReconciliation() {
        assertEquals(Status.VERIFIED, refresh());
        boot = null; pass(1_000);
        assertRefusedWithoutChange("the new sample has no boot count");
        boot = 7;
        assertEquals("The same boot is still provable", Status.VERIFIED, refresh());
    }

    @Test public void implausibleFirstSampleIsNotStored() {
        backendMs = wallMs + 24 * HOUR + 1;
        assertEquals(Status.RECONCILIATION_REQUIRED, refresh());
        assertEquals("empty", row());
    }

    @Test public void missingOwnerLimitsRefuseEverySample() {
        assertEquals(Status.RECONCILIATION_REQUIRED, clock(null).refresh().status());
        assertEquals("empty", row());
    }

    @Test public void failedCommitWithholdsTheTime() {
        db.execSQL("CREATE TRIGGER fail_utc BEFORE INSERT ON trusted_utc BEGIN SELECT RAISE(ABORT,'fixture'); END");
        var used = new int[1];
        assertEquals(Status.STORAGE_UNAVAILABLE, clock(LIMITS).withTrustedTime(utc -> used[0]++));
        assertEquals(0, used[0]);
        assertEquals("empty", row());
    }

    @Test public void realDeviceReportsUsableClocks() {
        var device = TrustedUtcStore.device(context);
        assertTrue(device.elapsedRealtimeNanos() > 0);
        if (android.os.Build.VERSION.SDK_INT >= 24) assertNotNull(device.bootCount());
    }
}
