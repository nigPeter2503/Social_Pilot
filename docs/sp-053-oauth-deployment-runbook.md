# SP-053 · Runbook triển khai và kiểm chứng OAuth qua HTTPS

Minh chọn Cloudflare Quick Tunnel cho lượt kiểm thử ngày 29/11. Backend Spring Boot và `cloudflared` chạy trên cùng một máy Windows. Bản bàn giao cần chốt hostname, revision và hai hiện vật JAR/APK. [Issue #55](https://github.com/nigPeter2503/Social_Pilot/issues/55) · [Kết quả ngày 29/11](evidence/sp-053-quick-tunnel-verification-2026-11-29.md)

## Bắt đầu một lượt Quick Tunnel với hai kênh

1. Tại `backend/` của revision ứng viên, dùng JDK 21 chạy `.\gradlew.bat test bootJar`. Lưu JAR và checksum từ `Get-FileHash .\build\libs\socialpilot-backend-0.1.0.jar -Algorithm SHA256`. Chuẩn bị một JAR đã kiểm chứng để quay lui. [Cấu hình mẫu](../backend/.env.example)
2. Trên máy chạy backend, mở Quick Tunnel bằng `cloudflared tunnel --url http://127.0.0.1:8080` và ghi hostname HTTPS được cấp. Giữ connector chạy qua các lần restart JAR. URL `*.trycloudflare.com` được cấp lại khi khởi động Quick Tunnel mới. [Cloudflare Quick Tunnels](https://developers.cloudflare.com/tunnel/get-started/quick-tunnels/)
3. Đăng ký chính xác `https://<hostname>/api/oauth/facebook/callback` trong Valid OAuth Redirect URIs của Meta app đang dùng. Đặt cùng URI vào `FACEBOOK_REDIRECT_URI`. Cả Facebook Page và Instagram Professional dùng đường dẫn callback này. Nạp `FACEBOOK_APP_ID`, `FACEBOOK_APP_SECRET`, `FACEBOOK_TARGET_PAGE_ID`, `FACEBOOK_GRAPH_API_VERSION` và, nếu Page cần quyền Business Portfolio, `FACEBOOK_BUSINESS_MANAGED_PAGE` ở môi trường tiến trình. Đặt `SERVER_ADDRESS=127.0.0.1` và `PORT=8080`. [Cấu hình OAuth của SP-022](https://github.com/nigPeter2503/Social_Pilot/pull/96)
4. Chạy `java -jar .\build\libs\socialpilot-backend-0.1.0.jar`. Kiểm `http://127.0.0.1:8080/api/health`, sau đó từ mạng hoặc thiết bị khác mở `https://<hostname>/api/health`. Cả hai cần trả HTTP 200, `UP`, `CONFIGURED` và `socialpilot-oauth`. Health chỉ cho biết tiến trình phản hồi và cấu hình có định dạng hợp lệ. Ghi riêng kết quả OAuth thật.
5. Tại `android/`, build APK ứng viên với đúng URL bằng `.\gradlew.bat '-PsocialpilotOauthApiBaseUrl=https://<hostname>/' :app:assembleDebug`. Để cài song song cho phép thử Meta, dùng [công thức APK QA](#apk-qa-sp-053). Giao Thiện hostname, SHA nguồn, SHA-256 JAR và APK, cùng kết quả health. Nếu phải tạo Quick Tunnel mới, đăng ký URI mới, khởi động lại backend với URI mới và build lại APK trước khi thử. [Hướng dẫn môi trường](development.md)

Đặt App Secret trong môi trường của tiến trình bằng kho bí mật hoặc phiên nhập cục bộ phù hợp. Trong log và ảnh bàn giao, giữ thời gian, mã lỗi và thông tin nhận diện bản build. Che toàn bộ query callback và mọi giá trị token, state, verifier, mã handoff hay App Secret.

<a id="apk-qa-sp-053"></a>

## Dựng APK QA cài song song để thử Meta

Dùng một checkout riêng tại SHA cần thử. Lượt Samsung ngày 29/11 dùng `d3172f13239114ef1bdbd19ce94224fbbb860788` với init script thêm hậu tố `.sp053qa` cho build debug và tài nguyên đặt tên **SocialPilot SP-053 QA**. Lấy thư mục công thức từ nhánh tài liệu này. Nếu đang dựng lại từ SHA lịch sử, dùng đường dẫn tuyệt đối tới thư mục công thức trong checkout tài liệu. [Init script](evidence/sp-053-qa/sp053-physical.init.gradle) · [Tài nguyên nhãn QA](evidence/sp-053-qa/sp053-qa-res/values/strings.xml)

Tại `android/` của checkout cần thử, thay đường dẫn và hostname bên dưới bằng giá trị của lượt thử. Script tìm `sp053-qa-res` cạnh thư mục `android/`. Đưa Android SDK Command-Line Tools vào PATH để dùng `apkanalyzer`.

```powershell
$qaRecipe = 'C:\path\to\docs\evidence\sp-053-qa'
$qaBaseUrl = 'https://<hostname>/'
$qaInit = Join-Path $qaRecipe 'sp053-physical.init.gradle'
Copy-Item -LiteralPath (Join-Path $qaRecipe 'sp053-qa-res') -Destination '..' -Recurse

.\gradlew.bat -I $qaInit "-PsocialpilotOauthApiBaseUrl=$qaBaseUrl" :app:assembleDebug
if ($LASTEXITCODE -ne 0) { throw 'Build APK QA thất bại.' }

$qaApk = '.\app\build\outputs\apk\debug\app-debug.apk'
$qaAppId = apkanalyzer manifest application-id $qaApk
if ($LASTEXITCODE -ne 0 -or $qaAppId -ne 'com.socialpilot.app.sp053qa') {
    throw 'Dừng cài đặt: application ID của APK không khớp bản QA.'
}
Get-FileHash -LiteralPath $qaApk -Algorithm SHA256
```

Ghi SHA nguồn, application ID và SHA-256 của chính APK vừa kiểm trước khi chạy `adb install $qaApk`. Khi đối chiếu APK đã lưu của lượt Meta ngày 29/11, dùng digest ở [hồ sơ APK QA](evidence/sp-053-quick-tunnel-verification-2026-11-29.md#apk-qa-meta-20261129). Mỗi lần dựng với hostname hoặc chữ ký khác cần ghi checksum riêng.

Hai bản có thể cùng đăng ký `socialpilot://oauth/callback`. Nếu Android hỏi app nhận callback, chọn **SocialPilot SP-053 QA**. Nếu callback tự mở bản khác, xóa lựa chọn mở mặc định của bản đó rồi bắt đầu một phiên OAuth mới. Xác nhận trình duyệt trả về app QA và kiểm tra trạng thái kết nối của từng kênh trong app này.

## Kiểm restart, khả năng phục hồi và số đo

1. Cài APK ứng viên. Qua trình duyệt hệ thống, kết nối mỗi kênh thật và đối chiếu đúng Page/Instagram sau khi mở lại app. Có thể dùng lại hồ sơ phù hợp với hostname và bản build đã chọn. [OAuth hai kênh của SP-022](evidence/sp-022-fixture-verification.md#oauth-meta-thật-qua-https-ngày-25112026) · [OAuth Instagram của SP-065](sp-065-instagram-oauth-verification.md)
2. Để một phiên đăng nhập đang chờ ở trình duyệt. Restart **riêng JVM**, giữ connector cùng hostname. Khi health HTTPS trở lại HTTP 200, hoàn tất phiên cũ trong TTL phiên. Kỳ vọng `INVALID_STATE`. Bắt đầu phiên mới và kiểm kết nối thành công trên app. Ca Facebook thật đã có hồ sơ và hai ảnh từ SP-010. [Bằng chứng restart Facebook](evidence/sp-010-backend-restart-callback-2026-11-12.md)
3. Ghi phiên bản JDK, thời điểm phát lệnh, thời điểm Spring báo sẵn sàng, thời gian tới HTTP 200 đầu tiên qua HTTPS và PID. Đo working set và private memory của PID bằng `Get-Process -Id <java-pid>`, chia `WorkingSet64` và `PrivateMemorySize64` cho `1MB` để ghi MiB. Ghi nguồn đo và thời điểm lấy mẫu. Lượt Quick Tunnel ngày 29/11 dùng một tiến trình Windows và không đo wake. Nếu dùng host có sleep, đo từ request đánh thức rồi thử callback mới.
4. Diễn tập rollback trên môi trường thử. Giữ hostname và tunnel, dừng đúng JVM, kiểm SHA-256 JAR đã chọn rồi khởi động bằng cấu hình đã ghi. Kiểm health HTTPS, phiên OAuth mới và provider được hỗ trợ. Khôi phục JAR ứng viên và kiểm lại. Khi thử bằng Meta giả, ghi riêng kết quả điều hướng và để trạng thái đăng nhập thật ở **Chưa chạy**.

Khi health loopback đạt nhưng HTTPS lỗi, kiểm trạng thái connector, hostname đang được cấp và cổng origin. Nếu health HTTPS đạt nhưng callback thất bại, đối chiếu callback URI trong Meta và backend với base URL trong APK, sau đó xem mã lỗi và quyền của tài khoản thử. `INVALID_STATE` sau restart là kết quả dự kiến của phiên cũ.

## Hostname cố định cho bản bàn giao

Khi có tên miền trên Cloudflare, tạo một tunnel có tên và thêm **Published application** với subdomain của nhóm trỏ về `http://127.0.0.1:8080`. Chạy connector trên host và xác nhận tunnel Healthy. Đăng ký callback ở Meta, cấu hình backend và build APK như trên với hostname cố định. Ghi người có quyền restart, cơ chế tự khởi động, chính sách sleep và chi phí đã thống nhất. Hostname này do route DNS giữ ổn định qua các lần restart connector. [Thiết lập Cloudflare Tunnel](https://developers.cloudflare.com/tunnel/get-started/) · [Cách định tuyến hostname](https://developers.cloudflare.com/tunnel/concepts/routing/)

## Hồ sơ thử ngày 19/11

**Revision đã thử:** `230c2a6` · **Ngày:** 19/11/2026 (Asia/Bangkok) · **Người thử trên điện thoại:** Ngô Gia Minh. Môi trường thử gồm JDK 21.0.7, một tiến trình Spring Boot trên Windows, Cloudflare Quick Tunnel và Samsung SM-G990E. Phạm vi kiểm chứng thực tế là OAuth Facebook Page. [Issue #55](https://github.com/nigPeter2503/Social_Pilot/issues/55)

### Kết quả ngày 19/11

| Hạng mục | Kết quả | Bằng chứng |
|---|---|---|
| Build backend | `test bootJar` thành công trong 27 giây. 39 test đạt, 0 lỗi, 0 bỏ qua | Log Gradle và báo cáo XML của worktree SP-053 |
| Cài app Android | `assembleDebug` thành công. ADB báo `Success` khi cài APK lên Samsung SM-G990E | Kết quả build và cài qua ADB trong phiên kiểm thử |
| HTTPS health | `UP`, `CONFIGURED`, `socialpilot-oauth` | Minh gửi phản hồi từ URL HTTPS |
| OAuth Facebook mới trước restart | Kết nối thành công | Minh xác nhận trong phiên kiểm thử |
| Callback của phiên cũ sau restart | Trình duyệt hiển thị `{"code":"INVALID_STATE"}` | [Ảnh Minh cung cấp](evidence/sp-053-restart-invalid-state-2026-11-19.jpg). Trình tự restart dựa trên xác nhận của Minh |
| Phiên mới sau restart | Mở lại SocialPilot và kết nối thành công | Minh xác nhận ứng dụng báo thành công. Chưa có ảnh riêng của lần kết nối này |
| Health sau restart | `UP`, `CONFIGURED` tại `127.0.0.1:8080` | Đo ngày 19/11 lúc 14:14:29, PID 27140 |
| Thời gian khởi động | 3,108 giây theo log Spring của lần khởi động 13:49. JVM đã chạy 3,624 giây khi ghi dòng này | Log do Minh cung cấp, PID 28956. Chưa đo thời gian đến lần health đầu tiên qua HTTPS |
| Bộ nhớ sau restart | Working set **186,2 MiB**. Private memory **237,2 MiB** | Đo bằng PowerShell lúc 14:14:29, JVM PID 27140 khởi động lúc 14:11:39 |
| Wake sau khi host ngủ | Chưa kiểm thử | Lượt này dùng laptop và Quick Tunnel. Ca wake phụ thuộc môi trường triển khai |

Bằng chứng SP-010 dùng để đối chiếu ca restart trước đó. [Hồ sơ SP-010](https://github.com/nigPeter2503/Social_Pilot/blob/230c2a6/docs/evidence/sp-010-backend-restart-callback-2026-11-12.md)

### Tái lập môi trường ngày 19/11

1. Checkout revision cần triển khai. Mở PowerShell tại thư mục `backend` của worktree. Dùng JDK 21, chạy `.\gradlew.bat test bootJar` và xác nhận có `build\libs\socialpilot-backend-0.1.0.jar`. Ghi commit và kết quả test.
2. Với lượt thử trên laptop, giữ backend chỉ lắng nghe tại loopback. Trong cửa sổ riêng chạy `cloudflared tunnel --url http://127.0.0.1:8080` và giữ tunnel mở trong toàn bộ ca kiểm thử. Với host đã có HTTPS, dùng hostname của host và cấu hình secret tại host. Xác nhận môi trường và trần chi trước khi đăng ký dịch vụ có phí. [Quick Tunnel](https://developers.cloudflare.com/tunnel/get-started/quick-tunnels/)
3. Tại app Facebook đã dùng cho SP-010, thêm `https://<hostname>/api/oauth/facebook/callback` vào **Valid OAuth Redirect URIs**. Đặt cùng giá trị cho `FACEBOOK_REDIRECT_URI` trong môi trường backend. Đặt `FACEBOOK_APP_ID`, `FACEBOOK_TARGET_PAGE_ID` và `FACEBOOK_GRAPH_API_VERSION` theo app, Page thử và revision. Nạp `FACEBOOK_APP_SECRET` từ nơi quản lý secret. Kiểm tra cấu hình trong `backend/.env.example` của revision đã checkout. Spring đọc biến của tiến trình.
4. Tại `backend`, chạy JAR và chờ `Started OAuthApplication`.

   ```powershell
   & "$env:JAVA_HOME\bin\java.exe" -jar '.\build\libs\socialpilot-backend-0.1.0.jar' --server.address=127.0.0.1 --server.port=8080
   ```

5. Trong cửa sổ khác, kiểm `https://<hostname>/api/health`. Kỳ vọng `status=UP` và `oauth=CONFIGURED`. Ghi giờ khởi động, giờ nhận health đầu tiên và revision. Để đọc RAM, dùng PID Java từ dòng khởi động của JAR hoặc PID đang lắng nghe cổng 8080. Ghi WorkingSet64 và PrivateMemorySize64 theo MiB và thời điểm lấy mẫu.
6. Ở thư mục `android`, đặt `ANDROID_HOME` thành đường dẫn SDK cài Platform 36 nếu worktree chưa có `local.properties`. Kết nối thiết bị qua USB, cấp quyền USB debugging, build và cài với đúng hostname.

   ```powershell
   .\gradlew.bat '-PsocialpilotOauthApiBaseUrl=https://<hostname>/' :app:installDebug
   ```

7. Mở SocialPilot, chọn **Kết nối Facebook Page**, dùng tài khoản thử đã được cấp quyền và xác nhận đúng Page đích. Ghi kết quả sau khi trình duyệt trả về app. Nếu có `stage=page_list code=ACCESS_DENIED`, so `FACEBOOK_TARGET_PAGE_ID` với Page được chọn và kiểm quyền tạo nội dung của tài khoản trên Page.

### Trình tự kiểm restart và wake ngày 19/11

1. Bắt đầu một phiên OAuth từ app và dừng tại màn hình Facebook trước khi xác nhận. Giữ nguyên tunnel và hostname.
2. Dừng **backend** và chạy lại đúng JAR với cùng biến môi trường. Kiểm `/api/health` trả `UP` rồi hoàn tất màn hình Facebook đang mở. Ghi kết quả `INVALID_STATE`.
3. Mở lại app và bắt đầu một phiên mới. Hoàn tất xác nhận. Ghi toast hoặc trạng thái kết nối mới và Page đích. Tạo phiên mới nếu phiên trước đã mất.
4. Khi có host với cơ chế sleep, để dịch vụ đi vào trạng thái ngủ và ghi thời gian nhàn rỗi. Gọi health qua HTTPS để đánh thức dịch vụ, đo thời gian tới `UP`, sau đó kiểm callback OAuth với phiên mới. Lưu log, revision và điều kiện sleep của chính host.

Backend hiện giữ phiên OAuth tạm thời trong bộ nhớ một instance. Khi restart, phiên đang chờ hết hiệu lực. Client secret nằm phía backend và Android lưu credential nhận được trong kho mã hóa. Nếu triển khai nhiều instance, phải chốt cách chia sẻ phiên và TTL trước khi đưa lên host.

### Ghi nhận rollback và bàn giao ngày 19/11

- Chọn JAR của revision đã kiểm chứng, giữ cấu hình môi trường phù hợp với revision đó và dùng lại hostname đã đăng ký. Khởi động JAR và gọi health qua HTTPS. Tạo phiên OAuth mới từ app rồi xác nhận callback thành công. Quy trình rollback ở trên chưa chạy trong lượt 19/11.
- Giao Thiện URL HTTPS của môi trường dùng chung và Gradle property cần đặt. Trong PR đính kèm bảng lệnh, revision và ảnh đã lược bỏ dữ liệu nhạy cảm. Reviewer dự kiến là Đạt và Thiện. Lượt 19/11 dùng URL Quick Tunnel tạm. Host ổn định, sleep/wake và rollback theo dõi theo bản bàn giao hiện hành ở trên.
