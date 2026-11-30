# SP-036 — Bản chỉnh sửa văn bản và duyệt cục bộ

Ngày 30/11/2026 (UTC+7). Nhánh này dựa trên PR #82 tại `cc6a943`, dùng schema Room v4 và `EditorDao` của SP-036 đã có trên nhánh đó.

Từ danh sách brief trên màn chính, mỗi kênh đã chọn có nút mở editor riêng. Editor đọc phiên bản hiện tại của đúng `briefId/channelId`, cho sửa văn bản, đếm code point Unicode, xem trước và lưu thành phiên bản bất biến. Lưu bản mới đi qua transaction `saveVersion` với current version và brief revision kỳ vọng; approval của target hiện tại bị xóa, lịch sử approval cũ được giữ. Nút duyệt chỉ bật khi văn bản hiển thị khớp phiên bản hiện tại, có hộp xác nhận; transaction chỉ duyệt current version. Văn bản chưa lưu giữ qua tái tạo Activity. Màn có chuỗi VI/EN và trạng thái tải, thiếu target, lỗi đọc/ghi.

Kiểm tra tại Android bằng Gradle Wrapper: `assembleDebug`, `testDebugUnitTest` (285/285), `lintDebug`, `assembleDebugAndroidTest` đều đạt. Trên AVD API 36, `EditorPreviewInstrumentedTest` đạt 1/1: lưu phiên bản đầu, duyệt, sửa rồi xoay màn, xác nhận văn bản chưa lưu còn nguyên, lưu phiên bản hai, approval target mất, approval cũ và lịch sử hai bản còn, `requireEnqueueable` từ chối phiên bản hai. Chạy kèm ba ca `BriefFormInstrumentedTest` để kiểm đường vào màn chính: 4/4 đạt. Dữ liệu test dùng brief/channel giả cục bộ và được xóa sau ca.

Đây là editor văn bản cục bộ. Chưa có giới hạn ký tự/định dạng được xác nhận theo capability của Facebook/Instagram, preview ảnh theo payload thật, kiểm thử bài đúng/vượt giới hạn, hoặc queue SP-026 tích hợp. Không dùng approval trên màn này như bằng chứng đủ điều kiện đăng thật. Cần Minh bàn giao capability, payload và giới hạn đã kiểm chứng cho từng kênh; cần SP-031 và SP-026 tích hợp trước nghiệm thu đường preview → queue. Không đánh dấu SP-036 hoàn tất từ PR này.

Ngày 30/11/2026: theo review của Đạt, chỉ lưu `unsavedText` khi lần đọc Room đầu đã xong và người dùng đã sửa. Tái tạo Activity trong lúc bốn worker đang giữ hàng đợi đọc vẫn hiển thị phiên bản đã lưu sau khi đọc xong; ca mới cùng các ca persistence đạt 7/7 trên AVD API 36. Đã ghép head SP-035 chứa guard revision AI và SP-024 từ `main`; Android build, unit test và lint đạt.
