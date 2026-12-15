# SP048 exact read envelope — 2026-12-15

Decision: [Thiện precision/scope ACK](https://github.com/nigPeter2503/Social_Pilot/pull/150#issuecomment-7727854428), [Đạt storage proposal](https://github.com/nigPeter2503/Social_Pilot/pull/150#issuecomment-7709700392). Consumer count/save/observe ACK remains sufficient. Main checked at execution: `5937fa642b7597f98fb462dd4e1828729f395e7a`, including PR154. This supersedes the pending-envelope statements in the historical count-input handoff.

| ACK | Existing implementation | New implementation / remaining boundary |
|---|---|---|
| Exact count input, source validation, CAS intent | GoalRevisionEditor | ALREADY_IMPLEMENTED; calculator/editor unchanged |
| Negative, >100, DECIMAL128, UNKNOWN | GoalCalculator | ALREADY_IMPLEMENTED; map exact decimal strings without Double |
| Generation/revision/cancel | GoalObservation | Existing guards retained; `envelope(metadata, sources)` maps only the delivered current result |
| Separate read envelope and typed identity | Missing | GoalReadEnvelope `sp048-count-goal/0.1.0`, GoalView with absent legacy progress, exact payload authoritative |
| Original source provenance | GoalSample has metric/scope/event/window/coverage/stale/reset | Source adds producer-supplied typed scope, namespace, snapshotId, collectionId, sourceRef, collectedAt; missing metadata is unavailable |
| Durable history/CAS/FK/cleanup | Unbound write port | WAIT Đạt final schema/lifecycle and real adapter; no migration number chosen |

Read entry: after existing `select/deliver`, call `GoalObservation.envelope(Metadata, Map<sourceId, Source>)`. Caller supplies authoritative goal/revision/definition/version/unit, opaque producer scopeKey, typed Platform/AccountType/externalAccountId and ChannelScope. All duplicated identities are checked, including every referenced source's scope and metric. Missing result, metadata or source returns typed unavailable with no envelope. No delimiter/display-name inference. A baseline or target that cannot be represented as long exactly is unavailable. GoalView baselineSnapshotIds come from original Source.snapshotId; baseline leaf IDs remain in the immutable baselineSources. Source.sample preserves value/event/window/cohort/stale/reset/full coverage and is not converted into a fabricated MetricSource.

ProgressExact carries canonical BigDecimal strings (strip trailing zeroes, plain notation) or null, DECIMAL128 division precision, domain reason/completion/calculatedAt. Completion is copied, never derived from format or percentage. GoalView.progress stays null to avoid Double narrowing and misleading shared provenance. Unknown calculations retain available baseline provenance; actual provenance contains only IDs the calculator reports as used, never invented attempted sources. Metadata insufficient for those refs is unavailable. Lists are immutable copies.

Regression oracles include -25/0/125, a fractional near-target result, a DECIMAL128 1/3 percentage literal, a value above Double integer precision, null/stale/partial/reset, missing/mismatched metadata/source and cancel. Existing tests cover stale/revision/DELTA boundaries. Full command: `gradlew.bat --offline --no-daemon :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest`. Execution result is recorded separately in the execution receipt; test counts are not additive with targeted suites.

Producer127's actual GoalView has platform/channel/revision but lacks account type/external account, definitionVersion/unit and original source detail needed here. Binding remains unavailable until a trusted caller supplies those fields. This is a functional module read mapper, not Room/UI/restart acceptance. No shared DTO/default registry/AppContainer/database change, no Meta/real AI/device execution. Đạt still owns persistence/CAS/FK/cleanup/schema decision; Thiện already ACKed the consumer contract.
