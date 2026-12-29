# Inbox followup —28/12/2026

Documentary index [E210](inbox-navigation-receipt.json), execution10499c6e,
documentary65247569, [PR190](https://github.com/nigPeter2503/Social_Pilot/pull/190).
This supplements historical E206; it does not rewrite that source or add counts.
Latest CI/review state is in [packet.followups/latestTaskStates](packet.json).

The API37 navigation harness gate is resolved: public touch DOWN/UP after scrolling
opens actual InboxActivity and asserts its visible root. No direct performClick,
production/dependency change or guard weakening. Latest regression13PASS/0FAIL/0SKIP,
plus one process-restart identity seed→force-stop→recover with new PID. Navigation-only
pass overlaps13; older12/bootstrap/worker phases are historical, not added.
Final wrapper app/testAPK/JVM/lint PASS;1131JVM/113suites0failure/error/skip;
lint0errors120warnings. Exact QA APK/testAPK binary hashes are in E210.

First argument failure executed no tasks/tests. Two device attempts crashed before
methods; QA exit-info LOW_MEMORY retained. After stopping the verified idle QA
Gradle daemon, same APK and AVD passed. No user app killed or data altered.
The public-touch change addresses the original hidden InputManager API failure;
the LOW_MEMORY workaround is an environment precondition, not an app fix.

Remaining gate: Minh exact target/current read grant/APK/install/channel/revision/
native IDs; Nghị build/source/expected-ID packet; Thiện thread-real filter/refresh/
timestamp/offline receipts. E1004+4 not repeated. #186/#187 remain open; production
Room ordering and reply authority/UTC/Goal/report dataset gates remain as before.
44required33B+11N,2optional,0accepted;rc=null,locked=false,videoNOT_RECORDED;
actual hours chưa có số liệu. Existing #174/storyboard reused after common RC only.
