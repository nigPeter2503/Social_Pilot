package com.socialpilot.app.data.repository.comment;

import com.socialpilot.app.data.local.comment.*;
import com.socialpilot.app.data.local.publishedpost.PublishedPostScope;
import com.socialpilot.app.data.local.publishedpost.SimulatedCommentStore;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.domain.contract.Cancelable;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.crypto.spec.SecretKeySpec;
import org.junit.Test;
import static org.junit.Assert.*;

/** Real coordinator/listener locking, local offline completion, no HTTP or device state. */
public class InboxRefreshConcurrencyTest {
    private CommentPageRequest query() {
        return new CommentPageRequest(CommentPageRequest.Account.FACEBOOK_PAGE, "fixture-channel", 1,
                "fixture-account", "fixture-post", CommentPageRequest.Target.POST, "fixture-post", null,
                CommentPageRequest.Query.FB_TOPLEVEL, 2, null, "v27.0", null);
    }
    private static void await(CountDownLatch latch) {
        try { assertTrue("barrier timed out", latch.await(5, TimeUnit.SECONDS)); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new AssertionError(e); }
    }
    @Test(timeout = 15000) public void cancelDuringCoordinatorCompletionDoesNotDeadlockOrCancelOtherConsumer() throws Exception {
        var q = query();
        var store = new SimulatedCommentStore();
        store.seed(new PublishedPostScope(q.platform, q.account.type, q.channelId, 1, q.externalAccountId), q.postId);
        var codec = new CommentCursorCodec(new SecretKeySpec(new byte[16], "AES"));
        var cache = new CommentCache(CommentPageWriter.forSimulation(store, codec));
        List<Runnable> work = new ArrayList<>();
        var coordinator = new CommentSyncCoordinator(cache, ignored -> { throw new AssertionError("No provider"); },
                () -> 1000L, () -> false, work::add, 1);
        CountDownLatch delivering = new CountDownLatch(1), releaseCompletion = new CountDownLatch(1);
        CountDownLatch cancelEntered = new CountDownLatch(1);
        AtomicInteger changes = new AtomicInteger(), otherChanges = new AtomicInteger();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        var batch = InboxRefresh.start(Collections.singletonList(q), (request, callback) -> {
            Cancelable listener = coordinator.refresh(request, result -> {
                // The actual coordinator owns its listener monitor while entering this callback.
                delivering.countDown(); await(releaseCompletion); callback.complete(result);
            });
            return () -> { cancelEntered.countDown(); listener.cancel(); };
        }, changes::incrementAndGet);
        coordinator.refresh(q, result -> {
            assertEquals(CommentSyncCoordinator.State.OFFLINE, result.state()); otherChanges.incrementAndGet();
        });
        assertEquals(1, work.size());
        Thread completion = new Thread(() -> { try { work.get(0).run(); } catch (Throwable t) { failure.set(t); } }, "refresh-completion");
        Thread cancel = new Thread(() -> { try { batch.cancel(); } catch (Throwable t) { failure.set(t); } }, "refresh-cancel");
        // A failing pre-fix run must not strand the test JVM on the intentionally reproduced monitor cycle.
        completion.setDaemon(true); cancel.setDaemon(true);
        try {
            completion.start(); await(delivering); cancel.start(); await(cancelEntered);
            releaseCompletion.countDown(); completion.join(2000); cancel.join(2000);
            System.out.println("completion=" + completion.getState() + ", cancel=" + cancel.getState());
            assertFalse("completion blocked by batch/listener lock inversion", completion.isAlive());
            assertFalse("cancel blocked by batch/listener lock inversion", cancel.isAlive());
            if (failure.get() != null) throw new AssertionError(failure.get());
            assertEquals(0, changes.get()); assertEquals(1, otherChanges.get());
            batch.cancel();
        } finally { releaseCompletion.countDown(); }
    }

    @Test public void listenerCancellationRunsOutsideBatchMonitorAndCanReenterCancel() {
        AtomicReference<InboxRefresh> batch = new AtomicReference<>(); AtomicInteger cancellations = new AtomicInteger();
        batch.set(InboxRefresh.start(Collections.singletonList(query()), (q, cb) -> () -> {
            assertFalse(Thread.holdsLock(batch.get())); cancellations.incrementAndGet(); batch.get().cancel();
        }, () -> fail("No completion")));
        batch.get().cancel(); batch.get().cancel(); assertEquals(1, cancellations.get());
    }
}
