# SP050 → Minh / Thiện / Đạt — hai kỳ, wording và persistence

Source code: `36d8518de0d9777877645ea32693e5cb2c1847f5`. Tài liệu bàn giao mới; không đổi code/schema/registry.

## Minh — manifest cụ thể, chưa đủ hai tuần

P1: [2026-11-30,2026-12-07), P2: [2026-12-07,2026-12-14), Asia/Ho_Chi_Minh, bounds epoch/UTC giữ nguyên ở JSON gốc. P1 thiếu dataset thật; P2 có follower points/counters/replay lịch sử nhưng thiếu metadata/coverage/rights, chưa phải full-week source. Không tái tạo số hoặc đổi point thành DELTA tuần. Manifest mới giữ từng artifact/hash/source và danh sách field cần trả lời theo kỳ: metric/version/unit/kind, typed scope, leaf/snapshot/collection, event/collection/window/cohort, quyền report/AI/retention/delete. Verified aggregate nội bộ đã được nêu trong kế hoạch, AI reuse vẫn chờ quyền cụ thể. Nếu chọn kỳ khác phải version hóa manifest.

## Thiện — bảng code→template đang hiện thực

JSON mới trích **5 code VI–EN từ report_strings.xml đang dùng**, khác bảng proposal cũ: %1$s là rowId đã validate; claim render metric/value/refs riêng. Nhờ trả đúng code và câu thay thế cần sửa tại #152, không xin ACK nguyên tắc. Nghị giữ màn báo cáo; Thiện xác nhận wording.

## Đạt — candidate persistence

Giữ PK(reportId,revision), uniqueness(scope,logicalRequestId), ordinal/FK source/claim/refs và completion CAS. sourceHash=frozen WeeklySource.key khác manifestHash=typed source-set; trace giữ logical/gateway request riêng. JSON dẫn receipt API23/36 candidate, không production migration. Chỉ chờ release schema/base/export.

Flow chọn/tạo/hủy/history/source detail đã có ở PR152; default WeeklyReportAccess vẫn unavailable trước producer authority/release. Synthetic đủ/thưa/conflict/stale đã giao, dùng ngay cho QA; chưa có tuần thật hay quyền AI thì không chạy live. Trả lời theo field/kỳ/code tại #152.

[Manifest máy đọc được](sp050-recipient-handoff-2026-12-18.json). Bằng chứng runtime dẫn trong manifest thuộc lượt 17/12, không phải kiểm thử mới ngày 18/12.
