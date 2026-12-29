# Shared Android UTC client — reply and agent cleanup

Refs #173, #149, #151, #167; SP-043/044 consumes the SP-024 backend contract.
This extends the existing `BackendReplyClock`, rather than adding another time client.

**Cập nhật 28/12/2026:** hai cổng `HighWater` và `AcceptancePolicy` đã có bản hiện thực, xem
[TrustedUtcStore](trusted-utc-store-2026-12-28.md). Consumer thật dùng `store.clock()` thay cho `transport.clock(...)`.

## API for Đạt

```java
BackendUtcTransport transport = new BackendUtcTransport(ownerApprovedHttpsOrigin);
BackendReplyClock sharedClock = transport.clock(sharedDurableHighWater, ownerAcceptancePolicy);

// Background worker. Use the SAME singleton/store for reply and agent cleanup.
BackendReplyClock.Status status = sharedClock.withTrustedTime(utc -> {
    // Apply the approved operation synchronously with this fresh sample.
    // Do not enqueue a later prune with this Instant or retain it as a clock.
});
```

Symbols: `com.socialpilot.app.data.remote.social.BackendUtcTransport.clock(HighWater, AcceptancePolicy)`
and `BackendReplyClock.withTrustedTime(Consumer<Instant>)`. `refresh()` remains available for
diagnostics; its result expires and `utc()` returns null at age >=1 second. The legacy constructors
are proposal/fixture seams; real consumers use `transport.clock` with an explicit owner policy.

`ownerApprovedHttpsOrigin` must contain only the HTTPS origin (root path, no userinfo, query
or fragment). The transport fixes `/api/runtime/utc`, creates a new UUID for each refresh, sends
no OAuth/Meta/provider credential, and uses platform TLS/hostname verification. It creates a
dedicated OkHttp client with no inherited interceptors/auth/cookies/cache. Redirects, IO retries
and status-based follow-ups are disabled/rejected, including 408/503 Retry-After:0. There is one
10-second total call timeout including DNS/TLS/body, plus an elapsed-time postcheck. Parsing
accepts exactly three unique JSON string fields: contract, matching requestId and representable
UTC `Z` instant >= epoch. HTTP200/application-json/no-store are required; body limit4096bytes.

The factory supplies Android `SystemClock.elapsedRealtimeNanos`, including device suspend.
Receipt is measured after the body is completely read. Parsing, owner policy and durable save
consume the same freshness budget. At age >=1second the sample is rejected. There is no retry
inside `refresh` or `withTrustedTime`. A later, independently requested operation may obtain a
new sample. No device wall clock, HTTP Date or cached high-water is returned as current UTC.

## Durable high-water and release boundary

`HighWater.load()` must throw on unreadable or missing continuity after suspected restore;
null is allowed only for an independently established first installation. `save()` means durable
commit, not an asynchronous preferences apply. Share the store and singleton across both
consumers. A rollback is rejected before save. A failed save withholds the sample. A slow save
can advance high-water while yielding STALE; that conservative result must not be rolled back.

`AcceptancePolicy.accept(previous,next)` must attest reviewed deployment/clock and approved
forward-jump/restore/reconciliation rules. Rejection or exception returns RECONCILIATION_REQUIRED
without save or consumer invocation. No arbitrary production jump threshold is invented here.
The backend response alone does not establish clock trust. This is a candidate transport, not a
concrete production high-water implementation or AppContainer binding. Default reply/auto gates
remain closed. Disconnect invalidation and privacy deletion must not wait on a UTC request.
TTL marker pruning and quota use remain blocked after uncertainty/restore until owner reconciliation.

## Contract feedback on #173

Accept10-second total deadline, no retry and use within1second from receipt (including durable
save). A cold start exceeding the deadline closes the gate; the client does not retry it. UUID
echo/strict JSON/no-store/exact origin/TLS/redirect rejection are implemented. The proposed ±2s
comparison outside the independent observer's send/receive interval is a QA measurement rule,
not production tolerance. Record deployment SHA, UUID, synchronized observer source, monotonic
RTT and send/receive wall time, after ready/restart/cold-start. Forward jumps or uncertain restore
require owner reconciliation before quota/prune; never reset high-water as if freshly installed.

## Verification and remaining evidence

TLS tests run against a local MockWebServer and locally generated synthetic certificate;
they do not contact Render, Meta or an AI provider. Test trust injection is package-private;
the public transport constructor uses platform trust and hostname checks.

Tests cover request shape/no credentials, exact echo/contract, malformed/duplicate/extra JSON,
missing no-store/wrong content type/oversized body, origin rejection, untrusted TLS, redirect and
retryable statuses (one request each), broken connection/no retry, delayed body/10s call timeout,
rollback, storage failure, unreadable high-water, persistence consuming the freshness budget,
held result expiry and rejected forward jump. The first local run failed because the test SAN
omitted127.0.0.1; corrected the fixture, preserved hostname verification and added request-count
assertions so rejection tests cannot pass merely from a TLS failure.

Build/test receipts are published beside this handoff after execution. Device/network tests,
Android→deployed-backend HTTPS, host-clock measurement, durable restore/high-water adapter,
forward-jump production policy, AppContainer integration and common RC remain separate gates.
No deployment, live reply, AI call or spend is performed by this change.
