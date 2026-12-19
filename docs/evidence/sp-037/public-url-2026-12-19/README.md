# SP037 và kết nối Android–backend

Tôi kiểm Android QA trên emulator API 36 từ main 1ee8e2c ngày 19/12/2026. Runner báo OK (2 tests).

## URL công khai

Tôi mở [IANA Reserved Domains](https://www.iana.org/domains/reserved#example-domains) bằng Android ACTION_SEND, dùng nút đọc chi tiết và kiểm topic nhận tiêu đề của trang thật. Room lưu nguyên URL, gồm fragment. Tôi viết caption theo phần Example domains của IANA, lưu thành bản v1, mở lại editor và kiểm Room vẫn giữ caption cùng nguồn gốc. Bản nháp ở trạng thái Needs approval.

[Ảnh nguồn và trạng thái đã đọc](SP037-public-source.png) · [Ảnh bản nháp mở lại trong editor](SP037-saved-editor-draft.png)

Ca này dùng kênh QA và caption viết thủ công từ nguồn thật. Phần tự sinh caption bằng provider còn chờ kiểm riêng. Tôi dừng ở bản nháp.

## Android gọi backend

Spring Boot chạy trên HTTPS loopback với cấu hình OAuth giả lập. Android emulator kết nối qua adb reverse. Bộ thử tin đúng chứng chỉ TLS cục bộ rồi dùng OkHttp gọi GET /api/health và Retrofit với OAuthApi của app gọi POST /api/oauth/facebook/start. Health trả HTTP 200 và đúng service. OAuth start trả response thành công, deserialize và validate được session, expiry và URL Facebook. Ca dừng ở phản hồi start, trước khi mở trang đồng ý hoặc đổi token.

Lần khởi động bằng cấu hình mặc định báo thiếu app ID, secret, callback HTTPS và Page ID. Endpoint HTTPS dùng chung và OAuth with Meta thực tế vẫn cần cấu hình triển khai của nhóm.

[Log Android API 36](Android-API36.txt)
