# Kiến trúc SocialPilot

> **[Bàn giao TV4 ngày 01/01/2027](handoffs/tv4-2027-01-01.md)** · Minh giao Nghị toàn quyền thao tác thật trên Facebook Page và Instagram Professional của đồ án. Nghị tự quyết nội dung và xác nhận từng đích. Xem biên bản để tra điều kiện UTC, AI và phần việc còn lại của Đạt, Thiện. Quyết định này thay các yêu cầu cũ về việc xin Minh duyệt từng lượt.

Android Java/XML → ViewModel/LiveData → nghiệp vụ Java → Repository → Room/API.
ExecutorService dùng chung cho tác vụ nền trong process. WorkManager dành cho công việc bền vững có thể trì hoãn.
AI gọi trực tiếp từ thiết bị đến provider. Backend Spring Boot phục vụ OAuth có client secret.

Ứng viên SP-024 bổ sung endpoint đọc giờ backend cho vòng đời reply; endpoint mặc định tắt,
không tự chứng minh clock tin cậy hoặc cho phép gửi. Hợp đồng và điều kiện phát hành tại
[backend UTC](backend-utc-contract.md).

Hiện đã nối luồng topic → kiểm tra → lưu Room → quan sát danh sách. Room chưa chứa key/token.
Tại main 40c4f808, AppContainer đã nối dịch vụ AI, adapter đăng bài, đồng bộ comment và collector số liệu. AppDatabase dùng Room 14 với migration Goal và Report. Reply vẫn thiếu authority, draft và sender thực. Hai hàm bindGoalConsumer và bindReportConsumer chưa được gọi trong production. Clock và khóa dùng chung đang ở PR #219. Giữ riêng trạng thái có code và kết quả kiểm thử trên thiết bị.

Hợp đồng social v1 (SP-009) có DTO kênh/capability, request/result đăng, lỗi chuẩn hóa và DTO OAuth đồng bộ Android/backend. Xem [hợp đồng social](social-contract.md) cho ví dụ, ràng buộc phiên, ownership và ca kiểm chứng. Các interface chưa thay thế adapter đăng bài production hoặc queue. SP-010 đã ghi nhận callback/handoff Facebook trên điện thoại thật và một bài Page qua Graph API Explorer. State/replay, TTL và race có test hồi quy với provider giả; vòng đời token và publish từ app vẫn chưa nghiệm thu.

Kho phiên OAuth một instance dùng chung khóa cho các index, cleanup và consume; gọi Graph ngoài khóa và kiểm lại phiên trước khi phát hành handoff. `Clock` server quyết định TTL phiên 10 phút và handoff 60 giây, từ chối tại đúng hạn. Danh sách Page duyệt tối đa 25 request, kiểm ngân sách 30 giây giữa các request; dựng URL Graph cố định từ cursor, không gọi trực tiếp `paging.next`.

Android lưu `connected_v2` (toàn bộ Page/credential/metadata) và `pending_v2` (session/verifier) thành hai payload AES-GCM riêng, có version và AAD theo tên record. Mỗi payload được mã hóa trước rồi ghi một commit. Lỗi ghi hoặc giải mã làm record không khả dụng, không hiển thị metadata kết nối thiếu token. Dữ liệu OAuth v1 từng trường bị loại bỏ và yêu cầu kết nối lại vì không thể xác minh chúng chưa bị ghi dở; không đổi hay xóa Room/bản nháp.

SP-065 dùng cùng callback Facebook Login cho Instagram. Phiên backend xác định provider,
backend đổi User Access Token sang dài hạn trước khi lấy Page token cho Instagram.
Android lưu kết nối Instagram trong record AES-GCM riêng theo kênh. Spike đăng từ một phiên bản
đã duyệt, lưu container ID trước khi gọi xuất bản, rồi giữ media ID và permalink. Khi kết quả
chưa rõ, phép đối soát chỉ đọc trạng thái hoặc đọc lại permalink. Hàng đợi production vẫn thuộc
SP-025/SP-026. Xem [cách kiểm chứng SP-065](sp-065-instagram-oauth-verification.md).

## Quy tắc cần giữ khi triển khai tiếp

- Bài được duyệt theo phiên bản; chỉnh sửa làm mất hiệu lực duyệt.
- PublishQueue cần transaction, khóa duy nhất và đối soát; chưa rõ kết quả thì dừng để kiểm tra.
- Giữ trước ngân sách nguyên tử cho hai nhánh; hủy Future phải đi kèm hủy HTTP Call.
- API key/token được mã hóa bằng Keystore, không lưu plaintext trong Room/log/backup.
- OAuth cần state, ràng buộc phiên, PKCE khi hỗ trợ và mã bàn giao một lần có TTL.
- URL/comment là dữ liệu đầu vào; không được ghi đè quy tắc duyệt và ngân sách.
- Qua Facebook Login, tách đích Page và Instagram Professional liên kết theo ID và quyền. Với Instagram, phân biệt container ID lúc chuẩn bị ảnh với media ID và permalink sau xuất bản.
- Quyền Facebook/Instagram phải kiểm chứng thật ở tuần 1; mock không thay bằng chứng nghiệm thu.

## Phân công dữ liệu và schema chung

TV4 — Tô Lãng Nghị sở hữu API, snapshot, repository, công thức, lưu mục tiêu/tính tiến độ và F7.N2 (nghiệp vụ cùng giao diện báo cáo AI). TV3 — Đỗ Phước Thiện sở hữu XML/ViewModel F7.B1 (số liệu từng bài), F7.B2 (đường tăng trưởng), F7.B3 (dashboard), F7.N1 (phân tích theo nhóm), F7.N3 (mục tiêu); không tính lại chỉ số trong UI. Snapshot thật bắt đầu từ tuần 2–3 khi có quyền API, tuần 4 dùng lịch sử đã tích lũy; thiếu quyền phải ghi blocker, giữ khoảng trống dữ liệu.

[Hợp đồng dữ liệu Room SP-012](room-schema-contract.md) ghi quy ước ID, quan hệ, ownership, khóa duy nhất, xóa theo kênh và kế hoạch migration từ v1. Các quyết định retention và reconnect còn mở được ghi cùng người phụ trách trong hợp đồng.
Nguyễn Đức Đạt (TV2) điều phối schema Room, phiên bản database và chuỗi migration theo [CONTRIBUTING mục 6](../CONTRIBUTING.md#6-phối-hợp-phần-dùng-chung). Chủ module đề xuất entity/DAO, migration và kiểm thử phần mình; Đạt chốt thứ tự tích hợp phần chung. Quy ước chi tiết cần được nhóm chốt trong tuần 1; phân công này chưa đồng nghĩa thiết kế schema đã hoàn tất.

## Bản đề xuất dữ liệu F6/F7 để review

[Hợp đồng analytics SP-020](analytics-data-contract.md) mô tả comment,
pagination/dedup, snapshot, công thức, mục tiêu và đầu ra dashboard. Bản này dùng
hợp đồng Social v1 đã merge. Thiện đã xác nhận phạm vi UI của draft-2. Mapping
capability/error và đề xuất lưu trữ còn chờ Minh và Đạt xác nhận.
[Fixture có nhãn MO_PHONG](contracts/analytics-examples.json) và
[hồ sơ kiểm tra](sp-020-verification.md) phục vụ review, không phải bằng chứng API thật.
Chưa thêm Java DTO/repository, thay SocialConnector hoặc đổi Room version/migration.
