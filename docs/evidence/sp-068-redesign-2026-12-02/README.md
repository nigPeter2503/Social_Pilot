# Bằng chứng triển khai sáu màn Android · 02/12/2026

Ảnh và log kiểm thiết bị tương ứng với mã Android tại commit `8ba20fbc51d0ae8ce2f84919651c292468c81a5a`, từ baseline `3682615c5d2b5f24cb95d89c0192bb31dbd4fac5`. SHA-256 của APK bàn giao khớp APK đọc lại từ emulator, `98DBA6EC92C5B401FEA6753B4916F3CBE431D44F2927721EEA72C8844F4FB321`.

- [Sáu màn Android](six-screens-contact-sheet.png)
- [Prototype và Android cạnh nhau](prototype-vs-android.png)
- [Bằng chứng các trạng thái khó](edge-cases-contact-sheet.png)

## Kết quả kiểm thử

- Windows, JDK 21.0.10, Gradle 8.13, AGP 8.13.2. Tại `android/` chạy `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`. Build đạt, 746 unit test đạt, lint 0 lỗi và 82 cảnh báo. Chạy lại ba tác vụ trên cùng cây mã trước khi commit cũng đạt.
- Emulator SocialPilotMobileFix, Android API 37 x86_64. Ảnh chính dùng 390 × 844 dp. Ca hẹp dùng 320 × 640 dp, chữ 200%, giao diện tối và Gboard. Chạy AndroidJUnitRunner với Espresso 3.7.0 thông qua init script kiểm thử cục bộ.
- Có 53 lượt thiết bị đạt, 0 thất bại. Hai lượt tự bỏ qua ở package mặc định đã chạy đạt ở biến thể `.sp022review` và đã nằm trong số 53. Các lượt gồm cả cùng ca chạy ở nhiều cấu hình. Lượt nạp dữ liệu cho demo được ghi riêng.
- Hồi quy 12/12 đạt theo báo cáo bàn giao. Các kiểm tra chính gồm giữ caption khi Back, cuộn tới CTA khi mở IME, mở lại brief ngoại tuyến với cùng `briefId`, kết nối 0/1/2 kênh, AI lỗi một phần theo hai chiều, lịch sử chỉ đọc và giữ lần gửi Facebook v1 khi đang xem v2.
- OAuth Meta thật, đăng Meta thật, AI BYOK thật và lời đọc TalkBack là `NOT_RUN`. Các ca tích hợp dùng fixture cục bộ. Diff nằm ở Android, giữ nguyên schema Room và contract backend.

| Lượt thiết bị | Đạt | Thất bại | Bỏ qua |
| --- | ---: | ---: | ---: |
| `ai-reverse` | 1 | 0 | 0 |
| `home-counts` | 1 | 0 | 0 |
| `instagram-editor` | 1 | 0 | 0 |
| `intro-narrow-offline` | 1 | 0 | 0 |
| `oauth-denied-reconnect` | 1 | 0 | 0 |
| `offline-brief` | 1 | 0 | 0 |
| `publish-history-editor-back` | 1 | 0 | 0 |
| `regression-default` | 37 | 0 | 2 |
| `six-screens` | 1 | 0 | 0 |
| `sp022review` | 2 | 0 | 0 |
| `stress-editor-photo-gesture` | 1 | 0 | 0 |
| `stress-editor-photo` | 1 | 0 | 0 |
| `stress-gesture-vi` | 1 | 0 | 0 |
| `stress-threebutton-en` | 1 | 0 | 0 |
| `stress-threebutton-vi` | 1 | 0 | 0 |
| `version-history-save-conflict` | 1 | 0 | 0 |
