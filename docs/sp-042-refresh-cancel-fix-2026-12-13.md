# SP042 — refresh cancellation deadlock fix

Responds to [Minh P2](https://github.com/nigPeter2503/Social_Pilot/pull/148#pullrequestreview-6317145212) at6dd2987. Tested code commit **2049861798448a757a946120e400c1679352fb16**; publication afterward adds documentation/evidence only. [Results/source/APK hashes](evidence/sp-042/refresh-cancel-fix-2026-12-13/results.json).

Root cause: UI cancel held InboxRefresh monitor while waiting for coordinator listener monitor. Completion held listener monitor while entering batch callback, waiting for InboxRefresh. Fix marks cancellation, copies and clears listeners under batch lock, then cancels detached handles outside it. Registering a handle also cancels outside batch lock. Shared coordinator, schema, UI resources and contracts unchanged. Cancellation remains idempotent, stale callbacks suppressed; cancelling this batch does not cancel another consumer of the shared flight. An already executing callback may finish before cancel acquires the batch monitor; existing ViewModel generation guards still apply.

Regression uses actual CommentSyncCoordinator/Listener with local offline completion and barriers, not an invented listener lock. Original source: completion/cancel bothBLOCKED and assertionFAIL. Fixed source: both terminate,0cancelled-batch notifications and1other-consumer completion. Second regression checks handle cancellation happens outside batch monitor and can re-enter cancel without duplicate cancellation.

Required four Gradle tasks offlinePASS: **807JVM/58suites,0failure/error/skip; lint0errors/73warnings**. QA build uses separate package via external init script; final API23/36 each22device cases/phases (total44), covering Inbox/Room/VI–EN/rotation/restart and production wiring. Both QA AVDs have no network routes; original/live AVDs untouched. These are fixtures, not true Meta acceptance. Worker-specific runner was not rerun; previous46/device and805/JVM counts keep their original source.

0MetaGET/0write/0AI; B0/auth/bootstrap/live gates unchanged. No merge/Done/approval or reviewer request. Iteration logs retained with explicit failed-versus-passing meaning in results.json.
