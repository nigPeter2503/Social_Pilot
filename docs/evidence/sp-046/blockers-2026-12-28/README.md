# PR #191 blocker regression

Execution source: `61fff5f49543f6516baa6dcc283da4d65d31f2b5`. Production/JVM source: `4b876c1a2034fafdba4e987abd4deb541fe1d8a1`; the only subsequent delta corrects two instrumentation fixtures. Base/main Room11: `4e3f66420cb06d847aebfffc37b0e9f7280eb797`. The containing documentary commit changes no executable source.

- Startup follower verification uses current OAuth scopes, writes UNVERIFIED pending before dispatch and persists failure. Only a valid response commits AVAILABLE. Fail/cancel/reopen cannot become an automatic startup retry loop.
- The conditional post entrypoint delegates the existing verifier/CAS/journal and remembers exact-target pending/failure. Media metadata is required. Dashboard has no media descriptor and stays unavailable for first post verification until the consumer supplies it. No generic post grant is fabricated.
- Each malformed Channel is isolated with safe error codes; remaining channels reconcile. Observer registration runs on IO. Remembered older daily revisions retire when a new revision is admitted.
- Batch planning is outside Channel monitor, filters platforms and snapshots journal/ownership. The 40-post regression asserts exactly2 credential reads and zero network. No elapsed-time speed claim.
- Refresh status is independent of cached loads: queue/verification/unavailable/offline and VI/EN provider-refresh labels. Cached reads do not erase the action receipt.

Validation: wrapper build/testAPK/JVM/lint PASS. 1132 JVM/113 suites, zero failures/errors/skips; final fixture-only command reused unchanged JVM inputs as UP-TO-DATE from4b876c1a. Lint 0 errors/120 warnings. Device:62 passed,0 failed,0 skipped; includes grant/cancel/Room reopen, first probes, malformed lifecycle, worker cleanup A/B/r+1, cached UI/locale and the ReportFlow case previously crashing. One additional force-stop/recovery scenario overlaps the cache-zero method; counts are not summed.

Initial4b876c1a device result60pass/2fail/0skip/no process crash is retained in receipt. Failures were missing required account id in fake FB JSON and the old hidden-API Espresso assertion. Production validators and gates were not relaxed.

[Receipt](receipt.json) contains exact APK/testAPK hashes, all actual method statuses and local log hashes. Raw logs/binaries are local workspace artifacts, not uploaded. [Consumer API handoff](../../../handoffs/sp046-entrypoints-2026-12-28.md). No live Meta/paid AI/Auto, OAuth or schema change, measurement-window tolerance, whole-SP acceptance or RC claim.
