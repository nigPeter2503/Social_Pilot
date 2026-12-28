# SP-046 → Thiện — admitted refresh / daily entry points

Refs #48. On IO, call `container.metricCollection.manualRefresh(scope, follower, posts)`;
null means admission unavailable, otherwise Ticket supplies immutable job/collectionId,
workId and enqueue Operation. Explicit daily opt-in calls
`scheduleDailyFollower(scope)`; null means unavailable. Startup enables neither.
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
