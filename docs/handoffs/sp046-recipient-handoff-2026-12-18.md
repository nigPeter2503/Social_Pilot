<!-- current-unblock-20261218 -->
> Packet hiện tại: [SP046 — phiếu đầu vào](./sp046-unblock-inputs-2026-12-18.md). Mainv8/export đã có tại `1ee8e2c1069f48751aed99be3ca8c063121c17c9`; còn chờ candidate slot/authority đúng scope.
<!-- /current-unblock-20261218 -->

# SP046 → Thiện / Minh / Đạt — manifest query và release

Source code hiện tại: `1865e71913220e36aa01d2e35b732a37a2f09404`. Các link receipt/source cũ trong JSON giữ đúng phạm vi lịch sử. Tài liệu bàn giao mới; không đổi code/schema/registry.

## Thiện / SP047, SP049, SP038 — READY theo phạm vi

13 query samples hiện hữu được index từng case trong JSON: contract/scope/input/expected/DTO/source và binding status. Dùng observeCachedDashboard cho cache; chỉ gọi refresh khi có thao tác và gate được cấp. Callback ở worker, UI tự marshal main và cancel/epoch khi đổi scope. Giữ 0 khác null, >100% không clamp; raw refs/timestamp/coverage không được bỏ. O05 giữ latest u2 và last-good rate u1 riêng từng metric. Không nối preview0.2 vào default registry0.1.

## Minh / SP026, SP024 — WAIT release

Main hiện 3829250c3d3a2b753ad76f63c6b0456fb9c61c50 chỉ có export7; SHA main v8=null. Sau #127 mới nhận export8 và cleanup projection, rồi queue8→9. Không dùng SHA nhánh làm SHA main đã phát hành.

## Đạt / SP012 — PARTIAL

DDL/FK6-field/index-order, sample FK3-field, admission order/replay, completion CAS, rollback ordinal2, recovery và giữ raw refs đã có packet/receipt. Candidate SQLite đã chạy API23/36 ngày17/12. Chỉ còn release base/export/slot và production binding; không hỏi lại M2. Source point/replay không tạo thành hai tuần thật.

**Nơi trả lời:** thread bàn giao #127: Minh cung cấp authority nguồn/reuse/delete; Đạt cung cấp released SHA/export/slot; Nghị nối producer sau đó. Thiện có thể dùng fixture/DTO ngay, không cần ACK lại semantics.

[Manifest máy đọc được](sp046-recipient-handoff-2026-12-18.json). Bằng chứng runtime dẫn trong manifest thuộc lượt 17/12, không phải kiểm thử mới ngày 18/12.
