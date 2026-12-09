# SP-045 durable POST verification · 09/12/2026

Owner Tô Lãng Nghị (TV4). Source **`1a03b72b560ad54270ac86217bdc780d05e09b8a`**.
Continuation base `e3ab52fbf61d6bd422b755a248d41629756bf0d6`.
Main preflight `b5dc95fee71c52e07222c64a8a8c05cc401e19b1`/v6; #119 base/head unchanged,
#127 head `b0687517d7558ce90c63bac705d47b48d2df4c15`. Both preflight heads have 4/4 successful
checks. Those checks do not cover this change. Source/publication and final results are pinned
in the accompanying manifests; the exact publication head/CI/body readback is in the workspace
root `SP045-SP046-PUBLICATION-2026-12-09.json` and PR #119.

## Implementation and root cause

The old production binding always used `EvidenceSource.UNVERIFIED`; its in-memory Evidence
held a Snapshot and there was no writer or restart-safe identity. The new production provider
uses `PostVerificationJournal` and exposes explicit `verifyPost(request, media, callback)`.
An ordinary read never probes or promotes metadata, READ_COMMENTS, generic operation grants,
Explorer or fixtures. Test providers remain explicitly FAKE/MO_PHONG, including API_THAT namespace.

- `PostVerificationSession` pins the original current grant, actual stored POST decision (null
  means absent), local PublishedPost ID/ownership evidence, exact query/account/revision/version/
  period and the journal before wire. A temporary per-metric authorization is private to that
  verification. Existing adapter admission, bounded GET, normalization and callback guards apply.
- Only a successful, normalized, numeric exact-target observation produces a verification record.
  Numeric zero is valid. The probe writes no Snapshot, MetricSample, CollectionAttempt or T1 label.
  Provider failures, unsupported mappings and omitted/invalid values never mint grants.
- Commit compares grant identity, prior POST decision, prior journal and ownership inside the
  same AppDatabase transaction. Simultaneous probes of one journal may commit at most one winner;
  another verification must retry explicitly. Concurrent unrelated targets conservatively share
  this Channel CAS boundary. No network runs inside the transaction or callback transaction.
- Cancel linearizes with delivery and its entire commit on the existing adapter Pending monitor.
  Cancellation before delivery suppresses callback and persistence. If delivery wins, cancellation
  waits until that delivery/commit finishes. Exact commit-boundary race testing is separately marked.
- Restoration rebuilds the original target/identity descriptor. It never constructs a grant from
  the current Snapshot to validate old evidence. Fingerprint v1 covers platform/account/channel/
  external identity/revision/status, opaque credential ref/revision/status, session, linked Page,
  API version, scopes, POST decision event UUID and **all three exact expiry components**. The original fingerprint, nullable
  prior decision, media, decision UUID and full metric definitions remain in the record.
- verifiedGrant, OAuth token/refresh token, Keystore material and probe collection identity are not
  serialized. Restore checks descriptor constructors and metric-definition identity. Unknown,
  malformed or duplicate journal entries fail closed with LOCAL_ERROR; no empty-success fallback.

An additional race was reproduced on API23 with the fresh decision UUID assignment disabled:
re-recording an equal-value capability during GET wrongly returned verified=true (expected false).
The fix gives every explicit POST decision write a durable event UUID, including equal-value/ABA
writes. It participates in the original fingerprint. `decision-red-api23.txt` and red APK/source
hashes are separate from the green results; this was not a live or baseline acceptance run.

Explicit POST verification currently admits mapped Facebook Page queries with both existing Page
read scopes, and Instagram Professional IG_REACH with instagram_basic + instagram_manage_insights.
It does not add LinkedIn verification admission or mappings for unsupported IG/FB impression queries.
Media classification is an explicit input pinned to this verification decision; the metric GET
does not independently discover/revalidate media classification from a separate metadata endpoint.

## Persistence format for review

No Room schema/version/entity/DAO migration change. Production remains the existing v7/6→7
proposal on the same `AppDatabase`/`socialpilot.db`, 18 tables, with all 14 v6 roots and exports1–6
unchanged. No additional analytics runtime DB or TTL. Production SP-046 7→8 still waits for actual
main v7 SHA; sequential ACK remains valid.

The existing `channels.capabilitiesJson` column accepts legacy `ChannelCapability[]`. Once a POST decision event or verification
record exists, it stores `{formatVersion:1, capabilities:[...], postMetricEvidence:[...], postDecisionRef?:UUID}`.
The journal is independent of capabilities, so an absent operation stays absent. Ordinary unrelated
capability updates preserve the journal. Disconnect/reconnect clear it with the existing Channel
retirement/new-grant write. Old descriptors may remain after same-revision rotation but fail identity
checks; they cannot authorize the new grant. No automatic re-pin or TTL is used.

This is an explicit shared JSON format evolution requiring review with Channel/OAuth consumers.
This source reads both formats. An older binary expecting only the legacy array cannot read an
envelope after a POST verification; downgrade compatibility is not claimed. Inventory reads only
capabilities and never emits the verification journal. This does not silently allocate a schema slot.

## Execution checklist

- [x] Preflight status/branch/HEAD/remote main/PR heads/checks and existing evidence.
- [x] Durable producer, identity-preserving restore, explicit adapter verification and production wiring.
- [x] Add offline regression for codec, journal, persistence/restart, stale decisions, credential/
  reference/expiry changes, cancel/late callback, concurrent verification, A reconnect/B isolation,
  storage rollback and production last-good/401 ordering.
- [x] Final app/JVM/lint/test APK and focused API23/API36 results.
- [x] Final production/startup regressions and process seed/resume; manifests pin source and APKs.
- [ ] Publication/PR body and exact-head CI readback (workspace receipt records completion).

## Results and commands

[Results](evidence/sp-045/post-verification-2026-12-09/results.json),
[source/APK hashes](evidence/sp-045/post-verification-2026-12-09/source-manifest.json),
[source diff](evidence/sp-045/post-verification-2026-12-09/source.patch).
JDK21.0.13+9, Gradle8.13 offline, one worker, Xmx512m:

```powershell
# cwd: android; JAVA_HOME=D:/CNTT/mobile/.reviews/pr70-tools/jdk-21.0.13+9
# ANDROID_HOME=C:/Users/ASUS/AppData/Local/Android/Sdk
.\gradlew.bat --offline --no-daemon --max-workers=1 '-Dorg.gradle.jvmargs=-Xmx512m -Dfile.encoding=UTF-8' :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest
.\gradlew.bat --offline --no-daemon --max-workers=1 '-Dorg.gradle.jvmargs=-Xmx512m -Dfile.encoding=UTF-8' '-PdeviceTestRunner=com.socialpilot.app.core.MetricLiveRunner' :app:assembleDebugAndroidTest
```

- Expected/actual app/test APK builds SUCCESS; JVM **771/771, 52 suites, 0 failures/errors/skips**.
  Lint **0 errors/74 warnings**; the extra OldTargetApi warning is reported by this environment,
  not suppressed or addressed by changing target/version. `build-green.txt`, `isolated-build-quoted.txt`,
  `jvm-summary.json`, `lint.xml` retain the results.
- Each API23/API36: **35 POST cases** (12 previous binding +23 verification), **96 production/offline
  restart invocations** [89,5,1,1], **4 startup/inventory invocations**, **2 separate POST seed/resume
  process invocations** = **137**. Expected/actual PASS. Seed/resume uses real Room/Keystore with
  FAKE credentials, requires different PIDs and compares the original journal exactly; still zero
  collections/attempts. Normal read after restart performs only the explicitly FAKE transport GET.
- Four app/WorkManager DB/WAL checksums match around isolated startup. Inventory/readback never
  constructs AppContainer or restores disk WorkManager. This is scoped startup evidence, not a
  claim of zero IO across the whole application from a client request counter.
- Analytics validator75/75, IG fixture/sanitized, Draft and schema validators PASS. Schema/export
  guard confirms14 v6 roots/exports1–6 retained. `run-api.ps1`, `run-device.ps1`, `run-isolation.ps1`
  contain exact instrumentation commands; API23's already-booted AVD ran the same steps directly.
- JDK25 task-configuration failure, fixture checked-exception compilation failure and unquoted
  PowerShell Gradle property failure are retained as build/setup iterations. They are not counted
  as passing regressions. The red decision run is one intentionally failing case, also excluded.

## Exact remaining work

Can still code/test offline: a separately instrumented cancel-at-commit boundary race; concurrent
same-label creation in the existing follower live harness; media discovery/verification contract
and a constrained explicit POST live harness. Current concurrent POST journal CAS and two-process
identity restore are tested; they do not claim those distinct cases. LinkedIn explicit verification
and unsupported mappings remain outside this increment. Full UI instrumentation is NOT_RUN.

Review/merge: reviewers must assess the shared Channel JSON format, downgrade limit and new source;
previous review/CI are not approvals for it. SP-045 is not complete/merged. No new Room schema slot
is needed for this journal. SP-046 production7→8/fresh/all1–7 upgrades/consumer still need actual
main v7 exact SHA and subsequent integration tests, without re-requesting the sequential ACK.

Live: POST exact-target verification/T1/T2 and real-provider fault/rotation acceptance remain
NOT_RUN. They require a newly approved endpoint/request budget; current remaining Meta budget is0.
No re-login or generic Meta permission request is justified by these FAKE tests. Media classification
is explicit input, not independently established by the metric GET; no new media capability is claimed.

Every remaining test is NOT_RUN unless the exact coverage above says otherwise. Earlier
capture and test iterations remain separate; see `evidence/sp-045/post-binding-2026-12-09/` for
the handed-off baseline. Six historical follower GET on source076a16f remain unchanged; this
continuation makes zero Meta requests and the live request budget remains zero. No original app
upgrade, clear, import or backfill. No merge, issue closure, SP-047/SP-048/AI report expansion.
