# SP-034 — Mapping event và phạm vi xóa nhật ký

> [2026-12-15 offline implementation and test update](evidence/sp-030-034-offline-2026-12-15.md) · The registry remains blocked and the shared database stays on v7.

Phần chuẩn bị của [SP-034](https://github.com/nigPeter2503/Social_Pilot/issues/36). Nguồn là [hợp đồng AI](ai-provider-contract.md), [pipeline](agent-pipeline-text-stages.md), [ledger](ai-budget-ledger-contract.md) và [ownership Room](room-schema-contract.md). Fixture dùng hai kênh với `AiEvent` và `UsageRecord`, chưa đăng ký log repository hoặc migration.

## Mapping

| Nguồn | Trường và quy tắc |
|---|---|
| `AiRequest` / `STARTED` | Chụp `sessionId`, `channelId`, `connectionRevision`, `stepId`, `requestId`, provider/model đã chọn và thời điểm từ đồng hồ app. Kênh và revision cùng có hoặc cùng null. Giữ một record theo requestId cho mỗi attempt. |
| `TEXT_DELTA` | Chỉ dùng luồng sự kiện để hiện nội dung đang chạy. Nhật ký kỹ thuật không lưu delta. Nội dung người dùng xem lại đi theo vùng dữ liệu của brief/snapshot và cùng phạm vi xóa. |
| `COMPLETED`, `FAILED`, `CANCELLED` | Lưu trạng thái, mã lỗi enum và thời điểm kết thúc. Terminal lặp không ghi đè. Chỉ ghép ledger khi requestId, session, kênh, bước, provider và model khớp. Revision đến từ request/event. |
| Usage và chi phí | Giữ `REPORTED`, `PARTIAL` hoặc `MISSING`. Giá trị 0 do provider báo khác trường null. `SETTLED` có estimate và đơn vị tiền, hiển thị nhãn ước tính. `UNCERTAIN` còn theo dõi, `RELEASED` chưa dispatch. Thiếu ledger giữ trạng thái thiếu và chi phí null. |
| Bước cục bộ | Template hoặc đóng gói có bản ghi theo phiên/kênh/bước/attempt của pipeline. Không gán requestId hoặc số phí provider giả khi chưa có lượt gọi. Mapping sáu bước sẽ được nối sau #112. |

Metadata dùng danh sách trường cho phép. Không chuyển object request/response vào nhật ký kỹ thuật hay hồ sơ xuất. Key, token, credential reference, URL ký, header, thông báo lỗi thô, prompt ghép từ hệ thống và đầu ra suy luận nội bộ không nằm trong danh sách. Nội dung hợp lệ của brief và draft để người dùng xem lại cần được tách khỏi nhật ký kỹ thuật và kiểm riêng trên UI/export.

## Xóa và chặn ghi lại

- Xóa phiên lấy đúng `sessionId`, bao gồm mọi nhánh của phiên đó. Từ chối terminal muộn kể cả khi retry dùng requestId mới. Khi triển khai Room, ghi dấu xóa và dọn dòng trong cùng transaction.
- Ngắt kênh nhận `channelId` và revision đã ngắt từ SP-024. Dọn nhật ký có cùng ID và revision nhỏ hơn hoặc bằng mốc đã ngắt. Giữ revision kết nối mới, kênh kia và scope dùng chung. Mốc ngắt chỉ tăng. Callback phải qua cùng gate trước ghi.
- Sổ chi phí có vòng đời riêng. Xóa log không release reservation, sửa tổng hoặc làm mất đối soát. Dùng hook quên liên kết kênh theo [hợp đồng ledger](ai-budget-ledger-contract.md).

## Kiểm chứng phần tách được

`AgentLogScopeFixtureTest` kiểm ba ca offline trong bộ nhớ. Hai kênh có kết quả thành công và lỗi/hủy, phân biệt số 0, usage thiếu và phí ước tính. Không sao chép prompt hay delta giả chứa chuỗi nhạy cảm. Terminal lặp, số liệu từ attempt khác, xóa phiên, xóa theo revision và callback đến muộn đều có assertion. Có thể chạy `gradlew.bat --offline :app:testDebugUnitTest --tests '*AgentLogScopeFixtureTest'` trong `android/`.

Từ v10, `AppDatabase` giữ nhật ký theo phiên. Đọc lại sau restart, transaction Room và chặn ghi sau khi xóa đã kiểm trên AVD API 37, xem [hồ sơ ngày 25/12/2026](evidence/sp-033-034-room-v10-2026-12-25.md). App chưa có chức năng xuất nhật ký ra file. Màn nhật ký và bản sao thô dữ liệu app đã được quét, không chứa key, xem [hồ sơ ngày 26/12/2026](evidence/sp-033-034-retry-privacy-2026-12-26.md).
