<!-- current-unblock-20261218 -->
> Packet hiện tại: [SP048 — phiếu đầu vào](./sp048-unblock-inputs-2026-12-18.md). Mainv8/export đã có tại `1ee8e2c1069f48751aed99be3ca8c063121c17c9`; còn chờ candidate slot/authority đúng scope.
<!-- /current-unblock-20261218 -->

# SP048 → Thiện / SP049 — save, refresh và exact envelope

Source code hiện tại: `29735d7961d08185a495308933fc8158a08e76f6`. Các link receipt/source cũ trong JSON giữ đúng phạm vi lịch sử. Tài liệu bàn giao mới; không đổi code/schema/registry.

**AVAILABLE candidate:** 30 request/response đã có, dùng đúng envelope sp048-count-goal/0.1.0; không sửa GoalView0.1.0/default registry. 100→120: actual110=50%,95=−25%,125=125%. Completion/reason được đọc độc lập phần format. JSON ghi từng bước save→select→prepare→calculate→deliver→cancel và thread cần dùng.

SqlGoalStore nhận DB/guard/reference resolver do caller cấp; expectedPreviousRevision=0 khi tạo, bằng revision hiện tại khi sửa; conflict giữ input và yêu cầu reload, không tự overwrite. Cùng leaf có thể giữ cả vai trò baseline và actual.

PersistedGoalReader là refresh adapter được gọi sau sync commit, **chưa phải production observeProgress subscription**. Nghị cung cấp nguồn/repository/authority; Thiện sở hữu form/hiển thị SP049. Đổi goal/scope/thoát màn phải cancel; UI chỉ nhận deliver thắng generation và revision.

**WAIT:** registered production schema/base, authoritative producer metadata và DELTA proof. Thiện có thể nối fake/sample trong QA; không tự tạo source stamps hoặc gọi createCandidateSchema trên DB thật. Không xin lại ACK count/precision/envelope đã chốt. Trả lời field còn thiếu tại #150.

[Manifest máy đọc được](sp048-recipient-handoff-2026-12-18.json). Bằng chứng runtime dẫn trong manifest thuộc lượt 17/12, không phải kiểm thử mới ngày 18/12.
