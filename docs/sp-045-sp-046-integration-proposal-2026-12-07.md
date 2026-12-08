# Superseded decision · 08/12/2026

Đạt đã ACK sequential SP-045/#119 6→7 trước, SP-046/#127 7→8 sau main v7 SHA.
Combined6→7/chờ cấp slot bên dưới chỉ còn lịch sử07/12. [Productionv7 mới](sp-045-production-v7-2026-12-08.md).
Collector patch cũ giữ nguyên để đối chiếu; implementation được hoàn thiện/compile/test riêng tại #127 candidate,
[evidence local](../../Social_Pilot-SP046-production/docs/sp-046-preparation-2026-12-08.md). #132 còn OPEN.

---

# SP-045 → SP-046 integration proposal · 07/12/2026

Base production: main b5dc95fee71c52e07222c64a8a8c05cc401e19b1, AppDatabase v6.
SP-045 source: f6abcf6fd197e9e33ca12e05cc04c5482f80c07e. SP-046 dependency: #127 / bc1872f0c98dd6dd9030bfc904a60b27cf8ee7e4.
Only SP-045 was changed. The SP-046 checkout was read only.

## Schema decision awaiting Đạt

Preferred proposal: one assigned 6→7 slot on the shared AppDatabase for four Snapshot tables
(metric_definitions, snapshots, metric_samples, metric_collection_attempts) plus
analytics_projection_commits from #127. Owner/base/DDL/order and projection retention must be ACKed.
The runnable SP-045 candidate7 currently contains **only Snapshot + all 14 v6 roots**;
it does not prove the combined five-table migration. #127 candidate remains v5-based and must be
rebased separately. If Đạt chooses sequential slots, Snapshot and projection need distinct consecutive
versions and one production migration per edge. Neither PR owns 6→7 merely by proposing it.

Production open()/exports1–6 remain exactly main. Keep 5→6 for SP-026. Merge order proposal:
review/assign slot → SP-045 shared persistence + combined schema integration candidate → #127 source/factory
integration → production fresh/1–6 upgrades/restart/rollback → consumer ACK → separately authorized live.
Do not activate the default collector simply because candidate7 works.

## Concrete SP-045 seam

FrozenMetricCollection.Request contains the exact immutable DashboardQuery, namespace, frozen MetricJobs
and canonical MetricDefinitions. It rejects undeclared scopes, missing scope jobs, changed semantics and
duplicate subject/operation/requested-period targets. Multiple explicit business periods can coexist;
they are never rewritten to the historical query window. Jobs retain collectionId/start across retry.
The bridge uses the coordinator's **same SnapshotDao**, checks every current scope/local cohort ownership
before any provider IO, then delegates all collection to MetricCollectionCoordinator. The writer repeats
revision/ownership checks inside each atomic definition/sample/attempt transaction.

Collected has job admission/retry/cancel/error results, retained-good scoped History and exact
SubjectAttempts(scope,key,attempts). Attempts completing after requestedEnd are delivered separately,
without widening historical sample reads [from,through]. Errors/offline are available per subject outcome;
unknown/local failures must not become an empty successful projection. References always carry the
subject key/scope/collection plus attemptId, never just the attempt UUID.

History is a collection receipt, not the materialized query. #127 must re-read eligible samples and exact
subject attempts on the same Room transaction that writes its immutable full query commit UUID/payload.
Its SnapshotProjectionInputs currently filters historical attempts at requestedEnd, so **fresh post-window
attempt references require an integration change**. Store the frozen request/subject keys durably for
redelivery, then read attemptsForCollection under the materialization transaction and merge references.
Do not append only pre-commit in-memory refs, use timestamps/hashes as identity, or make a subject attempt
the query commit UUID. Replay an old query commit must not promote it to latest.

## Separate integration candidate

[Collector adapter patch](integration-candidates/sp-045-sp-046-collector.patch) adds only
Sp045ProjectionCollector against RoomAnalyticsSource.Collector from #127. It delegates to the shared
bridge and normalizes fresh subject outcomes, offline and cancel/busy without a second HTTP collector.
It is intentionally **not applied to #119 or #127**. git apply --check passes, but compile/runtime/combined
projection verification are **NOT_RUN** because the #127 classes are absent here. The patch is a reviewable
adapter proposal; it does not implement the durable planner, exact-ref extension, schema, factory or hooks.
The Planner must return persisted frozen jobs; freeze allocates once, recovery reuses the same request.

## Hooks and retention required with #127

| Trigger / existing SP-045 point | Integration action after commit | Gate |
|---|---|---|
| MetricCollectionCoordinator.CommitListener after SnapshotWriter delivery (manual/Worker/daily) | Compose with provider.afterCommit; coalesce affected registered queries; materialize after collection transaction, then publish invalidation | #127 persistent query registration + shared DB |
| Frozen query refresh | Collect all frozen jobs; materialize one separate UUID with errors, retained samples and exact subject references | Durable planner + #127 Inputs extension |
| PublishedPost metadata/import/revalidation on current revision | Rematerialize registered queries whose cohort/grouping is affected after metadata transaction commits | SP-041 metadata event adapter; no invented topic/format |
| AppContainer.retireMetrics / Channel retirement | Cancel old revision jobs/daily identities; Snapshot cleanup remains scoped to r; remove/invalidate projections referring to r after transaction | Combined retention/cleanup policy, preserve B/r+1 |
| Reconnect r→r+1 | Old query/snapshot publication rejected; ownership GET/import/revalidate before POST jobs at new revision | Existing scoped ownership guard + #127 Publication monitor |
| RoomAnalyticsSource.commit / watch | Notify only after immutable full payload/reference commit; reattach reads persisted UUID | #127 invalidation tracker; do not notify from preflight |

Projection retention must never leave a live projection pointing to deleted private inputs. Until the
shared transaction/cascade policy is implemented, production wiring stays unavailable. Keep immutable
public definition registry entries still referenced by another channel/revision/namespace. Background hook
and metadata/cleanup integration are dependency work, **not verified runtime behavior in #119**.

## Review/acceptance still required

Combined fresh/1–6 upgrades; reference integrity + rollback; same UUID/payload after process death;
identical metadata produces different new commits; old replay does not change latest; multi-scope partial
errors retain correct good references; background/metadata/retirement invalidation. These are NOT_RUN here.
SP-048 goal writes and SP-047/SP-049 UI are outside this continuation.
