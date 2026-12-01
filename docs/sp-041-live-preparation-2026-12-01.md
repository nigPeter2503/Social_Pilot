# SP-041 — chuẩn bị nghiệm thu live trên Pixel 9

Hồ sơ chuẩn bị và lỗi ban đầu; xem [kết quả cuối Facebook/Instagram PASS](sp-041-live-verification-2026-12-01.md). Source đã kiểm được commit tại `30acd12ad50f1fdd897acaa3d6d62af783c213fa`. Các trạng thái chưa có grant/local/tunnel hoạt động bên dưới thuộc thời điểm chuẩn bị; tunnel và backend tạm đã dừng sau nghiệm thu.

Ngày 01/12/2026, Asia/Saigon. Candidate head `61742018c906ba273d1d601fd5e7d1e2430be0fb`, merge-base `9991c9d`, main đã đối chiếu `5fec758`. Giữ toàn bộ diff reconnect/Room trước đó. Thay đổi mới vẫn local, chưa commit/push/review/merge/đóng issue.

## Kết quả đã có

- Người dùng đã đăng nhập Facebook trong Chrome trên `emulator-5554`, Pixel 9 API37. Không dùng cookie Chrome làm credential của SocialPilot.
- Cài APK và androidTest bằng `install -r`, không xóa data app/Chrome. Inventory qua Application/Room production **1/1 PASS**, lúc kiểm có **0 Channel**; inventory không gọi Meta.
- Backend OAuth **53/53 tests**, 0 failure/error/skip, `test bootJar` PASS. Android **731/731 JVM**, build/androidTest PASS, lint **0 lỗi/17 warning**. Lượt build đầu harness gặp quyền truy cập field/package-private; đã chuyển đọc checkpoint qua DAO có sẵn, không mở rộng API production, rồi build lại PASS.
- Người dùng đã xác nhận rõ cho phép public Quick Tunnel tạm thời chỉ đến `127.0.0.1:8080`, dừng khi nghiệm thu xong. Auto-review ban đầu từ chối; không thử cách khác để vượt chặn. Chỉ khởi động lại đúng connector sau khi có xác nhận này.
- Tunnel hiện hành: `https://favors-came-cafe-metres.trycloudflare.com/`. Redirect: `https://favors-came-cafe-metres.trycloudflare.com/api/oauth/facebook/callback`. Người dùng đã báo nhập App Secret cục bộ và lưu redirect. Health **local và HTTPS đều UP/CONFIGURED**; health chưa chứng minh grant Meta.
- APK trỏ đúng hostname mới, build PASS và đã cài; SHA256 **`8C007A5C3A1D0F4D8377665FCE821BFF05EB19F9054BFE48EB61E926417A41CC`**. JAR SHA256 **`F6B09736F6AB30832E0FFEF924F6A1CB3C4DD1A27F7341BF5FF0DDE1F2380379`**.
- Đã mở Connect Facebook từ SocialPilot. Chrome tới màn Meta của tài khoản đang đăng nhập; đang chờ người dùng chọn Page/xác nhận quyền và callback về app. Không tự bấm màn authentication/consent.

## Blocker Meta đã quan sát

Sau bước tiếp tục trên Meta, trang OAuth báo **URL bị chặn / URI chuyển hướng chưa nằm trong danh sách được phép**. Chưa có callback/grant được xác minh. Đã tạo một phiên chẩn đoán local theo đúng OAuthStartRequest (không gửi URL chẩn đoán này sang Meta), chỉ xuất các field không secret: app ID `1650819950076669`, host `www.facebook.com` và redirect **`https://favors-came-cafe-metres.trycloudflare.com/api/oauth/facebook/callback`**. Các field này khớp config/APK hiện hành; state/session ID/token không xuất ra evidence.

Người dùng/owner cần kiểm đúng Meta app, trường **Valid OAuth Redirect URIs** của Facebook Login, HTTPS/path/không thêm slash cuối, và Client/Web OAuth Login. Không thay trường này bằng App Domains. Sau khi owner lưu, bắt đầu OAuth mới từ app vì phiên cũ có TTL. Không restart backend hoặc yêu cầu người dùng gửi lại secret. Artifact đã lọc: `D:/CNTT/mobile/.reviews/sp041-live-20261201/oauth-redirect-check.json`.

**Lượt thử lại sau khi người dùng báo đã lưu:** health HTTPS vẫn UP/CONFIGURED, không restart backend. Đã bắt đầu một phiên mới từ Connect Facebook; Meta hiện “Tiếp tục dưới tên Nghị Tô?”. Đang chờ người dùng hoàn tất consent và callback. Chưa đủ bằng chứng tuyên bố whitelist/grant đã đạt. Bộ chạy được bổ sung phase `targets` chỉ đọc ID/số bình luận từ published_posts hoặc IG media bằng grant app; compile/androidTest/lint PASS, chưa cài lại test APK trong khi OAuth đang chờ để tránh gián đoạn phiên. Count hint không thay bằng chứng hai trang comment gốc.

## Bổ sung code cho lượt live

`FACEBOOK_COMMENT_READ_ENABLED` mặc định false; bật true riêng cho môi trường nghiệm thu. Facebook xin thêm `pages_read_user_content`; Instagram với Facebook Login xin thêm `instagram_manage_comments`. Giữ scope và hành vi publish hiện hữu, không xin quyền reply mới. [Nguồn Meta cho Instagram Facebook Login](https://www.postman.com/meta/instagram/documentation/6yqw8pt/instagram-api) · [Page reference](https://developers.facebook.com/docs/graph-api/reference/page/).

Backend đã lấy scopes Facebook từ `debug_token` thực tế, loại giá trị sai định dạng/trùng và chuyển chúng cùng API version qua OAuth handoff; trước đó metadata này bị bỏ. Không coi scope được yêu cầu là scope được cấp. Regression kiểm opt-in riêng từng nền tảng và handoff Facebook chứa đúng grant metadata.

`CommentLiveInstrumentedTest` yêu cầu opt-in `sp041Live=true`, AndroidJUnitRunner chuẩn và SocialPilotApplication thật. Không nhận fixture credential, không cài Channel giả. Inventory chỉ đọc metadata không chứa secret. Collect dùng grant app đang kết nối, kiểm scope/revision, ownership GET và GET comments thật trước khi ghi READ_COMMENTS/AVAILABLE cho đúng revision. Sau đó chạy production import/repository với real network và chính socialpilot.db, ghi page IDs/resume/terminal, local root ID, checkpoint, refresh/dedup.

Offline phase force-stop riêng app, tạm tắt mạng, đọc bằng repository mặc định của AppContainer và so IDs/checkpoint giữa hai PID; khôi phục trạng thái mạng trước thử. Reports không ghi nội dung comment, token/secret, cursor hoặc query callback. Chỉ cho HTTPS GET đến graph.facebook.com; không POST/reply/tạo comment. Collect/offline mới **compile**, chưa được tính PASS live.

## Đầu vào đang chờ và bước tiếp

1. Người dùng hoàn tất OAuth Facebook rồi Instagram trong app; Minh/owner hỗ trợ nếu app chưa có permission/role cần thiết trên Meta. Backend đang giữ nguyên tiến trình để không mất phiên OAuth đang chờ.
2. Pin Channel/revision/API version/scopes mới từ inventory. Không lấy trạng thái Chrome login thay Channel production.
3. Chọn Page post và IG media được owner xác nhận, đủ ≥2 trang comment. Người dùng có thể gửi link hoặc cho phép dò sau khi app kết nối. Không tự đăng comment để tạo dữ liệu test.
4. Nghị chạy collect, refresh, force-stop/offline readback và đối chiếu từng ID/checkpoint. Hiện **0 app comment live GET**, chưa có local post/comment ID thật cho lượt nghiệm thu này; không đánh dấu SP-041 hoàn tất.

Các kết quả migration API23/36 **108 executions** vẫn thuộc [lượt kiểm chứng riêng](sp-041-continuation-2026-12-01.md), không chuyển thành live PASS. Không cần điện thoại thật để chạy lượt này trên emulator có mạng.

## Công cụ và evidence local

`D:/CNTT/mobile/.reviews/sp041-live-20261201/` giữ config không secret, inventory JSON, script nhập ẩn App Secret và script chạy live. Secret chỉ được người dùng nhập cục bộ, truyền qua môi trường tiến trình backend; không lưu vào repo/file cấu hình/chat.

Logs: `sp041-live-20261201-backend-build.log`, `sp041-live-20261201-android-final.log`, `sp041-live-20261201-https-apk.log` dưới `.reviews`. Trạng thái tiếp theo phải dựa trên callback/inventory và report collect/offline thật, không dựa vào hồ sơ chuẩn bị này.
