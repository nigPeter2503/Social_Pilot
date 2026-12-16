package com.socialpilot.app.domain.social;

import org.junit.Test;

import static com.socialpilot.app.domain.social.InstagramQueuePolicy.*;
import static com.socialpilot.app.domain.social.InstagramQueuePolicy.Action.*;
import static org.junit.Assert.*;

public class InstagramQueuePolicyTest {
    private static final Scope A = new Scope("page-a", 1);
    private static final Scope B = new Scope("page-b", 1);
    private static final Scope RECONNECTED = new Scope("page-a", 2);
    private static final Retry FIRST = new Retry(0, 4, 0, 0);
    private final FakeWorker worker = new FakeWorker();

    // Each call reads a new snapshot. Only the simulated DAO can grant a single dispatch.
    private static final class FakeWorker {
        Scope current = A;
        Eligibility eligibility = Eligibility.APPROVED;
        boolean online = true;
        Retry retry = FIRST;
        long now = 100;
        int creates, publishes, reads;
        boolean claimed;

        Decision run(Stage stage) {
            Decision decision = decide(new Snapshot(A, current, stage, eligibility, online, retry), now);
            switch (decision.action()) {
                case CREATE_CONTAINER -> creates++;
                case CLAIM_AND_PUBLISH -> {
                    if (!claimed) {
                        claimed = true;
                        publishes++;
                    }
                }
                case READ_CONTAINER, READ_LINK -> reads++;
                default -> { }
            }
            return decision;
        }
    }

    @Test public void q01_duplicateReadySnapshotsStillNeedOneWinningClaim() {
        assertEquals(CLAIM_AND_PUBLISH, worker.run(Stage.READY).action());
        worker.run(Stage.READY);
        assertEquals(WAIT_FOR_OWNER, worker.run(Stage.DISPATCH_ACTIVE).action());
        assertEquals(1, worker.publishes);
    }

    @Test public void q02_offlineWaitsForConnectivityBeforeCreating() {
        worker.online = false;
        assertEquals(WAIT_NETWORK, worker.run(Stage.NEW).action());
        assertEquals(0, worker.creates);
        worker.online = true;
        assertEquals(CREATE_CONTAINER, worker.run(Stage.NEW).action());
        assertEquals(1, worker.creates);
    }

    @Test public void q03_restartWithSavedContainerOnlyPolls() {
        assertEquals(READ_CONTAINER, worker.run(Stage.CONTAINER_SAVED).action());
        assertEquals(READ_CONTAINER, worker.run(Stage.PROCESSING).action());
        assertEquals(2, worker.reads);
        assertEquals(0, worker.creates);
        assertEquals(0, worker.publishes);
    }

    @Test public void q04_createTimeoutOrFailedCheckpointNeverRecreates() {
        assertEquals(RECONCILE, worker.run(Stage.CREATE_UNCERTAIN).action());
        assertEquals(0, worker.creates);
        assertEquals(0, worker.publishes);
    }

    @Test public void q05_revalidateBeforeDispatch() {
        worker.eligibility = Eligibility.APPROVAL_CHANGED;
        assertEquals(REQUIRE_APPROVAL, worker.run(Stage.READY).action());
        worker.current = RECONNECTED;
        assertEquals(STOP_STALE, worker.run(Stage.READY).action());
        assertEquals(0, worker.publishes);
    }

    @Test public void q06_interruptedOrUnknownDispatchOverridesRetry() {
        worker.retry = new Retry(4, 4, 500, 800);
        for (Stage stage : new Stage[]{Stage.INTERRUPTED, Stage.UNKNOWN}) {
            assertEquals(RECONCILE, worker.run(stage).action());
            assertEquals(RECONCILE, worker.run(stage).action());
        }
        assertEquals(0, worker.publishes);
    }

    @Test public void q07_knownMediaSurvivesEditAndLinkFailure() {
        worker.eligibility = Eligibility.APPROVAL_CHANGED;
        assertEquals(READ_LINK, worker.run(Stage.MEDIA_SAVED).action());
        worker.retry = new Retry(1, 4, 200, 0);
        assertEquals(WAIT_BACKOFF, worker.run(Stage.MEDIA_SAVED).action());
        worker.now = 200;
        assertEquals(READ_LINK, worker.run(Stage.MEDIA_SAVED).action());
        assertEquals(COMPLETE, worker.run(Stage.VERIFIED).action());
        assertEquals(2, worker.reads);
        assertEquals(0, worker.publishes);
    }

    @Test public void q08_laterDeadlineWinsAndLimitSurvivesRestart() {
        worker.retry = new Retry(2, 4, 150, 400);
        assertEquals(new Decision(WAIT_BACKOFF, 400), worker.run(Stage.PROCESSING));
        worker.retry = new Retry(3, 4, 500, 200);
        assertEquals(new Decision(WAIT_BACKOFF, 500), worker.run(Stage.PROCESSING));
        worker.now = 500;
        assertEquals(READ_CONTAINER, worker.run(Stage.PROCESSING).action());
        worker.retry = new Retry(4, 4, 0, 0);
        assertEquals(RETRY_LIMIT, worker.run(Stage.PROCESSING).action());
        assertEquals(RETRY_LIMIT, worker.run(Stage.MEDIA_SAVED).action());
        assertEquals(1, worker.reads);
    }

    @Test public void q09_permanentErrorsHaveSpecificActions() {
        worker.eligibility = Eligibility.RECONNECT;
        assertEquals(REQUIRE_CONNECTION, worker.run(Stage.MEDIA_SAVED).action());
        worker.eligibility = Eligibility.NO_PERMISSION;
        assertEquals(REQUIRE_PERMISSION, worker.run(Stage.READY).action());
        worker.eligibility = Eligibility.INVALID_IMAGE;
        assertEquals(FIX_IMAGE, worker.run(Stage.NEW).action());
        worker.eligibility = Eligibility.APPROVED;
        assertEquals(CHECK_CONTAINER, worker.run(Stage.CONTAINER_FAILED).action());
        assertEquals(0, worker.creates + worker.publishes);
    }

    @Test public void q10_retiredScopeCannotAcceptLateCallbackOrAffectOtherChannel() {
        for (Scope scope : new Scope[]{null, B, RECONNECTED}) {
            worker.current = scope;
            for (Stage stage : Stage.values()) assertEquals(STOP_STALE, worker.run(stage).action());
        }
        assertEquals(CREATE_CONTAINER, decide(new Snapshot(B, B, Stage.NEW,
                Eligibility.APPROVED, true, FIRST), 100).action());
        assertEquals(0, worker.creates + worker.reads + worker.publishes);
    }

    @Test public void q11_missingMediaOrWrongOwnerNeverCompletes() {
        assertEquals(RECONCILE, worker.run(Stage.PUBLISHED_NO_ID).action());
        assertEquals(RECONCILE, worker.run(Stage.OWNER_MISMATCH).action());
        assertEquals(0, worker.publishes);
    }

    @Test public void q12_manualAndDisconnectEvidenceFenceNewSubmissions() {
        assertEquals(STOP_DONE, worker.run(Stage.SUCCESS).action());
        assertEquals(STOP_STALE, worker.run(Stage.REMOVED).action());
        for (Eligibility block : new Eligibility[]{Eligibility.MANUAL_PENDING,
                Eligibility.RETAINED_UNKNOWN, Eligibility.RETAINED_SUCCESS}) {
            worker.eligibility = block;
            assertEquals(block == Eligibility.RETAINED_SUCCESS ? STOP_DONE : RECONCILE,
                    worker.run(Stage.NEW).action());
            worker.run(Stage.READY);
        }
        assertEquals(0, worker.creates + worker.publishes);
    }
}
