**Publication update:** source commit **b339ba01c586874d773b83dd944e5e71fb1ba0c9** now pins the tested Android tree. User authorized push and short review comments; CI for the new PR head must be read separately. Capture-time manifests/results remain historical evidence.

# SP-045 production v7 · 08/12/2026

Owner Tô Lãng Nghị (TV4). Worktree Social_Pilot-SP045-production, branch feat/sp-045-production-snapshots.
HEAD **131da6cdc599657f061a328e3963e87b45e2b187**, base/main **b5dc95fee71c52e07222c64a8a8c05cc401e19b1**. Tested source commit **b339ba01c586874d773b83dd944e5e71fb1ba0c9**; capture-time parent HEAD and overlay remain recorded;
overlay SHA-256 **52846e65c0be422510f7ab9ef996581925741527d832832a5468fccacafd1d56**. [Exact source files, Git blob SHAs and APK hashes](evidence/sp-045/production-v7-2026-12-08/source-manifest.json)
and [complete source patch](evidence/sp-045/production-v7-2026-12-08/source.patch) pin this verification; source files were verified against this commit.

## Result and schema

Applied [Đạt's ACK](https://github.com/nigPeter2503/Social_Pilot/pull/119#issuecomment-7489400830):
SP-045/#119 owns 6→7. #132 head 193abd007e210254ffc1442987114ece904ac80f is OPEN, not merged.
AppDatabase now registers metric_definitions, snapshots, metric_samples, metric_collection_attempts,
SnapshotRoomQueries and RoomSnapshotDao.Schema, MIGRATION_6_7, open()/builder and AppDatabase/7.json.
Same socialpilot.db, no destructive fallback. All 14 v6 entities and exports 1–6 unchanged.
Root v6 upgrade uses AppDatabase/6.json; historical SnapshotCandidateDatabase/6.json is not used.

DDL matches #132: definition PK; namespace/channel/subject/collection unique Snapshot; cascade channel→snapshot/attempt
and snapshot→sample; definition FK NO ACTION; sample PK includes periodKey. Scoped Snapshot/attempt,
definition and snapshot/observedAt indexes remain. [DDL/export/root comparison](evidence/sp-045/production-v7-2026-12-08/schema-summary.json).
POST still resolves local PublishedPost under current install, namespace, scope/revision and checks ownership
again in the atomic definition/sample/attempt transaction. Error attempts retain last-good. Collection identity
survives retry/restart; manual/new revision collections use fresh IDs. Cleanup is channel+retired revision across
all namespaces, cascades samples, retains shared definitions/B/r+1 and is idempotent after reopen. No TTL added.

AppContainer binds the shared DAO and existing coordinator/ChannelMetricProvider. Follower admission still requires
current capability, binding/version and credential; POST transport remains closed pending exact target/metric grants.
No daily schedule was activated and no Meta request was made. This local production-schema proof is not live acceptance.

## New verification

Windows, Temurin21.0.13+9, Gradle8.13 offline, AGP8.13.2, Room2.8.5, SDK36/min23.
JAVA_HOME=.reviews/pr70-tools/jdk-21.0.13+9; ANDROID_HOME=.reviews/pr70-tools/sdk.
Build command in android: gradlew.bat --offline --no-daemon --console=plain :app:assembleDebug
:app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest.

| Check | Expected → actual | Log |
|---|---|---|
| app/test APK + JVM + lint | PASS; **755/755**,50 suites,0 fail/error/skip; **0 errors / 73 warnings** | [build](evidence/sp-045/production-v7-2026-12-08/build.txt), [JVM](evidence/sp-045/production-v7-2026-12-08/jvm-summary.json) |
| API23 emulator-5590 | production fresh/all1–6→7, roots/queue/ownership/rollback/Worker → **82+2 PASS** | [log](evidence/sp-045/production-v7-2026-12-08/api23.txt) |
| API36 emulator-5582 | same → **82+2 PASS** | [log](evidence/sp-045/production-v7-2026-12-08/api36.txt) |
| validators | analytics **75/75**; IG mock/sanitized offline replay, Draft PASS | [analytics](evidence/sp-045/production-v7-2026-12-08/analytics.txt), [IG](evidence/sp-045/production-v7-2026-12-08/instagram.txt), [replay](evidence/sp-045/production-v7-2026-12-08/instagram-sanitized.txt), [Draft](evidence/sp-045/production-v7-2026-12-08/draft.txt) |
| schema roots/DDL | 14/14 root entities exact, exports 1–6 unchanged, additive DDL equals fresh7 | [script](evidence/sp-045/production-v7-2026-12-08/verify-schema.cjs) |

Each API:77-test batch +5 WorkManager cases +2 explicit offline/process phases. SnapshotRoomDeviceTest now opens
AppDatabase directly; its six source-version paths bypass helper migration before production open. It asserts Draft
NULL/UTC/sequence, Channel/Brief/version/approval, post/comment/checkpoint/membership, queue/request keys and new writes
after reopen. A migration fault rolls back to raw v6; normal production open then recovers to v7 with queue intact.
Other regression tests separately compare Room exports and real builder paths. Worker/binding/bridge also use AppDatabase.
Two added tests prove physical cascade/definition NO ACTION and restart cleanup across namespaces while retaining B/r+1.
Offline state and changed PID are asserted; original snapshot/collection/attempt IDs,0,timestamps/basis survive.

Query plans use160 persisted collections and assert scoped Snapshot/attempt indexes and sample PK;
SQLite still uses temporary sorting. This is index evidence, not a production-scale benchmark.
[API23 plans](evidence/sp-045/production-v7-2026-12-08/api23-query-plans.txt), [API36 plans](evidence/sp-045/production-v7-2026-12-08/api36-query-plans.txt).

Red evidence retained: inherited Snapshot DAO in historical comment fixture caused the initial test compile failure;
fixture now explicitly rejects the unavailable port. Wiring test expected CANCELLED although coordinator's existing
unknown-scope admission returns FAILED; corrected assertion retains gap check. API36 initially had an unresponsive
ADB transport on5592; only isolated QA AVD was restarted read-only on5582. No live AVD was opened. Full general UI
suite NOT_RUN. Historical755/80+2/75 from07/12 is not used; identical JVM/fixture totals above come from new runs.

## CI, handoff and remaining work

GitHub responses under github/ record all fetched comments/reviews and four green checks on published131da6c;
those checks do not validate the new source commit. Review P3 title/body is addressed in the local draft only.
Old evidence bytes/manifests are preserved. Current source/test results and limitations are in
[verification](sp-045-current-verification.json), [live NOT_RUN](sp-045-live-manifest.json),
[DAO handoff](handoffs/sp-045-analytics-input.md), [draft PR/comments](sp-045-continuation-pr-draft.md).

SP-046 remains separate. After normal #119 review/merge, pin exact main v7 SHA and integrate7→8; agent did not merge
to open that gate. Minh supplies current Channel/revision/version and READ_FOLLOWER_COUNT; POST also needs current
local ownership and per-metric/query/media/version grants. Live test owner authorizes scope/request budget separately.
Then Nghị collects real T1 and later compatible T2/readback, and Thiện reviews the new production source/binding.
No push/comment/request review/merge/issue closure; SP-045 and SP-046 are not marked complete.

New text logs normalize line endings/trailing whitespace only. Historical evidence files remain unchanged.
