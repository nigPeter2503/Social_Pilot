# E104 · Integrated HTTPS flow and provider-accepted result loss

Source head and byte hashes are in `receipt.json`. This is QA-only; production code/network policy/bindings/schema are unchanged from E103. No real Meta/AI call, E100 cache UI, Samsung/common APK signoff or acceptance change.

## Priority 1 completed

Six new device cases use real candidate SQLite/draft access/dispatcher and both real HTTP adapters against HTTPS MockWebServer. The certificate is trusted only by the test client; production cleartext remains disabled.

- Facebook and Instagram: exact POST form → GET returned reply node → exact ID/parent/text → persisted receipt/VERIFIED after SQLite reopen; duplicate send makes no extra requests.
- Readback404: accepted receipt remains SUCCESS/UNAVAILABLE, no resend.
- Mismatched parent/text: accepted receipt remains SUCCESS/MISMATCH, no resend.
- Lost POST response: UNKNOWN, no GET or second POST, survives reopen.
- Quota refusal: rollback before either HTTP adapter, zero attempt/claim/request.

## Priority 2 completed

The seed makes a real HTTPS POST to the fake provider and obtains ID789 through MetaManualReplyTransport. A test-only decorator pauses before giving that ID back to the dispatcher/confirm. With no transaction held open, SQLite is DISPATCHING with one attempt and zero receipts. An fsynced/atomically renamed marker records fake acceptance and the PID. The host checks the target PID is still live and instrumentation has not exited, then force-stops only the dedicated QA package.

That seed is deliberately interrupted and **is not counted PASS**. The next process requires a different PID and persisted acceptance proof, checks raw DISPATCHING, explicitly calls the existing interruptPending recovery port, and opens the real Inbox/ViewModel compose path. UI UNKNOWN, exact draft, null local reply ID, warning/disabled Send and no resend are checked. Direct SQL reservation is blocked, with one attempt/zero receipts, integrity_check=ok/no FK violations.

This is an accepted-ID-loss boundary before dispatcher confirm, not a kill inside an SQLite commit or proof of automatic production lifecycle recovery. The fixture acceptance row knows synthetic ID789; production cannot infer a lost ID and remains UNKNOWN for reconciliation.

## Results

23 instrumentation PASS (7 new: six integration + one crash recovery), plus one expected interrupted crash seed. Breakdown: 20 regression/integration/touch, one completed-receipt seed, one completed-receipt restore, one interrupted-send recovery. Logs and before/after/live PID proof are adjacent. Debug app/test APK build and lint passed; lint has 0 errors/114 warnings. The unchanged 967 JVM tests are the E103 baseline, not a new local JVM run in E104; published-head CI runs its normal checks.

`run.ps1` captures the host orchestration; adjust its root/SDK paths for another Windows checkout. Source handoff `docs/handoffs/tv4-http-crash-qa-2026-12-20.md` describes commands and boundaries. Matrix stays 44 required + 2 optional, accepted0, RCnull/unlocked; E101–E103 and the frozen evidence index are preserved.

## Remaining owner inputs

| Owner | Needed for production/live |
|---|---|
| Minh | Exact APK current account/channel/revision/capability AVAILABLE/ROOT ownership and read/send grants both channels; metric/version/baseline/current/P1/P2/common RC/SP-052; review #153. Max1 reply/channel/exact text/E100/Samsung scope already received. |
| Đạt | Release base/schema/slot/receipt migration/key/claim/quota/scope lock/identity/clock/prune/recovery/settlement; review #149/#151/#150/#127/#152; AI model/priceRevision/gold/eight smoke IDs/SP-057. |
| Thiện | Common APK/Samsung UI/consumer/Goal progressExact logs; QA72c31abe installer/hash/signer/install-upgrade/OAuth→#60, SP-058 second device/signoff/video; existing #131/#114 findings. |
| Nghị | Bind production authority/source/content/tone/storage/grants and lifecycle recovery after release contracts, build exact reply APK and run both preflights before approved live QA. |
