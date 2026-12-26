package com.socialpilot.app.data.ai;

import static com.socialpilot.app.domain.ai.BranchSnapshot.Phase.*;
import static com.socialpilot.app.domain.ai.DualStreamTestSupport.*;
import static org.junit.Assert.*;

import com.socialpilot.app.domain.ai.DualStreamCoordinator;
import com.socialpilot.app.domain.contract.AiProvider;
import com.socialpilot.app.domain.contract.ai.AiError;
import com.socialpilot.app.domain.contract.ai.AiRequest;
import com.socialpilot.app.domain.contract.ai.ModelCapabilities;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public final class DualStreamHttpTest {
    private MockWebServer server;

    @Before public void start() throws Exception {
        server = new MockWebServer();
        server.start();
    }

    @After public void stop() throws Exception { server.shutdown(); }

    @Test public void bothHttpRequestsOverlapAndFragmentedTextRetainsOrder() throws Exception {
        long origin = System.nanoTime();
        CountDownLatch arrived = new CountDownLatch(2);
        AtomicLong startA = new AtomicLong();
        AtomicLong startB = new AtomicLong();
        AtomicLong finishA = new AtomicLong();
        AtomicLong finishB = new AtomicLong();
        server.setDispatcher(new Dispatcher() {
            @Override public MockResponse dispatch(RecordedRequest request) throws InterruptedException {
                boolean a = request.getBody().readUtf8().contains("prompt-a");
                (a ? startA : startB).set(System.nanoTime() - origin);
                arrived.countDown();
                if (!arrived.await(5, TimeUnit.SECONDS)) return new MockResponse().setResponseCode(503);
                return stream().setChunkedBody(a ? result("Xin ", "chào 👋") : result("One ", "two"), 1);
            }
        });
        AiProvider adapter = adapter(10_000);
        AiProvider tracked = (req, listener) -> {
            AiProvider.Attempt actual = adapter.prepare(req, listener);
            return new AiProvider.Attempt() {
                @Override public void run() {
                    actual.run();
                    ("A".equals(req.channelId) ? finishA : finishB).set(System.nanoTime() - origin);
                }

                @Override public void cancel() { actual.cancel(); }
            };
        };
        try (DualStreamCoordinator coordinator = coordinator(tracked)) {
            coordinator.start(request("A", "a1", "prompt-a"), request("B", "b1", "prompt-b"));
            DualStreamCoordinator.Snapshot done = await(coordinator, s -> s.first.phase != RUNNING && s.second.phase != RUNNING
                    && finishA.get() > 0 && finishB.get() > 0);
            assertEquals(COMPLETED, done.first.phase);
            assertEquals(COMPLETED, done.second.phase);
            assertEquals("Xin chào 👋", done.first.text);
            assertEquals("One two", done.second.text);
            assertEquals(2, server.getRequestCount());
            assertTrue(Math.max(startA.get(), startB.get()) < Math.min(finishA.get(), finishB.get()));
            System.out.printf("Mock HTTP overlap microseconds since test start: A=[%d,%d] B=[%d,%d]%n",
                    micros(startA), micros(finishA), micros(startB), micros(finishB));
        }
    }

    @Test public void cancelAClosesBlockedHttpWhileBCompletesAndOnlyARetries() throws Exception {
        CountDownLatch bMayFinish = new CountDownLatch(1);
        CountDownLatch aReturned = new CountDownLatch(1);
        AtomicInteger aCancels = new AtomicInteger();
        server.setDispatcher(new Dispatcher() {
            @Override public MockResponse dispatch(RecordedRequest request) throws InterruptedException {
                String body = request.getBody().readUtf8();
                if (body.contains("first-a")) {
                    String first = delta("prefix");
                    return stream().setBody(first + done()).throttleBody(first.length(), 4, TimeUnit.SECONDS);
                }
                if (body.contains("retry-a")) return stream().setBody(result("retry", " A"));
                if (!bMayFinish.await(5, TimeUnit.SECONDS)) return new MockResponse().setResponseCode(503);
                return stream().setBody(result("keep", " B"));
            }
        });
        AiProvider adapter = adapter(10_000);
        AiProvider tracked = (req, listener) -> {
            AiProvider.Attempt actual = adapter.prepare(req, listener);
            if (!"a1".equals(req.requestId)) return actual;
            return new AiProvider.Attempt() {
                @Override public void run() {
                    try {
                        actual.run();
                    } finally {
                        aReturned.countDown();
                    }
                }

                @Override public void cancel() {
                    aCancels.incrementAndGet();
                    actual.cancel();
                }
            };
        };
        Ledger ledger = new Ledger();
        try (DualStreamCoordinator coordinator = new DualStreamCoordinator(id -> tracked, ledger, PRICING)) {
            coordinator.start(request("A", "a1", "first-a"), request("B", "b1", "keep-b"));
            await(coordinator, s -> "prefix".equals(s.first.text));
            assertTrue(coordinator.cancelBranch("A"));
            assertTrue(aReturned.await(2, TimeUnit.SECONDS));
            bMayFinish.countDown();
            DualStreamCoordinator.Snapshot result = await(coordinator,
                    s -> s.first.canRetry && s.second.phase == COMPLETED);
            assertEquals(CANCELLED, result.first.phase);
            assertEquals("prefix", result.first.text);
            assertEquals("keep B", result.second.text);
            assertEquals(1, aCancels.get());
            assertEquals("UNCERTAIN", ledger.state("a1"));
            assertTrue(coordinator.retry(request("A", "a2", "retry-a")));
            DualStreamCoordinator.Snapshot retried = await(coordinator, s -> s.first.phase == COMPLETED);
            assertEquals("retry A", retried.first.text);
            assertEquals("b1", retried.second.requestId);
            assertEquals("keep B", retried.second.text);
            assertEquals(3, server.getRequestCount());
        } finally {
            bMayFinish.countDown();
        }
    }

    @Test public void disconnectKeepsPartialAAndDoesNotFailB() throws Exception {
        CountDownLatch arrived = new CountDownLatch(2);
        server.setDispatcher(new Dispatcher() {
            @Override public MockResponse dispatch(RecordedRequest request) throws InterruptedException {
                boolean disconnect = request.getBody().readUtf8().contains("disconnect-a");
                // Keep both requests in flight before cutting A's connection.
                arrived.countDown();
                if (!arrived.await(5, TimeUnit.SECONDS)) return new MockResponse().setResponseCode(503);
                if (!disconnect) {
                    return stream().setBody(result("keep", " B"));
                }
                // MockWebServer disconnects halfway through the body, after exactly one SSE event.
                String first = delta("prefix");
                return stream().setBody(first + first).setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY);
            }
        });
        try (DualStreamCoordinator coordinator = coordinator(adapter(10_000))) {
            assertTrue(coordinator.start(request("A", "a1", "disconnect-a"), request("B", "b1", "keep-b")));
            // Wait for terminal outcomes, then assert success so a failed peer is not reported as a timeout.
            DualStreamCoordinator.Snapshot result = await(coordinator,
                    s -> (s.first.canRetry || s.first.phase == COMPLETED) && s.second.phase != RUNNING);
            assertEquals("B error: " + (result.second.error == null ? result.second.problem : result.second.error.code),
                    COMPLETED, result.second.phase);
            assertEquals(FAILED, result.first.phase);
            assertTrue(result.first.canRetry);
            // A body shorter than its declared Content-Length is a protocol error in the adapter.
            assertNotNull(result.first.error);
            assertEquals(AiError.Code.PROTOCOL_ERROR, result.first.error.code);
            assertEquals("prefix", result.first.text);
            assertTrue(result.first.partial);
            assertEquals("keep B", result.second.text);
            assertEquals(2, server.getRequestCount());
        }
    }

    @Test public void timeoutIsNotCancellationAndDoesNotFailB() throws Exception {
        server.setDispatcher(new Dispatcher() {
            @Override public MockResponse dispatch(RecordedRequest request) {
                if (request.getBody().readUtf8().contains("timeout-a")) {
                    return stream().setBody(done()).setBodyDelay(2, TimeUnit.SECONDS);
                }
                return stream().setBody(result("keep", " B"));
            }
        });
        try (DualStreamCoordinator coordinator = coordinator(adapter(400))) {
            coordinator.start(request("A", "a1", "timeout-a"), request("B", "b1", "keep-b"));
            DualStreamCoordinator.Snapshot result = await(coordinator, s -> s.first.canRetry && s.second.phase == COMPLETED);
            assertEquals(FAILED, result.first.phase);
            assertEquals(AiError.Code.TIMEOUT, result.first.error.code);
            assertEquals("keep B", result.second.text);
        }
    }

    @Test public void cancelSessionStopsBothActiveHttpStreams() throws Exception {
        AtomicInteger cancelled = new AtomicInteger();
        CountDownLatch returned = new CountDownLatch(2);
        server.setDispatcher(new Dispatcher() {
            @Override public MockResponse dispatch(RecordedRequest request) {
                String first = ": padding larger than the incoming request body\n"
                        + ": padding larger than the incoming request body\n" + delta("prefix");
                return stream().setBody(first + done()).throttleBody(first.length(), 4, TimeUnit.SECONDS);
            }
        });
        AiProvider adapter = adapter(10_000);
        AiProvider tracked = (req, listener) -> {
            AiProvider.Attempt actual = adapter.prepare(req, listener);
            return new AiProvider.Attempt() {
                @Override public void run() {
                    try {
                        actual.run();
                    } finally {
                        returned.countDown();
                    }
                }

                @Override public void cancel() {
                    cancelled.incrementAndGet();
                    actual.cancel();
                }
            };
        };
        Ledger ledger = new Ledger();
        try (DualStreamCoordinator coordinator = new DualStreamCoordinator(id -> tracked, ledger, PRICING)) {
            coordinator.start(request("A", "a1", "session-a"), request("B", "b1", "session-b"));
            await(coordinator, s -> "prefix".equals(s.first.text) && "prefix".equals(s.second.text));
            coordinator.cancelSession();
            assertTrue(returned.await(2, TimeUnit.SECONDS));
            DualStreamCoordinator.Snapshot result = await(coordinator, s -> s.first.canRetry && s.second.canRetry);
            assertEquals(CANCELLED, result.first.phase);
            assertEquals(CANCELLED, result.second.phase);
            assertEquals("prefix", result.first.text);
            assertEquals("prefix", result.second.text);
            assertEquals(2, cancelled.get());
            assertEquals(2, server.getRequestCount());
            assertEquals("UNCERTAIN", ledger.state("a1"));
            assertEquals("UNCERTAIN", ledger.state("b1"));
            assertEquals(1, ledger.settlements("a1"));
            assertEquals(1, ledger.settlements("b1"));
        }
    }

    @Test public void cancelAfterWorkerEntryBeforeCallAttachDoesNotSendA() throws Exception {
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger cancelled = new AtomicInteger();
        server.enqueue(stream().setBody(result("keep", " B")));
        AiProvider adapter = adapter(10_000);
        AiProvider tracked = (req, listener) -> {
            AiProvider.Attempt actual = adapter.prepare(req, listener);
            if (!"A".equals(req.channelId)) return actual;
            return new AiProvider.Attempt() {
                @Override public void run() {
                    entered.countDown();
                    boolean interrupted = false;
                    try {
                        while (true) {
                            try {
                                if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("Attach gate timed out");
                                break;
                            } catch (InterruptedException expected) {
                                interrupted = true;
                            }
                        }
                        actual.run();
                    } finally {
                        if (interrupted) Thread.currentThread().interrupt();
                    }
                }

                @Override public void cancel() {
                    cancelled.incrementAndGet();
                    actual.cancel();
                }
            };
        };
        Ledger ledger = new Ledger();
        try (DualStreamCoordinator coordinator = new DualStreamCoordinator(id -> tracked, ledger, PRICING)) {
            coordinator.start(request("A", "a1", "not-sent-a"), request("B", "b1", "keep-b"));
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            assertTrue(coordinator.cancelBranch("A"));
            assertFalse(coordinator.snapshot().first.canRetry);
            release.countDown();
            DualStreamCoordinator.Snapshot result = await(coordinator,
                    s -> s.first.canRetry && s.second.phase == COMPLETED);
            assertEquals(CANCELLED, result.first.phase);
            assertEquals("", result.first.text);
            assertEquals("keep B", result.second.text);
            assertEquals(1, cancelled.get());
            assertEquals(1, server.getRequestCount());
            assertEquals("RELEASED", ledger.state("a1"));
            assertEquals(1, ledger.settlements("a1"));
        } finally {
            release.countDown();
        }
    }

    @Test public void retryAfterHttpFailureOnlyAddsOneRequestForA() throws Exception {
        server.setDispatcher(new Dispatcher() {
            @Override public MockResponse dispatch(RecordedRequest request) {
                if (request.getBody().readUtf8().contains("fail-a")) {
                    return stream().setBody(delta("partial"));
                }
                return stream().setBody(result("new", " result"));
            }
        });
        Ledger ledger = new Ledger();
        try (DualStreamCoordinator coordinator = new DualStreamCoordinator(id -> adapter(10_000), ledger, PRICING)) {
            coordinator.start(request("A", "a1", "fail-a"), request("B", "b1", "keep-b"));
            DualStreamCoordinator.Snapshot failed = await(coordinator, s -> s.first.canRetry && s.second.phase == COMPLETED);
            assertEquals(AiError.Code.INCOMPLETE, failed.first.error.code);
            assertEquals("partial", failed.first.text);
            assertEquals(2, server.getRequestCount());
            assertTrue(coordinator.retry(request("A", "a2", "retry-a")));
            DualStreamCoordinator.Snapshot result = await(coordinator, s -> s.first.phase == COMPLETED);
            assertEquals("a2", result.first.requestId);
            assertEquals("new result", result.first.text);
            assertEquals(failed.second.requestId, result.second.requestId);
            assertEquals(failed.second.phase, result.second.phase);
            assertEquals(failed.second.text, result.second.text);
            assertEquals(3, server.getRequestCount());
            assertEquals("UNCERTAIN", ledger.state("a1"));
            assertEquals(1, ledger.settlements("a1"));
            assertEquals(1, ledger.settlements("a2"));
            assertEquals(1, ledger.settlements("b1"));
        }
    }

    @Test public void sessionCancelRevokesDispatchOfBWhileCancelOfAIsStillRunning() throws Exception {
        AtomicInteger received = new AtomicInteger();
        server.setDispatcher(new Dispatcher() {
            @Override public MockResponse dispatch(RecordedRequest request) {
                received.incrementAndGet();
                return stream().setBody(result("late ", "text"));
            }
        });
        CountDownLatch aRunning = new CountDownLatch(1);
        CountDownLatch aCancelEntered = new CountDownLatch(1);
        CountDownLatch releaseACancel = new CountDownLatch(1);
        CountDownLatch aStopped = new CountDownLatch(1);
        CountDownLatch bAtCredential = new CountDownLatch(1);
        CountDownLatch releaseCredential = new CountDownLatch(1);
        ModelCapabilities.Support yes = ModelCapabilities.Support.SUPPORTED;
        OpenAiProvider adapterB = new OpenAiProvider(server.url("/v1/responses"), () -> {
            bAtCredential.countDown();
            awaitQuietly(releaseCredential);
            return "mock-credential";
        }, Collections.singletonList(new ModelCapabilities(AiRequest.Provider.OPENAI, "fixture-model",
                yes, yes, ModelCapabilities.Support.UNKNOWN, yes, 64)), 10_000);
        AiProvider routed = (req, listener) -> {
            if (!"A".equals(req.channelId)) return adapterB.prepare(req, listener);
            return new AiProvider.Attempt() {
                @Override public void run() {
                    listener.onEvent(com.socialpilot.app.domain.contract.ai.AiEvent.started(req, 1));
                    aRunning.countDown();
                    awaitQuietly(aStopped);
                    listener.onEvent(com.socialpilot.app.domain.contract.ai.AiEvent.terminal(req, 2,
                            com.socialpilot.app.domain.contract.ai.AiEvent.Type.CANCELLED, null,
                            com.socialpilot.app.domain.contract.ai.AiUsage.MISSING, false, true));
                }

                @Override public void cancel() {
                    aCancelEntered.countDown();
                    awaitQuietly(releaseACancel); // A slow transport cancel.
                    aStopped.countDown();
                }
            };
        };
        Ledger ledger = new Ledger();
        try (DualStreamCoordinator coordinator = new DualStreamCoordinator(id -> routed, ledger, PRICING)) {
            coordinator.start(request("A", "a", "prompt-a"), request("B", "b", "prompt-b"));
            assertTrue(aRunning.await(5, TimeUnit.SECONDS));
            assertTrue(bAtCredential.await(5, TimeUnit.SECONDS));
            Thread canceller = new Thread(coordinator::cancelSession, "cancel-session");
            canceller.start();
            assertTrue(aCancelEntered.await(5, TimeUnit.SECONDS)); // Cancel is stuck inside A.
            DualStreamCoordinator.Snapshot cancelled = coordinator.snapshot();
            assertEquals(CANCELLED, cancelled.first.phase);
            assertEquals(CANCELLED, cancelled.second.phase);
            assertEquals(0, received.get());
            releaseCredential.countDown(); // B continues while A's cancel is still held.
            long deadline = System.currentTimeMillis() + 5_000;
            while (ledger.settlements("b") == 0 && System.currentTimeMillis() < deadline) Thread.sleep(10);
            assertEquals(0, received.get()); // B never sent its request.
            assertEquals(0, server.getRequestCount());
            assertEquals("RELEASED", ledger.state("b")); // Certainly not dispatched: released once.
            assertEquals(1, ledger.settlements("b"));
            releaseACancel.countDown();
            canceller.join(5_000);
            DualStreamCoordinator.Snapshot settled = coordinator.snapshot();
            assertEquals(CANCELLED, settled.second.phase);
            assertEquals("", settled.second.text);
            assertEquals(0, server.getRequestCount());
        } finally {
            releaseCredential.countDown();
            releaseACancel.countDown();
        }
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private DualStreamCoordinator coordinator(AiProvider provider) {
        return new DualStreamCoordinator(id -> provider, new Ledger(), PRICING);
    }

    private OpenAiProvider adapter(long timeout) {
        ModelCapabilities.Support yes = ModelCapabilities.Support.SUPPORTED;
        return new OpenAiProvider(server.url("/v1/responses"), () -> "mock-credential",
                Collections.singletonList(new ModelCapabilities(AiRequest.Provider.OPENAI, "fixture-model",
                        yes, yes, ModelCapabilities.Support.UNKNOWN, yes, 64)), timeout);
    }

    private static long micros(AtomicLong offset) { return TimeUnit.NANOSECONDS.toMicros(offset.get()); }

    private static MockResponse stream() { return new MockResponse().setHeader("Content-Type", "text/event-stream"); }

    private static String result(String one, String two) { return delta(one) + delta(two) + done(); }

    private static String delta(String text) {
        return "data: {\"type\":\"response.output_text.delta\",\"item_id\":\"msg\","
                + "\"content_index\":0,\"delta\":\"" + text + "\"}\n\n";
    }

    private static String done() {
        return "data: {\"type\":\"response.completed\",\"response\":{\"status\":\"completed\"}}\n\n";
    }
}
