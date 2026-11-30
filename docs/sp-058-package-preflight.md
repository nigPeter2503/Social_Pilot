# SP-058 — Bước dựng gói có thể đối chiếu

Chạy `scripts/sp058-package.ps1` từ một checkout Windows sạch tại revision muốn bàn giao. Script gọi hai Gradle Wrapper của repository: Android `assembleDebug`, `testDebugUnitTest`, `lintDebug`; backend `test`, `bootJar`. Nếu một lệnh thất bại, script dừng và không tạo gói. Script cũng dừng nếu Git còn thay đổi hoặc đang theo dõi tệp cấu hình riêng như `.env`, `local.properties`, keystore hay `google-services.json`.

Sau khi build đạt, script tạo thư mục duy nhất trong `dist/` (được Git bỏ qua), sao chép APK/JAR, dùng `git archive HEAD` để tạo ZIP mã nguồn và ghi `build-manifest.json` với revision, kích thước, SHA-256 của từng tệp. Gói không chứa log build, biến môi trường, token hoặc URL OAuth được nhập riêng lúc chạy. Người bàn giao phải kiểm lại nội dung ZIP, secret trong tài liệu và checksum trước khi phát hành; kiểm tên tệp của script không thay thế rà bí mật trong nội dung.

Đây là bước preflight. Gói SP-058 cuối cần bản tích hợp sau SP-052/056/057, cài sạch và nâng cấp trên thiết bị demo, dựng lại ở máy thứ hai, health HTTPS, slide/video và manifest 8 nhóm sản phẩm cùng revision. Không dùng APK debug của một PR đang mở làm bản bàn giao cuối.
