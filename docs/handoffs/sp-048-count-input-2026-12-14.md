> Cập nhật 17/12: envelope đã triển khai tại GoalReadEnvelope; phần DRAFT bên dưới là lịch sử. Xem [mapping nguồn SP046 → goal hiện tại](sp048-sp046-source-mapping-2026-12-17.md) cho mapper, metadata còn thiếu và giới hạn DELTA.

# SP048 — count input and metadata handoff

14/12/2026 · Asia/Ho_Chi_Minh. Uses [Thiện's consumer decision](https://github.com/nigPeter2503/Social_Pilot/pull/150#issuecomment-7675912491). This is implemented module input behavior plus a **DRAFT metadata proposal**, not Room/restart acceptance.

`GoalRevisionEditor.saveRevision(Input, expectedPreviousRevision, currentScope, currentConnectionRevision, baselineSources, now)` is the module create/edit entry point. It parses baseline/target text, validates nonnegative integral counts, converts with `longValueExact()`, checks metadata/current scope and sourced baseline using the existing calculator validator, then invokes an injected write port exactly once. The port has no runtime implementation or binding. `Input` retains the user's original strings on INVALID/CONFLICT/STALE_SCOPE; no retry overwrites another revision. The returned CountRevision is a validated **write intent**, not evidence of persistence.

`Input.metadata` supplies identity/metric/source/period metadata; its baseline/target members are not a second authority. The two input strings supply values for the candidate. Mapping creates a fresh immutable GoalDefinition with exact long-derived BigDecimals, retaining every other metadata field. Original goal objects and the previous intent are unchanged. Create requires revision1/expected0; edit requires expected+1, with no overflow. The future adapter must atomically enforce expected revision and current connection/scope, and insert history instead of overwriting it.

| Requirement | Implementation / distinction |
|---|---|
| SAVED / INVALID / CONFLICT / STALE_SCOPE | Editor Result; write port only SAVED/CONFLICT/STALE_SCOPE after validation |
| Missing / bad numeric text | BASELINE or TARGET + REQUIRED / INVALID_NUMBER |
| Negative / fraction / overflow | NEGATIVE / FRACTIONAL / OUT_OF_LONG_RANGE before every write intent |
| Integral representations | 120,120.0,120.000,1.20E2 all map exactly to120; no UI syntax restriction added |
| Baseline0 and target>baseline | Both kinds; MAX_LONG accepted exactly when valid; no subtracting longs |
| Invalid target | TARGET / TARGET_NOT_GREATER, including equal/lower/zero denominator |
| Engagement | BASELINE/MUST_BE_ZERO; nonempty unique fixed cohort, no lifetime-total reinterpretation |
| Baseline source | Existing GoalCalculator.validate checks IDs, source scope/revision/definition/version/unit/cohort, at/before start, freshness/coverage/reset and exact follower baseline value |
| Producer metadata | METRIC/INVALID_METADATA when version/unit/definition missing; never inferred from metric name |
| Source/scope errors | BASELINE_SOURCE,COHORT,SCOPE with stable codes; stale/partial source preserves calculator sourceReason |
| Raw progress and observation | Existing GoalCalculator/GoalObservation retained, including negative/>100, UNKNOWN reasons, [start,end), revision/generation/cancel guards |

## DRAFT separate read envelope for Thiện and Đạt

Propose `GoalReadEnvelope` version **sp048-count-goal/0.1.0-draft**, containing existing `DashboardData.GoalView goal`, `metricDefinitionId`, `definitionVersion`, `unit` and opaque `scopeKey`. This does not replace/default-register analytics DTO0.1.0 or opt into SP046 DTO0.2.0. Shared Java/JSON classes are **not implemented**; producer and consumer must confirm the version/shape before adapter work. Duplicated definitionId must equal goal.metricDefinitionId, otherwise reject. Missing metadata is invalid; no default is inferred.

Actual PR1271bf441e read signatures were inspected: GoalView includes ChannelScope/platform/channelId/connectionRevision and long baselineValue/targetValue but lacks unit/definitionVersion; CalculatedValue has value/reason/bounds/coverage/freshness/provenance, and accepts Long/Double rather than BigDecimal. This change does not narrow raw domain progress to double or change its reason semantics. The future read adapter must provide its own approved provenance/precision mapping before constructing GoalProgress.

| Module-local validated source | Proposed read mapping |
|---|---|
| CountRevision.goal.goalId/revision | GoalView.goalId/revision, unchanged |
| goal.scope | Envelope.scopeKey, copied as opaque producer-supplied identity; never parsed from a delimiter/display name |
| goal.connectionRevision | GoalView.scope.connectionRevision; typed platform/channel/account context must come from the producer and match scopeKey, not be guessed |
| goal.definition | GoalView.metricDefinitionId and envelope.metricDefinitionId, exact equality |
| goal.definitionVersion/unit | Separate envelope definitionVersion/unit, required verbatim |
| goal.kind | Explicit matching of the two GoalKind enum values; no name-derived metric metadata |
| baselineValue/targetValue | GoalView long baselineValue/targetValue, exact; fraction/overflow never reaches this mapping |
| goal.baselineIds | GoalView.baselineSnapshotIds, ordered immutable copy |
| goal.start/end/zoneId | GoalView.periodStart/periodEnd/zoneId, UTC epochs + pinned IANA zone, end exclusive |
| goal.cohort/createdAt | GoalView.cohortPostIds/createdAt, exact order and original time |
| GoalCalculator.Progress | Separate pending precision/provenance mapping; raw value/reason/completion must survive, no stale/partial REACHED claim |

Thiện: consumer save/observe/count-input semantics already ACKed; only confirm this envelope version/shape and typed scope/precision mapping, then bind UI to the production adapter when delivered. No new ACK request was sent.

Đạt: still needs entity/index/cleanup ownership and source→target migration slot/order for goal history/source/cohort/progress, including lifecycle invalidation and current-revision CAS. No AppDatabase/entity/schema/registry/AppContainer changes, no new version slot or RAM fallback. Producer binding/source trust and Room survive-restart checks remain NOT_RUN until those decisions and the real adapter exist. Recording test ports count write intent only.
