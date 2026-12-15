# SP056 evidence refresh — 15/12/2026

Scope: working matrix/index/datasets, no product source or production schema changes. rc=null, locked=false, accepted=0. No owner approval or common release candidate is invented.

## Source and result boundaries

Eight source artifacts were read at immutable commit refs; exact-byte SHA256 and Git blob SHA1 matched during capture. A source-file hash identifies code/document content, not a test result. Results and CI are separate statements in [capture.json](capture.json), committed first at `53abeca03d0bcdff24593b179790add615ef9f06`. Later index entries pin that snapshot and check its local UTF8-LF hash. Original29 entries remain unchanged. No media was downloaded or relabelled.

| PR | Source head | Result as reported in captured packet | CI at capture |
|---|---|---|---|
| [#156](https://github.com/nigPeter2503/Social_Pilot/pull/156) | `e5aec79fcc00f8d8c2d1644fd01fd35fd6032ce2` | M2 combined owner packet;20 briefs/28 branches | 2/4 |
| [#159](https://github.com/nigPeter2503/Social_Pilot/pull/159) | `b92c47c10c88a2a960648b48df91f593f3d2d6e1` | M2 branch report:9 normal device cases | 2/4 |
| [#154](https://github.com/nigPeter2503/Social_Pilot/pull/154) | `d74a9bfddfe2958481a1126598a5f69c9663c655` | Hai cấu hình 2/2, gate 10/10, full 807, lint 0/74 | 4/4 |
| [#149](https://github.com/nigPeter2503/Social_Pilot/pull/149) | `bdabb0863b0b2e674f3b67a2439f07fce69cb0c9` | 45 riêng, 801 full, lint 0/71 | 3/4 |
| [#150](https://github.com/nigPeter2503/Social_Pilot/pull/150) | `c40b22e8c6fb321bf9ae2794a7e16c6357cb3897` | 26 riêng, 833 full, lint 42/74. QA với locale 833, lint 0/74 | 2/4 |
| [#152](https://github.com/nigPeter2503/Social_Pilot/pull/152) | `1f19ee68a24f7cc144722ff9f8af3e621c8c4c49` | 47 riêng, 803 full, lint 0/71 | 3/4 |

M2 e5aec79f is a documentary revision. Its20-brief trace belongs to a combined local candidate based on main1580f453/#155, with #140/#141 copies and unpublished changes; the exact combined code commit was not supplied. Do not label that result as a test of e5aec79f or any individual branch. The b92c47c1 branch-specific9 cases are a separate report. Fixture traces, images and cases are not additive and do not establish paid provider quality, production migration or live Meta behavior.

The trace was parsed during aggregation:20 sample IDs(10VI/10EN),28 branches,26 COMPLETE and2 intentional IG IMAGE failures. Fixture timings are not latency. The older dataset rows remain historical; the additional run is separate and does not establish byte-identical input datasets. SP043 gold/canned predictions remain unchanged and are not a model evaluation.

For the four fixes, local branch/full/integration outcomes remain separate. #150 standalone lint has42 inbox translation errors while its separately composed locale integration passes. #149/#152 merge CI and both #150 Android jobs remain blocked by locale#154. Ready flags and CI in the capture are historical observations, not current-state monitors.

## Checks and remaining inputs

Run `node docs/verify-sp-056.cjs` and `git diff --check`. The validator checks matrix/dataset totals, local references, immutable URL metadata and the captured snapshot hash/manifest consistency. It does not refetch every historical remote artifact or certify a common-RC acceptance. No Android/backend/device test is rerun for this docs-only aggregation.

Keep19 PARTIAL,5 BLOCKED,20 UNDETERMINED and0 accepted until owners provide acceptance evidence on a shared RC. Minh supplies RC/SP052 and source/right decisions; Đạt and Thiện reconcile owner packets, report/packaging and consumer requirements. A final video must be recorded/replayed and opened with the receiver. APK/signer, execution source/date, owners and video must agree. Storyboard remains NOT_RECORDED, unknown contribution hours stay unknown and two Optional requirements stay separate.

## Current supplement

[Next content execution](next-content.md) records the later SP048/SP050 heads and full checks. The locale wait and CI above are historical; main already contains PR154. Matrix remains unlocked, no RC and zero accepted.

[QA SP052 current supplement](qa-sp052.md): đã có bộ QA main5937fa6 và E01–E10; không thay đổi lịch sử ở trên hoặc khóa RC.

[Available design handoffs E043–E046](available-handoffs.md) giữ documentary evidence riêng với runtime/QA/RC.
