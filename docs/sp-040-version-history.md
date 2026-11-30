# SP-040 — Lịch sử và khôi phục phiên bản theo kênh

Nhánh này dựa trên persistence SP-036 đã có trong PR #82. Mỗi brief có target sẽ có nút mở lịch sử của đúng kênh trên màn hình chính. Lịch sử đọc `content_versions` từ Room, đánh dấu version hiện hành và version đang được duyệt, hiển thị text và tình trạng ảnh. Ảnh còn trong `ImageStore` có thể mở tại chỗ; không cần mạng để đọc lịch sử hoặc khôi phục.

Khi chọn bản cũ, màn hình yêu cầu xác nhận rồi gọi `EditorDao.restoreVersion` với `sourceVersionId`, `expectedCurrentVersionId` và `brief.updatedAt` đã đọc. DAO lấy text/ảnh từ bản nguồn trong cùng transaction, tạo `versionId` mới, giữ mọi bản cũ và xóa `approvedVersionId` hiện hành. Nếu current hoặc revision brief đổi trước lúc ghi, thao tác thất bại mà không thêm version. Ảnh được tham chiếu lại bằng cùng mã tệp; màn hình không xóa ảnh khi khôi phục.

Kiểm chứng ngày 30/11/2026: Android `assembleDebug`, `testDebugUnitTest`, `lintDebug` đạt. Trên AVD API 36, `EditorHistoryInstrumentedTest` cùng 4 ca `EditorPersistenceInstrumentedTest` đạt 5/5. Ca UI tạo hai version dùng chung một ảnh PNG, duyệt bản hai, khôi phục bản một, xác nhận bản thứ ba có đúng text/ảnh/parent, không có approval, ảnh vẫn mở được và lịch sử ba bản còn sau tái tạo Activity. Ca persistence kiểm stale current không tạo version mới và bản chưa duyệt không qua `requireEnqueueable`.

Giới hạn: SP-026 queue production chưa được nối vào version nên điều kiện chặn ở admission/dispatch còn phải tích hợp ở chính queue. Chưa có bộ dữ liệu nâng cấp chứa ảnh từ phiên bản cũ để chạy ca migration qua nhiều bản app; schema draft v1 hiện chỉ có topic, không có ảnh. Chưa có ca restart tiến trình với mạng bị tắt trên thiết bị thật.
