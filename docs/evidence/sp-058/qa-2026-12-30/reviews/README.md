# Các lượt tôi tự kiểm

Mỗi thư mục giữ build log, log runner và APK hash/signer/manifest theo đúng PR source. Không cộng selection chồng lặp hay nhận fixture thành common RC. App/test APK chỉ lưu ở máy QA, không được nhận là file tải kèm PR này.

| PR/source | JVM | Thiết bị/validator của tôi |
| --- | --- | --- |
| 215 f38a1e56 | 1150,0 fail/error/skip | API23:22 PASS/1 phase SKIP/0FAIL; Report seed/recover PID3314→3364 riêng. Report history offline/cancel, sparse cleanup và rollback/migration có assertion |
| 191 8fbff6a3 | 1154,0 fail/error/skip | API23 refresh/recovery28 PASS/1FAIL do test CompletableFuture không có API23; snapshot/binding29/29. Cùng APK API36 ca regression mới1/1. Không đổi lượt lỗi thành PASS |
| 214 673490c0 | 1150,0 fail/error/skip | API36 Goal12/12, save/commit/observe/Room reopen/revoke và form. Không nhận Room reopen là process death |
| 207 0f5c5b76 | 1176,0 fail/error/skip | API36:19 PASS/1 phase SKIP/0FAIL; journal seed/recover riêng đạt và có assertion PID khác. 16ReplyFactory,3journal thường; protocol60safety/56classifier đạt |
| 212 5d79ebd4 | Tài liệu | Checklist ID đầy đủ theo tuple, VI/EN, sync từng thread, cache/restart; chưa chạy thật |
| 211 c6fcb45d | Tài liệu | verify-sp-056, LF/CRLF portability, link nội bộ,44mã đúng thứ tự/không trùng,2optional riêng đạt |
| 210 d5f440de | Tài liệu | Parser fixture và sanitized-API fixture IG01–13, local links đạt; không gọi API thật |

Installed-APK pullback trên API36 cho #191/#214/#207 có hash MATCH tại ../installed-qa-hashes.json; #215 chỉ có hash đầu ra build, không nhận đã pullback xác minh. Signer/manifest là của gói fixture, không phải signer của Minh QA hay commonRC.

File readback GitHub ghi approval/commit_id đúng từng head; approval không tự tồn tại cho source mới khi tác giả push tiếp. Dataset model chưa chạy thật;56classifier+4safety chưa được nhận là60prediction/chất lượng TaskBrief.
