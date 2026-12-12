# SP-045 continuation · 07/12/2026

Owner Tô Lãng Nghị. Local implementation only; no push, GitHub comment/review request, merge or issue closure.
Source tested and committed: **f6abcf6fd197e9e33ca12e05cc04c5482f80c07e**.

## Baseline and current schema

Checkout Social_Pilot-SP045-production / feat/sp-045-production-snapshots was clean at
bfa61be799ef96a1c4543c50c407d470c8405c94 before evidence capture. Fetch succeeded with network permission;
main is **b5dc95fee71c52e07222c64a8a8c05cc401e19b1**. Main was merged locally at
27582d2666fe34465aaf033cfd28d078a8e22796 without conflicts. AppContainer retains production
open(), queue/publish adapters, Channel/disconnect/credential cleanup, comments/PublishedPost, editor,
AI/budget/navigation together with the existing conditional Snapshot wiring.

Production is **AppDatabase v6**, chain 1→2→3→4→5→6, exports 1–6. The 5→6 edge belongs to
SP-026/#126 (main merge 66089cd). AppDatabase.java and all production exports are identical to fetched
main. No production Snapshot migration, entity/DAO registration or runtime analytics DB was added.

Read CONTRIBUTING/development, Room/analytics/social contracts, both local TV4 plans, current manifests,
SP-041 PublishedPost/reconnect handoff, #119/#127 bodies/reviews/comments/CI and #126/#87 evidence;
SP-046 integration continuation/source was inspected read-only. No applicable AGENTS.md was found.
[Baseline record](evidence/sp-045/continuation-2026-12-07/baseline.json).

## New implementation

- Candidate **v7**, PROPOSED_6_7 only in androidTest, includes all **14 production v6 entities exactly**,
  including publish_jobs/request keys, plus four Snapshot tables. Room processor exported candidate7
  separately. Old candidate6 is historical; it is not a production schema or an upgrade input for production.
- Candidate migration tests now start from each v1–v6 export. They preserve Draft IDs/NULL/UTC/sequence,
  Channel/Brief/version/approval, post/comment/query/checkpoint/membership and v6 queue state/dispatch/
  container/post/local-post IDs, nullable permalink, error/nextAction, request keys/revision and unique/FK.
  An injected DDL failure rolls back to production v6 and keeps queue/draft readback through AppDatabase.open().
- FrozenMetricCollection accepts pinned query/scopes/namespace/jobs/definitions, checks the whole batch
  before provider IO and delegates to the existing coordinator/store. Exact per-subject attempt references
  include refreshes after requestedEnd, while history and business-period semantics stay unchanged.
  FAKE tests cover multi-scope offline/retained-good, replay, stale revision, changed definitions/namespace,
  post-window attempts and two business periods in a wider historical query. Room bridge/reopen is tested.
- Existing RoomPostOwnership/reader/writer/cleanup and Worker/daily behavior were traced and regressed:
  current install local post IDs; fresh ownership GET/revalidation after reconnect; namespace isolation;
  atomic sample/definition/attempt rollback; last-good/0/null/time/provenance; cancel/r→r+1/A preserves B.
- [SP-046 proposal and hook matrix](sp-045-sp-046-integration-proposal-2026-12-07.md) plus a separate
  unpublished collector patch preserve PR boundaries. No #127 source was copied into production here.

## Verification on the new tree

Windows, JDK Temurin21.0.13+9, Gradle8.13 --offline, AGP8.13.2, Room2.8.5,
SDK36/min23. JAVA_HOME used .reviews/pr70-tools/jdk-21.0.13+9; ANDROID_HOME used its sdk.
API23 emulator-5590 and API36 emulator-5592 used isolated QA AVDs under .reviews/sp041-devices,
started hidden/no-window/read-only. The live Pixel9/API37 AVD was not opened or modified.

| Command/device | Expected → actual | Evidence |
|---|---|---|
| android: gradlew.bat --offline --no-daemon --console=plain :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest | build app/test APK, JVM green, lint no errors → PASS; **755/755**, 50 suites, 0 fail/error/skip; lint **0 errors/73 warnings** | [Build](evidence/sp-045/continuation-2026-12-07/build.txt), [JVM cases](evidence/sp-045/continuation-2026-12-07/jvm-summary.json), [lint XML](evidence/sp-045/continuation-2026-12-07/lint.xml) |
| run-device.ps1 -Serial emulator-5590 / API23 | candidate+production regression, Worker and process readback → **80/80 + 2/2 phases PASS**, 0 fail/skip | [API23](evidence/sp-045/continuation-2026-12-07/api23.txt), [offline](evidence/sp-045/continuation-2026-12-07/api23-offline-connectivity.txt) |
| run-device.ps1 -Serial emulator-5592 / API36 | same → **80/80 + 2/2 phases PASS**, 0 fail/skip | [API36](evidence/sp-045/continuation-2026-12-07/api36.txt), [offline](evidence/sp-045/continuation-2026-12-07/api36-offline-connectivity.txt) |
| node docs/contracts/verify-analytics-examples.cjs | fixture formulas → **75/75 PASS**, MO_PHONG | [Log](evidence/sp-045/continuation-2026-12-07/analytics.txt) |
| node docs/api-verification/instagram/verify-fixtures.cjs; verify-api-fixtures.cjs | mock and sanitized offline response replay → PASS; no live API claim | [Mock](evidence/sp-045/continuation-2026-12-07/instagram.txt), [sanitized](evidence/sp-045/continuation-2026-12-07/instagram-sanitized.txt) |
| node docs/verify-sp-045-draft-fixture.cjs | v1 42/11/7, NULL/UTC/sequence → PASS | [Log](evidence/sp-045/continuation-2026-12-07/draft.txt) |
| git diff/check + production/candidate schema comparison | production v1–v6 unchanged; 14 exact roots in candidate7 → PASS | [Source hashes](sp-045-file-manifest.json), [results](evidence/sp-045/continuation-2026-12-07/results.json) |
| git apply --check docs/integration-candidates/sp-045-sp-046-collector.patch | separate adapter patch applies → PASS; compile/runtime **NOT_RUN** pending #127 | [Proposal](sp-045-sp-046-integration-proposal-2026-12-07.md) |

Each API's 75-test batch = SnapshotRoom19 + ChannelMetricBinding7 + RoomWorker/bridge3 + production
CommentMigration6 + BriefMigration4 + EditorPersistence6 + ChannelRepository21 + PublishQueue7 +
production Comment/Metric wiring2. Five additional WorkManager tests cover daily durable identity,
retry/deadline/manual queue/cancel/revision and period serialization. Two explicit offline phases run
SnapshotRoom processDeathReadback with force-stop between processes; test asserts PID differs and
snapshot/collection/attempt IDs, value0, observedAt/collectedAt/basis survive. Active default network:none
was captured and QA network settings restored. Each invocation uses FAKE/MO_PHONG, including namespace
API_THAT tests; there were **0 Meta requests** and no live credentials were used.

Query plans on 160 persisted collections use scoped Snapshot/attempt indexes and sample PK. SQLite uses
a temporary sort for deterministic ordering; no claim of sort elimination or production-scale performance.
[API23 plan](evidence/sp-045/continuation-2026-12-07/api23-query-plans.txt),
[API36 plan](evidence/sp-045/continuation-2026-12-07/api36-query-plans.txt).

The first build could not write Gradle cache inside the sandbox; it was rerun with approved cache access.
Initial bridge compile found package-private mapping access; canonical expectedDefinitions helpers fixed
it without widening constructors. [Red log](evidence/sp-045/continuation-2026-12-07/build-bridge-access-red.txt).
Final gates were rerun after separating fresh attempt refs and business periods, not to replace old red
results. Earlier green runs/first device logs are retained with first-/before- names, but are not added to
final counts. No minSdk increase, lint suppression or assertion removal. Lint warnings are recorded in
full (security preference, Gradle dependencies and existing UI/resource locations); no new metric source
location appears in the warning report. Historical 732/732 and 68+2 are not current results.

## External gates and precise status

[Thiện on #119](https://github.com/nigPeter2503/Social_Pilot/pull/119#issuecomment-7474215326)
confirms v6 roots/queue preservation and no pending brief/editor schema PR; it explicitly asks Đạt to
assign the next slot. [Thiện on #127](https://github.com/nigPeter2503/Social_Pilot/pull/127#issuecomment-7474854456)
requests the same rebase/slot and distinguishes candidate from real dashboard data. Neither is a slot ACK
or production approval. #119/#127 reviews were empty at capture; each published old head has four green
CI checks. Those CI results apply to bfa61be/bc1872f, **not this unpublished local source**. Raw read-only
GitHub responses are retained beside results; SP-012 issue comments also contained no slot ACK.

| Layer | Current state / owner opening the gate |
|---|---|
| Snapshot candidate v7 / FAKE | PASS targeted fresh/1–6 upgrades, constraints, rollback, ownership, Worker, reopen |
| Production root v6 | PASS targeted regression; AppDatabase/exports exactly fetched main |
| Production Snapshot persistence | NOT_REGISTERED; Đạt ACK exact base/owner/source→target/tables/order, then Nghị register/export/readback |
| Default collector/subscription | DEPENDENCIES_UNAVAILABLE; no schedule activation |
| SP-046 combined materialization/refs/hooks | NOT_RUN; #127 dependency, durable planner/exact refs and retention integration required; separate proposal supplied |
| API_THAT follower/POST and T1/T2 | NOT_RUN, no production IDs; Minh verify grants/current revision/version; user separately authorize request scope/budget after production persistence/readback |

Follower has no POST dependency. POST additionally needs current-install ownership and per-query/media/
metric/version grants. READ_COMMENTS/Explorer/SP-066 do not prove those grants or T1/T2. Do not backfill
history, edit clocks or replace missing numeric data with0. Two future real compatible app collections
with persisted IDs/readback are still required. SP-045 is **not complete**.

[Handoff](handoffs/sp-045-analytics-input.md#continuation-2026-12-07),
[unpublished PR/ACK/review drafts](sp-045-continuation-pr-draft.md),
[current verification](sp-045-current-verification.json), [live NOT_RUN](sp-045-live-manifest.json).
30/11 and 01/12 evidence remains unchanged; their former current manifests are archived in this run's folder.
