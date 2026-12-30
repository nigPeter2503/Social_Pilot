# Admitted collection entry points — SP-046

Refs #48/#127. Base `4e08a835`; final code `33ec0622a0dbdc57e017fce849376aa3301ce887`.
Main rechecked at `4e3f6642`; Room11/default analytics0.1 unchanged. No observed0.2
activation or new schema. Authority.current production remains blocked.

`AppContainer.metricCollection` now exposes manualRefresh and explicit daily-follower
subscription. ChannelMetricProvider reuses current Channel/grant/API-version and
exact target bindings before enqueue; missing capability/ownership/target proof
returns unavailable. Admission's temporary request identifier is never stored or
published as a source ID. Actual collection IDs still come from MetricJob.fresh.
The channel monitor serializes admission/enqueue with invalidation; workers recheck
scope/grant during read/write. Construction schedules no collection/subscription.

Existing pipeline was already connected and is reused: MetricCollectionWorker →
coordinator/RoomSnapshotDao → afterMetricCollection/materializeAffected → frozen
collector/planner/RoomAnalyticsSource → DefaultAnalyticsRepository. No new mapper,
definition registry, UTC client or parallel producer store.

[Receipt/logs/APK hashes](receipt.json): final build app/testAPK/full JVM/lint PASS,
1131 methods/113 suites,0 failure/error/skip; lint0 errors/120 warnings. Initial
source392b85d8 device selection:36 pass/1 skip. Final33ec0622 changes only the exact
public-share QA guard to `.qa.sp046v8qa`, compatible with current build constraints;
the skipped replay passed there. Both packages are QA-only; the guard was retained.
That replay uses existing captured inputs with zero provider reads, not current
production authority, new live collection or weekly coverage. Runs are separate.

Final source33ec0622 also ran 7 selected existing cleanup/concurrency methods:
rollback/retry, reopen cleanup, stale write rejection, reconnect revalidation,
atomic ownership, keep B/r+1 and publication/invalidation:7 PASS/0 SKIP/0 FAIL.
The first selection used a wrong SnapshotRoomDeviceTest package (1 other method
passed,1 class-loading failure); its raw log is retained and not counted as success.

Current grant/disconnect/late callback, exact-target evidence changes, durable worker
retry/reopen and source failure checks remain labelled synthetic regression. Actual
provider reuse rights, current authority and exact leaf/snapshot/collection/attempt
linkage plus production cleanup/retry receipt remain external gates. Six GETs on
21/12 do not fill them. No Meta/paid AI, automatic daily opt-in or full-SP acceptance.

Consumer API and DTO handoff: [SP-046 entry points](../../../handoffs/sp046-entrypoints-2026-12-28.md).
