# SP-048 → SP-049 — persistence / observeProgress seam

Use GoalRuntimeFactory.bind(sharedSql, requiredInputs) after Goalv13 release;
available=false leaves UI unavailable. Inputs provide DAO guard, raw-reference
resolver, existing producer, current scope/revision/time, committed-update observer,
IO and UI executors. No baseline or clock fallback is created. One Access shares
SqlGoalStore and GoalRevisionEditor; each observer obtains its own subscription.

Call `subscription.observeProgress(goalId, callback)`; deliver the returned
GoalReadEnvelope.Result unchanged. progressExact and reason/completion are computed
by the existing calculator/mapper. Never recalculate/clamp progress in the View.
Upstream changes must include source commits, Goal edits and lifecycle invalidation;
call cancel on selection/scope changes, onStop/clear, and before replacing a producer.
Queued IO/UI generations are discarded. Missing metadata remains UNKNOWN.

Save through `access.editor().saveRevision` with original input, expected previous
revision and current scope. Preserve SAVED/INVALID/CONFLICT/STALE_SCOPE; do not retry
overwrites. Save notifications must trigger subscription refresh. Request–Calculation
pairing and store CAS remain inside the data layer.

First QA Goal: FB Page demo r2, FOLLOWER_LEVEL ← FOLLOWER_COUNT/GAUGE/LATEST/COUNT,
Asia/Ho_Chi_Minh,7 days from valid baseline plus creation,target=baseline+1.
[Required producer packet](../evidence/sp-048/observe-seam-2026-12-27/producer-packet.json)
has null real values/IDs until producer authority/freshness/reuse proof exists.

[Execution evidence](../evidence/sp-048/observe-seam-2026-12-27/README.md) is candidate
SQLite/subscription QA. Thiện retains form/observe UI. AppDatabase remains v11 on
current main; Goal12→13 migration is prepared only, registration after replyv12.
