# Reply cleanup journal — prepared integration branch

Refs #45/#46. Source `6c484310a5fcfe73f0e75cf57a11f9de09dfb8f1`.
Schema base #187 `bf320ded` plus one adopted quota patch #186 (`4f59ca3f`,
integration cherry-pick `cb582eb1`). Both predecessor PRs are unmerged at capture.
Do not open another PR containing their duplicate changes; rebase/retarget the
journal-only delta after predecessors enter main. No schema version added here.

ReplyCleanupJournal captures attempt/action linkage, invalidates and deletes private
draft/approval/auto-config payload in one shared-lock transaction. Missing original
UTC remains null and RECONCILE_REQUIRED across retry/reopen; it is never replaced by
a later time. Content hashes are removed with private cleanup. Recovery reuses the
recorded event. Day30 purge first retries capture/cleanup, then removes dependent
references in FK order, without settling or decrementing quota. Expired buckets
are removed only if unreferenced. Absence of a journal/marker is not resend authority.

- [Gradle](gradle.txt): assemble app/testAPK, full JVM/lint, QA suffix .qa.nghireplycleanup;
  1131 methods/113 suites, 0 failure/error/skip; lint 0 errors/120 warnings.
- [Device](device.txt): 24 methods passed, 0 failure/skip (7 journal methods + 17
  existing shared-binding methods). Pixel_9 read-only API37/Android17/x86_64/16KB.
  [Source/package/APK/testAPK receipt](receipt.json).
- New coverage: first event/reconnect, day29/30, B/r+1, late callback after purge,
  missing/rollback clock, missing timestamp cannot be filled, private cleanup rollback,
  purge rollback then reopen/retry, pre-capture interrupted journal, expired/unreferenced
  buckets only. These are synthetic authority/key/provider tests on production Room.
- git diff --check passed. No backend change or backend tests.

An initial install preflight ran before app output-metadata.json existed and stopped
at the package guard; it installed nothing and executed no tests. Retried only after
the build finished. Production app/data and system audio were untouched. No live
Meta/AI, Auto enablement or RC acceptance. Channel lifecycle composition and trusted
UTC policy/authority binding remain a separate task.
