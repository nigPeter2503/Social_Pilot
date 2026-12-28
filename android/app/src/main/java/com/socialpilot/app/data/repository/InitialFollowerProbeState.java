package com.socialpilot.app.data.repository;

import java.util.Objects;

/** Durable local probe control metadata, never a measurement or provider authorization. */
public record InitialFollowerProbeState(String attemptId, Status status, Long retryAfterAt) {
    public enum Status { PENDING, RETRYABLE, FAILED }
    public InitialFollowerProbeState {
        if (attemptId == null || attemptId.isBlank()) throw new IllegalArgumentException("Missing probe attempt");
        Objects.requireNonNull(status);
        if (retryAfterAt != null && (retryAfterAt < 0 || status != Status.RETRYABLE))
            throw new IllegalArgumentException("Invalid probe retry deadline");
    }
}
