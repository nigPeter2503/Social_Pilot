# SP-039 — Đề xuất AI trong editor

Thiện thực hiện; kiểm chứng ngày 07/12/2026, trên main gốc `3682615`.

## Phần đã triển khai

Từ editor của một phiên bản đã lưu, mở **Viết lại và tạo hook bằng AI**. Lưu sửa tay trước khi mở. Chọn vùng văn bản rồi yêu cầu viết lại; phần ngoài vùng chọn được giữ nguyên bằng phép ghép chuỗi cục bộ. Không cắt giữa cặp surrogate UTF-16.

**Tạo 3 hook** yêu cầu đúng ba chuỗi khác nhau, không rỗng và không xuống dòng. Chọn một phương án chỉ thay dòng đầu, giữ nguyên phần thân. Phản hồi sai cấu trúc bị từ chối.

**Tạo lại ảnh cho kênh này** dùng ImageService chung, cấu hình kích thước theo nền tảng và ngân sách chung. Nếu dịch vụ dùng template dự phòng, giao diện ghi rõ đây là ảnh cục bộ, chưa phải bằng chứng ảnh AI thật. Văn bản và phiên bản kênh khác được giữ nguyên.

Không phản hồi nào tự ghi phiên bản. Bấm **Lưu đề xuất thành bản chưa duyệt** mới tạo version con bằng transaction hiện có. Kiểm tra version gốc, revision brief và revision kết nối trước khi ghi; phiên bản mới cần duyệt lại. Hủy hoặc đóng màn hình vô hiệu hóa callback cũ và dọn ảnh chưa được nhận. Không sửa schema Room.

## Kiểm chứng

Windows, JDK/Gradle theo repo; emulator Android API 36. `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `assembleDebugAndroidTest` đạt. Ba unit test TextRevision đạt; bốn ca AiTextEditDeviceTest đạt trên APK sau sửa system insets:

1. Ba hook, chọn B chỉ thay mở đầu, bỏ approval cũ.
2. Có phiên bản mới được duyệt trước lúc áp dụng: từ chối đề xuất cũ, giữ version và approval mới.
3. Không đủ ngân sách: không dispatch provider, giữ dữ liệu và approval.
4. Tạo ảnh template rồi áp dụng: giữ caption, chỉ đổi ảnh kênh chọn, không đổi version/approval kênh còn lại.

Các ca dùng provider giả và ledger/Room thật; không dùng key người dùng. Ảnh chụp là fixture, không chứng minh Meta hoặc provider AI thật:

![Ba hook fixture](evidence/sp-039/sp039-hooks-fixture.png)
![Ảnh template fixture](evidence/sp-039/sp039-image-fixture.png)

## Phần còn thiếu để nghiệm thu toàn bộ SP-039

- Alt text có thể sửa và lưu theo version: cần phối hợp Đạt chốt schema/migration chung, hiện chưa triển khai và chưa đổi database version.
- Minh xác nhận capability/giới hạn alt text và payload đăng thật theo nền tảng; chưa có bàn giao này. Không gửi alt text giả định vào adapter.
- Chưa thử provider AI BYOK thật, gửi alt text Meta thật, TalkBack hoặc toàn bộ biến thể cấu hình màn hình. Các kiểm tra fixture không thay cho các bằng chứng này.
- Cần hai reviewer khác tác giả và xử lý review trước merge; issue #41 vẫn mở.

Ngày 11/12/2026: đồng bộ main b5dc95f, giữ editor/preview/history/publish journal của redesign. Handle submit chỉ được nhận trên main thread khi generation còn hiện hành; lượt cũ tự hủy riêng, không ghi đè handle mới. Bắt lỗi admission/reservation để bỏ busy và mở điều khiển, giữ version/approval. Build/unit/lint/APK test đạt; API36 7/7 AiTextEditDeviceTest đạt, thêm hồi quy A chậm → hủy → B → A trả muộn → hủy B hoặc đóng màn, và ledger reserve ném lỗi với 0 dispatch. Alt text và provider thật vẫn còn mở như trên.

Ngày 13/12/2026 — sửa finding hook một dòng (#131), source dced35f: openingEnd dùng ranh giới câu đầu trong dòng mở đầu và giữ nguyên phần phân cách/các câu sau. Với `New coffee is here. Save 10% until Sunday.`, chọn Hook B giữ ` Save 10% until Sunday.`; khi áp dụng vẫn tạo version mới chưa duyệt. Unit test thêm nhiều câu cùng dòng, khoảng trắng và tiếng Việt. API23 ca Activity/Room/ledger/provider giả singleLineHookKeepsOfferAndRequiresApprovalAgain đạt trên bản tích hợp afdb6e6; không có AI request thật. Build/lint/907 JVM của bản tích hợp đạt. Alt text vẫn chờ hợp đồng lưu/payload và capability như mục còn thiếu.
