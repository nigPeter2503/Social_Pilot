# UTC TLS fixture — SP-043

Refs #45, #167. Base `4e08a835ef1a922752dfba4f5f66de0a71ac93c3`.
Execution source: `da95d37963f178b4016e6e9a7262d480bdcb1fd8`.
The documentary commit adding this receipt does not change execution source.

Both transport constructors and the redirect fixture use explicit
`https://localhost:<server.getPort()>/`. Platform hostname verification and fixture
certificate validation remain enabled. Production code and request-count assertions
are unchanged. [Reported Docker hostname failure](https://github.com/nigPeter2503/Social_Pilot/pull/167#issuecomment-8122148038).

Executed with Gradle Wrapper 8.13, JBR 21.0.13.1, Windows, installed Android SDK.

| Check | Result | Log |
|---|---|---|
| `:app:testDebugUnitTest --tests '*BackendUtcTransportTest' --tests '*BackendReplyClockTest' --offline --console=plain` | 8 transport + 6 clock methods, 0 failure/error/skip | [focused.log](focused.log) |
| `:app:assembleDebug :app:testDebugUnitTest :app:lintDebug --offline --console=plain` | BUILD SUCCESSFUL; 1131 tests / 113 suites, 0 failure/error/skip; lint 0 errors, 120 warnings | [minimum.log](minimum.log) |
| `git diff --check` | Passed before source commit | Source diff |

Focused methods overlap the full suite and are not added to its total. Counts were
read from JUnit XML, lint counts from lint-results-debug.txt. The source commit was
made while the focused run was executing, with no file content changes during the run.

Local synthetic TLS only. Docker Desktop hostname mapping was not reproduced here;
no hosts-file changes, Render clock claim, live Meta, paid AI, device pass or RC signoff.
No device run is required for this JVM fixture-only change.
