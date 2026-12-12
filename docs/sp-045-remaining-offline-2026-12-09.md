# SP-045 offline continuation · 09/12/2026

Owner Tô Lãng Nghị (TV4). Source `4cb0dbf1b0625983c8a58c6090a46cefc6597939`,
continuation base `1a0001c944c684580587b0a49f3bd66babf09c16`.
Main preflight remains `b5dc95fee71c52e07222c64a8a8c05cc401e19b1` (AppDatabase v6);
PR #127 remains `b0687517d7558ce90c63bac705d47b48d2df4c15`.
This source does not change AppDatabase v7, `socialpilot.db`, the 14 v6 roots, exports 1–6,
schema, or the SP-046 7→8 gate.

## Root cause and change

- The follower live harness previously read an absent SharedPreferences key, created a
  `MetricJob`, then committed it without serializing read/create/commit. Two concurrent
  same-label calls could create distinct collection IDs before the first write and orphan
  one execution. The device test forces both old reads before either write, then proves
  the new writer gives both callers one frozen ID and start time. New labels get new IDs;
  restart/readback returns the same ID. Scope, revision, version and original grant identity
  mismatch fail closed. The historical six GET follower capture stays separate and unchanged.
- A deterministic Room barrier now pauses POST verification inside the journal CAS transaction.
  The test waits until cancel is blocked on the adapter delivery monitor. When commit wins,
  exactly one journal record and callback exist; the cancel winner tests still show zero
  HTTP/callback/journal. HTTP and callback remain outside Room. No sleep timing is used to
  establish the ordering.
- The POST journal records `mediaVerification=UNVERIFIED_CALLER_INPUT`. A successful metric
  GET proves only that exact metric response; it does not independently classify media.
  Legacy records without this field restore as unverified. There is no path in this source
  that can mint a verified media classification from caller input or metadata. Independent
  provider media readback remains unimplemented and is **NOT_RUN**.
- The opt-in isolated harness now separates `inventory`, `postVerify`, `postCollect`, and
  `postReadback` for one owned Instagram `IG_REACH` target. It requires positive per-invocation
  budget for wire phases, an exact HTTPS GET URL allowlist, a host arm nonce, and no redirect
  or automatic retry. It records admitted operations, network attempts and sent headers.
  Probe creates no collection receipt. Collect freezes local post/query/version/media/grant
  and label identity before wire; readback has no provider operation. The counters only
  describe this harness, not all application IO.

## Checks tied to this source

Gradle offline, JDK 21, one worker, Xmx512m:

```powershell
# cwd android; JAVA_HOME=D:/CNTT/mobile/.reviews/pr70-tools/jdk-21.0.13+9
.\gradlew.bat --offline --no-daemon --max-workers=1 '-Dorg.gradle.jvmargs=-Xmx512m -Dfile.encoding=UTF-8' :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest
.\gradlew.bat --offline --no-daemon --max-workers=1 '-Dorg.gradle.jvmargs=-Xmx512m -Dfile.encoding=UTF-8' '-PdeviceTestRunner=com.socialpilot.app.core.MetricLiveRunner' :app:assembleDebugAndroidTest
```

Expected/actual: both APK variants and app build PASS; JVM **773/773, 53 suites**, zero
failure/error/skip; lint **0 errors/74 warnings**. API 37 on the final app/normal-test APK
pair: **72/72** focused POST, follower and POST journal, production wiring, Room recovery,
and Channel tests. API 37 isolated test APK: **1/1** inventory, `sentRequests=0`,
`pendingPublishJobs=0` in its isolated report. All provider fixtures are FAKE/MO_PHONG,
including the test `API_THAT` namespace. [Build log](evidence/sp-045/remaining-offline-2026-12-09/build-final.txt),
[device log](evidence/sp-045/remaining-offline-2026-12-09/api37-source-final.txt),
[isolated inventory](evidence/sp-045/remaining-offline-2026-12-09/api37-isolated-inventory-source-final.json),
[results](evidence/sp-045/remaining-offline-2026-12-09/results.json), and
[source/APK hashes](evidence/sp-045/remaining-offline-2026-12-09/source-manifest.json).

Earlier failed/setup runs are retained in `api37-production.txt` and
`api37-isolated-inventory.txt`; neither is counted as PASS. The final source logs above
are the only green device counts.

## Still NOT_RUN or gated

- API 23 and API 36 on this source: **NOT_RUN**, because the current host has only an API 37
  AVD image. Earlier 137 invocations per API belong to source `1a03b72`, not this source.
- POST live verify/T1/T2, independent media readback, real provider fault injection, full UI
  instrumentation: **NOT_RUN**. Remaining Meta budget is zero; no new Meta request was made.
- SP-046 production 7→8/consumer: **NOT_RUN_WAIT_MAIN_V7_SHA**. Main still has v6;
  sequential ACK exists, and PR #119 is not self-merged.

The older binary cannot read the v1 capability envelope after a POST decision/verification;
this shared format still requires Channel/OAuth consumer review and two member approvals.
No issue was closed, reviewer contacted, or live budget spent in this continuation.

## Approved POST live preflight · 09/12/2026

A later approval allowed at most three GETs to the exact IG reach URL for post
`18111630677338097` on a read-only clone. The local Room preflight found **zero** rows
for that post. The handoff's channel `32808a5f-58b6-4e7b-8a0a-15de158490c4` is also
absent from the current install, which has a different IG channel ID. The clone was
stopped before any live phase: **0 Meta GETs**, no proxy arm, no POST verify/T1/T2.
The original AVD userdata size and modification time remained unchanged; temporary
database copies were removed. The approval is bound to that exact post/URL and cannot
be reused for another target. [Preflight evidence](evidence/sp-045/post-live-preflight-2026-12-09/preflight.json).

## Current-install POST inventory · 09/12/2026

A separate local-only inventory on the read-only clone found one Channel for the current
Instagram identity but **zero** `published_posts` rows under that Channel. The v6 Room
database contains one local post in total, so there is no current-install Instagram
post target for the proposed IG reach harness. The earlier approved post is still
absent. No test instrumentation or provider operation ran, and **0 SP-045 Meta GETs**
were sent. The clone was stopped, temporary Room copies removed, and the original AVD
userdata size/mtime remained unchanged. [Sanitized inventory](evidence/sp-045/post-local-inventory-2026-12-09/inventory.json).

The next dependency is a PublishedPost root actually owned by the current Instagram
Channel, with its exact external ID and ownership evidence reconciled. The historical
handoff cannot be re-bound to the new Channel by assumption. A later live proposal must
name the new exact URL and request budget; the previous approval covered only the absent
post.

## Later owner/root continuation on read-only clone · 09/12/2026

After a separate approval for one exact ownership GET, the current `manualqa` Channel was
verified on an isolated v6→v7 clone. The owner GET used **1/1** app-counted request and
created a correct PublishedPost root in that clone; Room readback confirmed the new local
ID, Channel/revision and owner. The original installation was unchanged. The clone was
stopped, so its root is ephemeral. POST insights/T1/T2 remain **NOT_RUN**. The host proxy
did not record the connection; the app's exact-URL budget is the request-count evidence.
[Full evidence and limits](sp-045-post-owner-live-2026-12-09.md).
