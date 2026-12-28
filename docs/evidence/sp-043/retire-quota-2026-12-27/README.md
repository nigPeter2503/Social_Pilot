# Shared retire quota regression — SP-043/044

Refs #45, #46 and [M2 review](https://github.com/nigPeter2503/Social_Pilot/pull/151#pullrequestreview-6521714067).
Base `4e08a835ef1a922752dfba4f5f66de0a71ac93c3`.
Execution source `f159a8d0189ebdb5b8efe59e5689a3b922368cf5` cherry-picks Minh's
`4f59ca3f7e0084f79a378e7d257096159e3b6087` once onto Nghị's branch.
The alternative d1431962 patch was not applied. Later documentary commits do not
change the APK/testAPK source. No claim of whole-SP acceptance.

The query selects only RESERVED attempts/claims/quota attached to the retired
channel/revision before invalidation. Release occurs inside the same shared-lock
transaction; settlement failure rolls back. DISPATCHING becomes UNKNOWN and keeps
its quota. Candidate production binding remains unavailable and Auto OFF.

| Verification | Actual |
|---|---|
| Gradle Wrapper 8.13/JBR 21.0.13.1 | `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :app:lintDebug '-PsocialpilotQaSuffix=.qa.nghiretire' --offline --console=plain` successful |
| JVM XML | 1131 tests / 113 suites; 0 failure/error/skip |
| Lint | 0 errors, 120 warnings |
| Device | Pixel_9, Android 17/API 37/x86_64/16KB, read-only, emulator-5560 started by this session |
| Package | com.socialpilot.app.qa.nghiretire; only this new QA package was cleared |
| Selected device methods | SharedReplyBindingDeviceTest + QuotaStoreDeviceTest + ReplyStoreDeviceTest: 30 passed, 0 failure/skip |

Device coverage includes pre-handoff held=0/reopen, post-handoff UNKNOWN/held,
duplicate retire and late callbacks, quota and marker-trigger rollback, B and new
revision retention. Each fixture opens an isolated UUID database. Existing methods
in these classes are regression coverage, not 30 new tests.

Logs: [Gradle](gradle.txt), [device](device.txt), [receipt with APK hashes](receipt.json).
Initial [command argument failure](initial-command.txt) and [runner-name failure](initial-runner.txt)
are retained: neither executed test methods. Fixed quoting/literal runner without
source changes; the successful rerun is counted once.

No real app/data modified, no live provider/Meta calls, no paid AI or common RC.
No backend changes, so backend tests were not run. Source-only TLS fix #185 is a
separate PR and is not included in this quota patch.
