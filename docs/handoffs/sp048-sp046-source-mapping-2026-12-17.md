# SP048 — mapping nguồn SP046 sang goal

Ngày 17/12/2026. Consumer branch PR150 trước thay đổi: `f13257fe8a711014e0af31898cc39bbc96ffdace`. Producer SP046 đối chiếu: PR127 `00ac446b07c47f0d39376b646c0610600a8c3a2e`. Đây là mapper thuần, chưa đăng ký vào AppContainer/Room/UI và chưa chọn migration. Không xác nhận nguồn thật hay quyền collection từ dữ liệu fixture.

## Nguồn và đích

Mapper: `android/app/src/main/java/com/socialpilot/app/data/repository/goal/Sp046GoalSourceMapper.java`. Đầu vào là các record Snapshot/MetricSample đã có trên cả hai branch. Không cần ghép PR127 hoặc sao chép lớp production của PR đó vào PR150. Kết quả giữ cả raw snapshot/sample bên cạnh `GoalReadEnvelope.Source` để không mất observedAtBasis, provider/requested window, API version và missingReason.

| Field đích | Nguồn authoritative / điều kiện |
|---|---|
| scope.channel.platform/accountType/externalAccountId/channelId/connectionRevision | Snapshot.Scope; đối chiếu full tuple với currentScope do producer cung cấp. Snapshot account phải khớp platform. Account/channel/revision khác trả SCOPE_MISMATCH. Runtime sau này phải đọc current scope và source cùng transaction; đối số mapper không thay thế final lifecycle gate. |
| scopeKey | Opaque currentScope.scopeKey từ producer, phải bằng GoalDefinition.scope; không tự dựng từ displayName hoặc tách delimiter. |
| definitionId/unit | MetricSample.definition; payload phải bằng Registry.definition bất biến đã được producer duyệt, ID/unit phải khớp goal. |
| definitionVersion | Registry.definitionVersion bắt buộc và khớp goal. Raw MetricDefinition chưa có field version riêng; không parse suffix `v99` hay mặc định `1`. Runtime registry binding còn WAIT. |
| sample.id | SHA256 của tuple UTF-8 có length prefix: version mapping, namespace, opaque scope + full typed scope, snapshot, collection, subject, definition/version/unit/API, observedAt/basis. Ổn định khi map lại nguồn, độc lập goalId/revision; không dùng snapshotId đơn lẻ hoặc UUID UI. Giữ raw tuple trong Mapped. Không chứa token. |
| namespace/snapshotId/collectionId/sourceRef | Snapshot.source/snapshotId/Key.collectionId và MetricSample.sourceRef; sample phải thuộc snapshot đúng namespace và có đúng một leaf definition+provider-period tương ứng. Thiếu metadata không dựng provenance giả. |
| value | Long → BigDecimal.valueOf, giữ 0 và Long.MAX_VALUE exact; null vẫn null, giữ missingReason trong raw. Âm bị từ chối. |
| at/collectedAt | MetricSample.observedAt/collectedAt nguyên bản; không dùng đồng hồ UI. collectedAt phải nằm trong collection và không trước observedAt. Chỉ nhận basis PROVIDER/COLLECTION. |
| actualStart/actualEnd của follower LEVEL | Bằng observedAt (điểm quan sát), không giả thành interval DELTA. Raw provider-period không phù hợp với đường follower LEVEL này. |
| fullCoverage/stale/reset | Quality từ producer, cả ba là Boolean bắt buộc; thiếu trả MISSING_METADATA, false/true được giữ nguyên. Không mặc định FULL/fresh/no-reset từ snapshot tồn tại. Raw snapshot hiện không chứa đầy đủ quyết định này. |
| baselineIds | Caller chọn ID leaf do mapper trả về, theo baseline hợp lệ tại/trước goal.start; mapper không tự chọn hoặc đặt giá trị baseline từ UI. GoalCalculator tiếp tục kiểm giá trị baseline, freshness, coverage, reset. |
| actual/progress/completion | GoalCalculator rồi GoalReadEnvelope hiện hữu; giữ decimal exact, reason và UNKNOWN, không qua double, không clamp âm hoặc >100. |
| goalId/revision/target/start/end/zone/cohort/createdAt | Từ GoalDefinition đã được editor xác thực; không lấy từ metric hoặc tự tạo trong mapper. Chọn kỳ, deadline và target là dữ liệu goal. |

## Hai loại goal

**FOLLOWER_LEVEL:** triển khai đường raw FOLLOWER_COUNT/GAUGE/COUNT/CHANNEL, subject phải là channel hiện hành, cohort rỗng. Hai nguồn baseline và actual có thể được map độc lập rồi đưa vào calculator/envelope. Missing/stale/partial/reset giữ đúng trạng thái thay vì trở thành REACHED.

**ENGAGEMENT_INCREASE:** trả `DELTA_EVIDENCE_REQUIRED`. Snapshot raw cumulative/lifetime hoặc tổng observed 0.2 không chứng minh phần đóng góp [actualStart,actualEnd) của cohort cố định. Không lấy chênh lệch hai lần đọc rồi tự coi là DELTA. Cần producer giao definition/version/unit, cohort local/native ownership, source refs từng thành phần, interval đóng góp, coverage/freshness/reset và bằng chứng không overlap/gap trước khi mở mapper DELTA.

## Đầu vào còn thiếu để binding runtime

- Producer SP046/phần Nghị: current typed scope + opaque scopeKey; registry version đã chốt và quality có nguồn kiểm chứng. Các field raw đã có được map trực tiếp, không yêu cầu tạo lại.
- Đạt: persistence/CAS/FK/cleanup, schema slot và transaction đọc current scope + nguồn; chưa thêm bảng hoặc migration ở đây.
- Thiện: consumer envelope/precision đã ACK; không cần xin lại ACK. Room/UI/restart chỉ kiểm khi adapter runtime được nối.
- Minh: quyền/ownership và provenance nguồn thật theo phạm vi đã chốt; mapper thuần không cấp collection/live.

## Kiểm chứng

`Sp046GoalSourceMapperTest` dùng **synthetic producer fixtures**, kiểm end-to-end Snapshot → GoalSample → calculator → envelope; replay identity, exact count, zero/null, quality, account/revision mismatch, registry version, leaf membership/duplicate, invalid time và từ chối DELTA thiếu bằng chứng. Kết quả chạy được ghi ở receipt riêng; không coi nội dung test là kết quả chạy. Không có HTTP, Room hay AVD trong nhóm test này.

Receipt và log: [results.json](../evidence/sp-048/source-mapping-2026-12-17/results.json), [checks.txt](../evidence/sp-048/source-mapping-2026-12-17/checks.txt). SHA256 trong receipt ghim đúng mapper/test đã chạy; CI từ xa được theo dõi riêng.
