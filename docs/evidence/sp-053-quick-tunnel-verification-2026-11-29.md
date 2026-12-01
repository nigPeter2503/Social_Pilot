# SP-053 · Quick Tunnel và restart OAuth ngày 29/11/2026

Minh chọn Quick Tunnel để thử HTTPS trước khi có tên miền cố định. Lượt dưới đây dùng JDK 21 trên Windows, một JVM, `cloudflared 2026.11.1` và thông số Meta giả. Client kiểm thử dùng URL HTTPS công khai, đi qua Cloudflare tới backend trên loopback. Connector giữ cùng hostname qua bốn lần chạy JAR. Kết thúc phép thử, JVM và tunnel của lượt kỹ thuật đã dừng. [Runbook SP-053](../sp-053-oauth-deployment-runbook.md) · [Issue #55](https://github.com/nigPeter2503/Social_Pilot/issues/55)

## Revision và kiểm tra build

| Phạm vi | SHA nguồn và SHA-256 hiện vật | Kết quả |
|---|---|---|
| Backend ứng viên | `d3172f13239114ef1bdbd19ce94224fbbb860788` · `03932bc7e1312f9a7363194f9607701854a10bc229c35168056ec30157f3815b` | Tại `backend/`, `.\gradlew.bat test bootJar --offline --no-daemon` thành công. 51/51 test đạt. |
| Backend quay lui | `6c22deee565920d9ad977f26c2a79d38a23f8023` · `049aee882b86f0fab53c7262599e6c7534a21264b7be9d978582bd88231563c1` | Cùng lệnh, 51/51 test đạt. Hai revision có cùng cây mã nguồn và cấu hình backend. Bài thử dùng hai JAR build riêng để kiểm quy trình thay JAR. |
| Android smoke build | `d3172f13239114ef1bdbd19ce94224fbbb860788` · `e6c19d0b63a610cfcc72703546d59e214d80ffcfef94968b190928657827b796` | Tại `android/`, `.\gradlew.bat '-PsocialpilotOauthApiBaseUrl=https://oauth.example.test/' :app:assembleDebug :app:testDebugUnitTest :app:lintDebug --offline --no-daemon` thành công. 282/282 test đạt, lint 0 lỗi, 6 cảnh báo. APK này dùng hostname giả. |

Lượt Gradle backend đầu tiên từ bản sao archive thiếu `docs/contracts`, khiến 8 test đọc fixture thất bại. Bổ sung fixture từ đúng revision và chạy lại cả hai bản backend cho kết quả trên. [Fixture OAuth](../contracts/oauth-examples.json)

## Kết quả qua một hostname Quick Tunnel

Thời gian đo từ lúc chạy tiến trình tới HTTP 200 quan sát được, gồm thời gian polling. Số RAM lấy từ PID Java sau khi health HTTPS đạt.

| Lần khởi chạy | Spring báo sẵn sàng | Health loopback | Health qua HTTPS | Working set | Private memory |
|---|---:|---:|---:|---:|---:|
| JAR ứng viên lần đầu | 4,539 s | 6,033 s | 7,681 s | 214,9 MiB | 259,6 MiB |
| JAR ứng viên sau restart | 4,960 s | 6,393 s | 6,539 s | 217,8 MiB | 263,7 MiB |
| JAR quay lui | 4,647 s | 6,249 s | 6,418 s | 211,0 MiB | 256,7 MiB |
| Khôi phục JAR ứng viên | 3,951 s | 5,195 s | 5,443 s | 175,0 MiB | 220,5 MiB |

- Cả bốn lần đều trả **HTTP 200 `UP / CONFIGURED / socialpilot-oauth`**. Các route start cho Facebook và Instagram trả HTTP 200 và cùng URI callback HTTPS đã cấu hình.
- Tạo phiên cho từng kênh trước restart, rồi gửi callback mô phỏng sau restart trên cùng hostname. Cả hai phiên cũ trả **HTTP 400 `INVALID_STATE`**, không có `Location` và có `Cache-Control: no-store`.
- Trên JAR sau restart, JAR quay lui và JAR ứng viên khôi phục, phiên mới của mỗi kênh tiếp nhận callback mô phỏng từ chối quyền và trả **HTTP 303 `ACCESS_DENIED`** vào deep link Android, với `no-store`. Ca này dừng trước khi gọi Meta.
- Số đo và kết quả trên thuộc host thử. Bản bàn giao cần bộ hostname, JAR/APK và hồ sơ OAuth thật phù hợp. Sleep/wake chưa chạy. Dùng các hồ sơ OAuth thật đã có để đối chiếu phạm vi và quyết định ca nào cần chạy bổ sung. [Restart Facebook SP-010](sp-010-backend-restart-callback-2026-11-12.md) · [OAuth hai kênh SP-022](sp-022-fixture-verification.md) · [OAuth Instagram SP-065](../sp-065-instagram-oauth-verification.md)

<a id="apk-qa-meta-20261129"></a>

## Kết quả OAuth Meta thật trên Samsung

Mở Quick Tunnel riêng và build APK debug với URL của lượt thử, init script QA và tài nguyên nhãn app. Dùng [công thức trong runbook](../sp-053-oauth-deployment-runbook.md#apk-qa-sp-053) để dựng một APK cho lượt kiểm mới.

| Hiện vật lịch sử | SHA nguồn | Application ID | SHA-256 của tệp APK |
|---|---|---|---|
| APK QA dùng thử Meta trên Samsung với Quick Tunnel riêng | `d3172f13239114ef1bdbd19ce94224fbbb860788` | `com.socialpilot.app.sp053qa` | `7198ea496d817445dcc5593662349720f27e616588674fa37f01050825496beb` |
| APK smoke với hostname giả | `d3172f13239114ef1bdbd19ce94224fbbb860788` | `com.socialpilot.app` theo cấu hình build | `e6c19d0b63a610cfcc72703546d59e214d80ffcfef94968b190928657827b796` |

ADB cài và mở QA app trên Samsung SM-G990E thành công. Package và nhãn **SocialPilot SP-053 QA** đã được đối chiếu trực tiếp trên APK QA đã lưu. Ghi SHA-256 riêng nếu dựng với hostname mới.

Sau khi Minh nạp cấu hình Meta thử cục bộ, backend trả health HTTP 200 `UP / CONFIGURED / socialpilot-oauth` qua loopback và Quick Tunnel. Spring báo khởi động trong 4,356 giây. Lúc đọc health, working set là 171,3 MiB và private memory là 217,4 MiB. Hai route start trả HTTP 200, dùng `www.facebook.com`, yêu cầu `business_management` và có callback trùng URL tunnel trong APK QA.

| Ca | Kết quả quan sát |
|---|---|
| Facebook Page qua trình duyệt hệ thống | Minh xác nhận trong luồng Meta. Sau khi Android về app QA, giao diện báo **Đã kết nối**. |
| Instagram Professional qua trình duyệt hệ thống | Minh xác nhận riêng lượt Instagram. Sau callback, app QA báo **Đã kết nối**. |
| Đóng tiến trình QA và mở lại | Dừng và mở lại riêng package QA trên Samsung SM-G990E, Android API 36. Đọc hai trạng thái từ giao diện, cả Facebook và Instagram đều là `CONNECTED`. |
| Restart JVM qua cùng hostname Quick Tunnel | Tạo phiên start cho từng provider bằng cấu hình Meta thật, giữ connector, restart JVM và kiểm health công khai. Lượt đo từ lệnh restart tới lần HTTP 200 quan sát được là 6,555 giây. Callback cũ mô phỏng cho từng provider trả HTTP 400 `INVALID_STATE`. Sau đó cả hai route start trả HTTP 200 với callback cũ của hostname đang dùng. |

Lượt restart JVM dùng callback mô phỏng để kiểm state cũ. Lượt cấp quyền thật trên Samsung được xác nhận ở hai ca riêng trong bảng. Hồ sơ này phục vụ môi trường Quick Tunnel thử. URL cố định, wake và cấu hình bàn giao vẫn cần xác nhận khi chọn host bàn giao.
