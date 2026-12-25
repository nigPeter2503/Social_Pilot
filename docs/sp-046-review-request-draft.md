# SP-046 — draft nhờ review code, chưa gửi

Nhờ Đạt và Thiện review production/DTO **0.1.0** của PR127 sau tích hợp main45cb2f9; source đã kiểm **248078653184137d36d13f71c47b69175ab2c46a**. Packet publication sau đó chỉ thêm docs/evidence. [Readiness và bằng chứng](sp-046-review-readiness-2026-12-12.md). Không dùng source v5 hoặc gate chờ main v7 cũ làm trạng thái hiện tại.

- **Đạt:** hai P2 thiếu/hỏng frozen plan và mixed job/cohort; migration7→8 cùng shared builder, UUID/replay/latest, atomic cleanup, retained-good và định danh input.
- **Thiện:** DTO/query/binding0.1.0, definition/source/window/zone, Number/null/freshness/PARTIAL, generation/cancel/reattach; giữ UI không tự tính công thức. Finding nhãn Page trong PR147 cần sửa riêng trước nghiệm thu consumer tích hợp.

Bốn Gradle tasks,856JVM/65suites,lint0/71,45Node và mỗiAPI23/36 **37regression+SEED/RESUME/GUARDS** đạt. Replay capture API_THAT đã lọc qua migration7→8/default binding/DTO không gọi provider; không biến replay thành collection thật.

**0.2.0 chưa phải runtime hoàn chỉnh:** [draft quyết định](handoffs/sp-046-observed-consumer-0.2.0-draft.md) còn chờ Đạt/Thiện chốt. Sau đó Nghị triển khai opt-in/Room/collector/restart trước preflight và xin phép live. Sáu GET mới approved0/used0; ledger17/23 và6slot target khác giữ khóa. Human approvals là kết quả review, không thể tự ký. Không gửi draft này hoặc đổi trạng thái GitHub trong lượt chỉ yêu cầu kiểm tra/báo cáo.
