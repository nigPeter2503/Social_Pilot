**Publication update:** source commit **37055c1b5929a308a26fbd235b471f2a0b4f138e** now pins the tested Android tree. User authorized push and short review comments; CI for the new PR head must be read separately. Capture-time manifests/results remain historical evidence.

# SP-046 preparation before main v7 · 08/12/2026

Worktree Social_Pilot-SP046-production / feat/sp-046-production-projection. HEAD **bc1872f0c98dd6dd9030bfc904a60b27cf8ee7e4**, historical tested source f02fdc2948a9e83299374d29f8a6f673ae06244e;
merge-base **1bbf86b1e61c4060ada05f47f54021a12f2053f7**. Remote main **b5dc95fee71c52e07222c64a8a8c05cc401e19b1** is v6, so production 7→8 is **WAIT_MAIN_V7_SHA**.
No production AppDatabase/exports/builder change, no AppDatabase/8.json and no claim of production readiness. #132 is OPEN.
Tested source commit **37055c1b5929a308a26fbd235b471f2a0b4f138e**; capture-time overlay SHA-256 **943e3f980f5dddf50cbeaad0dca5c957612f248006d8a77c6b6b6010f2a46a8e**;
[source manifest](evidence/sp-046/preparation-2026-12-08/source-manifest.json), [patch](evidence/sp-046/preparation-2026-12-08/source.patch).

## Candidate implementation

DurableProjectionPlanner persists the whole-query UUID, exact immutable query, namespace, scopes, jobs, canonical
definitions and collection identities before execution. It checks current Channel/revision/account/local post ownership
within that transaction. Restore validates canonical inputs and reuses identities; resumeProjection replays completed
commits without collection or sequence promotion. Two new executions with identical metadata have different UUIDs.

Sp045ProjectionCollector completes the old apply-check-only adapter using the shared FrozenMetricCollection and
MetricCollectionCoordinator. The #119 seam and RoomSnapshot classes are explicitly copied for candidate compilation;
no second HTTP collector/runtime database is created. SnapshotProjectionInputs re-reads samples and exact subject
attempts from the same Room transaction that inserts immutable payload/errors/query/references. A frozen collection's
attempt after requestedEnd is included without admitting samples after that boundary. Provider business periods are
independent of the historical window. Local failures remain errors,0/null/reason and last-good semantics remain intact.

Callable materializeAffected hooks persist actual committed MetricJob identities, then rematerialize registered queries
without HTTP; metadata-only hooks inherit the preceding frozen collections. Both retain post-window exact references.
retireInputs removes all namespace/multi-channel projections/plans referencing the retired scope in the same transaction
as source cleanup; rollback/reopen/retry preserves B/r+1. retainsInput provides a conservative exact-reference scan for
retention inside the deletion transaction. No TTL is added. Room invalidation is after commit; consumer callbacks have
no Room transaction. **Production Worker/metadata/disconnect adapters are not wired yet**: that belongs to the gate's
main v7 integration, not this candidate proof.

Candidate schema: analytics_projection_commits retains PK sequence, unique commitId and index(queryKey,sequence).
analytics_projection_executions has PK commitId and index(queryKey); payload is frozen request. It deliberately has no
FK to a projection that does not exist before execution. Multi-scope ownership/reference integrity is checked in the
shared transaction and retired plans/projections are removed together. Exact input refs stay in immutable payloads;
no separate reference index table was added. Retention scans preserve every referenced immutable input, including
replayable older commits. #127's final schema diff must review this design after pinning main v7.

ProjectionPreparationDatabase is a **private fresh-only candidate v1**:12 old v5 roots +4 Snapshot tables +projection
+execution =18. It is not production v7, does not include queue v6, and proves no production upgrade path.
Historical ProjectionCandidateDatabase/6.json remains unchanged. AppContainer.analytics still reports dependencies
unavailable. DTO/query consumer 0.1.0 and merged#89 repository/attempt identity fixes remain unchanged.

## New verification

Same JDK21/Gradle8.13/Room2.8.5/SDK36/min23 environment as SP-045. Command:
gradlew.bat --offline --no-daemon --console=plain :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest.
Build and both APKs PASS; **735/735 JVM,49 suites,0 fail/error/skip; lint 0 errors / 8 warnings**.
These are new runs, not the historical735 count. Analytics validator **75/75** rerun with MO_PHONG inputs.
[Build](evidence/sp-046/preparation-2026-12-08/build.txt), [JVM](evidence/sp-046/preparation-2026-12-08/jvm-summary.json), [formulas](evidence/sp-046/preparation-2026-12-08/analytics.txt).

Each API23/API36: **27/27 Room cases +6/6 offline process phases PASS**.16 existing source/repository/consumer cases
plus11 new candidate cases, then old projection seed/read, completed frozen request seed/read and pre-execution plan
seed/read with force-stop between processes. [API23](evidence/sp-046/preparation-2026-12-08/api23.txt), [API36](evidence/sp-046/preparation-2026-12-08/api36.txt).
Offline default-network:none and changed PID are asserted. QA app data was reset only between SP-045v7 and #127v5
APKs to avoid an unrelated downgrade on disposable read-only AVDs. No live app/credential or Meta request was used.

Independent expected checks: persisted follower0 survives restart; historical follower10 at150 remains the sole sample
for[100,300] even when a fresh99 sample arrives at500; the exact500 attempt is referenced. Metadata preserves that ref;
background attempt550 is referenced while sample12 at550 remains excluded. Coverage for this gauge fixture is one
eligible historical sample; it makes no delta/growth/ER claim. Missing baseline is not synthesized. Existing analytics
fixtures independently calculate(12+3+5)/400×100=5%,100→95 givesdelta−5/growth−5%, zero denominator/null/PARTIAL,
zone/group/coverage cases against the contract; formulas were not changed. No goal-write/UI/AI-report expansion.

Rollback trigger keeps prior data and durable plan, retry executes no extra HTTP; corrupt/missing plan or failed plan
storage cannot become empty success. A/r cleanup removes multi-scope/all-namespace projections and keeps B/r+1.
Initial test compilation used package-private result constructors; a test-only factory in the provider package fixes
that without widening production constructors. Earlier/pre-hook passes are archived and not added to final counts.

## Remaining gate and handoff

Normal #119 owner/reviewers must publish/review/merge production v7 under separate authorization. Nghị then pins exact
main v7 SHA, synchronizes#127, registers7→8/entity/DAO/export on the same DB, binds production event adapters and atomic
disconnect/retention, and runs fresh/all 1–7→8 plus production repository/consumer tests. Those production checks are
**NOT_RUN**. Candidate snapshots are real Room but provider inputs are FAKE, including API_THAT namespace fixtures.
T1/T2 real reconciliation remains NOT_RUN pending Minh's current grants and explicit live request budget; Thiện's old
consumer ACK is not acceptance of this source/binding. Published-headCI4/4 applies only tobc1872f, not this local diff.
No push/comment/request review/merge/closure. [Manifest](sp-046-current-verification.json),
[live](sp-046-reconciliation-manifest.json), [contract](handoffs/sp-046-dashboard-contract.md).

New text logs normalize line endings/trailing whitespace only. Historical evidence files remain unchanged.
