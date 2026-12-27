# Reply L1 validation — PR #149, 26 December 2026

Input `19adb5b8b4ef8db6f54c26322f117afd3d2ca5dd`; integrated main `5937170f0559de1a9cea0ec925ec21c55da8b301`, Room v11. Source is pinned by the Android subtree in [receipt](receipt.json); the publication commit must preserve that subtree.

Actual: assembleDebug, testDebugUnitTest, lintDebug and assembleDebugAndroidTest PASS; 1007 JVM / 92 suites, 0 fail/error/skip; lint 0 errors/115 warnings. API37 isolated QA package: 43 tests PASS. [Build](build.txt), [device](device.txt). Raw JUnit XML remains at the local directory in the receipt, with per-file hashes. Counts belong only to this branch. Old/intermediate runs are not added.

Red reproduction is recorded separately on the M2 baseline in PR #167; it is not attributed as a separate red run on this branch.

Credentials are prepared outside scopeLock/Room. DAO authority uses the same database transaction. Final ticket/payload check, DISPATCHING and nonblocking enqueue are serialized with revoke. HTTP/readback waits occur outside scopeLock. RetiredWork.authorityLock must return the same ReplyBinding.scopeLock before production wiring; disconnect, reconnect/grant promotion and capability invalidation use ChannelRepository → authorityLock → Room order. The default unbound constructor does not enable reply.

Prepared.start is a one-shot, nonblocking local handoff, implemented with OkHttp enqueue. It cannot look up credentials or call ChannelRepository. Once enqueued, the request is conservatively potentially sent; cancellation is not proof of non-delivery. A server-received request is explicitly tested. Results use ticket/CAS; late/duplicate callbacks cannot recreate deleted payload/receipt. UNKNOWN never authorizes retry. API23-compatible latch/callback code is used.

This branch contains the manual candidate and settlement injection port. Shared manual/auto quota settlement is validated on #151/#167, not claimed from #149 tests.

No production migration, AppContainer enablement, Meta/AI calls or spend. Current authority/grants/source/lifecycle inputs, UTC origin/TLS/freshness and reconciliation still gate production. K1 and L1/T1 owner decisions are retained; this validation does not grant live scope. No acceptance promotion: 44 required (33B+11N), 2 optional separate, 0 accepted, RC null/unlocked.
