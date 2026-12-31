package com.socialpilot.app.data.local;

import android.content.Context;
import android.os.SystemClock;
import android.provider.Settings;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.socialpilot.app.data.remote.social.BackendReplyClock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Durable high-water and acceptance rule for the one UTC clock shared by reply, quota and agent cleanup.
 * It also wraps the transport, because the comparison needs the monotonic time and round trip of the same
 * sample. {@link BackendReplyClock} serializes load, read, accept and save, so one pending sample is enough.
 * There is no reset: replacing a lost or rejected high-water is a confirmed reconciliation, not app logic.
 */
public final class TrustedUtcStore implements BackendReplyClock.Transport, BackendReplyClock.HighWater,
        BackendReplyClock.AcceptancePolicy {
    /** Production thresholds belong to the backend owner. */
    public record Limits(long jumpToleranceMs, long wallToleranceMs) {
        public Limits {
            if (jumpToleranceMs < 0 || wallToleranceMs < 0) throw new IllegalArgumentException("Invalid UTC limits");
        }
    }

    public interface Device {
        long elapsedRealtimeNanos();
        /** Only ever used to refuse a sample, never to approve one. */
        long wallMs();
        /** Null when the device cannot report it (API 23). */
        Integer bootCount();
    }

    /** True when a reply key or its journal exists. A key is provisioned only after the first saved sample. */
    public interface KeyHistory { boolean exists() throws Exception; }

    /**
     * Rows holding identities made with the reply key, or quota spent under it. The clock and the key use
     * this one list, so neither can treat as a first installation what the other calls lost continuity.
     */
    private static final String[] KEYED_ROWS = {"reply_attempts", "reply_claims", "reply_receipts",
            "auto_reply_attempts", "quota_buckets", "quota_reservations", "retired_reply_markers",
            "reply_cleanup_attempts"};
    /** Further rows that need trusted time, but no key. Drafts and untimed disconnects are not proof. */
    private static final String[] TIMED_ROWS = {"reply_cleanup_pending WHERE firstDisconnectUtcMs IS NOT NULL",
            "agent_retired WHERE firstDisconnectUtcMs IS NOT NULL"};

    private record Sample(long utcMs, long elapsedMs, long rttMs, Integer boot) {}

    private final SupportSQLiteDatabase db;
    private final BackendReplyClock.Transport transport;
    private final Device device;
    private final KeyHistory keys;
    private final Limits limits;
    private final BackendReplyClock clock;
    private Sample pending;

    /** @param limits null until the owner fixes production thresholds: every sample is then refused. */
    public TrustedUtcStore(SupportSQLiteDatabase db, BackendReplyClock.Transport transport, Device device,
                           KeyHistory keys, Limits limits) {
        this.db = Objects.requireNonNull(db);
        this.transport = Objects.requireNonNull(transport);
        this.device = Objects.requireNonNull(device);
        this.keys = Objects.requireNonNull(keys);
        this.limits = limits;
        clock = new BackendReplyClock(this, this, () -> UUID.randomUUID().toString(), device::elapsedRealtimeNanos, this);
    }

    /** The only clock of this store. Every consumer must share it. */
    public BackendReplyClock clock() { return clock; }

    /** Null only for a proven first installation. An empty table with any reply history is lost continuity. */
    @Override public Instant load() throws Exception {
        pending = null;
        Sample stored = stored();
        if (stored != null) return Instant.ofEpochMilli(stored.utcMs);
        if (keys.exists() || hasKeyedRows(db) || anyRow(db, TIMED_ROWS)) {
            throw new IllegalStateException("UTC_CONTINUITY_UNKNOWN");
        }
        return null;
    }

    static boolean hasKeyedRows(SupportSQLiteDatabase db) { return anyRow(db, KEYED_ROWS); }

    private static boolean anyRow(SupportSQLiteDatabase db, String[] sources) {
        for (String rows : sources) {
            try (var row = db.query("SELECT 1 FROM " + rows + " LIMIT 1")) {
                if (row.moveToFirst()) return true;
            }
        }
        return false;
    }

    @Override public BackendReplyClock.Reading read(String requestId) throws Exception {
        long sent = device.elapsedRealtimeNanos();
        BackendReplyClock.Reading reading = transport.read(requestId);
        if (reading == null || reading.utc() == null || reading.receivedNanos() < sent) return null;
        long rtt = (reading.receivedNanos() - sent + 999_999) / 1_000_000;
        pending = new Sample(reading.utc().toEpochMilli(), reading.receivedNanos() / 1_000_000, rtt, device.bootCount());
        return reading;
    }

    @Override public boolean accept(Instant previous, Instant next) {
        Sample now = pending;
        if (limits == null || now == null || next.toEpochMilli() != now.utcMs) return false;
        Sample old = stored();
        if ((old == null) != (previous == null)) return false;
        if (old == null) return Math.abs(now.utcMs - device.wallMs()) <= limits.wallToleranceMs;
        if (!sameBoot(old, now)) return false;
        long drift = (now.utcMs - old.utcMs) - (now.elapsedMs - old.elapsedMs);
        return Math.abs(drift) <= limits.jumpToleranceMs + old.rttMs + now.rttMs;
    }

    /**
     * Monotonic time proves continuity only inside one boot, and only a reported boot count identifies it.
     * After a reboot, or when the count is missing (API 23), device time is no independent proof: reconcile.
     */
    private static boolean sameBoot(Sample old, Sample now) {
        return old.boot != null && old.boot.equals(now.boot) && now.elapsedMs >= old.elapsedMs;
    }

    @Override public void save(Instant utc) {
        Sample now = pending;
        pending = null;
        if (now == null || utc.toEpochMilli() != now.utcMs) throw new IllegalStateException("UTC sample mismatch");
        db.beginTransaction();
        try {
            Sample old = stored();
            if (old != null && old.utcMs > now.utcMs) throw new IllegalStateException("UTC high-water moved");
            db.execSQL("INSERT OR REPLACE INTO trusted_utc(id,utcMs,elapsedRealtimeMs,rttMs,bootCount) VALUES(1,?,?,?,?)",
                    new Object[]{now.utcMs, now.elapsedMs, now.rttMs, now.boot});
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    private Sample stored() {
        try (var row = db.query("SELECT utcMs,elapsedRealtimeMs,rttMs,bootCount FROM trusted_utc WHERE id=1")) {
            return row.moveToFirst() ? new Sample(row.getLong(0), row.getLong(1), row.getLong(2),
                    row.isNull(3) ? null : row.getInt(3)) : null;
        }
    }

    public static Device device(Context context) {
        var resolver = context.getApplicationContext().getContentResolver();
        return new Device() {
            @Override public long elapsedRealtimeNanos() { return SystemClock.elapsedRealtimeNanos(); }
            @Override public long wallMs() { return System.currentTimeMillis(); }
            @Override public Integer bootCount() {
                int count = Settings.Global.getInt(resolver, "boot_count", -1);
                return count < 0 ? null : count;
            }
        };
    }
}
