# E104 · HTTPS send/readback integration and accepted-result process death

This change adds instrumentation fixtures only. Production source, AppContainer bindings, network policy and release schema/migrations are unchanged.

## Priority 1: both HTTP adapters and SQLite in one flow

`ReplyHttpIntegrationDeviceTest` runs the actual SqlReplyDraftAccess/SqlReplyStore → CandidateReplyDispatcher → MetaManualReplyTransport → MetaReplyReader → ReplyReadbackVerifier flow. Loopback MockWebServer uses HTTPS, with an ephemeral certificate trusted only by that test's OkHttp client. Production `usesCleartextTraffic=false` remains unchanged.

Six cases cover Facebook and Instagram success, readback404, mismatched parent/text, lost POST response and quota denial. Assertions check exact form bytes/GET fields, returned ID, persisted verification/receipt across SQLite reopen, single attempt, no extra POST/GET on a repeated send, UNKNOWN after missing send result and complete quota rollback before HTTP.

## Priority 2: kill while accepted ID has not reached receipt commit

`ReplyHttpCrashFixtureTest` requires explicit `fixturePhase=crash-seed` or `crash-restore` and the dedicated package `com.socialpilot.app.qa.tv4sp043`.

The seed runs a real HTTPS POST against the fake provider, receives ID789 inside the real transport, and records exactly one request. A test-only Transport decorator pauses before returning that ID to the production dispatcher, so `confirm()` has not run. SQLite shows DISPATCHING, one attempt and zero receipts, with no transaction held open. The seed publishes an fsynced/atomically renamed acceptance marker and waits for the host to force-stop it. The host checks the marker PID against the currently live target PID and verifies the instrumentation process is still running before killing the package. This seed is **expected to be interrupted**, not counted as a passing test.

The recovery phase requires a different process PID and persisted acceptance proof. It first checks the raw DISPATCHING/zero-receipt state, then explicitly invokes the existing `interruptPending(1)` recovery port, binds only fixture authority/storage, and opens the real Inbox/ViewModel compose flow. It verifies UNKNOWN, exact saved draft, no claimed local reply ID, warning text and disabled Send. Touching disabled Send/calling sendApproved produces no send; direct SQL re-reservation is blocked. One attempt, zero receipts, integrity_check=ok and no FK violations remain.

This covers loss of a provider-accepted ID before dispatcher receipt persistence. It does not claim a kill inside the SQLite commit, automatic production lifecycle recovery, real provider reconciliation or knowledge of a live reply ID after restart. The fixture's `qa_acceptance`/marker contain synthetic proof only; private candidate DB is deleted after recovery.

## Reproduction and interpretation

1. Build debug app/test APK with `-PsocialpilotQaSuffix=.qa.tv4sp043` and run the six HTTP integration cases alongside the existing 14 UI/SQLite regression cases.
2. Run E103 completed-receipt process seed/restore separately (two passing cases).
3. Start `ReplyHttpCrashFixtureTest#seedAcceptedHttpBeforeReceiptCommit -e fixturePhase crash-seed` asynchronously; wait for `files/e104-crash-accepted.json`; require live PID equality; `am force-stop` only this package.
4. Run `ReplyHttpCrashFixtureTest#recoverUnknownInNewProcessWithoutResend -e fixturePhase crash-restore`; read `files/e104-crash-recovery.json`.

Expected final result: 23 passing instrumentation cases (7 new: six integration + one recovery) and one deliberately interrupted crash seed. Existing 967 JVM tests are the unchanged E103 production/JVM baseline; this QA-only change adds no JVM test and does not claim a fresh local JVM run. CI still runs its normal checks on each published head.

No real Meta reply/Graph readback/AI call or E100 cache/Samsung signoff. AppContainer remains unbound. Release inputs stay with Minh (exact APK current capability/account/revision/ROOT ownership and read/send grants, metrics/P1/P2/common RC), Đạt (base/schema/slot/receipt migration/key/claim/quota/scope lock/identity/clock/prune/recovery/settlement, AI model/price/gold/smoke), Thiện (common APK UI/consumer/Goal progressExact, QA72c31abe receipts/SP-058). Nghị still binds production after those contracts and runs both preflights before approved live QA.

Final execution: debug app/test APK build PASS; lint 0 errors/114 warnings. 23 instrumentation PASS plus one expected interrupted seed. At the accepted-ID barrier host confirmed live PID7199; recovery PID7297 showed UNKNOWN, one attempt/zero receipts and zero resends. E104 publishes logs/runner/hash and PID proof. No new local JVM run; production source unchanged from E103.
