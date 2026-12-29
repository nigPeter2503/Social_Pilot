> Latest reviewer followup: [reapproval retirement fix](reapproval-followup-2026-12-29.md), execution25aea4fb. The original scope and results below remain historical; the new delta also changes two shared SQL queries.

# Reply journal port on production Room12

Base/main `92c1b0dda37bebb4aa83ada07b5a530c507be33c`. Original implementation patch `6c484310`, not prepared documentary head `d3550146`; port `69b3e206` carries only journal/test. Production source `754ec83b7b709282dd96beeb63a9212fc7739575`; main merge `800d4e1d` changes backend/docs only; final instrumentation `6c3704c8a5fe18bab86e84f4fb6aacbc455e5f63` adds one lock-expiry test. The containing evidence commit is documentary. [Receipt](receipt.json) preserves hashes, method identities, crash and per-run boundaries. Raw logs/APKs are local-only.

The journal captures attempt/action linkage before deleting private draft/payload/hash, retains the original disconnect timestamp (including null), recovers committed invalidation, and scopes cleanup through the retired revision. Reconnect/duplicate retirement cannot extend the marker. Missing time still allows privacy deletion; it leaves RECONCILE_REQUIRED and cannot acquire a new timestamp from a later retry. UNKNOWN claims without a marker do not admit fresh manual reapproval. Purge never settles/refunds quota; only expired unreferenced buckets are removed. Other channel/new revision data remains intact.

`purge` now requires a fresh VERIFIED BackendReplyClock.Result from the one shared durable clock after its acceptance/reconciliation policy and high-water commit, plus the prior trusted reading. Bare Instant values cannot supply authority. Proof freshness is checked again inside the scope/Room transaction, so expiry while waiting rolls back. No wall-clock fallback, second UTC store or production policy is introduced. The clock proof in tests is explicitly synthetic. Production composition must keep limits=null/access unavailable until owner policy and continuity inputs exist; this PR does not wire or enable TTL/sender/live.

No AppDatabase/DDL/schema/export/ReplyStores changes: main Room12/trusted_utc constraints and merged quota/fresh manual reapproval are preserved.

Self-run JDK21/Wrapper assembleDebug,assembleDebugAndroidTest,testDebugUnitTest,lintDebug PASS. JVM1146/113suites0fail/error/skip,lint0errors151warnings. Recheck on final test-only source passes; JVM UP-TO-DATE with byte-identical app APK and unchanged production/JVM inputs. Backend source is exactly merged main#198, not a new implementation here.

API37/read-only isolated package `com.socialpilot.app.qa.nghicleanup`:
- Initial instrumentation process died before completed methods; QA exit-info records LOW_MEMORY. Retained separately; not counted as pass/skip. UWB HAL crash buffer is unrelated evidence, not an inferred application stack.
- Same APK intermediate run35/35PASS.
- Final testAPK36/36PASS,0fail/skip, including cleanup day29/30, null/rollback/rejected/stale proof, proof expiry behind scope lock, rollback/reopen/interrupted capture, unknown missing marker, quota before/after handoff, A/B/revision isolation, all supported production migrations and Channel lock regressions.
- Additional seed→force-stop→recover is one scenario PASS with PID inequality and unchanged firstDisconnect. Ordinary method reopens Room; it is not claimed to prove process death. Do not sum overlapping35/36 or seed/recover.

No real app/data, volume/mute, provider/UTC/AI call, Auto, deploy, merge or force push. Production policy/current authority/commonRC and independent reviews remain gates. rc=null,locked=false; no whole-SP/RC acceptance; actual hours chưa có số liệu.
