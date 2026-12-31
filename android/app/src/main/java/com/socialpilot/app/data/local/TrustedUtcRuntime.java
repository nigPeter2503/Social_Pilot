package com.socialpilot.app.data.local;

import androidx.sqlite.db.SupportSQLiteDatabase;
import com.socialpilot.app.data.remote.social.BackendReplyClock;
import com.socialpilot.app.data.security.ReplyKeyLifecycle;
import java.io.IOException;
import java.time.Instant;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * The one trusted clock, high-water and reply key of the app, shared by reply, quota and marker cleanup.
 * Without an approved policy nothing leaves the device and nothing is stored. There is no reset here:
 * a lost high-water or key, a reboot and an unknown boot count all wait for a confirmed reconciliation.
 */
public final class TrustedUtcRuntime {
    /** Rows holding identities made with the reply key, or quota spent under it. A new key would orphan them. */
    private static final String[] KEYED_ROWS = {"reply_attempts", "reply_claims", "reply_receipts",
            "auto_reply_attempts", "quota_buckets", "quota_reservations", "retired_reply_markers",
            "reply_cleanup_attempts"};

    private final SupportSQLiteDatabase db;
    private final ReplyKeyLifecycle.Store keyStore;
    private final ReplyKeyLifecycle keys;
    private final TrustedUtcStore store;
    private final String policyRevision;

    /** @param limits and policyRevision are both null until the owner opens the production gate. */
    public TrustedUtcRuntime(SupportSQLiteDatabase db, BackendReplyClock.Transport transport,
                             TrustedUtcStore.Device device, ReplyKeyLifecycle.Store keyStore,
                             TrustedUtcStore.Limits limits, String policyRevision) {
        if (policyRevision != null && policyRevision.trim().isEmpty() || (limits == null) != (policyRevision == null)) {
            throw new IllegalArgumentException("UTC limits and policy revision belong together");
        }
        this.db = Objects.requireNonNull(db);
        this.keyStore = Objects.requireNonNull(keyStore);
        this.policyRevision = policyRevision;
        keys = new ReplyKeyLifecycle(keyStore);
        Objects.requireNonNull(transport);
        // A consumer that calls the clock directly must not reach the network before approval either.
        store = new TrustedUtcStore(db, limits != null ? transport : id -> {
            throw new IOException("UTC policy not approved");
        }, device,
                () -> keyStore.journal() != ReplyKeyLifecycle.Journal.EMPTY || keyStore.existing() != null, limits);
    }

    public BackendReplyClock clock() { return store.clock(); }
    public BackendReplyClock.HighWater highWater() { return store; }
    /** Null while the gate is closed. */
    public String policyRevision() { return policyRevision; }

    /** Reads only. A missing key next to rows made with it is lost continuity, never a first installation. */
    public ReplyKeyLifecycle.Result lookupKey() {
        boolean keyed;
        try { keyed = hasKeyedRows(); }
        catch (RuntimeException unreadable) {
            return new ReplyKeyLifecycle.Result(ReplyKeyLifecycle.Status.UNAVAILABLE, null);
        }
        return keys.lookupExisting(keyed);
    }

    /**
     * Returns the existing key, or creates the first one. Creation runs inside a verified reading, so the
     * high-water is already saved: a key without a high-water always means lost data. Worker thread only.
     */
    public ReplyKeyLifecycle.Result openKey() {
        ReplyKeyLifecycle.Result found = lookupKey();
        if (policyRevision == null || !mayProvision(found)) return found;
        synchronized (clock()) {
            // Another caller may have created the key while this one waited for the clock.
            var opened = new ReplyKeyLifecycle.Result[]{lookupKey()};
            if (mayProvision(opened[0])) clock().withTrustedTime(utc -> opened[0] = keys.provisionFirstInstall());
            return opened[0];
        }
    }

    /** First installation, or a stop between creating the key and marking it ready. */
    private boolean mayProvision(ReplyKeyLifecycle.Result found) {
        if (found.status() == ReplyKeyLifecycle.Status.MISSING) return true;
        if (found.status() != ReplyKeyLifecycle.Status.UNAVAILABLE) return false;
        try { return keyStore.journal() == ReplyKeyLifecycle.Journal.PROVISIONING && !hasKeyedRows(); }
        catch (Exception unreadable) { return false; }
    }

    /** Retention needs two trusted readings: one already saved and a fresh one now. Worker thread only. */
    public BackendReplyClock.Status prune(Consumer<Instant> work) {
        Objects.requireNonNull(work);
        if (policyRevision == null) return BackendReplyClock.Status.RECONCILIATION_REQUIRED;
        synchronized (clock()) {
            try {
                if (store.load() == null) return BackendReplyClock.Status.RECONCILIATION_REQUIRED;
            } catch (Exception unavailable) { return BackendReplyClock.Status.STORAGE_UNAVAILABLE; }
            return clock().withTrustedTime(work);
        }
    }

    private boolean hasKeyedRows() {
        for (String table : KEYED_ROWS) {
            try (var row = db.query("SELECT 1 FROM " + table + " LIMIT 1")) {
                if (row.moveToFirst()) return true;
            }
        }
        return false;
    }
}
