# Inbox bootstrap / refresh — SP-041/042

Followup28/12: [public-touch navigation regression](../navigation-2026-12-28/README.md)
resolves the API37 harness gate on source10499c6e. This original receipt/log remains
historical; live target/grant/expected-ID and RC gates are unchanged.

Refs #43/#44. Code execution source `155ea2abceb71ea2d4c42cb3ff627324ef170a42`,
base `4e08a835`. Later evidence commits do not change the tested Java.
Main rechecked at continuation: `4e3f6642`, Room11. Its #175/#179/#184 delta does
not change these files/contracts. New UI #189 remains a separate integration review.

Discovery now considers persisted PublishedPosts before Inbox load/refresh. Only
the current verified FB Page/IG Professional ownership/revision/read capability can
bootstrap. `CommentRepository.prepareWork` persists the cursor-free query through
the existing Room/source/revision guard. Discovery makes no HTTP request; refresh
and worker retain the shared repository and unique work. Existing root queries are
reused, including different query policy already stored for that root. No UUID from
another installation, capability promotion or new cache/worker implementation.

| Check / source155ea2ab | Result |
|---|---|
| app/testAPK/full JVM/lint | 1131 methods/113 suites,0 failure/error/skip; lint0 errors/120 warnings; BUILD SUCCESSFUL |
| Final bootstrap/discovery/cache and selected VI–EN/lifecycle UI | 12 passed/0 failed/0 skipped |
| Filter process restart | seed + force-stop + recover passed; one method identity |
| Worker fixture runner | 5 passed/1 phase-gated skip; skipped offlineRestartAndPull then passed queue + force-stop + resume with disconnect=true |
| Unresolved navigation harness | Espresso InputManager.getInstance missing on API37; one failure retained, no passing navigation claim |

[Receipt with exact APK/normal-testAPK/worker-testAPK hashes and all logs](receipt.json).
`CommentDeviceRunner` is required for worker fixtures. Initial normal-runner selection
had7 pass/6 skip; it overlaps final coverage. Initial UI suite reported6 pass/1 fail,
including a method that returns without a phase; it is not process-restart proof.
Both initial compile failures are retained (test declaration/signature mistakes).
Custom progress bundles are not JUnit method completions. No overlapping run/phase
totals are added. The initial failing navigation invocation's testAPK digest was
not captured before runner rebuild; final hashed normal/test runs are identified
separately. Source is known; no missing digest is invented.

Read-only Pixel_9 API37/Android17/x86_64/16KB, isolated com.socialpilot.app.qa.nghiinbox.
Continuation recreated the AVD and executed the final worker phases there. Only QA
app data/radios were changed, with radio state restored; host volume/mute unchanged.
No source/test relaxation for the Espresso failure; no alternate API image installed.

E100 is reused as historical 4+4 real reads/offline equality at f987d131, not rerun.
Exact-APK live filter/refresh/readback remains gated by [target checklist](target-checklist.json).
No Meta/paid AI, OAuth change or whole-SP acceptance. Draft review until the API37
navigation harness limitation and target acceptance are explicitly addressed.
