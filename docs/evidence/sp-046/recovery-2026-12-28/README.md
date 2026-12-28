# Initial follower probe recovery — offline regression

Base/main `740a877c` / Room12, previous PR191 `220fd0b0`. Candidate `c1af30a3` is superseded. Production/JVM source `42d3adc3a2f9628bed2d1ae4594b5a5fce607144`; instrumentation source `fc8da5648b81ee6e5270448ef20c411a89495e8c` changes only two private-QA whitelist checks. The containing evidence commit is documentary. [Receipt](receipt.json) has per-method run results, artifact/log hashes and reuse boundaries; raw logs/APKs are local-only.

Startup checks connectivity before marking pending; no network leaves NOT_CHECKED. Durable typed attempt/status/retry deadline is stored atomically with capability in the existing payload, no Room bump. Startup never loops failures or pending. Explicit Refresh can retry temporary network/timeout/5xx/429 after its deadline or orphan pending, with full-grant/current-capability/attempt CAS. A process registry keyed channel/revision prevents duplicate live probes across provider instances or unrelated post decisions. Successful numeric/current-identity response alone commits AVAILABLE and scheduling stays unique. Permission/auth/identity denials remain terminal, including AUTH_REQUIRED with HTTP500. Cancel fences late callbacks. Legacy FAILED rows with lost cause/deadline stay unavailable rather than guessing permission or retry timing.

Merged only main into PR191, not PR190 implementation. Room12, UI189, current guards, post verification, default0.1 and observed0.2OFF retained. Dashboard Refresh and VI/EN hint distinguish provider refresh from opening cache. [Consumer handoff](../../../handoffs/sp046-entrypoints-2026-12-28.md) documents recovery and remaining inputs.

JDK21/Wrapper checks on42d3: build/testAPK/JVM/lint PASS,1147JVM/113suites0failure/error/skip,lint0errors151warnings. Same checks onfc8da564 PASS; JVM UP-TO-DATE because production/JVM inputs identical. App APK hashes match; testAPK differs only for the explicit QA whitelist.

API37 isolated QA, all providers/time/network synthetic:
- Candidate8/8 recovery methods PASS, retained separately and not substituted for final source.
-42d3 initial run76selected:70PASS/0FAIL/6SKIP. Four UI methods were blocked by old private-QA package whitelist; two methods require external restart phases. Skips remain in the initial log.
-fc8da564 guarded run13/13PASS (9 recovery +4 UI),0fail/skip. It overlaps the9 recovery methods above; do not sum suites.
-Orphan PENDING seed→force-stop→recover: one scenario PASS with PID inequality. The synthetic crash window is after durable pending commit and before dispatch. Initial ordinary orphan method is not claimed to prove an external process restart.
-Cached-zero seed→force-stop→verify: one scenario PASS. No seed/recover double counting.
-The older generic MetricWork.offlineProcessRestart method still requires its alternate MetricDeviceRunner/phase and was not run here; its initial skip is retained, not called pass. New follower orphan-process recovery above is independently exercised.

No inherited62/62 receipt is counted as a new recovery test. A custom WorkManager diagnostic status bundle without class/test is not a terminal method result and is excluded from counts. No live Meta/AI/UTC call, OAuth/config/deploy/merge, real app/data or system audio change. Current authority/reuse/raw refs/media/real cleanup/target receipts and reviews remain gates. rc=null,locked=false; no whole-SP/project/RC acceptance; actual hours chưa có số liệu.
