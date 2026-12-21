# SP-037 — External Sharesheet and restricted page

Thiện kiểm ngày 11/12/2026; emulator Android API36. Code ứng dụng ở `7af3a3a`; test source nằm cùng packet này. Build app/unit/lint/APK test đạt.

[Video Android Sharesheet → SocialPilot](external-source-and-blocked-page-api36.mp4) · [Kết quả 3/3](external-sharesheet-api36.txt)

Ứng dụng nguồn là `ShareSourceActivity` của APK kiểm thử `com.socialpilot.app.test`, chạy ở process khác. Nó gọi ACTION_SEND/text/plain qua Android chooser và test chọn SocialPilot từ danh sách hệ thống. Đây là kiểm tích hợp từ một ứng dụng kiểm thử riêng, không phải Chrome hoặc app người dùng. Helper chỉ khai báo trong manifest androidTest, không có trong APK ứng dụng.

- Chia sẻ URL Wikipedia có ngoặc cân bằng; người dùng nhập brief và bấm lưu. Nguồn đọc lại từ Room bằng đúng URL ban đầu.
- Hủy sau Sharesheet: số brief và job publish không đổi. Mở form không tự lưu hoặc đăng.
- Với `https://github.com/login`, bấm đọc metadata qua repository thật. App hiện lý do login/access restriction; vẫn nhập tay và lưu brief cùng nguồn. Không nhập tài khoản, không đăng nhập hoặc vượt giới hạn truy cập. Ca live chỉ chạy khi truyền `sp037LiveUrl`.

Lệnh tái lập sau cài APK app và APK test:

```powershell
adb shell am instrument -w -e class com.socialpilot.app.ui.ExternalShareDeviceTest -e sp037LiveUrl https://github.com/login com.socialpilot.app.test/androidx.test.runner.AndroidJUnitRunner
```

Các ca dùng Wikipedia chỉ kiểm đường chia sẻ và lưu nguồn, không đọc nội dung bài. Chưa kiểm Chrome/Gmail, trang trả HTTP402 thật hoặc thiết bị vật lý. Không coi phép thử này là xác minh mọi website hoặc toàn văn. Nghiệm thu cuối vẫn cần hai reviewer trên head cuối và merge PR.

APK app SHA-256: 9AD311BEA7F5345EA5BBB40B72B545F1DC4C709B4F9F0CB03647F2CB93A1D27D

APK test SHA-256: 97DD2A3DAE1C98174CDD33462EB45C38985EC0273A5D2C157C17F7F02B1883AA

Video SHA-256: A2B216F80EA6D77086E051E984D102278D5256F7202A3C9492E61514271B6B25
