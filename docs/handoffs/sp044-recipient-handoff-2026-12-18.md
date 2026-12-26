<!-- owner-faq-approval-current -->
> **ĐÃ DUYỆT NỘI DUNG:** Nghị duyệt6FAQ cho demoSocialPilot trên FB/IG hiện có đến khi sửa/thu hồi. [Approval](./sp044-owner-faq-2026-12-18/owner-approval.json) · [Exacttext/version/hash](./sp044-owner-faq-2026-12-18/approved-content.json). Không xin lại phê duyệt6câu. AutoOFF; evaluation/currentauthority/marker/schema vẫn riêng.
<!-- /owner-faq-approval-current -->

<!-- current-unblock-20261218 -->
> Packet hiện tại: [SP044 — phiếu đầu vào](./sp044-unblock-inputs-2026-12-18.md). Mainv8/export đã có tại `1ee8e2c1069f48751aed99be3ca8c063121c17c9`; còn chờ candidate slot/authority đúng scope.
<!-- /current-unblock-20261218 -->

# SP044 → Minh / Đạt — shared claim, marker và quota

Source code hiện tại: `3310439c0da304d515bbb28a33a22420060cca92`. Các link receipt/source cũ trong JSON giữ đúng phạm vi lịch sử. Tài liệu bàn giao mới; không đổi code/schema/registry.

Minh đã báo REPLY_COMMENT AVAILABLE ở scope manualqa; không đồng nghĩa auto-ready. Dùng chung action identity/SqlReplyStore của #149, cùng DB/transaction; manifest ghi symbol claim/quota/admission/settle/recovery/cleanup cho Đạt nối release. Không mở namespace hoặc quota owner theo channel/revision/config.

**Đã chốt, không hỏi lại:** [quyết định TV1 trong #160](https://github.com/nigPeter2503/Social_Pilot/blob/194ac19c82aa558d854c04ec4fdf948c9b21527f/docs/TaskBrief/completion-plan.md#L44) giữ UNKNOWN qua restart/reconnect, cần proof chưa gửi + user confirmation để gửi lại; marker tối thiểu giữ tối đa30ngày từ disconnect, hết hạn vẫn cần đối soát. Candidate hiện chưa có production expiry job/key authority; chỉ giao mapping và chỉ rõ thiếu binding. Không coi xóa marker là chưa từng gửi.

**Còn cần field cụ thể tại #151:** Minh cấp canonical owner continuity, pinned zone/clock và receipt/proof mapping thực tế; Minh/Đạt gắn marker TTL/deletion theo quyết định đã có; Đạt release schema. FAQ/calibration chưa có thẩm quyền → OFF/evaluationReviewed=false. Worker/transport/auto live chưa chạy.

[Manifest máy đọc được](sp044-recipient-handoff-2026-12-18.json). Bằng chứng runtime dẫn trong manifest thuộc lượt 17/12, không phải kiểm thử mới ngày 18/12.
