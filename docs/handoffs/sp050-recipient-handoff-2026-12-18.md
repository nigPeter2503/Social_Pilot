<!-- owner-policy-received-20261218 -->
> **Đã nhận quyết định chủ kênh:** [Approval](./sp050-owner-data-consent-2026-12-18/approval.json) · [Policy/version/hash](./sp050-owner-data-consent-2026-12-18/policy.json) · [Binding ready](./sp050-owner-data-consent-2026-12-18/binding-ready.json). Owner report/AI consent and deletion policy received; actual source/coverage/provider grant/release remain pending. Không hỏi lại phần owner đã duyệt.
<!-- /owner-policy-received-20261218 -->

<!-- current-unblock-20261218 -->
> Packet hiện tại: [SP050 — phiếu đầu vào](./sp050-unblock-inputs-2026-12-18.md). Mainv8/export đã có tại `1ee8e2c1069f48751aed99be3ca8c063121c17c9`; còn chờ candidate slot/authority đúng scope.
<!-- /current-unblock-20261218 -->

# SP050 → Minh / Thiện / Đạt — hai kỳ, wording và persistence

Source code hiện tại: `0eba2a4137ef044d24ecb8bcf8601d84f91d1dd5`. Các link receipt/source cũ trong JSON giữ đúng phạm vi lịch sử. Tài liệu bàn giao mới; không đổi code/schema/registry.

## Minh — manifest cụ thể, chưa đủ hai tuần

P1: [2026-11-30,2026-12-07), P2: [2026-12-07,2026-12-14), Asia/Ho_Chi_Minh, bounds epoch/UTC giữ nguyên ở JSON gốc. P1 thiếu dataset thật; P2 có follower points/counters/replay lịch sử nhưng thiếu metadata/coverage/rights, chưa phải full-week source. Không tái tạo số hoặc đổi point thành DELTA tuần. Manifest mới giữ từng artifact/hash/source và danh sách field cần trả lời theo kỳ: metric/version/unit/kind, typed scope, leaf/snapshot/collection, event/collection/window/cohort, quyền report/AI/retention/delete. Verified aggregate nội bộ đã được nêu trong kế hoạch, AI reuse vẫn chờ quyền cụ thể. Nếu chọn kỳ khác phải version hóa manifest.

## Thiện — bảng code→template đang hiện thực

JSON mới trích **5 code VI–EN từ report_strings.xml đang dùng**, khác bảng proposal cũ: %1$s là rowId đã validate; claim render metric/value/refs riêng. Nhờ trả đúng code và câu thay thế cần sửa tại #152, không xin ACK nguyên tắc. Nghị giữ màn báo cáo; Thiện xác nhận wording.

## Đạt — candidate persistence

Giữ PK(reportId,revision), uniqueness(scope,logicalRequestId), ordinal/FK source/claim/refs và completion CAS. sourceHash=frozen WeeklySource.key khác manifestHash=typed source-set; trace giữ logical/gateway request riêng. JSON dẫn receipt API23/36 candidate, không production migration. Mainv8/export đã sẵn sàng; còn chờ phân bổ/release candidate theo SCHEMA-RELEASE.

Flow chọn/tạo/hủy/history/source detail đã có ở PR152; default WeeklyReportAccess vẫn unavailable trước producer authority/release. Synthetic đủ/thưa/conflict/stale đã giao, dùng ngay cho QA; chưa có tuần thật hay quyền AI thì không chạy live. Trả lời theo field/kỳ/code tại #152.

[Manifest máy đọc được](sp050-recipient-handoff-2026-12-18.json). Bằng chứng runtime dẫn trong manifest thuộc lượt 17/12, không phải kiểm thử mới ngày 18/12.
