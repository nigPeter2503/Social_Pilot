# SP-068 — Đề xuất quy tắc giao diện Android

Trạng thái ngày 30/11/2026 (UTC+7): **đề xuất của Thiện, chờ Minh, Nghị và Đạt phản hồi trong [SP-068](https://github.com/nigPeter2503/Social_Pilot/issues/110)**. Tài liệu này chưa phải quyết định đồng thuận và chưa cho phép coi [SP-069](https://github.com/nigPeter2503/Social_Pilot/issues/111) đã hoàn thành.

## Đầu vào và lựa chọn đề xuất

- [Theme SocialPilot trên main](../android/app/src/main/res/values/themes.xml) đang dùng `#176B61` cho primary/secondary và parent `Theme.MaterialComponents.DayNight.NoActionBar`.
- [Bản thử TypeGallery](https://github.com/nigPeter2503/Social_Pilot/blob/682b871/docs/evidence/sp-023/sp-023-typegallery-facebook.png) dùng kem, nâu, font EB Garamond/Manrope và thanh tiêu đề tối. [Tài liệu gốc](https://github.com/nigPeter2503/Social_Pilot/blob/682b871/docs/typegallery-design-system-DESIGN.md) mô tả góc vuông; bản thử Android đã đổi thẻ sang 8dp và điều khiển sang 6dp.
- [Bản thử giao diện sáng mới nhất](https://github.com/nigPeter2503/Social_Pilot/blob/004bfe997f3e8aa5a6000a2187bc1b5bad3dd42b/docs/evidence/sp-023/sp-023-light-overview-en.png) của PR #97 dùng sans-serif, nền trắng, thẻ xám nhẹ, nút xanh lam và góc bo nhỏ. Đây là nhánh thử, chưa nằm trên main.

**Tôi đề xuất B:** giữ theme SocialPilot trên main làm nền; dùng cấu trúc và cách trình bày dễ đọc của bản sáng SP-023, nhưng đưa màu thao tác về token xanh hiện có của SocialPilot. Như vậy các màn không mang hai màu nhận diện riêng. Tôi đề xuất thẻ 8dp, nút/bộ lọc/nhãn 6dp như bản thử trước; số đo này cần được kiểm lại ở cỡ chữ lớn và màn nhỏ. Không đưa màu xanh lam của bản thử sáng hoặc toàn bộ palette/font TypeGallery vào shared resources trước khi nhóm chọn hướng chung.

## Quy tắc đề xuất cho SP-069

| Thành phần | Quy tắc và biến thể cần có |
| --- | --- |
| Màu | Resource theo vai trò `primary`, `onPrimary`, `background`, `surface`, `onSurface`, `outline`, `success`, `warning`, `error`; dùng `#176B61` làm primary sáng hiện tại. Định nghĩa màu ở `values` và `values-night`, kiểm tương phản chữ, viền và trạng thái trong cả hai chế độ trước khi chốt mã hex còn lại. |
| Chữ | Ưu tiên font hệ thống sans-serif trên Android cho body, nhãn và thao tác; tiêu đề phân cấp theo `sp`, không khóa chiều cao hàng chữ. VI/EN dùng cùng cấp chữ, tự xuống dòng ở cỡ chữ lớn. |
| Khoảng cách | Dùng bội số 4dp; 8dp cho khoảng gần, 16dp trong nhóm, 24dp giữa các nhóm. Mép màn tối thiểu 16dp; chiều cao vùng chạm tối thiểu 48dp. |
| Thanh tiêu đề | Một tiêu đề màn và vùng Back hệ thống; không dùng thanh trang trí tối chỉ ở một màn. Giữ trạng thái cuộn và bộ lọc khi quay lại. |
| Thẻ tổng quan/thẻ nội dung | Surface + chữ onSurface; 8dp, viền nhẹ hoặc độ nổi nhất quán. Thẻ tổng quan chỉ tóm tắt, thẻ nội dung chứa hành động và trạng thái; không dùng màu làm nguồn thông tin duy nhất. |
| Nút | Primary cho hành động chính của mỗi nhóm; secondary cho hành động phụ; text/ghost cho mở rộng chi tiết; destructive chỉ cho thao tác xóa/ngắt kết nối. Có trạng thái enabled, pressed, focused, disabled, loading. |
| Bộ lọc | Nhãn rõ, trạng thái selected có cả nền/viền và mô tả truy cập; giữ lựa chọn sau tái tạo Activity; cuộn ngang hoặc xuống dòng trên màn hẹp. |
| Nhãn trạng thái | Kèm chữ cụ thể: Đã kết nối, Cần kết nối lại, Chưa xác minh, Thiếu quyền, Ngoại tuyến. Màu chỉ bổ trợ, không gộp `chưa xác minh` thành `đã cấp quyền`. |

## Trạng thái và hành vi

- **Tải:** chỉ báo tiến trình, không thay danh sách cũ bằng trạng thái rỗng trước khi đọc xong. Khóa đúng hành động đang chạy, tránh lặp yêu cầu.
- **Rỗng:** thông báo vì sao chưa có dữ liệu và hành động tiếp theo nếu có; phân biệt chưa có cache khi offline.
- **Lỗi:** giữ dữ liệu đã biết nếu an toàn, cho **Thử lại** sau lỗi đọc; không dùng Thử lại để tự kích hoạt kết nối OAuth.
- **Offline:** hiển thị dữ liệu cache cùng nhãn thời điểm nếu có, nói rõ thao tác cần mạng. Đọc lại khi trở về màn hoặc người dùng bấm Thử lại.
- **Thiếu quyền/hết hạn:** nêu kênh và thao tác bị ảnh hưởng, đường vào kết nối lại; không suy luận quyền thật từ sự hiện diện của tài khoản.
- Dùng chuỗi trong `values/strings.xml` và `values-en/strings.xml`; kiểm màn 360dp, font scale ít nhất 1.3, TalkBack label và thứ tự focus. Kiểm light/dark trước khi áp dụng rộng.

## Phạm vi và điểm cần chốt

Màn đối chiếu đầu tiên là **Kênh của tôi** trên PR #97. Tôi đề xuất màn thứ hai là **form brief SP-035**, vì có nút, trạng thái lưu/lỗi và nhập liệu; chỉ áp dụng sau khi SP-069 có resource/style ổn định và PR #82 được tích hợp. SP-069 do Minh triển khai shared components; mỗi owner áp dụng vào màn mình trong PR riêng để tránh đụng XML đồng thời.

Chưa có phản hồi A/B/C của các thành viên trong issue tại lúc viết. Cần xác nhận (1) B hay phương án khác, (2) xanh SocialPilot hay xanh lam bản thử, (3) 8dp/6dp, (4) màn áp dụng thứ hai, (5) mức hỗ trợ dark mode trước bàn giao. Nếu ý kiến chưa thống nhất hết ngày 30/11, ghi rõ người cần quyết định và mốc mới trong issue; không đánh dấu SP-068 hoàn tất chỉ vì có tài liệu này.
