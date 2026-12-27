# E103 · Reader, touch/process restore and PR #162 review

Source heads, review URL and artifact hashes are recorded in `receipt.json`. This supplements E101/E102; no acceptance rows or RC status change.

## Completed work

- Reviewed #162 at `75dd4833d2d3dc6e5892f7aebbaa32fc0610fe9f`, traced scope/config/session caller and Docker paths. Independently ran backend test/bootJar, 54/54 PASS with JDK25 release21. Submitted APPROVE and read it back. CI push/PR SUCCESS. Docker image build and OAuth callback/grant were not performed by this review.
- Implemented MetaReplyReader for Facebook/Instagram with Facebook Login, using the returned reply node and observed ID/text/parent fields. Checks current authority before/after GET; no cache, redirect, retry, paging or send; strict bounded UTF-8/JSON response handling. Eight MockWebServer tests cover success on both platforms, mismatch, stale/revoked/rotated grant, bad target, missing/error/oversize/invalid UTF-8 body, disconnect/HTTP errors/redirect/503 without retry.
- Added actual MotionEvent touch injection on the AVD for Approve/Send confirmations and the disabled restored Send button; verified exact text/receipt/label and no new attempt after Activity recreation.
- Ran separate process seed/restore instrumentation phases with an explicit force-stop boundary. Both phases persist their PID, and the restore phase requires a different PID. Reopened the file-backed candidate SQLite receipt through the real ViewModel compose path, checked ID/text/VERIFIED and one attempt/receipt. The target may already exit when instrumentation ends; the test does not assume a live process remains after a phase. This verifies a completed receipt after actual process restart, not an in-flight crash or automatically reopening a dialog.

Final validation: 967 JVM PASS, debug app/test APK build PASS, lint 0 errors / 114 warnings. Instrumentation 16/16 = 14 regression/touch cases + 1 process seed + 1 process restore. Package `com.socialpilot.app.qa.tv4sp043`, Pixel_9 API37, synthetic selection/authority/candidate storage and fake send/readback only. Review backend contributes a separate 54 tests, not part of 967 Android JVM tests.

No live Meta reply, real Graph readback, AI call or E100 cache UI. Touch injection on emulator does not replace Samsung/common APK signoff. Production AppContainer remains unbound; no release Room migration is installed. Matrix remains 44 required + 2 optional, accepted 0, RC null/unlocked.

## Remaining inputs

| Owner | Needed next |
|---|---|
| Minh | On exact reply APK: current account/channel/revision, REPLY_COMMENT AVAILABLE and ROOT ownership both platforms, appropriate current read/send grants. Public API Reader contract is implemented; no separate mapping document is needed to begin it. Metric/baseline/current/P1/P2, common RC/SP-052 remain. Max-one-reply approval/exact text/E100/Samsung scope already received. |
| Đạt | Release base/schema/slot/migration including receipt; key/claim/quota and scope lock; identity/clock/prune/reconciliation; review #149 and model/price/gold/eight smoke IDs/SP-057. |
| Thiện | Integrated APK/Samsung UI/consumer, Goal progressExact logs; QA 72c31abe APK/hash/signer/install-upgrade/OAuth → #60, SP-058 second device/signoff/video. |
| Nghị | Production authority/source/content/tone/storage/grant bindings after release contracts; build exact reply APK, both preflights, then approved live QA. Reader and touch/process candidate work are complete. |

Source handoff `docs/handoffs/tv4-reader-touch-2026-12-20.md` contains API references, credential requirements and exact phase commands. Existing E101/E102 are preserved; E103 is a separate supplement to the frozen evidence index.
