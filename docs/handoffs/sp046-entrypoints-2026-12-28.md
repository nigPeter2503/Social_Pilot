# SP-046 → Thiện — admitted refresh / daily entry points

Refs #48. On IO, call `container.metricCollection.manualRefresh(scope, follower, posts)`;
null means admission unavailable, otherwise Ticket supplies immutable job/collectionId,
workId and enqueue Operation. `scheduleDailyFollower(scope)` returns null when unavailable.
Startup observes local Channel changes on IO and schedules one unique daily follower job
only after current capability admission. An OAuth-scope-admitted, previously unchecked
follower grant receives one verification probe first. A durable UNVERIFIED PENDING marker
precedes dispatch; failed/canceled/crashed probes do not auto retry on every startup.
No scope is added by this flow; IG without instagram_manage_insights remains unavailable.
Use the current scoped Channel input, not IDs copied from another installation.

Follow the existing WorkInfo resultCollection/resultStarted/state/gap/errors/retryAt
contract. A queue ticket is not a successful metric/source receipt. On disconnect,
the existing AppContainer cleanup cancels work and daily IDs before shared projection/
snapshot retirement. Worker/adapter guards remain authoritative if grant changes
after enqueue. Failed cleanup remains pending for lifecycle restore/retry.

Read DashboardData through the default0.1 repository; derive no progress/report math
in the View. Registry supplies definition IDs/version/unit/kind. Source consumers
must retain exact scope/revision/grant and raw leaf/snapshot/collection/attempt refs;
missing metadata is unavailable, never timestamp/ID substitution. Reuse existing
Sp046GoalSourceMapper and report mapping. observed0.2 stays opt-in/unreleased.

Source/test evidence: [receipt](../evidence/sp-046/entrypoints-2026-12-27/README.md).
Production Authority.current/reuse/source linkage and cleanup runtime receipt remain
blocked per [owner handoff](https://github.com/nigPeter2503/Social_Pilot/pull/127#issuecomment-7993290171).
No live/API/AI authorization or weekly coverage is conferred by this handoff.

`refreshChannel(scope, nativePosts, completion)` returns Dispatch(queued, verifying).
The initial return is queue/verification admission, not successful collection. Completion
reports queued count after initial follower verification. UI uses separate refresh status;
cached selection/readback cannot erase unavailable/offline status. WorkInfo remains the
collection-result receipt. VI/EN reload now says refresh from provider.

For posts, call `metricCollection.verifyPost(request, media, callback)` only with an owned
exact target and explicit media metadata. It delegates the existing verifier/journal;
it never creates a generic metric grant. PublishedPost currently has no media descriptor,
so Dashboard refresh does not guess one or auto-probe posts without it. This metadata
handoff remains required before first post verification; existing admitted journal targets
collect normally. Null media is rejected. Probe failure confers no source/sample evidence.
This first-probe entrypoint returns null when unavailable/already attempted. It records
UNVERIFIED pending before GET and failed on unsuccessful completion in the same existing
exact-target journal. Cancel/crash keeps pending; provider recreation cannot silently
repeat it. A new explicit recovery decision is separate from automatic startup/refresh.

Planning snapshots the channel and journal, filters platform queries, and reads ownership
once per post outside the Channel monitor. Only current-grant recheck and enqueue remain
inside. Worker/adapter guards still reject authority or journal changes after enqueue.

## Follower recovery delta — source42d3adc3 / test fixturefc8da564

Production initial follower probes check connectivity before persisting pending. Startup/reconcile only admits NOT_CHECKED; it never loops durable failures or pending attempts. Explicit `refreshChannel` uses `retryInitialFollower` for RETRYABLE and orphan PENDING, still requiring current scope, OAuth scopes and full-grant/capability/attempt CAS. `InitialFollowerProbeState` is typed local control metadata in the existing capability envelope, not a sample/source ID and not a Room version change. Retry-After is retained as a deadline; explicit Refresh before it starts no probe. Valid numeric/current-identity response alone commits AVAILABLE. Unrelated capability writes preserve the metadata.

An in-process registry keyed channel/revision fences active probes across provider instances and unrelated post decisions. Cancel suppresses late callbacks and releases the live owner; persisted pending still needs an explicit action. After process death the registry is empty; explicit Refresh can recover the persisted attempt, with a new attempt ID fencing stale results. Permission/authentication/identity failure is terminal, including explicit authentication error carried by HTTP500. HTTP5xx/network/timeout/rate-limit can be retryable without fabricating a permission classification in SocialError. Legacy FAILED markers that lost their cause/retry deadline remain unavailable; no historical failure is silently reclassified as network failure. A reviewed recovery input/new grant would be needed for those ambiguous legacy rows.

The main/UI189 merge retains production Room12 and the new dashboard layout. Refresh dispatches provider work; the VI/EN cache hint distinguishes opening cached data from explicit provider refresh. Existing post-verification recovery remains a separate contract; this follower delta does not widen it. No actual grant/source/reuse authority, observed0.2 release, OAuth, Meta/paidAI/Auto or RC acceptance follows from synthetic tests.
