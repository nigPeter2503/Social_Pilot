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

## Dựng lại ca QA

Checkout SHA đầy đủ trong [biên nhận QA](SP058-QA-receipt.json). Chạy từ thư mục gốc checkout nguồn. Dùng JDK và Android SDK như build Android của repo, emulator API 36 đã khởi động và có Internet để đọc IANA. Các fixture bên dưới nằm trong thư mục bằng chứng của PR, có thể dùng đường dẫn tuyệt đối từ một checkout riêng.

```powershell
$evidence = 'C:\path\to\Social_Pilot\docs\evidence\sp-037\public-url-2026-12-19'
$qaDir = Join-Path ([IO.Path]::GetTempPath()) ("sp037-" + [guid]::NewGuid())
New-Item -ItemType Directory -Path $qaDir | Out-Null
$keystore = Join-Path $qaDir 'qa.p12'
$cert = Join-Path $qaDir 'sp037-backend-qa.pem'
$qaPassword = [guid]::NewGuid().ToString('N')
keytool -genkeypair -alias sp037-qa -keyalg RSA -keysize 2048 -validity 30 -dname 'CN=SP037 local QA' -ext 'SAN=IP:127.0.0.1' -storetype PKCS12 -keystore $keystore -storepass $qaPassword
keytool -exportcert -rfc -alias sp037-qa -keystore $keystore -storepass $qaPassword -file $cert

$tests = 'android/app/src/androidTest'
$assets = Join-Path $tests 'assets'
New-Item -ItemType Directory -Force $assets | Out-Null
Copy-Item "$evidence/Sp037PublicBackendEvidenceTest.java.txt" "$tests/java/com/socialpilot/app/ui/Sp037PublicBackendEvidenceTest.java"
Copy-Item $cert "$assets/sp037-backend-qa.pem"

Push-Location backend
.\gradlew.bat bootJar
$jar = (Get-ChildItem build/libs/*.jar | Where-Object Name -NotLike '*-plain.jar' | Select-Object -First 1).FullName
Pop-Location
```

Chạy backend ở terminal hiện tại với cấu hình QA bên dưới. Các giá trị Facebook chỉ phục vụ kiểm tra phản hồi OAuth start. Chứng chỉ công khai được đưa vào APK kiểm thử, keystore giữ tại thư mục tạm trên máy.

```powershell
java -jar $jar --server.address=127.0.0.1 --server.port=18765 --server.ssl.enabled=true "--server.ssl.key-store=file:$($keystore.Replace('\', '/'))" "--server.ssl.key-store-password=$qaPassword" --server.ssl.key-store-type=PKCS12 --server.ssl.key-alias=sp037-qa --socialpilot.facebook.app-id=1650819950076669 --socialpilot.facebook.app-secret=test-only-placeholder --socialpilot.facebook.redirect-uri=https://test-tunnel.example/api/oauth/facebook/callback --socialpilot.facebook.target-page-id=1234567890 --socialpilot.facebook.graph-api-version=v27.0
```

Mở terminal thứ hai ở checkout nguồn. Đặt lại `$evidence` và chọn serial emulator từ `adb devices`. Gradle init script ghim application ID và test application ID của harness.

```powershell
$evidence = 'C:\path\to\Social_Pilot\docs\evidence\sp-037\public-url-2026-12-19'
$serial = 'emulator-5556'
Push-Location android
.\gradlew.bat -I "$evidence/sp037-qa.init.gradle" :app:assembleDebug :app:assembleDebugAndroidTest
Pop-Location
adb -s $serial install -r android/app/build/outputs/apk/debug/app-debug.apk
adb -s $serial install -r android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s $serial reverse tcp:18765 tcp:18765
adb -s $serial shell am instrument -w -e class com.socialpilot.app.ui.Sp037PublicBackendEvidenceTest com.socialpilot.app.sp047qa.test/androidx.test.runner.AndroidJUnitRunner
adb -s $serial reverse --remove tcp:18765
```

Kết quả mong đợi là `OK (2 tests)`. Hai ảnh được lưu ở thư mục external files của package `com.socialpilot.app.sp047qa`. Đóng tiến trình backend QA sau khi chạy xong.
Trên AVD API23, sau cold boot, tôi cài bản QA 15/12 rồi cài đè APK main 1ee8e2c với cùng package và versionCode. File đánh dấu dữ liệu ứng dụng còn nguyên và MainActivity báo Status ok. Bộ RSS, URL và đổi scope dashboard đạt 11/11. Đây là kiểm thay APK cùng versionCode trên package QA. Cài sạch và migration theo bản RC vẫn cần lượt riêng.

[Log cài đè](SP058-API23-retry.txt) · [Log smoke API23](SP058-API23-smoke.txt)
