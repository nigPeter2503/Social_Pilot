# Concurrent Inbox read regression

Base/main `740a877c` (Room12), previous PR190 `a7e1c4aa`, reproduction source `2dde14ba`, fix/execution source `77361328e5dd609162706497a92fbc65d673e18c`. The containing evidence commit is documentary only. [Receipt](receipt.json) records hashes and run boundaries. Raw logs/APKs are local-only, not public artifacts.

Two posts of the same Facebook Page enter a synthetic transport barrier on two executor threads. The second response waits for the first completion, proving the pinned-capability race deterministically. Before the fix both methods fail (UNVERIFIED and AVAILABLE); after the fix both COMPLETE and each has exactly its own comment in production Room12. No Meta calls or production permission configuration changes.

The failed capability CAS now distinguishes a connected, identical full grant already AVAILABLE from real invalidation. Adapter guard admits only the sibling UNVERIFIED→AVAILABLE promotion; token, binding, ownership evidence, reply capability and other guards remain. Added in-flight permission-denial and changed-ownership-evidence tests, retaining grant replacement, cancel,429,offline reopen,publish replay and handled-state regressions. Merged main/UI189 without downgrading Room or replacing new Inbox cards; scoped handling action remains alongside reply.

JDK21/Gradle Wrapper: assembleDebug, assembleDebugAndroidTest, testDebugUnitTest, lintDebug PASS. JVM1146/113 suites,0fail/error/skip; lint0errors151warnings.

Pixel_9/API37, isolated package `com.socialpilot.app.qa.nghirace190`: ordinary runner run34PASS/1FAIL/0SKIP. The failed method requires CommentDeviceRunner.FixtureApp; only that cancellation method was rerun with the declared fixture runner and passed1/1. This is not a claim that the original run passed35/35. The process-restart method in the ordinary run has no phase and returns; separate seed→force-stop→recover proves one identity-restoration scenario with a different PID. Do not count seed/recover as independent tests or combine overlapping historical27/27 evidence.

Initial red-run instrumentation crash is retained (no completed methods, cause unconfirmed). The crash buffer contains an unrelated UWB HAL failure and does not establish an app crash cause. After stopping this session's completed Gradle daemon, the unchanged installed red APK ran both assertions and failed2/2. No failure/skip/crash discarded.

Live/current authority/native expected IDs/exact installed-target QA and new-head independent reviews remain gates. Auto/paidAI/live closed; rc=null,locked=false. No full SP or RC acceptance.

## UI merge follow-up — 2026-12-29

Reviewer on e2c89832 confirmed the race fix and found three stale editor-help strings restored during merge. Source `a549a8f8b035480add9abfa6addf953f3ff4df3a` restores exactly the main92c1b0dd entries in default/VI/EN; no Java/schema delta. [Follow-up receipt](ui-merge-followup-2026-12-29.json) records new APK/log hashes and run methods. Build/testAPK/JVM/lint command PASS; JVM1146 UP-TO-DATE from unchanged Java/JVM inputs, lint0errors151warnings. New API37 run24 runner PASS/0fail/skip; one restart hook returns without phase (not new restart evidence),23 methods execute behavior. Historical Room/cancellation/restart/race runs retain their original sources and are not summed. The optional action-row/icon suggestion is not changed by this narrow correction. New-head reviews/live/exact-target/commonRC remain gates.
