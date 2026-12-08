# SP-045 capability continuation after Đạt review · 08/12/2026

Baseline #119 **cc25866de2518acabdbc6c8c47ae0494d8ff8f5d**, main b5dc95fee71c52e07222c64a8a8c05cc401e19b1/v6. Branch feat/sp-045-production-snapshots.
Tested source commit **51dc09ff48d1691fe2b2fb7ba1b211a046f3df9a**; capture-time overlay SHA-256 **a0054f89f56bcd6b5dc671da85f1aa735ad31893596c322fd0291f3520cd11e6**.
[Exact source blobs/APK hashes](evidence/sp-045/capability-2026-12-08/source-manifest.json),
[complete patch](evidence/sp-045/capability-2026-12-08/source.patch). Committed source blobs match the tested manifest. CI of the next documentation/push head must be read separately.

## Review requests handled

[Đạt #119 re-review](https://github.com/nigPeter2503/Social_Pilot/pull/119#pullrequestreview-6237101861)
has no code blocker in the verified production v7 migration scope. Its P3 title/body has been updated on GitHub
to production v7/6→7, source b339ba0/head cc25866 with revision-pinned evidence. The PATCH was read back and matched;
[metadata capture](evidence/sp-045/capability-2026-12-08/pr119-metadata-verified.json). No merge/issue closure.

[Đạt #127 review](https://github.com/nigPeter2503/Social_Pilot/pull/127#pullrequestreview-6237096602)
has two P2: unknown/missing durable plan UUID replaces latest, and whole mixed job outside a query cohort blocks valid
follower materialization. [Self-contained fix prompt](handoffs/sp-045-sp-046-dat-fix-prompt-2026-12-08.md) records exact
head/source/inline links, reproductions, invariants, regression expectations and main-v7 integration conflicts/gate.
**Neither P2 is marked fixed here. #127 source/worktree is untouched.**

## Implementation

ChannelMetricProvider.verifyFollower is an explicit capability probe; call it from IO. It pins current account/channel/
revision, API version, credential reference, OAuth scope metadata and the prior durable follower capability. Its temporary
probe binding is confined to that request. It grants AVAILABLE only after the existing adapter normalizes a real numeric
API_THAT response and the current revision/credential/prior capability still match. Stored capability and other operations
are preserved on failure, omitted value, reconnect, newer permission decision or database error. Callback runs after Room
transactions finish. Ordinary read/Worker remains blocked while follower capability is UNVERIFIED.

Probe does not write a sample or count as T1. AppContainer.metricAccess exposes the same provider binding used by the
normal coordinator. POST binding remains null/unfinished integration; it is not relabeled as waiting for the user to grant
Meta permissions again. No AppDatabase version/entity/export/migration change, no new runtime database or TTL.

MetricLiveInstrumentedTest uses an explicit sp045Live=true opt-in. Inventory can inspect the actual existing app version
without provider IO. Verify/collect/readback require production v7. Wire phases require a positive authorized
metricRequestBudget and only permit HTTPS GET to graph.facebook.com; redirects and implicit retries remain disabled by
the shared adapters. Collect persists its MetricJob/collection identity before execution and reuses it for redelivery;
use different metricLabel values for T1/T2. Readback emits selected snapshot/sample/attempt IDs and timestamps without
credentials/cursors. It uses the production provider/coordinator/shared Snapshot store, never a fixture or Explorer token.

Example no-network inventory invocation on the matching installed app/test APK:

`adb -s <serial> shell am instrument -w -e class com.socialpilot.app.core.MetricLiveInstrumentedTest -e sp045Live true -e metricPhase inventory com.socialpilot.app.test/androidx.test.runner.AndroidJUnitRunner`

Choose metricChannel from that installation's fresh inventory. Verify/collect additionally take metricRequestBudget;
collect/readback take metricLabel. The source under test must match the target app. Existing manualqa has a different
application ID and requires a matching inventory test build; do not assume old local IDs or copy credentials across installs.

## New checks and actual results

Windows/Temurin21.0.13+9, Gradle8.13/AGP8.13.2/Room2.8.5, SDK36/min23. JAVA_HOME and ANDROID_HOME use
.reviews/pr70-tools/jdk-21.0.13+9 and sdk. Full command in android:

`gradlew.bat --offline --no-daemon --console=plain --max-workers=1 "-Dorg.gradle.jvmargs=-Xmx1024m -Dfile.encoding=UTF-8" :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest`

- Build/app/test APK PASS, **755/755 JVM**,50 suites,0 fail/error/skip; lint **0 errors/73 warnings**.
- API23 and API36 **each 88 regression cases +2 offline/restart phases PASS** (83-case batch +5 WorkManager +1+1).
  A separate opt-in QA inventory **1/1 per API** also passes at AppDatabase v7 with zero channels and zero requests;
  this is harness validation, not evidence about the real installation. **91 invocations per API in total.**
- Six added probe regressions cover successful numeric0→capability→collection→no-HTTP replay; error/omitted payload;
  wrong version/missing scoped metadata; newer permission decision; retired revision; capability-write failure preserving
  READ_COMMENTS. FAKE transport only, including API_THAT namespace fixtures.
- New analytics75/75, IG fixtures/sanitized offline replay and Draft validators PASS. Supplemental SQLite validator
  again confirms all14 root entities/exports1–6 unchanged and DDL equals fresh v7. Provider parse/mapping semantics unchanged.

[build](evidence/sp-045/capability-2026-12-08/build.txt), [JVM](evidence/sp-045/capability-2026-12-08/jvm-summary.json),
[API23](evidence/sp-045/capability-2026-12-08/api23.txt), [API36](evidence/sp-045/capability-2026-12-08/api36.txt),
[results](evidence/sp-045/capability-2026-12-08/results.json). Earlier counts belong to earlier sources; identical JVM
total here comes from the new final run. The initial build failed native mmap allocation (JVM crash log confirms memory
pressure). Closing extra QA and using one worker/1GB fixed build; no source build settings, checks or minSdk were weakened.
During source review capability verifiedAt was aligned with the existing seconds-only UTC contract; no red device pass
is invented for that static correction. Text logs normalize trailing whitespace/line endings only.

## Actual-install preflight and live status

Detected installed **com.socialpilot.app.manualqa**, version0.1.0; default package was absent before this diagnostic.
The original Pixel_9 was opened read-only, no snapshot save, all guest TCP redirected to an unreachable localhost proxy.
Existing app database/prefs file names were inspected; token/secret values were never dumped. A test-only inventory APK
targeted manualqa via a local init script; app binary/data were not upgraded or cleared. ADB/package service was unstable
under cold boot; the saved snapshot could not be loaded (cache snapshot missing). Inventory instrumentation returned
**Process crashed**, so **no current Channel/revision/credential readback was obtained**. No cause is asserted beyond
observed diagnostics. The clone was stopped; original userdata stayed9103212544 bytes, lastWrite2026-12-02 22:33:42.
[failed inventory log](evidence/sp-045/capability-2026-12-08/manualqa-inventory-crash.txt).

User confirms Meta Developers permissions are configured. This continuation does **not** request another grant ACK or
claim the user lacks permissions. Runtime verification is pending because the actual-install inventory did not complete;
recover a matching app/harness environment before requesting any live collection. Wire scope/budget remains an explicit
precondition. **0 Meta requests; real verification/T1/T2 NOT_RUN**. QA's empty inventory must not substitute for this check.

Remaining: diagnose current manualqa runtime/instrumentation, then authorized follower verification and T1/T2/readback;
complete POST target binding separately. SP-046 production7→8 waits for exact main-v7 SHA and its two P2 fixes/integration.
No goal-write/UI/AI report expansion; no merge/issue closure. Current manifests and master plan distinguish these states.

## Required follow-up checks

The synchronized fix prompt now includes a focused recheck of this capability/harness change. In particular, QA inventory
was empty and does not prove startup isolation with pending publish jobs: SocialPilotApplication.onCreate can enqueue
PublishJobWorker. Audit/isolate that path and other startup IO before any online live invocation; the metric-client counter
is not a whole-application network counter. Cancellation/credential rotation and wire-budget edge cases must be checked
against actual coverage. These checks are requirements for follow-up, not newly claimed PASS results.
