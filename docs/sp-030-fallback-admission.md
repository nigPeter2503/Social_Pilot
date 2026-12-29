# SP-030 — Điều kiện chuyển provider dự phòng

> [2026-12-15 offline implementation and test update](evidence/sp-030-034-offline-2026-12-15.md) · The registry remains blocked and the shared database stays on v7.

Phần chuẩn bị của [SP-030](https://github.com/nigPeter2503/Social_Pilot/issues/32), đối chiếu [AI Gateway](ai-provider-contract.md), [ledger](ai-budget-ledger-contract.md) và [checkpoint](agent-checkpoint-mapping.md). Wiring production chờ cùng vòng đời attempt/cancel của SP-033. Quyết định trong tài liệu áp dụng cho fixture hiện tại.

| Trạng thái lượt chính hoặc điều kiện lượt phụ | Quyết định |
|---|---|
| `PROVIDER_UNAVAILABLE` hoặc `CONNECTION_FAILED`, terminal xác nhận chưa dispatch, không partial và ledger đã `RELEASED`. Gồm lỗi DNS, TCP, TLS và hết giờ khi còn đang kết nối | Xét tối đa một provider khác cho đúng session/kênh/revision/bước. |
| Có thể đã dispatch, đã nhận text, kết quả/usage chưa rõ hoặc ghi ledger thất bại | Dừng tự chuyển. Giữ text nhận được, giữ khoản `UNCERTAIN` hoặc khoản còn đang giữ theo ledger. |
| Người dùng hủy, kết nối đã đổi, budget stop hoặc session/step đã hết hiệu lực | Dừng. Khi tích hợp cần kiểm lại guard dưới cùng vòng đời trước khi tạo attempt. |
| Provider phụ thiếu key, model/capability/giá chưa xác minh, output cap không đủ hoặc reserve bị từ chối | Gateway trả lý do và không dispatch. |
| Provider phụ trả lỗi, hết quota hoặc báo hủy | Dừng ở terminal của lượt phụ. Quyết toán lượt này qua ledger theo trạng thái dispatch/usage. |

Lượt phụ cần model riêng theo attempt, không ghi đè cấu hình người dùng. Giữ khoá logical task để loại callback cũ, cấp requestId mới và thông qua reserve/claim của gateway. Vòng đời tích hợp giữ đúng một kết quả cuối theo logical task. Lỗi mơ hồ sau dispatch không tự gửi lại. Kết quả fixture chỉ chứng minh các chuyển tiếp đã thử và gác cửa của gateway.

## Kiểm chứng fixture

`AiGatewayTest` dùng hai provider giả có nhãn, gateway thật và `RecordingBudget`. Bốn ca `fallbackFixture*` kiểm sequence reserve/release/reserve/settle, ID riêng và một kết quả khi callback terminal lặp, dừng khi hủy hoặc có chi phí chưa rõ, từ chối khi thiếu key/capability/trần, và chốt lỗi quota ở provider phụ. `BudgetLedgerTest` kiểm transaction và giới hạn thật trên store bộ nhớ.

Chạy trong `android/` bằng `gradlew.bat --offline :app:testDebugUnitTest --tests '*AiGatewayTest' --tests '*BudgetLedgerTest'`. Chưa chạy hai provider thật, đo hai lượt tính phí hoặc kiểm đường nối runtime. Cần quyền thử, cặp model đã xác minh và giới hạn lượt/quota/chi phí trước khi gọi API thật.
