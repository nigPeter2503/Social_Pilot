package com.socialpilot.app.data.remote.social;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/** Client for the proposed backend UTC contract. Not wired to production, no local-clock fallback.
 * Transport must validate the owner-approved HTTPS origin, TLS, status and response body. */
public final class BackendReplyClock {
    public static final String PROPOSED_CONTRACT = "reply-utc/1-proposal";
    public enum Status { VERIFIED, UNAVAILABLE, INVALID_RESPONSE, ROLLBACK, STORAGE_UNAVAILABLE }
    public record Reading(String contract, String requestId, Instant utc) {}
    public record Result(Status status, Instant utc) {}
    public interface Transport { Reading read(String requestId) throws Exception; }
    public interface HighWater {
        Instant load() throws Exception;
        void save(Instant utc) throws Exception;
    }

    private final Transport transport;
    private final HighWater highWater;
    private final Supplier<String> requestIds;

    public BackendReplyClock(Transport transport, HighWater highWater) {
        this(transport, highWater, () -> UUID.randomUUID().toString());
    }

    public BackendReplyClock(Transport transport, HighWater highWater, Supplier<String> requestIds) {
        this.transport = Objects.requireNonNull(transport);
        this.highWater = Objects.requireNonNull(highWater);
        this.requestIds = Objects.requireNonNull(requestIds);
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
        try { highWater.save(reading.utc()); }
        catch (Exception unavailable) { return result(Status.STORAGE_UNAVAILABLE); }
        return new Result(Status.VERIFIED, reading.utc());
    }

    private static Result result(Status status) { return new Result(status, null); }
}
