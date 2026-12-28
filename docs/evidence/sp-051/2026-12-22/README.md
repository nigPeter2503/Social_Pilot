# SP-051 — Chặn bắt đầu và thử lại khi offline

Tôi kiểm source a688a54a trên emulator API 23, package QA com.socialpilot.app.sp047qa.

- offline-api23.txt đạt 1/1. Tắt Wi-Fi và mobile data, mở AgentRunActivity với START_NOW rồi bấm Start. ViewModel giữ READY, chưa có session và nút vẫn dùng được.
- online-api23.txt đạt 5/5. Ba ca kiểm chặn trước đọc brief, mất mạng sau đọc brief nhưng trước dispatch, và thử lại offline giữ nguyên nhánh lỗi. Khi mạng trở lại, người dùng có thể bấm thử lại. Hai ca còn lại kiểm xoay màn hình và stream hiện có.
- Build app, APK kiểm thử, 913 unit test và lint đạt. Các ca dùng provider/model fixture, không gọi AI thật.

Host bật mạng cho hai ca lifecycle online, sau lượt thử trả Wi-Fi và mobile data về trạng thái ban đầu. Runtime đọc trạng thái mạng ở ViewModel; thông báo offline có bản VI/EN.
