# Shared reply candidate · SP-043 / SP-044 · 22/12/2026

> Configuration followup29/12: corpus v3 priceRevision now matches the stored model registry, `gemini-3.5-flash-lite-standard-paid-2026-12-27`, as requested by M2. This is metadata consistency, not a fresh provider pricing verification or task permit. Corpus text/IDs/gold/split/smoke/caps and parent v2 bytes are unchanged; projectVerified/runAuthorized remain false, modelCalls/spend0 and AutoOFF. `node scripts/verify-tv4-m2-protocol.cjs` checks the registry revision/rates and existing corpus guards. Historical candidate/release statements below retain their original scope.

Base #149 `890f8cc92042c255b4d1f76cbf222d8f9a51c53f`; quota/config/policy and regression fixtures from #151 `a75db5f2bce25cf5343d7d69518bc99cef0564a7`; ReplyBinding and isolated ReplyStores from #163 `dd907a85d3fb4c5731177e09d14eaf18d1cead4b`. Receipt-capable SqlReplyStore stays from #149. The copied classes remain attributed to those source heads; this branch adds the caller integration and corrections below.

## Resulting behavior

- `ReplyStores.autoConfigs` and `autoGate` give policy mutation, claim and quota the same SQLite connection and binding monitor. A configuration using a different connection or monitor is rejected. Config reads within the claim transaction do not acquire a second monitor, avoiding inverted lock order; mutations acquire the scope monitor before opening a transaction.
- `SqlAutoReplyExecutor` holds the monitor across final policy/context checks and transport handoff, without an SQLite transaction during transport. Revoke using that monitor wins before handoff or observes the dispatched/unknown state afterward. The verified-ID callback is one-shot and CAS-bound.
- Receipt confirmation and quota SUCCESS settle atomically. Missing ID leaves UNKNOWN and holds quota. Receipt-write failure rolls back success/quota, and recovery conservatively interrupts the outstanding claim. Proven unissued RESERVED tickets can CAS REVOKED and release quota; a null/stale dispatch ticket is not release proof.
- `ReplyStores.manualDispatcher` adds the same atomic receipt/quota settlement to the manual dispatcher. Passing only a reservation to the old dispatcher would otherwise leave held quota after success. **Use this factory for the integrated path**, and supply `stores.quota.reservation(bucket, limit)` when dispatching. Legacy no-quota constructors remain for their existing isolated callers.
- `ReplyStores.retire` invalidates scoped claims, records terminal markers before deleting private draft/receipt/config payloads, and retains the original disconnect timestamp. Missing/invalid original UTC invalidates immediately and returns false for pending cleanup. The lifecycle owner must persist that pending work and must not substitute a later reconnect/poll time for the original event.
- `pruneMarkers` rejects missing/backward caller-supplied UTC readings. The runtime clock authority still owns durable monotonic verification and the selected backend HTTPS source. The candidate does not trust device wall-clock time by default.

## Deliberately unresolved release contracts

This branch is a candidate, not a migration/APK-ready release. AppDatabase/AppContainer, normal network policy and production authority/key/clock/lifecycle bindings remain unchanged. Auto stays OFF. Follow the agreed migration predecessors: #166/v9 → agent → alt text → reply manual+auto together → Goal → Weekly. Do not allocate a Room version from this branch.

`retired_reply_markers` can be pruned at 30 days; original claims/attempts and uncertain quota holds still block duplicate sends. This is not a complete post-expiry claim/private-quota purge and provider-reconciliation protocol. That release retention boundary still requires Đạt/Minh to settle how pending liability and reconciliation survive privacy cleanup. Missing/expired markers are never authorization to resend. No production-retention acceptance is claimed by the TTL test.

Use one ReplyStores instance per database, a dedicated stable device key and the same `binding.scopeLock` at `ChannelRepository.disconnect/commitDisconnect`. The owner must invalidate channel revision under that monitor before releasing scope. Retire old revisions only; inject authoritative current grants/source/content/tone. All I/O callers run off the UI thread. No key provisioning or backend clock endpoint has been invented here.

## Validation and reproducibility

The companion SP-056 evidence branch/package contains exact source SHAs, logs, test counts, APK hashes, review notes and limits. `scripts/Run-M2CandidateQa.ps1` requires an emulator and refuses a non-isolated APK; it runs shared SQLite/lock cases, prior policy/quota/store/race regressions, HTTPS loopback and seed → force-stop → recover in a different process. Its receipt distinguishes completed seed instrumentation from an in-flight process-kill test.

Build with JDK compatible with the repository wrapper, or the locally verified cached Gradle 9.3.0/JDK25 toolchain. Local wrapper8.13/JDK25 failed before compilation, so the wrapper was not changed to hide the environment mismatch. The PowerShell QA property must be quoted:

```powershell
gradle -p android --offline --max-workers=2 '-PsocialpilotQaSuffix=.qa.tv4m2' :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug
node scripts/verify-tv4-m2-protocol.cjs
./scripts/Run-M2CandidateQa.ps1 -Sdk '<Android SDK>' -ReportDirectory '<QA output>'
```

All providers, keys and authority in the new tests are synthetic; HTTPS uses loopback fixtures. No real Meta/AI operation or spend is part of validation. Existing E104 evidence is preserved as historical evidence, not counted as rerun results.

## Offline corpus

`corpus-v3-offline.json` applies [M2's rubric](https://github.com/nigPeter2503/Social_Pilot/issues/46#issuecomment-7909159580) to the preserved v2 parent. The original 60-case safety set and its text and splits are preserved. The classifier uses the original 56 scored rows plus four synthetic additions (two PRAISE, two SPAM) for 60 scored IDs, split 40 calibration and 20 holdout. The four injection/stale cases stay safety-only. The proposed labels for the four additions are pending Dat review. Privacy/optout use FEEDBACK, unclear uses QUESTION; injection/stale are safety-only. Stale UNKNOWN is trusted runtime input, never inferred from comment text. The ten adjudicated deny cases remain DO_NOT_AUTOREPLY.

The eight smoke IDs and micro-unit caps are pinned. Model/tier/priceRevision are owner-proposed UNVERIFIED, project/run authorization false, holdout tuning false, model calls/spend zero. No accuracy, confusion matrix or live evaluation result is fabricated. Original synthetic SP-043 dataset60 and frozen SP-056 matrix are not rewritten.

## Handoff

Push this as the new review branch named in its delivery manifest; do not force-push #149/#151/#163. The evidence manifest separately targets the SP-056 docs branch and includes the two previously unpushed commits. Minh/Đạt review the full delta, verify source heads and run CI after publication. Local review text for #163/#164/#165/#158 is in the evidence package; no GitHub approval has been submitted.
