# SocialPilot — QA lượt 1

Tôi kiểm bản QA chung lượt 1 trên AVD API 23 riêng, từ SHA Android/backend đã bàn giao `72c31abe7c8d9d7faf706b5bdabed58a353a5753`. APK debug dựng với `-PsocialpilotOauthApiBaseUrl=https://social-pilot-cdyk.onrender.com/`. Health HTTPS trả `UP`, `CONFIGURED`, `socialpilot-oauth`.

| Ca | Kết quả |
| --- | --- |
| Cài sạch và mở APK của lượt 1 | PASS — PackageManager cài thành công, MainActivity trả Status ok. |
| Cài đè từ bản QA `5937fa6` có bản nháp Room | PASS — seed trên Room v7 và đọc lại sau nâng lên Room v8 đều OK (1 test). Giữ đúng nội dung tiếng Việt, ngôn ngữ và revision của bản nháp. Cùng versionCode, schema tăng 7→8. |
| Kiểm file cài thực tế | PASS — APK kéo ngược từ AVD có SHA-256 khớp file build. |
| OAuth Facebook Page / Instagram Professional trên máy nhận | BLOCKED — AVD này chưa có phiên Meta QA để cấp quyền và kiểm đọc lại đúng hai tài khoản. Hai lượt callback 2/2 do Minh xác nhận trên Samsung được ghi ở #55. |

APK `com.socialpilot.app`, `0.1.0` (`versionCode 1`), ký Android Debug. SHA-256 APK `6397227d654ca59ad675c1b415da169e6b9ae8a855515b13800a14f78013976d`. SHA-256 chứng thư `98534b04852399eca599b142305591b5c15e831196896e77fb7f5db45e11e5e7`. Đây là checksum bộ cài tôi dựng và thử trên AVD. [SHA nguồn](https://github.com/nigPeter2503/Social_Pilot/commit/72c31abe7c8d9d7faf706b5bdabed58a353a5753) · [OAuth trên Samsung](https://github.com/nigPeter2503/Social_Pilot/issues/55#issuecomment-7882349938).

https://github.com/nigPeter2503/Social_Pilot/issues/54#issuecomment-7907515097
