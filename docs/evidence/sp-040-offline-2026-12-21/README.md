# SP-040 — Lịch sử, khôi phục và khởi động lại offline

Tôi kiểm mã ứng dụng và test tại `7a16515` với package QA `com.socialpilot.app.sp047qa`. Build APK, APK kiểm thử, lint và 913 unit test đạt.

| Thiết bị | Khôi phục, duyệt lại, vào queue | Force-stop và đọc lại offline | History và Room |
| --- | --- | --- | --- |
| Emulator API 23 | [1/1](seed-api23.txt) | [1/1](verify-api23.txt) | [13/13](history-api23.txt) |
| Emulator API 36 | [1/1](seed-api36.txt) | [1/1](verify-api36.txt) | [13/13](history-api36.txt) |

[Ảnh luồng xác nhận khôi phục trên API 36](restore-confirm-api36.png).

Bộ kiểm thử mở PNG từ lịch sử, khôi phục bản cũ thành version mới, xác nhận queue từ chối khi chưa duyệt, duyệt lại rồi vào queue. Sau khi dừng tiến trình, Room giữ đủ ba bản, ảnh, approval mới và job QUEUED. Lượt test dùng fixture và dừng ở queue.

Ca migration tạo Room v4 có hai phiên bản dùng PNG thật, mở qua migration production lên v8, giải mã PNG rồi khôi phục version cũ. Kết quả giữ ảnh và lịch sử, approval mới rỗng. Dọn ảnh khi bỏ tham chiếu cuối và alt text tiếp tục theo dõi ở #42.
