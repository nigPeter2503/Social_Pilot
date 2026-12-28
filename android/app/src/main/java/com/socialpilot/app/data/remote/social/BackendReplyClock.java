package com.socialpilot.app.data.remote.social;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.function.LongSupplier;
import java.util.function.Consumer;

/** Client for the proposed backend UTC contract. Not wired to production, no local-clock fallback.
 * Transport must validate the owner-approved HTTPS origin, TLS, status and response body. */
public final class BackendReplyClock {
    public static final String PROPOSED_CONTRACT = "reply-utc/1-proposal";
    public enum Status { VERIFIED, UNAVAILABLE, INVALID_RESPONSE, ROLLBACK, STORAGE_UNAVAILABLE, STALE, RECONCILIATION_REQUIRED }
    public record Reading(String contract, String requestId, Instant utc, long receivedNanos) {
        public Reading(String contract, String requestId, Instant utc) {
            this(contract, requestId, utc, System.nanoTime());
        }
    }
    /** A short-lived result, never a reusable cached wall clock. */
    public static final class Result {
        private final Status status;
        private final Instant utc;
        private final long receivedNanos;
        private final LongSupplier elapsed;
        private Result(Status status, Instant utc, long receivedNanos, LongSupplier elapsed) {
            this.status = status; this.utc = utc; this.receivedNanos = receivedNanos; this.elapsed = elapsed;
        }
        public Status status() {
            long age = elapsed.getAsLong() - receivedNanos;
            return status == Status.VERIFIED && (age < 0 || age >= 1_000_000_000L) ? Status.STALE : status;
        }
        public Instant utc() { return status() == Status.VERIFIED ? utc : null; }
    }
    public interface Transport { Reading read(String requestId) throws Exception; }
    public interface HighWater {
        /** Throw if continuity is unknown (including suspected restore), never return null for lost state. */
        Instant load() throws Exception;
        /** Durable commit; shared consumers must use one store/clock singleton. */
        void save(Instant utc) throws Exception;
    }
    /** Owner policy must reject unverified deployment/clock, forward jumps and unresolved restore. */
    public interface AcceptancePolicy { boolean accept(Instant previous, Instant next); }

    private final Transport transport;
    private final HighWater highWater;
    private final Supplier<String> requestIds;
    private final LongSupplier elapsed;
    private final AcceptancePolicy policy;

    public BackendReplyClock(Transport transport, HighWater highWater) {
        this(transport, highWater, () -> UUID.randomUUID().toString());
    }

    public BackendReplyClock(Transport transport, HighWater highWater, Supplier<String> requestIds) {
        this(transport, highWater, requestIds, System::nanoTime, (previous, next) -> true);
    }

    public BackendReplyClock(Transport transport, HighWater highWater, Supplier<String> requestIds,
                             LongSupplier elapsed, AcceptancePolicy policy) {
        this.transport = Objects.requireNonNull(transport);
        this.highWater = Objects.requireNonNull(highWater);
        this.requestIds = Objects.requireNonNull(requestIds);
        this.elapsed = Objects.requireNonNull(elapsed);
        this.policy = Objects.requireNonNull(policy);
    }

    /** Shared entry point for reply and agent cleanup. Runs on a background worker, never retries.
     * Consumer must apply the reading synchronously; deferred work must obtain a fresh reading. */
    public synchronized Status withTrustedTime(Consumer<Instant> consumer) {
        Objects.requireNonNull(consumer);
        Result result = refresh();
        Instant utc = result.utc();
        if (utc == null) return result.status();
        consumer.accept(utc);
        return Status.VERIFIED;
    }

    /** Fresh reading only; never returns the last cached time as current trusted time. */
    public synchronized Result refresh() {
        Instant previous;
        try { previous = highWater.load(); }
        catch (Exception unavailable) { return result(Status.STORAGE_UNAVAILABLE); }
        Reading reading;
        String requestId;
        try {
            requestId = requestIds.get();
            if (requestId == null || requestId.isBlank()) return result(Status.INVALID_RESPONSE);
            reading = transport.read(requestId);
        } catch (Exception unavailable) { return result(Status.UNAVAILABLE); }
        if (reading == null || !PROPOSED_CONTRACT.equals(reading.contract())
                || !requestId.equals(reading.requestId()) || reading.utc() == null
                || reading.utc().isBefore(Instant.EPOCH)) return result(Status.INVALID_RESPONSE);
        try { reading.utc().toEpochMilli(); }
        catch (ArithmeticException invalid) { return result(Status.INVALID_RESPONSE); }
        if (previous != null && reading.utc().isBefore(previous)) return result(Status.ROLLBACK);
        if (!fresh(reading)) return result(Status.STALE);
        try {
            if (!policy.accept(previous, reading.utc())) return result(Status.RECONCILIATION_REQUIRED);
        } catch (RuntimeException rejected) { return result(Status.RECONCILIATION_REQUIRED); }
        try { highWater.save(reading.utc()); }
        catch (Exception unavailable) { return result(Status.STORAGE_UNAVAILABLE); }
        if (!fresh(reading)) return result(Status.STALE);
        return new Result(Status.VERIFIED, reading.utc(), reading.receivedNanos(), elapsed);
    }

    private boolean fresh(Reading reading) {
        long age = elapsed.getAsLong() - reading.receivedNanos();
        return age >= 0 && age < 1_000_000_000L;
    }
    private Result result(Status status) { return new Result(status, null, 0, elapsed); }
}
