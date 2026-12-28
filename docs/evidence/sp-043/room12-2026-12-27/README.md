# Reply Room v12 — schema/migration only

Refs #45/#46, [M2 schema order and K1/L1/T1](https://github.com/nigPeter2503/Social_Pilot/pull/167#pullrequestreview-6506859218).
Base `4e08a835ef1a922752dfba4f5f66de0a71ac93c3`, Room v11 already merged.
Final execution source: `3dd5ea13263e029bccddf686014e9d8471933a28`.
Subsequent evidence commits do not change APK source.

Production AppDatabase now registers Room entities and migration11→12 for existing
reply/approval/attempt/payload/claim/receipt/quota/config/admission/marker stores,
plus cleanup journal and non-content attempt/action linkage. Export12 is generated
by Room. No store/mapper/client duplicated; migration executes canonical store DDL,
not candidate helper methods. Index definitions match Room export. Existing SQL
CHECK constraints are retained on upgrade; fresh Room creation receives equivalent
INSERT/UPDATE constraint triggers, also installed by migration. Room export cannot
represent CHECK/triggers, so the device tests verify their behavior on both paths.

No runtime send binding or journal executor is introduced. AppContainer access stays
unavailable, Auto OFF. Goal/Weekly are not registered. The quota fix is separate #186;
this schema PR does not duplicate it. Journal/recovery and composition follow separately.

| Check | Result |
|---|---|
| Wrapper 8.13 / JBR21 / SDK36, assembleDebug + assembleDebugAndroidTest + testDebugUnitTest + lintDebug, `.qa.nghireplyroom`, offline | [BUILD SUCCESSFUL](gradle.txt); 1131 JVM methods/113 suites, 0 failure/error/skip; lint 0 errors/120 warnings |
| Fresh/upgrade/export/builder/rollback/reopen and comment/media regression | [17 methods passed](migration-device.txt), no failure/skip |
| Metric wiring, publish queue, projection, Room analytics, snapshots, public share replay, agent production Room | [51 passed / 2 skipped / 0 failed](production-regression.txt); 53 selected methods |
| Source diff | `git diff --check` passed |

The new migration class has three methods; its supported-version method exercises
versions1–11 through export-helper and direct production-builder paths. Those paths
are not counted as 22 additional test methods. Preexisting comment migration tests
also preserve their full legacy fixtures. Tests cover FK/unique indexes, invalid
states/counters, journal FK, draft cascade with retained non-content linkage, reopen,
and rollback leaving v11 data/version intact. Current-version assertions were updated
in affected tests; data assertions and explicit rollback-v11 assertions remain unchanged.

The two skipped methods require the public-share exact QA package and an explicit
agent two-process phase. They are not passed or rerun here. The initial PR description
misread the runner's selected total as passes; this correction follows the original
receipt, which already recorded 51 passed and 2 skipped. The migration group remains 17/17.

Pixel_9 read-only API37/Android17/x86_64/16KB, emulator-5560 created by this session;
new QA package only. [APK/testAPK hashes and group counts](receipt.json).
Initial source `16adc062` failed Android-test compilation because RoomDatabase is
not AutoCloseable; [initial log retained](initial-compile.txt), fixed explicitly in
`3dd5ea13`. No device execution claimed for the failed source.

No backend changes/tests, live Meta/AI, production installation or common RC signoff.
Runtime requires the shared singleton/lock, journal runner, continuity proof, current
authority/grants and owner UTC acceptance policy before access can be exposed.
