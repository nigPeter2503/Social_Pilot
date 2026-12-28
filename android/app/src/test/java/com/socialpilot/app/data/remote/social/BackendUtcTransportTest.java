package com.socialpilot.app.data.remote.social;

import static org.junit.Assert.*;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.SocketPolicy;
import okhttp3.tls.HandshakeCertificates;
import okhttp3.tls.HeldCertificate;
import org.junit.Before;
import org.junit.After;
import org.junit.Test;

/** Real TLS to local fixture only; no claim about Render deployment or synchronized wall clock. */
public class BackendUtcTransportTest {
    private static final String ID = "f4fa218f-36ce-4bb2-8796-546872101a68";
    private static final Instant NOW = Instant.parse("2026-12-26T10:00:00Z");
    private final MockWebServer server = new MockWebServer();
    private HandshakeCertificates trust;
    private final AtomicLong elapsed = new AtomicLong();
    private BackendUtcTransport transport;
    @Before public void setUp() throws Exception {
        HeldCertificate certificate = new HeldCertificate.Builder().addSubjectAlternativeName("localhost")
                .addSubjectAlternativeName("127.0.0.1").build();
        var serverTls = new HandshakeCertificates.Builder().heldCertificate(certificate).build();
        trust = new HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate()).build();
        server.useHttps(serverTls.sslSocketFactory(), false);
        server.start();
        transport = new BackendUtcTransport(fixtureOrigin(), trust.sslSocketFactory(), trust.trustManager(), elapsed::get);
    }
    @After public void close() throws Exception { server.close(); }
    // MockWebServer's inferred hostname can depend on Docker Desktop's hosts entries.
    private String fixtureOrigin() { return "https://localhost:" + server.getPort() + "/"; }
    private String json() { return "{\"contract\":\"reply-utc/1-proposal\",\"requestId\":\"" + ID + "\",\"utc\":\"" + NOW + "\"}"; }
    private MockResponse ok(String json) { return new MockResponse().setHeader("Content-Type", "application/json")
            .setHeader("Cache-Control", "no-store").setBody(json); }
    private void rejected() throws Exception {
        try { transport.read(ID); fail("must reject"); } catch (java.io.IOException expected) { }
    }
    @Test public void exactHttpsRequestHasNoCredentialsAndMatchesEcho() throws Exception {
        server.enqueue(ok(json()));
        assertEquals(NOW, transport.read(ID).utc());
        var request = server.takeRequest();
        assertEquals("/api/runtime/utc?requestId=" + ID, request.getPath());
        assertNull(request.getHeader("Authorization")); assertNull(request.getHeader("Cookie"));
        assertTrue(request.getHeader("Cache-Control").contains("no-store"));
        assertEquals(1, server.getRequestCount());
    }
    @Test public void redirectAndRetryableStatusesNeverSendSecondRequest() throws Exception {
        for (int status : new int[]{301, 302, 307, 401, 408, 421, 503}) {
            server.enqueue(ok(json()).setResponseCode(status).setHeader("Location", fixtureOrigin() + "elsewhere")
                    .setHeader("Retry-After", "0"));
            rejected();
        }
        assertEquals(7, server.getRequestCount());
    }
    @Test public void strictJsonHeadersEchoAndBodyLimitsFailClosed() throws Exception {
        for (String bad : new String[]{json().replace(ID, "wrong"), json().replace("reply-utc/1-proposal", "other"),
                json().replace("}", ",\"utc\":\"" + NOW + "\"}"), json() + "{}",
                json().replace("\"utc\"", "\"extra\""), json().replace("\"contract\"", "contract"),
                json().replace("Z\"", "+00:00\""), json().replace("2026-12-26T10:00:00Z", "1960-01-01T00:00:00Z"),
                "x".repeat(4097)}) {
            server.enqueue(ok(bad)); rejected();
        }
        server.enqueue(ok(json()).removeHeader("Cache-Control")); rejected();
        server.enqueue(ok(json()).setHeader("Content-Type", "text/plain")); rejected();
        assertEquals(11, server.getRequestCount());
    }
    @Test public void originAndPlatformTlsCannotBeBypassed() throws Exception {
        for (String origin : new String[]{"http://localhost/", "https://localhost/path", "https://u:p@localhost/",
                "https://localhost/?q=1", "https://localhost/#fragment"}) {
            try { new BackendUtcTransport(origin); fail(origin); } catch (IllegalArgumentException expected) { }
        }
        server.enqueue(ok(json()));
        try { new BackendUtcTransport(fixtureOrigin(), null, null, elapsed::get).read(ID); fail(); }
        catch (java.io.IOException expected) { }
        assertEquals(0, server.getRequestCount());
    }
    @Test public void totalDeadlineIncludesResponseBodyAndDoesNotRetry() throws Exception {
        server.enqueue(ok(json()).setBodyDelay(11, TimeUnit.SECONDS));
        long start = System.nanoTime(); rejected();
        long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        assertTrue("deadline " + millis, millis >= 9000 && millis < 11000);
        assertEquals(1, server.getRequestCount());
    }
    @Test public void brokenConnectionDoesNotRetry() throws Exception {
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START));
        rejected(); assertTrue(server.getRequestCount() <= 1);
    }
    @Test public void highWaterMustCommitBeforeConsumptionAndExpiryIncludesPersistence() {
        AtomicInteger used = new AtomicInteger();
        BackendReplyClock.HighWater water = new BackendReplyClock.HighWater() {
            public Instant load() { return NOW.minusSeconds(1); }
            public void save(Instant utc) { elapsed.set(1_000_000_000L); }
        };
        var clock = new BackendReplyClock(id -> new BackendReplyClock.Reading(
                BackendReplyClock.PROPOSED_CONTRACT, id, NOW, 0), water, () -> ID, elapsed::get, (p,n) -> true);
        assertEquals(BackendReplyClock.Status.STALE, clock.withTrustedTime(utc -> used.incrementAndGet()));
        assertEquals(0, used.get());
    }
    @Test public void retainedResultExpiresAndPolicyRejectsForwardJump() {
        var water = new BackendReplyClockTest.Water();
        var clock = new BackendReplyClock(id -> new BackendReplyClock.Reading(
                BackendReplyClock.PROPOSED_CONTRACT, id, NOW, 0), water, () -> ID, elapsed::get, (p,n) -> true);
        var result = clock.refresh(); assertEquals(NOW, result.utc());
        elapsed.set(999_999_999L); assertEquals(NOW, result.utc());
        elapsed.set(1_000_000_000L); assertNull(result.utc());
        assertEquals(BackendReplyClock.Status.STALE, result.status());
        elapsed.set(0);
        var denied = new BackendReplyClock(id -> new BackendReplyClock.Reading(
                BackendReplyClock.PROPOSED_CONTRACT, id, NOW.plusSeconds(86400), 0),
                water, () -> ID, elapsed::get, (p,n) -> false);
        assertEquals(BackendReplyClock.Status.RECONCILIATION_REQUIRED, denied.refresh().status());
        assertEquals(NOW, water.value);
    }
}
