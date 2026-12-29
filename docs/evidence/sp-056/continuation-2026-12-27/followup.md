# Working delta — 28/12/2026

Later28/12: [E210 Inbox followup](inbox-followup.md) resolves the navigation
harness gate mentioned in the historical Task4 row below. Use packet.followups
for latest review/CI; keep the row as a record of its original source.

Main4e3f6642, Room11. [Packet](packet.json) and [index](../evidence-index.json)
pin each documentary receipt and its separate execution SHA. E203–E209 supplement
E200–E202; historical65 entries and all46 matrix rows stay unchanged. No hours source:
**chưa có số liệu**. No SP/Project/RC closure, rc=null/locked=false/video NOT_RECORDED.

| Task/SP | Contribution and exact execution source | Review/evidence and limits |
|---|---|---|
|3a SP-043/044|Production Room12/fresh/migration/schema,3dd5ea13|[#187](https://github.com/nigPeter2503/Social_Pilot/pull/187),[E203](room12-receipt.json).17 device pass0skip; separate51pass2skip0fail (53 selected, not53passed). Corrected documentary head876c4bab; CI52145658092 success there. Still unmerged.|
|3b SP-043/044|Journal IDs before private deletion; immutable first/null disconnect time; day30 FK-safe purge, no quota refund,6c484310|[E204](cleanup-receipt.json),branch feat/sp-043-reply-cleanup-nghi atd3550146.24device pass0skip. PR held until186/187 to avoid duplicate precursor diffs.|
|3c SP-043/044|Shared factory/lock, durable high-water rejection, mandatory DAO history gate,b146b604|[E205](composition-receipt.json),branch feat/sp-043-reply-composition-nghi atd703e716.14device pass0skip;1136JVM/114suites. Earlier13 overlap. Default unavailable, no live binding.|
|4 SP-041/042|First admitted persisted-post query bootstrap,155ea2ab|[#190 Draft](https://github.com/nigPeter2503/Social_Pilot/pull/190),[E206](inbox-receipt.json). Final core/UI12pass;worker5pass1phaseSkip; offline queue/force-stop/resume pass. Navigation Espresso InputManager API37 unresolved. E1004+4 reused historically only.|
|5 SP-046|Admission/binding manualRefresh and explicit daily subscription,33ec0622|[#191](https://github.com/nigPeter2503/Social_Pilot/pull/191),[E207](metrics-receipt.json). Initial36pass1skip; exact QA replay1pass0providerReads; extra cleanup7pass. Wrong-class initial failure retained. Default0.1/observed0.2off.|
|6 SP-048/049|Guarded Request–Calculation subscription, conditional factory and unregistered12→13,73080d65|[#192](https://github.com/nigPeter2503/Social_Pilot/pull/192),[E208](goal-receipt.json).8devicepass; process seed/recover one additional identity. Candidate SQLite, not Room13 production. Target baseline+1/7days retained, real values null.|
|7 SP-050|Typed conditional access factory, unregistered13→14, full/sparse/history UI regression,4ce26d67|[#193](https://github.com/nigPeter2503/Social_Pilot/pull/193),[E209](report-receipt.json).11devicepass0skip plus one seed/recover identity; labelled synthetic30COUNT screenshot. Initial sparse helper failure retained; validator unchanged. Candidate not Room14.|

All Task4–7 final min-check runs:1131 JVM/113suites,0fail/error/skip,
lint0errors/120warnings,app/testAPK assembled. Task3a/b same JVM count;3c1136.
These suites overlap; never sum them. Final artifact hashes are in receipts. Nested
log hashes are raw capture bytes (possibly CRLF); Git-captured receipt hashes use
UTF8-LF. Execution-era logs retain their original source; receipt.executionSource
labels final code only. Earlier testAPK hashes not captured remain unknown.
CI on exact final heads is recorded in packet.json; NOT_RUN_NO_PR is explicit for
3b/3c. A local pass does not substitute CI or device/real-source acceptance.

Remaining fields/owners/triggers: Minh/Đạt UTC URL+deploySHA+independent clock and
jump/restore policy; Nghị integrates reply APK only after authority/continuity/history
inputs, then Minh exact-APK preflight and Thiện QA. Minh supplies exact Inbox target
and current grant; Nghị fixes harness, Thiện verifies target receipts. SP-046 provider
owner supplies current authority/reuse rights/exact leaf-snapshot-collection-attempt
linkage and real cleanup/retry receipt. SP-048 needs valid baseline at/before start
and independently collected in-period current; Thiện keeps form/observe UI. SP-050
needs P1 dataset/P2 coverage, rights/source linkage and actual task AI runtime permit
and cap checks; approved0.75USD/100attempts is unchanged. No GET21/12 substitutes.

Source main delta #175/#179/#184 does not grant live access or inference. #189 is
another author's open UI branch; reconcile consumer integration after review.
Minh/Thiện common Android/backend/endpoints/JAR/APK hashes/signer/SP052 cases/machine2/
signoff/video remain missing; QA72c31abe stays run1. Use existing #174/storyboard
after common RC, not a replacement documentary acceptance.
