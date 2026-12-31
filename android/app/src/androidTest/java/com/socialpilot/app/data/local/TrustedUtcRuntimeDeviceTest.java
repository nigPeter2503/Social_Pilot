package com.socialpilot.app.data.local;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.ai.pipeline.RoomAgentStore;
import com.socialpilot.app.data.remote.social.BackendReplyClock;
import com.socialpilot.app.data.remote.social.BackendReplyClock.Status;
import com.socialpilot.app.data.repository.commentai.ReplyRuntimeFactory;
import com.socialpilot.app.data.security.AndroidReplyKeyStore;
import com.socialpilot.app.data.security.ReplyKeyLifecycle;
import com.socialpilot.app.data.security.ReplyKeyLifecycle.Journal;
import java.security.KeyStore;
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Real Room file, Android Keystore key and journal preferences; only the backend and device clocks are fixtures. */
public final class TrustedUtcRuntimeDeviceTest {
    private static final long T0 = Instant.parse("2026-12-31T00:00:00Z").toEpochMilli();
    private static final long DAY = 86_400_000;
    /** Values the backend owner fixed for RC tests on 30/12/2026. Production stays null. */
    private static final TrustedUtcStore.Limits RC = new TrustedUtcStore.Limits(2_000, DAY);
    /** One row of every table that holds a keyed identity or quota. */
    private static final String[] KEYED_ROWS = {
            "reply_attempts VALUES('a','key','target','d',1,1,1,'h','UNKNOWN')",
            "reply_claims VALUES('key','target','a',1,'UNKNOWN')",
            "reply_receipts VALUES('a','d','r','NOT_CHECKED')",
            "auto_reply_attempts VALUES('a','c',1,1,'{}')",
            "quota_buckets VALUES('n','FACEBOOK','PAGE','o','2026-12-31','Asia/Ho_Chi_Minh',0,0)",
            "quota_reservations VALUES('a','n','FACEBOOK','PAGE','o','2026-12-31','Asia/Ho_Chi_Minh','USED')",
            "retired_reply_markers VALUES('key','UNKNOWN',1)",
            "reply_cleanup_attempts VALUES('c',1,'a','key')"};
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final String alias = "qa.utc." + UUID.randomUUID(), name = alias + ".db";
    private SharedPreferences journal;
    private KeyStore platform;
    private AppDatabase room;
    private SupportSQLiteDatabase db;
    private TrustedUtcRuntime runtime;
    private long elapsedMs = 50_000, wallMs = T0, backendMs = T0;
    private Integer boot = 7;
    private int calls;
    private Runnable duringRequest = () -> { };

    @Before public void open() throws Exception {
        assumeTrue("QA package required", context.getPackageName().startsWith("com.socialpilot.app.qa."));
        journal = context.getSharedPreferences(alias, Context.MODE_PRIVATE);
        platform = KeyStore.getInstance("AndroidKeyStore");
        platform.load(null);
        restart();
    }

    @After public void close() throws Exception {
        if (room != null) room.close();
        context.deleteDatabase(name);
        if (platform != null) platform.deleteEntry(alias);
        if (journal != null) journal.edit().clear().commit();
    }

    private void restart() { restart(RC, keys()); }
    private AndroidReplyKeyStore keys() { return new AndroidReplyKeyStore(alias, journal); }

    /** A new process: every object is rebuilt from the files, preferences and Keystore. */
    private void restart(TrustedUtcStore.Limits limits, ReplyKeyLifecycle.Store keyStore) {
        if (room != null) room.close();
        room = AppDatabase.open(context, name);
        db = room.getOpenHelper().getWritableDatabase();
        runtime = new TrustedUtcRuntime(db, id -> {
            calls++;
            duringRequest.run();
            elapsedMs += 100;
            return new BackendReplyClock.Reading(BackendReplyClock.PROPOSED_CONTRACT, id,
                    Instant.ofEpochMilli(backendMs), elapsedMs * 1_000_000);
        }, new TrustedUtcStore.Device() {
            @Override public long elapsedRealtimeNanos() { return elapsedMs * 1_000_000; }
            @Override public long wallMs() { return wallMs; }
            @Override public Integer bootCount() { return boot; }
        }, keyStore, limits, limits == null ? null : "qa");
    }

    private void pass(long ms) { elapsedMs += ms; wallMs += ms; backendMs += ms; }
    private long highWater() {
        try (var row = db.query("SELECT utcMs FROM trusted_utc")) { return row.moveToFirst() ? row.getLong(0) - T0 : -1; }
    }
    private String state() throws Exception { return keys().journal() + "/" + platform.containsAlias(alias); }
    private void assertKey(ReplyKeyLifecycle.Status expected, ReplyKeyLifecycle.Result actual) {
        assertEquals(expected, actual.status());
        assertEquals(expected == ReplyKeyLifecycle.Status.AVAILABLE, actual.key() != null);
    }
    private static byte[] tag(SecretKey key) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(key);
        return mac.doFinal(new byte[]{1, 2, 3});
    }

    /** The ordinary first start, checked at the moment the key is created. */
    private byte[] install() throws Exception {
        var saved = new long[]{-2};
        restart(RC, new Forwarding(keys()) {
            @Override public SecretKey create() throws Exception { saved[0] = highWater(); return super.create(); }
        });
        var first = runtime.openKey();
        assertKey(ReplyKeyLifecycle.Status.AVAILABLE, first);
        assertEquals("The high-water must be durable before the key exists", 0, saved[0]);
        return tag(first.key());
    }

    @Test public void highWaterIsSavedBeforeTheKeyAndBothSurviveRestart() throws Exception {
        byte[] first = install();
        assertEquals("READY/true", state());
        restart();
        assertArrayEquals(first, tag(runtime.openKey().key()));
        assertEquals("An existing key needs no request", 1, calls);
        pass(3_600_000);
        assertEquals(Status.VERIFIED, runtime.clock().refresh().status());
        assertEquals(3_600_000, highWater());
    }

    @Test public void closedPolicyNeitherAsksForTimeNorCreatesAKey() throws Exception {
        restart(null, keys());
        assertKey(ReplyKeyLifecycle.Status.MISSING, runtime.openKey());
        assertEquals(Status.RECONCILIATION_REQUIRED, runtime.prune(utc -> fail("closed")));
        assertEquals(Status.UNAVAILABLE, runtime.clock().refresh().status());
        assertEquals(0, calls);
        assertEquals("EMPTY/false", state());
        assertEquals(-1, highWater());
        assertNull(runtime.policyRevision());
    }

    @Test public void limitsAndPolicyRevisionBelongTogether() {
        for (Object[] wrong : new Object[][]{{RC, null}, {RC, " "}, {null, "qa"}}) {
            assertThrows(IllegalArgumentException.class, () -> new TrustedUtcRuntime(db, id -> null,
                    TrustedUtcStore.device(context), keys(), (TrustedUtcStore.Limits) wrong[0], (String) wrong[1]));
        }
    }

    @Test public void refusedOrUnsavedFirstSampleCreatesNoKey() throws Exception {
        backendMs = wallMs + DAY + 1;
        assertKey(ReplyKeyLifecycle.Status.MISSING, runtime.openKey());
        assertEquals("EMPTY/false", state());
        backendMs = wallMs;
        db.execSQL("CREATE TRIGGER fail_utc BEFORE INSERT ON trusted_utc BEGIN SELECT RAISE(ABORT,'fixture'); END");
        assertKey(ReplyKeyLifecycle.Status.MISSING, runtime.openKey());
        assertEquals("EMPTY/false", state());
        db.execSQL("DROP TRIGGER fail_utc");
        assertKey(ReplyKeyLifecycle.Status.AVAILABLE, runtime.openKey());
    }

    @Test public void lostHighWaterWithTheRealKeyStaysClosed() throws Exception {
        install();
        db.execSQL("DELETE FROM trusted_utc");
        int before = calls;
        assertEquals(Status.STORAGE_UNAVAILABLE, runtime.clock().refresh().status());
        assertEquals(Status.STORAGE_UNAVAILABLE, runtime.prune(utc -> fail("lost high-water")));
        assertEquals("No request before continuity is known", before, calls);
        assertEquals(-1, highWater());
    }

    @Test public void lostDatabaseWithTheRealKeyIsNotAFirstInstall() throws Exception {
        install();
        room.close(); room = null;
        assertTrue(context.deleteDatabase(name));
        restart();
        assertEquals(Status.STORAGE_UNAVAILABLE, runtime.clock().refresh().status());
        assertEquals(1, calls);
        journal.edit().clear().commit();
        assertEquals("The Keystore entry alone is history", Status.STORAGE_UNAVAILABLE, runtime.clock().refresh().status());
        assertKey(ReplyKeyLifecycle.Status.UNAVAILABLE, runtime.openKey());
        platform.deleteEntry(alias);
        keys().journal(Journal.READY);
        assertEquals("The journal alone is history", Status.STORAGE_UNAVAILABLE, runtime.clock().refresh().status());
        assertKey(ReplyKeyLifecycle.Status.CONTINUITY_LOST, runtime.openKey());
        assertEquals("READY/false", state());
        assertEquals(1, calls);
    }

    @Test public void unreadableKeyHistoryClosesTheClock() throws Exception {
        restart(RC, new Forwarding(keys()) {
            @Override public SecretKey existing() throws Exception { throw new java.security.KeyStoreException("fixture"); }
        });
        assertEquals(Status.STORAGE_UNAVAILABLE, runtime.clock().refresh().status());
        assertKey(ReplyKeyLifecycle.Status.UNAVAILABLE, runtime.openKey());
        assertEquals(0, calls);
        assertEquals("EMPTY/false", state());
    }

    @Test public void lostKeyBesideKeyedRowsIsNeverReplaced() throws Exception {
        install();
        platform.deleteEntry(alias);
        assertKey(ReplyKeyLifecycle.Status.CONTINUITY_LOST, runtime.openKey());
        journal.edit().clear().commit();
        db.execSQL("PRAGMA foreign_keys=OFF");
        for (String insert : KEYED_ROWS) {
            db.execSQL("INSERT INTO " + insert);
            assertKey(ReplyKeyLifecycle.Status.CONTINUITY_LOST, runtime.openKey());
            assertEquals(insert, "EMPTY/false", state());
            db.execSQL("DELETE FROM " + insert.substring(0, insert.indexOf(' ')));
        }
        assertEquals(1, calls);
    }

    /** Clock and key must agree on what counts as history when the high-water, key and journal are all gone. */
    @Test public void keyedRowsAloneCloseBothTheClockAndTheKey() throws Exception {
        db.execSQL("INSERT INTO reply_cleanup_pending VALUES('c',1,NULL,'RECONCILE_REQUIRED')");
        db.execSQL("INSERT INTO reply_cleanup_attempts VALUES('c',1,'a','key')");
        assertHistoryClosesEverything("reply_cleanup_attempts");
        db.execSQL("DELETE FROM reply_cleanup_attempts");
        db.execSQL("PRAGMA foreign_keys=OFF");
        for (String insert : KEYED_ROWS) {
            db.execSQL("INSERT INTO " + insert);
            assertHistoryClosesEverything(insert);
            db.execSQL("DELETE FROM " + insert.substring(0, insert.indexOf(' ')));
        }
        assertKey(ReplyKeyLifecycle.Status.AVAILABLE, runtime.openKey());
    }

    private void assertHistoryClosesEverything(String rows) throws Exception {
        assertKey(ReplyKeyLifecycle.Status.CONTINUITY_LOST, runtime.openKey());
        assertEquals(rows, Status.STORAGE_UNAVAILABLE, runtime.clock().refresh().status());
        assertEquals(rows, 0, calls);
        assertEquals(rows, -1, highWater());
        assertEquals(rows, "EMPTY/false", state());
    }

    @Test public void rebootBeforeTheKeyWaitsForReconciliation() throws Exception {
        assertEquals(Status.VERIFIED, runtime.clock().refresh().status());
        restart();
        boot = 8; elapsedMs = 90_000; wallMs = backendMs = T0 + DAY;
        assertKey(ReplyKeyLifecycle.Status.MISSING, runtime.openKey());
        assertEquals("EMPTY/false", state());
        assertEquals("The old high-water must stay", 0, highWater());
        assertEquals(Status.RECONCILIATION_REQUIRED, runtime.prune(utc -> fail("rebooted")));
    }

    @Test public void rebootKeepsTheKeyReadableButTheClockClosed() throws Exception {
        byte[] first = install();
        restart();
        boot = 8; elapsedMs = 90_000; wallMs = backendMs = T0 + DAY;
        assertArrayEquals(first, tag(runtime.openKey().key()));
        assertEquals(Status.RECONCILIATION_REQUIRED, runtime.clock().refresh().status());
        assertEquals(0, highWater());
    }

    @Test public void missingBootCountAcceptsOnlyTheFirstSample() throws Exception {
        boot = null;
        assertKey(ReplyKeyLifecycle.Status.AVAILABLE, runtime.openKey());
        pass(1_000);
        assertEquals(Status.RECONCILIATION_REQUIRED, runtime.clock().refresh().status());
        assertEquals(Status.RECONCILIATION_REQUIRED, runtime.prune(utc -> fail("unknown boot")));
        assertEquals(0, highWater());
    }

    @Test public void stopAfterCreatingTheKeyFinishesTheSameKey() throws Exception {
        restart(RC, new Forwarding(keys()) {
            @Override public void journal(Journal next) throws Exception {
                if (next == Journal.READY) throw new IllegalStateException("process stopped");
                super.journal(next);
            }
        });
        assertKey(ReplyKeyLifecycle.Status.UNAVAILABLE, runtime.openKey());
        assertEquals("PROVISIONING/true", state());
        byte[] created = tag(keys().existing());
        restart();
        assertArrayEquals(created, tag(runtime.openKey().key()));
        assertEquals("READY/true", state());
    }

    @Test public void stopBeforeCreatingTheKeyNeedsReconciliation() throws Exception {
        restart(RC, new Forwarding(keys()) {
            @Override public SecretKey create() { throw new IllegalStateException("process stopped"); }
        });
        assertKey(ReplyKeyLifecycle.Status.UNAVAILABLE, runtime.openKey());
        restart();
        assertKey(ReplyKeyLifecycle.Status.CONTINUITY_LOST, runtime.openKey());
        assertEquals("PROVISIONING/false", state());
    }

    @Test public void concurrentFirstOpensShareOneKey() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        try {
            var gate = new CountDownLatch(1);
            Callable<byte[]> open = () -> { gate.await(); return tag(runtime.openKey().key()); };
            var tasks = Arrays.asList(pool.submit(open), pool.submit(open));
            gate.countDown();
            assertArrayEquals(tasks.get(0).get(), tasks.get(1).get());
        } finally { pool.shutdownNow(); }
    }

    /** API 23: the waiting caller could never have its own second sample accepted. */
    @Test public void callerWaitingForTheFirstKeyReceivesItWithoutAnotherSample() throws Exception {
        boot = null;
        var pool = Executors.newSingleThreadExecutor();
        var waiting = new java.util.concurrent.atomic.AtomicReference<java.util.concurrent.Future<ReplyKeyLifecycle.Result>>();
        try {
            duringRequest = () -> {
                if (waiting.get() != null) return;
                var thread = new Thread[1];
                var started = new CountDownLatch(1);
                waiting.set(pool.submit(() -> { thread[0] = Thread.currentThread(); started.countDown(); return runtime.openKey(); }));
                try {
                    started.await();
                    // The second caller has seen MISSING and is now held at the clock.
                    for (int held = 0, tries = 0; held < 10 && tries < 500; tries++, Thread.sleep(10))
                        held = thread[0].getState() == Thread.State.BLOCKED ? held + 1 : 0;
                    assertEquals(Thread.State.BLOCKED, thread[0].getState());
                } catch (InterruptedException stopped) { throw new IllegalStateException(stopped); }
            };
            var first = runtime.openKey();
            assertKey(ReplyKeyLifecycle.Status.AVAILABLE, first);
            var second = waiting.get().get(10, java.util.concurrent.TimeUnit.SECONDS);
            assertKey(ReplyKeyLifecycle.Status.AVAILABLE, second);
            assertArrayEquals(tag(first.key()), tag(second.key()));
            assertEquals(1, calls);
        } finally { pool.shutdownNow(); }
    }

    @Test public void agentMarkerLeavesExactlyThirtyDaysAfterTheFirstDisconnect() throws Exception {
        RoomAgentStore agent = RoomAgentStore.bind(room, null);
        agent.forgetChannel("timed", 1, Instant.ofEpochMilli(T0));
        agent.forgetChannel("untimed", 1);
        assertEquals("A timed marker without a high-water is lost continuity", Status.STORAGE_UNAVAILABLE,
                runtime.prune(agent::pruneRetired));
        db.execSQL("DELETE FROM agent_retired WHERE channelId='timed'");
        assertFalse("An untimed marker never expires", agent.hasTimedRetirement());
        assertEquals("Cleanup never takes the first sample", Status.RECONCILIATION_REQUIRED, runtime.prune(agent::pruneRetired));
        assertEquals(0, calls);
        install();
        agent = RoomAgentStore.bind(room, null);
        agent.forgetChannel("timed", 1, Instant.ofEpochMilli(T0));
        assertTrue(agent.hasTimedRetirement());
        pass(30 * DAY - 1);
        assertEquals(Status.VERIFIED, runtime.prune(agent::pruneRetired));
        assertEquals("timed,untimed", markers());
        pass(1);
        assertEquals(Status.VERIFIED, runtime.prune(agent::pruneRetired));
        assertEquals("untimed", markers());
    }

    private String markers() {
        try (var row = db.query("SELECT group_concat(channelId) FROM (SELECT channelId FROM agent_retired ORDER BY channelId)")) {
            row.moveToFirst();
            return row.getString(0);
        }
    }

    @Test public void theAppSharesOneClosedRuntime() {
        var app = ((SocialPilotApplication) context.getApplicationContext()).container();
        TrustedUtcRuntime shared = app.trustedUtc();
        assertSame(shared, app.trustedUtc());
        assertNull("Production limits need the owner's decision", shared.policyRevision());
        assertKey(ReplyKeyLifecycle.Status.MISSING, shared.openKey());
        assertEquals(Status.UNAVAILABLE, shared.clock().refresh().status());
        try (var row = app.database.getOpenHelper().getReadableDatabase().query("SELECT 1 FROM trusted_utc")) {
            assertFalse("A closed gate stores no high-water", row.moveToFirst());
        }
        var inputs = new ReplyRuntimeFactory.ClockInputs(shared.clock(), shared.highWater(), shared.policyRevision());
        assertNull(inputs.policyRevision());
        assertEquals("EMPTY", context.getSharedPreferences(ReplyRuntimeFactory.KEY_CONTINUITY_PREFERENCES,
                Context.MODE_PRIVATE).getString(ReplyRuntimeFactory.KEY_ALIAS, "EMPTY"));
    }

    private static class Forwarding implements ReplyKeyLifecycle.Store {
        private final ReplyKeyLifecycle.Store real;
        Forwarding(ReplyKeyLifecycle.Store real) { this.real = real; }
        @Override public Journal journal() throws Exception { return real.journal(); }
        @Override public void journal(Journal state) throws Exception { real.journal(state); }
        @Override public SecretKey existing() throws Exception { return real.existing(); }
        @Override public SecretKey create() throws Exception { return real.create(); }
    }
}
