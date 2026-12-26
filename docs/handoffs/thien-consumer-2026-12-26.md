# Thiện — điểm nối consumer và gói QA tiếp theo

Ngày 26/12/2026 · SP-049/SP-058 · refs #51, #60. Tôi đối chiếu source trước khi bàn giao; phần candidate bên dưới chưa phải binding trên APK production. Không xin lại QA72c31abe, preset, mapping hoặc các ACK đã có.

## Source dùng để đối chiếu

| Phần | SHA |
|---|---|
| Main, consumer dashboard đang có | `5937170f0559de1a9cea0ec925ec21c55da8b301` |
| SP043 manual composer/receipt | `8d98092539612b288b07f6fa369a1e247b88651e` — #149 |
| SP043/044 shared binding | `ea4843fb15698f99974e7231bb6b5b6887e63ea9` — #167 |
| SP048/049 candidate save/read | `34c7b9731c11e43cf66ec321a07f4951d2e1b52b` — #150 |
| SP050 candidate report | `30b535f10523ea11a28eb18fdcf95eece272cfa1` — #152 |
| SP056 validator | `afc521bc53fc62350ca614282a4fb9a4e6c6360b` — #153 |

### Review đã thực hiện

| PR / đúng SHA trên | Kiểm tra trong lượt này | Kết quả |
|---|---|---|
| #149 | Build app/APK test, 1007 JVM test, lint; đọc delta L1 và composer/receipt | Đạt; approve lại |
| #167 | Build app/APK test, 1036 JVM test, lint; QA package riêng, 38 ca API36 | Đạt, 0 bỏ qua; approve lại |
| #150 | 36 test goal/consumer; đối chiếu code Goal không đổi sau ghép main | Đạt; approve lại |
| #152 | 40 test report/service; đối chiếu code report không đổi sau ghép main | Đạt; approve lại |
| #153 | verify-sp-056.cjs và test-sp056-validator-portability.cjs | Đạt: LF/CRLF, sửa thật bị từ chối, E091 trùng bị từ chối, lịch sử báo chưa chạy; approve lại |

Các tổng test thuộc từng nhánh, không cộng thành một bản nghiệm thu. [Log 38 ca API36](../evidence/sp-058/next-qa-2026-12-26/reply-candidate-api36.txt) thuộc #167 `ea4843fb`, package `com.socialpilot.app.qa.tv4sp043`: L1 manual 4, ChannelRepository 2, shared binding 15, Inbox send receipt 3, Inbox scope/composer 1, reply store 9, quota store 4. Loopback/fixture, không Meta/AI thật. SUCCESS/UNKNOWN giữ chặn resend; revoke không bị HTTP giữ khóa, callback muộn không tái tạo payload/receipt. Không coi đây là QA common RC hoặc thiết bị thứ hai cho SP058.

## SP049 save / read-observe / deliver / cancel

Các path Java tính từ `android/app/src/main/java/com/socialpilot/app/`.

| Điểm nối | Symbol/path, source #150 | Trách nhiệm consumer |
|---|---|---|
| Save | `domain/goal/GoalRevisionEditor.java`: `Input`, `saveRevision`, `WritePort.saveRevision`; `data/local/goal/SqlGoalStore.java`: `saveRevision` | Giữ input người dùng; baseline/target count nguyên exact; truyền expectedPreviousRevision và scope/revision hiện hành. Hiển thị SAVED/INVALID/CONFLICT/STALE_SCOPE, không tự retry/ghi đè conflict. |
| Read | `data/local/goal/SqlGoalStore.java`: `current`; `data/repository/goal/PersistedGoalReader.java`: `Producer`, `Sources`, `select`, `prepare`, `calculate` | IO đọc goal và nguồn có metadata/provenance. Calculation phải đi cùng đúng đối tượng Request đã dùng để tính. Không gọi calculator riêng rồi bỏ nguồn. |
| Deliver | `PersistedGoalReader.deliver(request, calculation)` | Chỉ render sau deliver trả true; reader kiểm generation, goal revision, authority và cache/refs. Dữ liệu unavailable giữ reason, không đổi thành 0/đạt. Restore là AS-OF, không coi cache cũ là tiến độ hiện tại trước khi tính lại. |
| Cancel | `PersistedGoalReader.cancel`; `domain/goal/GoalObservation.cancel` cho guard thuần | Đổi goal/kênh/revision, rời màn hoặc clear phải hủy subscription và tăng generation. Callback cũ không được đưa lên UI. |
| Observe trên UI hiện tại | Main: `ui/AnalyticsDashboardViewModel.java`: `select`, `publish`, `stop`; `ui/AnalyticsDashboardActivity.java`: `onStop` | Hiện nối `app.analytics.repository().observeCachedDashboard` và `Cancelable.cancel`, có generation + scopeEpoch, marshal main. Đây là đọc DashboardData/cache, không phải observeProgress của Goal runtime. |

**Chưa có:** form tạo/sửa Goal nối production, scheduler/subscription `observeProgress`, AppContainer binding cho SqlGoalStore/PersistedGoalReader hoặc migration Goal đã release. Các class candidate là điểm nối sẽ dùng, chưa tuyên bố màn hiện tại gọi chúng. Giữ thứ tự reply v12 → Goal; không tự cấp schema v13 trước khi v12 vào main. Nghị nối producer/runtime sau release và nguồn thật; tôi nối form/observe UI, chạy lại lifecycle/reopen trên bản đó.

### Envelope Goal

`domain/goal/GoalReadEnvelope.java` tại #150: contract `sp048-count-goal/0.1.0`. Dùng `Metadata` có goal/revision, definitionId/definitionVersion/unit và full typed Scope; `Source` giữ sample, namespace, snapshotId, collectionId, sourceRef, collectedAt. Render `progressExact` với decimal string/DECIMAL128, reason/completion; legacy `goal.progress` để null. Không clamp số âm hoặc >100%.

Mapping đã có, dùng lại đúng artifact tại SHA #150:

- [Mapping Snapshot → Goal](https://github.com/nigPeter2503/Social_Pilot/blob/34c7b9731c11e43cf66ec321a07f4951d2e1b52b/docs/handoffs/sp048-sp046-source-mapping-2026-12-17.md).
- Mapper `data/repository/goal/Sp046GoalSourceMapper.java`; sample identity là tuple có length prefix, không tự đặt source ID. Definition/version phải từ registry producer, không parse hậu tố hoặc tự mặc định 1.
- FOLLOWER_LEVEL nhận FOLLOWER_COUNT/GAUGE/LATEST/COUNT đúng channel; ENGAGEMENT_INCREASE vẫn `DELTA_EVIDENCE_REQUIRED` nếu thiếu interval/cohort/coverage. Không lấy lifetime hay observed total làm delta tuần.

## Observed / report: DTO và definition/version

| Consumer | Source/path | Version và giới hạn |
|---|---|---|
| Dashboard hiện tại | Main `ui/AnalyticsDashboardViewModel.java`, `domain/contract/analytics/DashboardData.java`, `data/repository/analytics/DefaultAnalyticsProvider.java` | Default 0.1.0 theo [manifest đã bàn giao](https://github.com/nigPeter2503/Social_Pilot/blob/34c7b9731c11e43cf66ec321a07f4951d2e1b52b/docs/handoffs/sp046-recipient-handoff-2026-12-18.json). Registry cấp definition ID bất biến theo account/API; không dùng proposal 0.2 để thay default. |
| Observed opt-in candidate | #150 `data/repository/analytics/ObservedReadback.java`, `data/local/analytics/SqlObservedStore.java` | `Snapshot.contractVersion=0.2.0`, Spec/Key giữ definition + version + unit. `productionEnabled=false`, `providerAtomicSnapshot=false`, observedAtBasis=COLLECTION; latest và lastGood riêng từng metric. Adapter chưa đăng ký production. |
| Observed draft nghĩa tính | #150 `docs/contracts/sp046-observed-consumer-0.2.0-draft.json` | DefinitionVersion 1: `proposal-fb-observed-engagement-total-top-level-window30s-v1-v27.0` (COUNT); `proposal-fb-observed-engagement-per-current-page-follower-window30s-v1-v27.0` (PERCENT). Window tối đa 30s; follower 0 → null/ZERO_DENOMINATOR, thiếu → null/MISSING_COMPONENT; >100 không clamp. Đây là definition ứng viên có nhãn, chưa cấp quyền collection/aggregation. |
| Report candidate | #152 `domain/report/WeeklyReportEnvelope.java`, `WeeklyLeafIdentity.java`, `WeeklySource.java` | Contract `sp050-weekly-report/0.1.0`; full typed scope, leaf giữ definitionId/definitionVersion/unit/kind, namespace, snapshot/collection/sourceRef. Metric version do producer cấp, không tự đặt một version chung cho mọi metric. Freeze nguồn, giữ logical request và gateway request riêng. |
| Report binding | #152 `data/report/WeeklyReportAccess.java`, `ui/report/WeeklyReportViewModel.java` | `load/matches/admit/complete/cancel/history` qua access; mặc định unavailable khi chưa có runtime. Không tạo nguồn thật từ fixture hoặc lấy GET 21/12 thay dữ liệu hai kỳ. |

Mapping report đã chốt được dẫn tại [inventory nguồn](https://github.com/nigPeter2503/Social_Pilot/blob/30b535f10523ea11a28eb18fdcf95eece272cfa1/docs/handoffs/sp050-source-mapping-inventory-2026-12-15.md) và [recipient manifest](https://github.com/nigPeter2503/Social_Pilot/blob/30b535f10523ea11a28eb18fdcf95eece272cfa1/docs/handoffs/sp050-recipient-handoff-2026-12-18.json). Không xin làm lại mapping. Nguồn authoritative, definitionVersion thực và coverage còn thiếu vẫn ghi thiếu.

## SP058 — packet vòng kế tiếp

[Mẫu receipt](../evidence/sp-058/next-qa-2026-12-26/packet-template.json) ghi sẵn expected và các trường APK/package/version/hash/signer, máy 1/máy 2, ngày/người/actual/evidence. Các kết quả mới đều BLOCKED/chưa chạy; không lấy test candidate làm signoff common RC. Khi Minh giao common Android/backend SHA, endpoint và JAR/hash, tôi dùng [quy trình dựng gói hiện có](../sp-058-package-preflight.md), kiểm đúng file đã cài và bổ sung actual từng ca. Nếu Android/backend khác SHA, phải pin riêng; script hiện có dựng cả hai từ một checkout nên không dùng mù cho hai SHA khác nhau.

Reply production theo thứ tự Nghị nối/build → Minh preflight exact APK → tôi QA. Auto-reply vẫn OFF, SUCCESS/UNKNOWN không mở resend. Gói cuối còn cần máy thứ hai, ma trận/video và báo cáo cùng common RC; RC/video chưa khóa.
