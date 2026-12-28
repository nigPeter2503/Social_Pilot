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
