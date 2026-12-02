# SP-046 · Production integration continuation · 01/12/2026

Owner Tô Lãng Nghị (TV4). Branch `feat/sp-046-production-projection`, isolated worktree
`D:\CNTT\mobile\Social_Pilot-SP046-production`. Publication of this continuation is authorized
by the owner; the follow-up Draft PR retains the production acceptance gates below.
Fetch and `ls-remote` both verified main **`8f1438f8a1a861d5bfd79a92b260ddc2e581ede5`**.
Before publication, main was fetched again at **`1bbf86b1e61c4060ada05f47f54021a12f2053f7`**
and fast-forwarded locally. Its only addition is `docs/sp-057-project-report.md`; the tested
Android source hashes match [the source manifest](sp-046-production-file-manifest.json).
Verified source is committed at **`f02fdc2948a9e83299374d29f8a6f673ae06244e`**.
Capture-time `workingTreeChanges=true` in evidence describes the original test run;
the source manifest matches this commit. Later publication edits only pin documentation.
SP-046/#89 is merged at `8ca0a07b3e57a186a022eacb21c81d994a04b367`; its attempt-ID fixes
remain in place. SP-041/#87 is merged at `8af857a400346f888b7c985c9653edb3dfc51b47`.

## Source and transaction boundary

`RoomAnalyticsSource` uses the supplied shared Room instance and the proposed
`analytics_projection_commits` table. It never opens another runtime database.
Each row contains an immutable full Batch, exact serialized query/namespace, a UUID,
and input references (snapshot/sample/definition/period and subject-attempt identities).
The input reader runs inside the same transaction as this materialization. Subject
collection writes may precede materialization; the dashboard commit represents the
frozen full captured projection, not a claim that remote endpoints collected atomically.

`refreshProjection` delegates collection through the SP-045 bridge. After collection,
it captures all retained eligible inputs across all query scopes and commits a new UUID,
payload and errors together. A normalized collector failure still captures last-good and
persists error/offline state. Storage failures become SourceFailure with fixed local
codes; they never become successful empty results. No provider HTTP, Worker or scheduler
is added to the SP-046 repository.

`commit(query, uuid, refresh)` is the redelivery entry point: persist its UUID in the
upstream durable request before redelivery. Replay returns the original frozen commit;
replaying an older commit never promotes it over a later sequence. The UUID is unique
across queries/namespaces and cannot be borrowed by a different scope set or window.
`readCached` deserializes the stored UUID and payload without sampling inputs or generating
an ID. `prepareCached` explicitly registers a previously unseen query from local history,
including an empty history, in a transaction without collection. The repository calls this
on IO before offline reads. Registration is idempotent and preserves existing errors.

Room invalidation watches committed projection/Channel changes. Publication uses the
same ChannelRepository monitor as reconnect/disconnect/reauth; its read check ends before
the consumer action, so it holds no Room transaction over a consumer callback. The
materialization write remains guarded through transaction completion. All production
Channel mutations currently use that repository; direct DAO mutations must not bypass it.

## SP-045 comparison and remaining integration

Read-only comparison used clean candidate **`bfa61be799ef96a1c4543c50c407d470c8405c94`**,
with verified source `438fa9b106bde7d9132917bf7ab4c13eec4c9993`. It adds
`RoomSnapshotDao`, `SnapshotRows`, `SnapshotRoomQueries`, `SnapshotSchema`,
`RoomPostOwnership` and conditional metric binding. These files are **not in main** and
were not silently copied into this branch. Main already contains SnapshotDao/history,
SnapshotWriter and MetricCollectionCoordinator ports used by this integration.

`SnapshotProjectionInputs` maps those existing ports under the encompassing transaction:
exact scope/revision/namespace, pinned registry definitions, local cohort, requested
period, history including the end boundary, and last-good channel values before the
start. It records subject-attempt references and normalizes latest outcomes. Conflicting
subject attempts at an identical completion time fail closed when the port cannot prove
their ordering. SP-045's operation labels (`FOLLOWER_COUNT`, PostRequest.Query) map to
the shared READ operations. Follower bindings are pinned per **ChannelScope**, not merely
per platform. Aliases such as views/likes/unique viewers are rejected. Reach retains
DISTINCT_TOTAL/LIFETIME; reviewed alignment must be supplied explicitly.

The production bridge must call MetricCollectionCoordinator for a frozen set of jobs,
aggregate every subject's outcome/offline state, then materialize this query. Background
collection, metadata changes and cleanup must materialize/invalidate affected registered
queries after their shared transaction commits. That upstream hook/bridge and scoped
projection retention/cleanup policy still need SP-045/Channel owner integration. The
factory does not invent jobs, metric grants or bindings for missing dependencies.

`AnalyticsProductionFactory` is connected to `AppContainer.analytics`. Its Provider is
called with the actual shared database, and must deliver a DAO on that instance, registry,
per-scope follower definitions, reviewed alignment and collector bridge. Main v5 lacks
the Snapshot/projection schema, so the default result is **DEPENDENCIES_UNAVAILABLE**,
repository null. There is no RAM fallback. READY cannot be claimed on current main.

## PublishedPost and live target

Uses `PublishedPostRepository` over `CommentRoomStore` on the shared AppDatabase v5.
No blocker waiting for SP-041 merge remains. Metadata title/publication time are retained;
topic/format are unknown because SP-041 does not provide those fields. Lookups use the
local IDs returned on the current installation. The [01/12 mapping](handoffs/sp-041-production-posts-2026-12-01.json)
is installation-specific evidence only: Facebook `1427548503779474_122109617565532657`,
Instagram `18111630677338097`. Import/revalidate ownership at the current revision through
`container.commentAccess.importPost(container.publishedPosts, currentScope, externalId)`.
A stable root after reconnect does not authorize snapshots from the previous revision.
READ_COMMENTS does not grant follower or post metrics.

## Verification

Final build/JVM/lint/AndroidTest APK **PASS**: **735/735 JVM, 49 suites, 0 failure/error/skip**;
lint **0 errors/9 warnings**. Analytics fixture **75/75**. Each of API23 and API36 passed
**16/16 Room tests + 2/2 process-death invocations (18/API)**. Offline was confirmed by
`Active default network: none`; PID differed across seed/read. API36 was rerun after
the first network-disable request had not yet removed the default network. Network
settings were restored; live emulator API37 was untouched.

| Fixture/manual expectation | Actual assertion |
|---|---|
| Retain follower 0 observed at 50 before [100,300], plus reach 0 at 200 | Two samples; real local post lookup/title, no invented alignment, latest numeric receipt 201 retained |
| Follower collection fails at 250 | READ_FOLLOWER_COUNT/NETWORK_ERROR, offline=true, attemptedAt=250; samples remain; subject execution is recorded as an input ref, not dashboard UUID |
| New follower 7 + permission error during query refresh | Repository callback PARTIAL; new repository/consumer renders 7 with ERROR/offline and retained provenance |
| Same metadata twice, then replay first UUID | Two durable commits; replay returns the first payload but latest read still returns the second UUID |
| Query never collected, including empty cache | Offline registration commits once without a collector; null attempt time is preserved and readback UUID stays stable |

Results are recorded after the final build/device run in
[the results manifest](sp-046-production-results-2026-12-01.json). The candidate database
is test-only: full production v5 roots plus the projection table, proposed 5→6 migration.
It has no Snapshot Room tables. Snapshot history in the mapper test is a labeled simulated
SnapshotDao; Room projection and PublishedPost paths use real Room. This does not prove
the unmerged SP-045 Room adapter, a combined Snapshot/projection migration, or a production
builder at v6. Existing production AppDatabase and exported schemas v1–v5 remain unchanged.

Build uses JDK Temurin21, Gradle8.13 offline and SDK36/min23. Initial JDK25 task creation,
Room test resource-closing compile error, API24 Map helpers, and null timestamp unboxing
in first-query registration were corrected; red logs
are retained separately. No suppressed lint errors or raised minSdk are used.

## Acceptance and next providers

Live reconciliation **NOT_RUN**: SP-045's current manifest has no app production T1/T2,
snapshot/collection IDs or readback. No Meta request was made. No samples are declared
reconciled or excluded from a nonexistent pair. The existing formula fixtures cover manual
expected values, negative delta, zero/null, incompatible semantics and partial coverage.

- Đạt/Thiện: assign the **combined** Snapshot/projection slot, source/target/base/order;
  do not reuse SP-041's 4→5 slot or register two competing v6 migrations.
- Nghị/SP-045: integrate the real DAO on shared Room, exact-query collector bridge,
  background/metadata invalidation and scoped cleanup; validate combined rollback,
  fresh/all supported upgrades, process death, query plans and input readback.
- Minh: verify the actual app grant per Channel/revision/operation/version; post metrics
  require per-query/media evidence and current PublishedPost ownership.
- Nghị then Thiện/SP-047: collect T1 and later T2, pin all IDs/definition/window/source,
  calculate expected independently, compare repository output and coverage/exclusions,
  then acknowledge the resulting source/consumer revision. Historical ACK/merge of #89
  is not production acceptance.

The original verification run made no external writes. The owner subsequently authorized
push and PR body publication. No review request, message, PR merge or issue closure is included.
