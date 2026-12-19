# SP-056 · Bổ sung QA ngày 19/12/2026

| Yêu cầu / mốc | Bằng chứng | Loại QA | Điều kiện còn thiếu |
|---|---|---|---|
| F3.N1 | E091 · API36 nhận URL IANA từ Sharesheet, đọc tiêu đề, lưu URL cùng fragment trong Room và mở lại bản nháp v1 có nguồn và caption viết tay | URL công khai, kênh QA | URL lỗi/bị chặn, nhập tay và chạy trên bản giao |
| F1.B1 | E092 · API36 nhận health 200 và đọc phiên OAuth start bằng Retrofit | HTTPS loopback, TLS thử và OAuth giả lập | Endpoint RC, consent, callback, token thật, đúng Facebook Page và Instagram Professional |
| SP-052 / SP-058 | E093 · Thiện báo 913 JVM, lint, APK test, API36 25 ca, backend test và bootJar đạt | Diễn tập theo comment của owner | Log/APK có thể đối chiếu độc lập và gói RC dùng chung |

E091 và E092 dùng chung [log API36](https://github.com/nigPeter2503/Social_Pilot/blob/1d51a72851b9e9bc6520c58495f1b0219fcadba5/docs/evidence/sp-037/public-url-2026-12-19/Android-API36.txt) với tổng hai test. [Hồ sơ #161](https://github.com/nigPeter2503/Social_Pilot/blob/1d51a72851b9e9bc6520c58495f1b0219fcadba5/docs/evidence/sp-037/public-url-2026-12-19/README.md) ghi nguồn chạy `1ee8e2c1069f48751aed99be3ca8c063121c17c9`. Commit chứa hồ sơ và log là `1d51a72851b9e9bc6520c58495f1b0219fcadba5`. APK, signer, lệnh đầy đủ và mã nguồn harness chưa có trong hồ sơ này.

E093 lấy từ [báo cáo của Thiện](https://github.com/nigPeter2503/Social_Pilot/issues/60#issuecomment-7861939261). E092 có [comment HTTPS của Thiện](https://github.com/nigPeter2503/Social_Pilot/issues/60#issuecomment-7862091506) kèm hồ sơ. [Bàn giao của Nghị](https://github.com/nigPeter2503/Social_Pilot/pull/153#issuecomment-7863265042).

SP-057 và SP-058 dùng [supplement.json](supplement.json) để truy bằng chứng. Ma trận có 44 mục bắt buộc, 2 optional và 0 đạt chính thức. Common RC vẫn để trống, ma trận chưa khóa và video chưa quay. Hồ sơ RC còn chờ SHA Android/backend, APK/hash/signer, cài mới/nâng cấp, máy thứ hai và signoff.

Chạy `node docs/verify-sp-056.cjs` và `node docs/evidence/sp-056/owner-qa-2026-12-19/verify.cjs` từ checkout #153. Validator supplement nhận tùy chọn đường dẫn manifest base64 chứa byte gốc để kiểm lại SHA-256 và Git blob SHA. [Kết quả kiểm chứng](validation.txt)
