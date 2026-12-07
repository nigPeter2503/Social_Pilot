# Bằng chứng prototype Android v2

Ngày kiểm thử và chụp ảnh là 02/12/2026. Mã Android được ghi tại commit `1c60083d3ad1e05bf0e3c9b4dfb1a089ed33f196` trên baseline `7702fe8f80e6`. Các ảnh dùng dữ liệu mẫu cục bộ.

## Sáu màn trên emulator

| Màn | Ảnh |
|---|---|
| Giới thiệu và demo hai kênh | [01-gioi-thieu.png](01-gioi-thieu.png) |
| Kết nối kênh | [02-ket-noi.png](02-ket-noi.png) |
| Trang chủ | [03-trang-chu.png](03-trang-chu.png) |
| Tạo brief | [04-tao-brief.png](04-tao-brief.png) |
| Chạy AI theo kênh | [05-chay-ai.png](05-chay-ai.png) |
| Editor Facebook v1 | [06-editor.png](06-editor.png) |

## Môi trường và kết quả

Windows 11 Home 10.0.26200, JDK 21.0.10, Gradle 8.13, Android Gradle Plugin 8.13.2. Emulator SocialPilotUiSmoke chạy Android API 37, độ phân giải 1344 × 2992 và mật độ 480 dpi ở cấu hình mặc định.

- Tại `android`, chạy `.\gradlew.bat --offline --console=plain :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`. Build đạt, 742 unit test đạt, lint có 0 lỗi và 45 cảnh báo. APK kiểm thử được build bằng `:app:assembleDebugAndroidTest`.
- Chạy AndroidJUnitRunner bằng `adb -s emulator-5564 shell am instrument -w -r -e class <danh-sách-lớp-hoặc-ca> com.socialpilot.app.test/androidx.test.runner.AndroidJUnitRunner`. Bộ hồi quy có 22 ca đạt và 2 ca bỏ qua theo điều kiện của gói SP-022. Sau chỉnh nhãn nút kết nối lại và khoảng cách nút trên màn AI, chạy lại 5 ca trọng tâm trên APK cuối và tất cả đều đạt. Hai lần chạy có ca trùng nhau.
- Ca demo kiểm tra Facebook vẫn mở được khi Instagram lỗi, thử lại Instagram, rồi mở lại riêng từng bản nháp. Bản nháp sinh từ AI được lưu chưa duyệt và mở lại vẫn dùng cùng phiên bản. Ca này dùng provider và dữ liệu mẫu qua cấu hình kiểm thử cục bộ.
- Kiểm tra trực tiếp nút “Duyệt Facebook (v1)” vẫn hiển thị ở chiều rộng 390 dp với cỡ chữ 125%.
- Test thiết bị dùng Espresso 3.7.0 qua cấu hình Gradle tạm cho môi trường API 37. Cấu hình tạm và ca demo bổ sung nằm ngoài source tree. Hai ca SP-022 cần gói `.sp022review`.
- Chưa kiểm chứng OAuth Meta thật, provider AI thật và đăng bài. Hàng đợi đăng trong prototype chưa có luồng tương ứng từ editor ở baseline.

[Chi tiết ca chạy trích từ AndroidJUnitRunner](emulator-results.txt)
