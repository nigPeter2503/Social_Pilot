package com.socialpilot.app.qa.inbox;

import java.io.IOException;
import java.net.Proxy;
import java.util.Objects;
import okhttp3.*;

/** QA only. A phase is immutable, closed by default and never inherited across processes/phases. */
public final class InboxRequestGate {
    public record Scope(String platform, String channel, long revision, String account, String post, String localPost) {
        public Scope {
            if (platform == null || channel == null || channel.isEmpty() || revision < 1
                    || account == null || account.isEmpty() || post == null || post.isEmpty()) throw new IllegalArgumentException("SCOPE");
        }
    }
    /** No token/reference/session/cursor is retained by the gate or its reports. */
    public record Proof(Scope scope, String install, String sourceSha256, String apkSha256, String signerSha256,
            String grantIdentitySha256, int databaseVersion, boolean credentialReadable, Long expiresAt, Long tokenExpiresAt, Long dataAccessExpiresAt, boolean connected,
            boolean readCommentsAvailable, boolean pendingWorkClear) {}
    public interface Current { Proof read(); }
    public interface Clock { long now(); }
    public static final class Denied extends IOException {
        public final String reason;
        private Denied(String reason) { super("SP042_GATE_" + reason); this.reason = reason; }
    }
    private final String phase;
    private final HttpUrl exact;
    private final Proof approved;
    private final Current current;
    private final Clock clock;
    private final long deadline;
    private final int budget;
    private final boolean collect;
    private int dispatched, admitted;
    private static final class Ticket { boolean used; }
    private boolean closed;

    private InboxRequestGate(String phase, HttpUrl exact, int budget, Proof approved, Current current,
            Clock clock, long deadline, boolean collect) {
        this.phase = phase; this.exact = exact; this.budget = budget; this.approved = approved;
        this.current = current; this.clock = clock; this.deadline = deadline; this.collect = collect;
    }
    public static InboxRequestGate locked() {
        return new InboxRequestGate("LOCKED", null, 0, null, () -> null, System::currentTimeMillis, 0, false);
    }
    /** Caller must possess separate user approval; constructing this object is not approval. */
    public static InboxRequestGate approvedPhase(String phase, String exactUrl, int budget, Proof expected,
            Current current, Clock clock, long deadline, boolean collect) {
        HttpUrl url = HttpUrl.get(exactUrl);
        if (!url.isHttps() || !url.host().equals("graph.facebook.com") || url.port() != 443
                || !url.username().isEmpty() || !url.password().isEmpty() || url.fragment() != null
                || url.queryParameter("access_token") != null || url.queryParameter("after") != null
                || !(phase.equals("P1-FB") || phase.equals("P1-IG") || phase.equals("P2-FB")
                || phase.equals("P2-IG") || phase.equals("P3-FB") || phase.equals("P3-IG")))
            throw new IllegalArgumentException("EXACT_FIRST_PAGE_PHASE_REQUIRED");
        if (budget < 1 || budget > (phase.startsWith("P3") ? 2 : 1)
                || collect != !phase.startsWith("P1") || expected == null || current == null || clock == null)
            throw new IllegalArgumentException("PHASE_BUDGET");
        if (!phase.endsWith(expected.scope().platform().equals("FACEBOOK") ? "FB" : "IG"))
            throw new IllegalArgumentException("PHASE_PLATFORM");
        String path = "/v27.0/" + expected.scope().post() + (collect ? "/comments" : "");
        if (!url.encodedPath().equals(path)) throw new IllegalArgumentException("PHASE_TARGET");
        return new InboxRequestGate(phase, url, budget, expected, current, clock, deadline, collect);
    }
    // Loopback-only simulation. Cannot issue a live provider permit.
    static InboxRequestGate simulation(String url, int budget, Proof proof, Current current) {
        HttpUrl exact = HttpUrl.get(url);
        if (!exact.host().equals("127.0.0.1") || !exact.scheme().equals("http") || budget < 1)
            throw new IllegalArgumentException("LOOPBACK_ONLY");
        return new InboxRequestGate("MO_PHONG", exact, budget, proof, current, () -> 100L, 1000L, true);
    }
    private static boolean hash(String value) { return value != null && value.matches("[a-fA-F0-9]{64}"); }
    private void validate(Request request) throws Denied {
        if (closed || budget == 0 || exact == null) throw new Denied("LOCKED");
        if (!request.method().equals("GET") || request.body() != null || !request.url().equals(exact))
            throw new Denied("METHOD_OR_EXACT_URL");
        if (clock.now() >= deadline) throw new Denied("PHASE_EXPIRED");
        Proof now;
        try { now = current.read(); } catch (RuntimeException failure) { throw new Denied("PREFLIGHT_UNREADABLE"); }
        if (now == null || !now.equals(approved)) throw new Denied("PREFLIGHT_CHANGED");
        if (now.scope() == null || now.install() == null || now.install().isEmpty()
                || !hash(now.grantIdentitySha256()) || !hash(now.sourceSha256()) || !hash(now.apkSha256()) || !hash(now.signerSha256())
                || now.databaseVersion() != 7 || !now.credentialReadable() || now.expiresAt() == null
                || now.expiresAt() <= clock.now() || now.tokenExpiresAt() == null || now.tokenExpiresAt() <= clock.now()
                || now.dataAccessExpiresAt() == null || now.dataAccessExpiresAt() <= clock.now()
                || !now.connected() || !now.pendingWorkClear() || !now.readCommentsAvailable())
            throw new Denied("PREFLIGHT_INCOMPLETE");
        if (collect && (now.scope().localPost() == null || now.scope().localPost().isEmpty()
                || !now.readCommentsAvailable())) throw new Denied("ROOT_OR_READ_CAPABILITY");
    }
    /** Application guard blocks wrong requests before DNS; network guard counts every dispatch. */
    public OkHttpClient client(Proxy proxy) {
        if (proxy == null || proxy.type() != Proxy.Type.HTTP) throw new IllegalArgumentException("EXPLICIT_HTTP_PROXY_REQUIRED");
        return new OkHttpClient.Builder().proxy(proxy).retryOnConnectionFailure(false)
                .followRedirects(false).followSslRedirects(false)
                .addInterceptor(chain -> {
                    Request request;
                    synchronized (this) {
                        validate(chain.request());
                        // Reserve before proxy CONNECT/DNS/socket. Failure does not refund the permit.
                        if (admitted >= budget) throw new Denied("BUDGET_EXHAUSTED");
                        admitted++;
                        request = chain.request().newBuilder().tag(Ticket.class, new Ticket()).build();
                    }
                    return chain.proceed(request);
                })
                .addNetworkInterceptor(chain -> {
                    synchronized (this) {
                        validate(chain.request());
                        Ticket ticket = chain.request().tag(Ticket.class);
                        if (ticket == null || ticket.used || dispatched >= budget) throw new Denied("DISPATCH_TICKET");
                        ticket.used = true;
                        dispatched++;
                    }
                    return chain.proceed(chain.request());
                }).authenticator(Authenticator.NONE).proxyAuthenticator(Authenticator.NONE).build();
    }
    /** Guard used by simulation transport tests at the exact dispatch boundary, never opens a socket. */
    public synchronized void beforeDispatch(Request request) throws Denied {
        validate(request);
        if (admitted >= budget) throw new Denied("BUDGET_EXHAUSTED");
        admitted++; dispatched++;
    }
    public synchronized void close() { closed = true; }
    public synchronized int admitted() { return admitted; }
    public synchronized int dispatched() { return dispatched; }
    public String phase() { return phase; }
}
