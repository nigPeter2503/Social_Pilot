# SP-046 — current-main integration, 29 December 2026

Execution source **65a34232546a3bece52537096e4f5dcf014d5f47** merges previous PR191 head57415cb209e14b4bde854d8a12d2fb44b07bba16 with main5f4e1d16862753fdccf10fbb24066d3c53ba3abd. The containing followup commit is documentary only. [Machine receipt](receipt.json); [historical recovery/viewport receipts](../recovery-2026-12-28/README.md).

Only three locale string files conflicted. Resolution retains all five analytics_refresh messages and analytics_cache_hint from PR191, and all three inbox_mark strings from main. XML parsing and Android type/name uniqueness pass for444resources per locale; every old PR value and every main value not intentionally changed by PR191 is preserved. Resource string analytics_groups and array analytics_groups are distinct legal Android resources. No new Java/test-source patch is introduced by the conflict resolution. AppDatabase13/schema exports, merged GoalFormAccess and conditional ReplyRuntimeFactory exactly match main. Automatic AppContainer/dashboard merges retain both metrics lifecycle/Refresh and current Goal/reply/Inbox behavior.

## Self-run verification

- Wrapper/JBR21.0.13.1: assembleDebug, assembleDebugAndroidTest, testDebugUnitTest, lintDebug PASS. Final QA package com.socialpilot.app.qa.nghirecovery191, ordinary AndroidJUnitRunner, no lifecycle-QA bootstrap. JVM **1151tests/114suites,0failure/error/skip**; lint **0errors/166warnings**. First build with a different isolated package also passed but was not installed; no counts are added across builds.
- API37 Pixel_9 owned read-only emulator, airplane1/wifi0, synthetic/intercepted sources only. Final metrics/Inbox/Goal-form selection: **91selected,89PASS,0FAIL,2SKIP**. Includes9follower recovery, scheduling/bindings/worker, Dashboard/Refresh/locale/scope retirement, ReportFlow, Inbox bootstrap and11Goal form cases.
- Production Goal migration/retirement is a **separate fresh instrumentation invocation on the same unchanged APKs**: **10selected,9PASS,0FAIL,1SKIP**. Includes all supported upgrade paths, fresh/rollback/CAS/raw constraints and actual AppContainer Goal-disconnect/reconnect cleanup. These two final selections have no duplicate methods. Skips are explicit MetricWork/Dashboard/Goal restart phases; no new process-death proof is claimed.
- Exact app/test APK hashes, signer, manifests, method-level statuses and local log hashes are in the receipt. Archived/tested APKs equal final Gradle outputs. Raw APK/log files remain local; hashes do not imply public downloads.

## Retained failure and test isolation

The first combined101method invocation finished95PASS/3FAIL/3SKIP: three production Goal-disconnect cases returned CLEANUP_PENDING after WorkManager fixture tests. This is retained, not relabeled as a pass. With identical app/test APKs, the Goal class alone in a fresh QA process passed9and skipped1. A minimal ordered selection of MetricWorkDeviceTest#newlyAdmittedRevisionRetiresRememberedDailyWork followed by GoalMigrationDeviceTest#appContainerDisconnectFindsCacheOnlyRawLink reproduced1PASS/1expectedFAIL.

Installed work-testing2.10.1 initializeTestWorkManager sets the process-wide delegate. Its closeWorkDatabase closes the delegate's WorkDatabase without restoring the production delegate. Later default-container retirement needs that global manager for cancellation. The final execution separates WorkManager fixture tests from production Goal tests into fresh instrumentation processes; no product behavior, assertion or test whitelist was weakened. The fixture-order limitation remains documented for future suite composition. The initial combined run and minimal red reproduction are not added to final pass counts.

Emulator boot UWB-service aborts occurred before app installation and are not attributed to PR191. The first protected airplane broadcast was rejected before tests; Android's supported connectivity shell command was then used. Ownership was checked by PID/start ticks/path/arguments/live AVD before cleanup; original guest airplane/wifi0/1 restored, private QA packages stopped and only this emulator stopped. Host volume and user apps/data unchanged.

Full-PR diff-check still reports CRLF whitespace in11historical reviewer log/XML files. Every flagged file is byte-identical to previous57415cb2; historical evidence is preserved. Android integration and the new documentary files pass scoped diff-check. No whole-PR whitespace-clean claim is made.

## Review and release boundary

PR191 still requires CI and independent review of its new integration head; approvals on57415cb2 do not automatically cover this merge. No self merge. Existing recovery/viewport receipts retain their source and counts. Current provider authority/reuse/raw linkage/media metadata, observed0.2 release, real Goal/report bindings, UTC production policy, commonRC/machine2/video remain separate gates. No Meta/UTC endpoint, OAuth, paidAI or Auto operation. rc=null,locked=false,acceptance=false; actual hours chưa có số liệu.
