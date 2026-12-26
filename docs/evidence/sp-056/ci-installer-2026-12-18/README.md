# E089 — bộ cài CI có thể tải ngay

[Tải artifact GitHub](https://github.com/nigPeter2503/Social_Pilot/actions/runs/50282876508/artifacts/17219647958) (cần đăng nhập/quyền repo), giải nén lấy `app-debug.apk`. Source #152 `0eba2a4137ef044d24ecb8bcf8601d84f91d1dd5`, push run 50282876508 success.

- APK SHA256 `32d54db67ee2108208ed59991c3a4ba2a7b0fb946ad496be2768426205cf8b48`
- Signer SHA256 `3a7e3fa86ade8f558760f070af3191d5339f1addfeba4d0d767c03771db6b689`
- Package `com.socialpilot.app`, minSdk23/target36, ordinary debug; loopback HTTPS mặc định.
- ZIP SHA256 `67fe8149bbf965336e980e7c14241617e9cc8d344f7a961285ccfac5a00d4609` là checksum archive, không dùng thay checksum APK.

Đã tải ZIP qua GitHub plugin, đối chiếu digest archive, xác minh chữ ký và package từ bytes thực. Chưa chạy/cài APK tải này trên máy người nhận; kết quả runtime hai API ở E082–E088 dùng APK QA riêng, không gán sang binary CI. Thiện có thể tải, kiểm hash/signer và cài trên máy/AVD sạch.

Đây là installer có link remote, không phải APK composition local hay RC đã khóa; không tự mở report/composer production ports, không cấp live B0/AI/reply. Backend/endpoint/callback/current target/GET list vẫn chờ đúng owner.
