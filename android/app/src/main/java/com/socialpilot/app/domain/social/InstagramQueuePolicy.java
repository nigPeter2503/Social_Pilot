package com.socialpilot.app.domain.social;

import java.util.Objects;

/**
 * Pure next-step decisions for a single Instagram job. Stages describe evidence
 * observed by the caller, not additional Room states. No decision grants a send.
 */
public final class InstagramQueuePolicy {
    private InstagramQueuePolicy() {}

    public record Scope(String channelId, long revision) {
        public Scope {
            if (channelId == null || channelId.trim().isEmpty() || revision < 1) {
                throw new IllegalArgumentException("Invalid connection scope");
            }
        }
    }

    public enum Stage {
        NEW, CREATE_UNCERTAIN, CONTAINER_SAVED, PROCESSING, READY, CONTAINER_FAILED,
        DISPATCH_ACTIVE, INTERRUPTED, UNKNOWN, PUBLISHED_NO_ID,
        MEDIA_SAVED, OWNER_MISMATCH, VERIFIED, SUCCESS, REMOVED
    }

    public enum Eligibility {
        APPROVED, APPROVAL_CHANGED, RECONNECT, NO_PERMISSION, INVALID_IMAGE,
        MANUAL_PENDING, RETAINED_UNKNOWN, RETAINED_SUCCESS
    }

    /** Absolute deadlines for the current safe step. A new worker must restore its attempt count. */
    public record Retry(int attempts, int limit, long backoffUntil, long retryAfterUntil) {
        public Retry {
            if (attempts < 0 || limit < 1 || backoffUntil < 0 || retryAfterUntil < 0) {
                throw new IllegalArgumentException("Invalid retry budget");
            }
        }
    }

    /** A null current scope means disconnected. VERIFIED requires media ID, link and ownership. */
    public record Snapshot(Scope job, Scope current, Stage stage, Eligibility eligibility,
                           boolean online, Retry retry) {
        public Snapshot {
            Objects.requireNonNull(job);
            Objects.requireNonNull(stage);
            Objects.requireNonNull(eligibility);
            Objects.requireNonNull(retry);
        }
    }

    public enum Action {
        STOP_STALE, STOP_DONE, RECONCILE, WAIT_FOR_OWNER, REQUIRE_CONNECTION,
        REQUIRE_PERMISSION, REQUIRE_APPROVAL, FIX_IMAGE, CHECK_CONTAINER,
        WAIT_NETWORK, WAIT_BACKOFF, RETRY_LIMIT, CREATE_CONTAINER, READ_CONTAINER,
        CLAIM_AND_PUBLISH, READ_LINK, COMPLETE
    }

    public record Decision(Action action, long resumeAt) {
        private Decision(Action action) {
            this(action, 0);
        }
    }

    public static Decision decide(Snapshot input, long now) {
        if (!input.job.equals(input.current)) return new Decision(Action.STOP_STALE);
        // Evidence of dispatch takes precedence over retry deadlines and later edits.
        return switch (input.stage) {
            case REMOVED -> new Decision(Action.STOP_STALE);
            case SUCCESS -> new Decision(Action.STOP_DONE);
            case VERIFIED -> new Decision(Action.COMPLETE);
            case DISPATCH_ACTIVE -> new Decision(Action.WAIT_FOR_OWNER);
            case CREATE_UNCERTAIN, INTERRUPTED, UNKNOWN, PUBLISHED_NO_ID, OWNER_MISMATCH ->
                    new Decision(Action.RECONCILE);
            case CONTAINER_FAILED -> new Decision(Action.CHECK_CONTAINER);
            case MEDIA_SAVED -> networkStep(input, now, Action.READ_LINK);
            case NEW -> networkStep(input, now, Action.CREATE_CONTAINER);
            case CONTAINER_SAVED, PROCESSING -> networkStep(input, now, Action.READ_CONTAINER);
            // The caller must still win claimForDispatch for this exact version and
            // container. A lost claim or a restarted worker must never issue the POST.
            case READY -> networkStep(input, now, Action.CLAIM_AND_PUBLISH);
        };
    }

    private static Decision networkStep(Snapshot input, long now, Action next) {
        if (input.eligibility == Eligibility.RECONNECT) return new Decision(Action.REQUIRE_CONNECTION);
        if (input.eligibility == Eligibility.NO_PERMISSION) return new Decision(Action.REQUIRE_PERMISSION);
        if (next != Action.READ_LINK) {
            switch (input.eligibility) {
                case APPROVAL_CHANGED -> { return new Decision(Action.REQUIRE_APPROVAL); }
                case INVALID_IMAGE -> { return new Decision(Action.FIX_IMAGE); }
                case MANUAL_PENDING, RETAINED_UNKNOWN -> { return new Decision(Action.RECONCILE); }
                case RETAINED_SUCCESS -> { return new Decision(Action.STOP_DONE); }
                case APPROVED -> { /* Continue to the retry budget. */ }
                default -> throw new IllegalStateException("Unexpected eligibility");
            }
        }
        Retry retry = input.retry;
        if (retry.attempts >= retry.limit) return new Decision(Action.RETRY_LIMIT);
        if (!input.online) return new Decision(Action.WAIT_NETWORK);
        long deadline = Math.max(retry.backoffUntil, retry.retryAfterUntil);
        return deadline > now ? new Decision(Action.WAIT_BACKOFF, deadline) : new Decision(next);
    }
}
