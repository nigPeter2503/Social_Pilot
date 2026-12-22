package com.socialpilot.app.data.remote.social;

import static org.junit.Assert.*;
import java.time.Instant;
import org.junit.Test;

public class BackendReplyClockTest {
    private static final Instant NOW = Instant.parse("2026-12-22T15:00:00Z");
    static final class Water implements BackendReplyClock.HighWater {
        Instant value;
        boolean failSave;
        public Instant load() { return value; }
        public void save(Instant utc) {
            if (failSave) throw new IllegalStateException();
            value = utc;
        }
    }
    private BackendReplyClock clock(Water water, Instant now) {
        return new BackendReplyClock(id -> new BackendReplyClock.Reading(
                BackendReplyClock.PROPOSED_CONTRACT, id, now), water);
    }

    @Test public void verifiedReadingPersistsHighWaterAcrossClientRestart() {
        Water water = new Water();
        assertEquals(NOW, clock(water, NOW).refresh().utc());
        assertEquals(BackendReplyClock.Status.VERIFIED, clock(water, NOW).refresh().status());
        assertEquals(NOW, water.value);
    }

    @Test public void missingBackendDoesNotReturnCachedTimeOrMachineTime() {
        Water water = new Water();
        water.value = NOW;
        var result = new BackendReplyClock(id -> { throw new java.io.IOException(); }, water).refresh();
        assertEquals(BackendReplyClock.Status.UNAVAILABLE, result.status());
        assertNull(result.utc());
        assertEquals(NOW, water.value);
    }

    @Test public void rollbackAfterRestartCannotLowerDurableHighWater() {
        Water water = new Water();
        clock(water, NOW).refresh();
        var result = clock(water, NOW.minusMillis(1)).refresh();
        assertEquals(BackendReplyClock.Status.ROLLBACK, result.status());
        assertNull(result.utc());
        assertEquals(NOW, water.value);
    }

    @Test public void wrongRequestOrContractCannotBecomeTrusted() {
        Water water = new Water();
        for (var reading : new BackendReplyClock.Reading[]{
                null, new BackendReplyClock.Reading("other", "request", NOW),
                new BackendReplyClock.Reading(BackendReplyClock.PROPOSED_CONTRACT, "old-request", NOW),
                new BackendReplyClock.Reading(BackendReplyClock.PROPOSED_CONTRACT, "request", null),
                new BackendReplyClock.Reading(BackendReplyClock.PROPOSED_CONTRACT, "request", Instant.EPOCH.minusMillis(1)),
                new BackendReplyClock.Reading(BackendReplyClock.PROPOSED_CONTRACT, "request", Instant.MAX)}) {
            var result = new BackendReplyClock(id -> reading, water, () -> "request").refresh();
            assertEquals(BackendReplyClock.Status.INVALID_RESPONSE, result.status());
            assertNull(result.utc());
            assertNull(water.value);
        }
    }

    @Test public void failedPersistenceWithholdsTrustedReading() {
        Water water = new Water();
        water.failSave = true;
        var result = clock(water, NOW).refresh();
        assertEquals(BackendReplyClock.Status.STORAGE_UNAVAILABLE, result.status());
        assertNull(result.utc());
    }

    @Test public void unreadableHighWaterDoesNotCallBackend() {
        BackendReplyClock.HighWater water = new BackendReplyClock.HighWater() {
            public Instant load() { throw new IllegalStateException(); }
            public void save(Instant utc) { fail(); }
        };
        assertEquals(BackendReplyClock.Status.STORAGE_UNAVAILABLE,
                new BackendReplyClock(id -> { throw new AssertionError(); }, water).refresh().status());
    }
}
