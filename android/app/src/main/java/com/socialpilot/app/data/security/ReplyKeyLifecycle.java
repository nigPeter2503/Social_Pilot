package com.socialpilot.app.data.security;

import java.util.Objects;
import javax.crypto.SecretKey;

/** Dedicated reply continuity. Lookup never creates or replaces a key. Single app process only. */
public final class ReplyKeyLifecycle {
    public enum Journal { EMPTY, PROVISIONING, READY }
    public enum Status { AVAILABLE, MISSING, CONTINUITY_LOST, UNAVAILABLE }
    public record Result(Status status, SecretKey key) {}
    public interface Store {
        Journal journal() throws Exception;
        void journal(Journal state) throws Exception;
        SecretKey existing() throws Exception;
        SecretKey create() throws Exception;
    }

    // Also serializes separate lifecycle instances using the same alias in this process.
    private static final Object LOCK = new Object();
    private final Store store;

    public ReplyKeyLifecycle(Store store) { this.store = Objects.requireNonNull(store); }

    /** expectedContinuity must include persisted DB/marker evidence, including restore detection. */
    public Result lookupExisting(boolean expectedContinuity) {
        synchronized (LOCK) {
            try {
                Journal state = store.journal();
                SecretKey key = store.existing();
                if (key == null) return result(expectedContinuity || state != Journal.EMPTY
                        ? Status.CONTINUITY_LOST : Status.MISSING);
                return state == Journal.READY ? new Result(Status.AVAILABLE, key)
                        : result(Status.UNAVAILABLE);
            } catch (Exception unavailable) { return result(Status.UNAVAILABLE); }
        }
    }

    /** Explicit first-install action only after the release owner proves no prior reply history.
     * Never call as fallback after lookup. A crash before key creation leaves continuity lost. */
    public Result provisionFirstInstall() {
        synchronized (LOCK) {
            try {
                Journal state = store.journal();
                SecretKey existing = store.existing();
                if (state == Journal.READY) return lookupExisting(true);
                if (state == Journal.PROVISIONING) {
                    if (existing == null) return result(Status.CONTINUITY_LOST);
                    // Complete the journal after a crash following successful creation; no rotation.
                    store.journal(Journal.READY);
                    return new Result(Status.AVAILABLE, existing);
                }
                if (existing != null) return result(Status.UNAVAILABLE);
                store.journal(Journal.PROVISIONING);
                SecretKey created = Objects.requireNonNull(store.create());
                store.journal(Journal.READY);
                return new Result(Status.AVAILABLE, created);
            } catch (Exception unavailable) { return result(Status.UNAVAILABLE); }
        }
    }

    private static Result result(Status status) { return new Result(status, null); }
}
