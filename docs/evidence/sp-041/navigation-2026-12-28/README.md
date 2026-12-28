# Inbox navigation harness followup — SP-041/042

Refs #43/#44, PR190. Base13b00a7d; main rechecked4e3f6642/Room11.
Execution source `10499c6e5624fae08b6acfa48855f0bd116db23e` changes only
InboxUiDeviceTest.mainNavigationOpensInbox. No app/dependency/production guards changed.

Original [bootstrap receipt](../bootstrap-2026-12-27/receipt.json) retains the
Espresso3.6.1 InputManager.getInstance failure on API37. This followup uses public
UiAutomation.injectInputEvent with touchscreen DOWN/UP at the visible button's
screen coordinates after scrolling, then an Activity monitor and visible-root
assertion. It still tests touch navigation, not direct performClick or direct
InboxActivity launch. It finishes the opened Activity and removes the monitor.

[Receipt/logs/hashes](receipt.json): wrapper assembleDebug/assembleDebugAndroidTest/
testDebugUnitTest/lintDebug PASS.1131 JVM/113suites0failure/error/skip;
lint0errors/120warnings.13 selected bootstrap/filter/VI–EN/lifecycle/navigation
device methods PASS,0failure/skip on API37. Navigation-only rerun overlaps13.
One additional process-restart identity passes seed→force-stop→recover with a
new PID assertion; its phases are not two independent methods.

QA package `.qa.nghiinboxnav`, read-only Pixel_9 emulator-5560 created this session.
Initial unquoted PowerShell QA property split: no task/test executed. First stage
command also used a path relative to wrong cwd; corrected before source commit.
First full device attempt and navigation-only attempt reported Process crashed;
package-specific exit-info identifies LOW_MEMORY before method completion.
Host free RAM950940KB. Idle QA Gradle daemon23720 held about1476MB; after stopping
that idle daemon free RAM2734252KB. Same AVD/APK then passed. Initial crashes and
argument failure remain; no user app/process was killed. Log hashes use UTF8-LF;
raw capture hashes are separately labelled. APK hashes are exact binary bytes.

This resolves API37 navigation harness. Exact target installation/APK/current read
grant and expected native ID sets remain absent; no thread-real test or E1004+4
repeat. Worker queue/resume155ea2ab stays historical, not rerun10499c6e. Production
code unchanged from bootstrap implementation. No Meta/paidAI/Auto or SP/RC acceptance.
