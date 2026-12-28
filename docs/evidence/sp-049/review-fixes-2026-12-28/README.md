# PR199 review fixes — Thiện — 28 December 2026

Execution source **dd8ad2e9de359055c4749069c2036df983b7c438**; integrates
main740a877c, including UI189, image cleanup195 and preview/history197.
Implementation of the five findings is source73fa0de3; dd8ad2e9 resolves the
shared-UI conflicts without discarding its hero/cards or the new Goal list.

All five findings: **Đã sửa**.

1. Saved goals are read from guarded goal_heads/revisions through GoalFormAccess.list,
   scoped by current authority and producer channel/revision metadata. Both picker
   and summary use this path, not the permanently empty DashboardData.goals.
   Integration test saves to SQLite, closes the form, opens dashboard and checks
   the picker contains Create plus the saved Goal; its target appears in summary.
2. Rotation before prepare returns preserves original100/101; onStop no longer
   writes blank fields into SavedStateHandle.
3. Another channel update fences delivery and reloads selected input while keeping
   user123 text; genuine producer denial disables Save. Reload intent survives
   consecutive invalidations and never reopens a stopped screen.
4. INVALID new input clears submittedGoalId; background/return prepares a new goal
   with null ID again. Unknown save outcome keeps its identity.
5. Shared insets applied after setContentView. API36 regression asserts title lies
   below the actual status-bar inset.

Checks on this composition: app/test APK build, **1,146 JVM tests**, zero failure/
error/skip, lint PASS. [Build](build.txt). **17/17 API36 methods PASS**, zero
failure/skip:9 form/review tests plus8 store/subscription tests.
[Device log](api36.txt). These are fixture/candidate SQL tests, not production
Room13 registration, live metrics, real producer baseline or common-RC signoff.
[View render](goal-api36.png) belongs to the earlier73fa0de3 review-fix source,
before the shared-UI merge; it is not a full system screenshot.

Earlier regression attempt [log](initial-fixture-api36.txt) had2 fixture failures:
one channel update used raw SQL outside Room's invalidation transaction, and the
dashboard channel fixture lacked graphApiVersion. Correcting these preserves
production authority checks. It is not counted as passing coverage.

Old source52326848/52-case API23 and storage restart receipts remain historical;
they are not relabeled as this new source. Auto OFF; no E100, OAuth, Meta/paid AI.
Inbox exact APK/preflight and commonRC/machine2/signoff/video remain independent.
See [current callsites/input contract](../../../handoffs/thien-consumer-delta-2026-12-28.md).
