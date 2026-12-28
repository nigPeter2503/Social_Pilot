# Goal observe/cancel seam — SP-048

Refs #50/#51. Execution `73080d657070f7655987dc9ed7ef1f93d20738d7`, base4e08a835.
GoalProgressSubscription uses existing PersistedGoalReader.prepare/calculate/deliver
with the exact Request–Calculation pair. Source/goal/lifecycle changes invalidate
queued generations; cancel removes the upstream observer and stale UI callbacks.
Missing producer/authority/metadata emits UNKNOWN/unavailable, not zero. Factory
requires released schema13 and all producer/guard/reference/scheduler inputs.

GoalMigration12→13 is prepared from canonical SqlGoalStore DDL, not registered in
AppDatabase. Device candidate fixture executes those statements; it does not prove
production upgrade12→13, Room entities/export/validation or a released Goal schema.
Replyv12 must merge before that registration/integration step.

[Receipt/logs/hash](receipt.json): app/testAPK/full JVM/lint PASS;1131 methods/113 suites,
0 failure/error/skip;lint0 errors/120 warnings.8 candidate SQLite store/subscription
methods pass,0 failure/skip, including2 new generation/factory tests. Existing CAS,
raw-ref FK rollback, reopen, >100% and exact envelope checks are reused, not reimplemented.
Seed/force-stop/recover passed in different processes for one separate test identity;
two phases are not two independent methods. QA package com.socialpilot.app.qa.nghigoal,
read-only API37; no production app or sources touched.

First real Goal still awaits a valid fresh baseline at/before start and separately
collected in-period current, each with full metadata/provenance/quality/IDs. No use
of follower1 on21/12 as a default. [Producer packet](producer-packet.json) and
[SP-049 API handoff](../../../handoffs/sp048-observe-api-2026-12-28.md) distinguish
prepared API from Thiện's future form/observe UI and real Goal acceptance.
