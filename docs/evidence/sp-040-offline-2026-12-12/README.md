# SP-040/SP-051 — offline process restart

Thiện kiểm ngày 12/12/2026 trên API36, source `e5a1cb2`, package QA riêng com.socialpilot.app.sp040qa. App v7 từ nhánh history, không thay DB app đang dùng; token chỉ là fixture mã hóa, không credential Meta thật.

Build app/APK test, 782 JVM và lint đạt. [13/13 hồi quy](regression-api36.txt): history5, persistence6, language2.

Host tắt Wi-Fi và mobile data, test xác nhận NetworkStatus offline ở cả pha restore/verify. [Restore seed 1/1](restore-queue-seed.txt): hai version dùng chung PNG hợp lệ, v2 đã duyệt; UI khôi phục v1 thành v3, approval=null; queue DAO từ chối trước duyệt. UI editor duyệt v3, queue DAO nhận đúng v3, lặp request không tạo job khác. Đây là kiểm admission thật, không gọi publish API.

Sau đó [UI locale seed 1/1](locale-seed.txt) dùng radio VI/EN trong Settings để chọn ngôn ngữ khác, không chỉ set locale hệ thống. Host force-stop QA package, rồi [restore verify 1/1](restore-queue-restart.txt) đọc lại Room: ba version, current/approval=v3, caption gốc, ảnh chung còn, job QUEUED và dispatchId=null. Ngôn ngữ nội dung brief vẫn vi. [Locale verify 1/1](locale-restart.txt) xác nhận resource/radio và app locale đã chọn tồn tại qua khởi động tiến trình mới.

Job fixture được hủy WorkManager, xóa đúng job/brief/ảnh fixture; locale và trạng thái mạng trả về ban đầu, QA process force-stop trước khi trả mạng. Chưa gửi Meta hoặc nghiệm thu physical device/alt text. Luồng admission + restart offline trên emulator nay đã có bằng chứng, không tiếp tục ghi hai mục này là chưa chạy; dispatch/provider/permalink thật là nghiệm thu riêng của publisher.
