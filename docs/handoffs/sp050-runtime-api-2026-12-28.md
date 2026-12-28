# SP-050 runtime/history handoff

Execution source4ce26d678fcd94a97410d48496e44855eee43ac3; evidence
[receipt](../evidence/sp-050/access-factory-2026-12-27/receipt.json).

Use WeeklyReportRuntimeFactory with required current authority, typed source query,
raw refs, history producer, executor and shared AI gateway/ledger. Read the exact
factory signature in source; missing input/schema returns unavailable. Consumer
must preserve sourceSetHash, request pairing, logicalRequestId/gatewayRequestId,
scope/revision, units/definition/version/timezone and frozen citations. Display
WeeklyReportPresentation from validated envelopes; do not calculate numbers in View.
Cancel the access lifecycle on selection/revision/disconnect; late completion cannot
publish into a replacement selection. Reuse history offline without new inference.

ReportMigration13→14 is prepared only. After Goal13 is merged, add Room entities,
export14 and production migration/fresh/upgrade/FK/index/rollback/reopen checks in
one reviewed registration change. Goal data is not a business dependency of report.
Thiện owns report screen integration with current UI; #189 redesign is separate.

Required real source packet: P1[2026-11-30,2026-12-07), P2[2026-12-07,2026-12-14)
in agreed timezone, scope/channel/current revision, rights, exact snapshot/collection/
attempt/leaf IDs, definition/version/unit/kind, actual coverage and quality/freshness.
All real IDs/datasets remain unavailable, not synthesized from QA or GET21/12.
Owner/source-provider inputs unlock dataset validation; Nghị binds runtime after
schema and authority are ready; actual task permit/project/model caps unlock AI.
Budget already approved; no new grant or first report acceptance is inferred here.
