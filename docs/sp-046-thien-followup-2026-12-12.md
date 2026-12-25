# SP-046 — Thiện comments and consumer follow-up

Read12/12/2026 · Producer base4ba39fe · [two source comments](evidence/sp-046/thien-followup-2026-12-12/remote-comments.json) · [audit](evidence/sp-046/thien-followup-2026-12-12/audit.json).

| Comment | Meaning/action taken | Remaining |
|---|---|---|
| [10:33UTC semantics ACK](https://github.com/nigPeter2503/Social_Pilot/pull/127#issuecomment-7650007611) |Accepted scope of consumer semantics; prepared concrete [0.2.0 test-only DTO draft](handoffs/sp-046-observed-consumer-0.2.0-draft.md),6newJVM cases and independent labels/IDs/windows/provenance. |Final versioned contract decision by Đạt/owner/consumer; no production/default0.1 change. |
| [11:18UTC read/cache ACK](https://github.com/nigPeter2503/Social_Pilot/pull/127#issuecomment-7650609739) |Record personal consumer ACK for UI9dda78f/head7949b6b on producer4ba39fe. PR147 now inspected at **a8de6b59453f05882e18fb06730aef7caf6c75b4**; shared0.1.0 contract/producer binding diff is empty. New UI uses observeCachedDashboard, generation/cancel, direct Number/null/unit/freshness/provenance rendering. |Static compatibility on new head is not a new personal ACK or whole-UI approval; Dat lifecycle/cache review and API_THAT UI T1/T2 acceptance remain. |

The PR147 consumer no longer warrants the old blanket “SP047 only fixture /personal ACK absent” blocker. Its evidence includes a production default-binding read path and synthetic cache-zero/restart; it does **not** establish numeric proposal/live measurements or actual real-thread/metric UI acceptance. The consumer's15suite executions+2restart phases were reported by Thiện, not rerun here. No code was changed on SP047/049 or PR147.

Prepared a0.2.0 draft to turn Thiện's proposal into a reviewable artifact without committing a shared production API prematurely. Default production Java/schema/registry/Room remain byte-for-byte unchanged. Host protocol now requires source-pinned final version0.2.0 owner/Dat/consumer acceptance, so the existing semantics-only comment cannot arm it. All synthetic receipt refs remain in unit fixtures only.

This source: four required Gradle tasks PASS; **856JVM/65suites**,0failure/error/skip (6newDTO tests); lint0errors/71warnings; **45Node tests PASS** (new semantics-only/missing-Dat/wrong-version/wrong-source gate case). New device/UI/live/Room numeric collector tests **NOT_RUN**, because no production/UI change and runtime remains unimplemented/unarmed. Earlier API23/36/results retain their original source attribution.

No Meta request, boot/install/clone action, OAuth, capability write or timestamp change. Existing live ledger remains17/23 with6different-target slots frozen. New6GET proposal is approved0/used0 and runtime.ready=false. Real observed-rate still lacks a follower in the same envelope; legacy E/ER null decisions remain valid.

Next: Đạt/owner/consumer decide the concrete0.2.0 shape/semantics; Nghị then completes opt-in collector/fake/Room/readback/build pins before seeking/running separately approved6GET. No reconnect request to Minh is needed for this proposed follower route. PR127 remains Draft; no review request/approval/merge/Issue48 Done is inferred.
