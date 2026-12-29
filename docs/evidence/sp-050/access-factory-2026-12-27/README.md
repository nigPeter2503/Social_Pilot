# Conditional report runtime seam — SP-050

Refs #52. Base `4e08a835ef1a922752dfba4f5f66de0a71ac93c3`; final execution
source `4ce26d678fcd94a97410d48496e44855eee43ac3`. Main rechecked at
`4e3f6642`, still Room11. No production migration registration or paid inference.

WeeklyReportRuntimeFactory composes the existing typed source producer,
PersistedAccess, SqlReportStore and shared gateway/ledger. Mandatory missing
authority/source/gateway inputs return unavailable; DB<14 or absent tables return
unavailable. AppContainer.weeklyReports remains unavailable. Existing source query,
frozen envelopes, validator, history/offline renderer and cancel lifecycle are reused.
ReportMigration.MIGRATION_13_14 delegates canonical DDL but is not registered.
The candidate fixture temporarily setting SQLite user_version14 checks the factory
gate only; it does not validate a Room14 schema/export/upgrade or production APK.

[Receipt, raw logs and APK/testAPK hashes](receipt.json): final assembleDebug,
assembleDebugAndroidTest,testDebugUnitTest,lintDebug PASS;1131 JVM/113 suites,
0 failure/error/skip; lint0 errors/120 warnings. Final source4ce device11 PASS,
0 failure/skip with explicit ordinary=true. One separate persistence identity ran
seed→force-stop→recover successfully with different PID on that exact APK;
the two phases are not two test identities. Coverage includes full/sparse synthetic
inputs, queued cancel/late completion, logical/gateway IDs, hash/CAS, history offline,
keep B/r+1 and unavailable ordinary build. QA package `.qa.nghireport` only.

Initial ce1 fixture emitted OBSERVATION for a null row:9 PASS/1 FAIL/1 SKIP;
validator correctly rejected it. Helper fixed to INSUFFICIENT_DATA/COLLECT_MORE
at9dff, production validator unchanged;10 PASS/1 flag skip then ordinary rerun1 PASS.
Final4ce only adds stable screenshot capture after READY;11 PASS/0 SKIP.
All initial/rerun logs retained, never added together. `pre-layout-receipt.json`
preserves9dff APK hashes before rebuilding4ce; earliest ce1 testAPK hash was not
captured and cannot be reconstructed from logs. Final receipt hashes refer to4ce.

[READY screen](report-flow-ready.png) is a labelled synthetic fixture (30 COUNT,
not a real report), captured after common mock gateway/ledger READY and inspected.
SHA256 `2bd45352f4093d39410800f1c29786ce7edb000b74d1d7a0c34502529042f8e6`.
`report-synthetic.png` is an earlier renderer diagnostic without visible claims,
not visual acceptance evidence. Neither is an RC/signoff video.

P1[30/11,07/12/2026) real dataset and P2[07/12,14/12) weekly coverage remain
missing. GET21/12/lifetime totals cannot substitute. Rights/current authority,
exact source linkage and task-specific model/project/tier/quota/usage/cap/permit
must be verified before inference. Owner budget0.75USD/100attempts is retained;
SP-013 smoke or #179 merge does not grant this task. No SP/RC acceptance.

[Consumer handoff](../../../handoffs/sp050-runtime-api-2026-12-28.md).
