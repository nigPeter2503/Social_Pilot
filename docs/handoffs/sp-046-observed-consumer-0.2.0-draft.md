# SP-046 → SP-047: opt-in observed metrics 0.2.0 draft

12/12/2026 · Nghị prepared; **test-only draft, not a final shared-contract decision**. [Machine contract](../contracts/sp046-observed-consumer-0.2.0-draft.json) · [tests/results](../evidence/sp-046/thien-followup-2026-12-12/results.json).

Thiện [ACKed semantics](https://github.com/nigPeter2503/Social_Pilot/pull/127#issuecomment-7650007611): independent observed engagement and engagement/current-Page-follower definitions,30s local envelope, COLLECTION timestamps/provenance, no clamp>100%,0follower→null/ZERO_DENOMINATOR, missing→null/MISSING_COMPONENT. Suggested0.2.0 is not an already-delivered production DTO. Nghị now supplies a concrete draft for contract decision; Đạt has not accepted this version. No capability/schema/GET approval follows from a semantics ACK.

## Concrete test-only shape

Java `Sp046ObservedConsumerDraft.preview(optedIn, Context, counters, follower)` returns empty when opt-in=false. It invokes the existing validated proposal calculator and returns a snapshot only in test source sets (metricTest/test), never main/default registry. No provider/Room API is called.

Snapshot carries0.2.0 version, exact channel/account/revision/grant/API/local+native post context, aggregate status, separate engagement/rate metrics, COLLECTION basis and providerAtomicSnapshot=false. Each metric carries definitionID/version1, unit COUNT/PERCENT, VI/EN labels, Number or null, reason, status, its own observation window and immutable full input provenance with raw timestamps/snapshot/collection/source refs.

| Case | Engagement | Rate | Aggregate status |
|---|---|---|---|
| (2+3+5),followers20 |10 |50% |AVAILABLE |
| (1+1+1),followers2 |3 |150%, no clamp |AVAILABLE |
| all counters0,followers2 |0 |0% |AVAILABLE |
| complete counters,followers0 |numeric |null/ZERO_DENOMINATOR |PARTIAL |
| complete counters,missing follower |numeric |null/MISSING_COMPONENT |PARTIAL |
| missing counter |null/MISSING_COMPONENT |null/MISSING_COMPONENT |UNAVAILABLE |
| post window valid,follower outside30s |numeric |null/OBSERVATION_WINDOW_EXCEEDED |PARTIAL |

Leaf metrics use AVAILABLE/UNAVAILABLE; snapshot PARTIAL means some metric has usable data while another is unavailable. Values retain their reasons rather than rendering missing as0. No provider atomicity, impression-rate, follower-growth or weekly-new-engagement claim. Net comparison remains the proposal's same-scope/account/revision/grant/source/definition, ordered non-overlapping observation windows; no summing lifetime totals into weekly/group/cross-channel values. Those aggregations need separate policy.

## Default and decision boundaries

Default DTO/query0.1.0, registry/factory/Roomv8/schema are unchanged. Current SP047 consumer is not patched or merged into SP046. It continues to render0.1.0. A versioned contract decision must pin this draft (or a revised version) and the exact source; final owner/Dat/consumer acceptance references are checked separately from HTTP budget and runtime readiness. Host `canArm` rejects a lone consumer semantics ACK, missing Dat, wrong version/source, missing user six-GET approval, or runtime.ready=false. Unit-test synthetic acceptance references are MO_PHONG and are not real approvals.

After Đạt/owner/consumer settle0.2.0, Nghị can implement the opt-in collector/production binding, verify fake/Room/readback, pin source/APK/signer and provide a concrete6GET phase request. User approval of6GET does not substitute for contract acceptance; no request runs before all gates. The legacy0.1.0 route and existing real aligned E/ER null guards remain intact.

Receipt validation checks structure, version and matching source; it does not authenticate GitHub authors. Before arming, an operator must read the actual source-pinned contract decisions. Unit fixture references are synthetic and must never be used as those decisions.
