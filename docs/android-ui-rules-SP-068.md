# SP-068 — Quy tắc và tình trạng giao diện Android

Thiện tổng hợp ngày 07/12/2026 (UTC+7), liên quan [SP-068](https://github.com/nigPeter2503/Social_Pilot/issues/110) và [SP-069](https://github.com/nigPeter2503/Social_Pilot/issues/111).

## Căn cứ hiện tại

Đề xuất B ngày 30/11 của tôi là lịch sử trao đổi, không còn mô tả giao diện đã tích hợp. [PR #128](https://github.com/nigPeter2503/Social_Pilot/pull/128) đã merge vào main `3682615`. [PR #129](https://github.com/nigPeter2503/Social_Pilot/pull/129), head `cc6dc7d`, tiếp tục chỉnh sáu màn theo thiết kế tác giả ghi đã chốt; đang review, chưa nằm trên main tại lúc tổng hợp. Tôi đã review và approve phạm vi triển khai của #129. Việc này không thay thế việc ghi quyết định và phạm vi áp dụng cuối cùng của nhóm ở issue #110.

| Thành phần | Main `3682615`, sau #128 | Candidate #129 `cc6dc7d` |
| --- | --- | --- |
| Theme | MaterialComponents DayNight NoActionBar, màu theo token `sp_*` | Giữ theme, cập nhật token sáng/tối |
| Nhận diện sáng | Accent `#AD3216`, brand `#C83E1D`, nền `#F7F6F2` | Accent/brand `#51288F`, nền `#F8F6F1` |
| Chữ | Style Title/Section/Body/Support; chưa đóng gói font riêng của candidate | Be Vietnam Pro regular/bold/extrabold, kèm giấy phép OFL |
| Kích thước | Gutter 16dp, token radius 14dp, nút/input 10dp | Gutter 15dp, token radius 16dp, nút/input 10dp; component có biến thể riêng |
| Sáu màn | Giới thiệu, Kết nối, Trang chủ, Brief, Chạy AI, Editor | Cùng phạm vi, thêm điều chỉnh typography, trạng thái, insets/IME và hành vi hồi quy |

Nguồn đối chiếu: `android/app/src/main/res/values/prototype_ui.xml`, `values-night/prototype_ui.xml`, `values/themes.xml` và `ui/PrototypeChrome.java` tại từng SHA. Không sao chép màu/font/bo góc cố định từ đề xuất cũ sang màn mới. Mỗi màn dùng style và token của bản tích hợp; nếu #129 merge, chủ màn cần kiểm lại với bộ token mới.

## Quy tắc bàn giao giữa các màn

- VI/EN nằm trong resource; chữ tự xuống dòng, không khóa chiều cao chứa nội dung. Vùng chạm tối thiểu 48dp. Màu trạng thái luôn có chữ hoặc biểu tượng đi kèm.
- Back hệ thống, Back trên thanh tiêu đề, system bars và bàn phím dùng hành vi Android. Với caption chưa lưu, phải có lựa chọn giữ/lưu hoặc bỏ rõ ràng trước khi rời/đổi kênh; không mất bản nháp do xoay màn hình.
- Tải/lỗi/offline/thiếu quyền được phân biệt. Giữ cache và thời điểm nếu có; dữ liệu chưa có không được hiện thành 0. OAuth và gửi bài phải xuất phát từ thao tác chủ động.
- Brief và version giữ đúng định danh khi mở lại. Kết quả AI được gắn kênh/revision; bản nháp mới cần duyệt lại. Lịch sử và lần gửi phải ghi đúng kênh, phiên bản, trạng thái, không gắn kết quả v1 vào v2.
- CTA có thể đặt cuối màn khi đủ chỗ; màn hẹp, chữ lớn hoặc mở IME phải cuộn tới được. Không dùng footer để che nút hay trường nhập.
- Không coi fixture, ảnh prototype hoặc trạng thái kết nối là bằng chứng quyền/API production. Tình trạng giả lập phải được ghi rõ trong evidence.

## Kiểm chứng và phần còn mở

Tôi chạy #129 nguyên trạng trên API36: EditorPreviewInstrumentedTest, BriefFormInstrumentedTest, AgentRunLifecycleDeviceTest và EditorPersistenceInstrumentedTest đạt **21/21**. Build, unit test, lint và APK test build đạt. Lượt đầu chịu ảnh hưởng hai fixture SP-039 chưa khởi tạo xong trên emulator của tôi; đã dọn đúng hai fixture rồi chạy lại mã PR nguyên trạng đạt. [Bằng chứng sáu màn và các giới hạn của tác giả](https://github.com/nigPeter2503/Social_Pilot/blob/cc6dc7d4cca76eebcc23c25b2bb5b6b95423cac2/docs/evidence/sp-068-redesign-2026-12-02/README.md) ghi thêm màn hẹp, chữ 200%, sáng/tối và Gboard. OAuth/Meta/AI thật và lời đọc TalkBack chưa được nghiệm thu từ các fixture này.

Để đóng SP-068/SP-069, cần nhóm ghi xác nhận hướng cuối và phạm vi áp dụng ngoài sáu màn ở #110/#111, cùng kết quả review/merge #129. Các màn Kênh của tôi, dashboard, history/restore, URL/RSS và AI edit có PR riêng; chưa được ghi là đã đồng bộ toàn bộ chỉ vì sáu màn đã có bản mới. Chủ màn cập nhật sau khi shared styles được merge, tránh nhiều nhánh sửa cùng resource đồng thời.

Tham chiếu lịch sử: [đề xuất B của tôi](https://github.com/nigPeter2503/Social_Pilot/issues/110#issuecomment-7271611679), [bản thử TypeGallery](https://github.com/nigPeter2503/Social_Pilot/pull/97). Không coi phương án xanh `#176B61` và bo 8dp/6dp của đề xuất đó là bộ token đang chạy trên main.

## Cập nhật 28/12/2026: bộ thành phần dùng chung cho mọi màn

Đạt bổ sung khi áp dụng thiết kế lại cho toàn bộ luồng, liên quan [SP-069](https://github.com/nigPeter2503/Social_Pilot/issues/111). Phần này mô tả nhánh `feat/sp-069-ui-redesign`, chỉ có hiệu lực khi PR được nhóm duyệt và merge. Ảnh trước và sau ở [`docs/evidence/sp-069-redesign-2026-12-28`](evidence/sp-069-redesign-2026-12-28/README.md).

| Cần gì | Dùng gì |
| --- | --- |
| Thanh tiêu đề | `layout/prototype_header.xml`. Màn mở từ thanh dưới cùng gọi `PrototypeChrome.showBack(header, false)` |
| Khối tím đầu màn | `PrototypeChrome.applyHeroInsets(...)`. Chỉ dùng cho Chào mừng, Chạy AI, Số liệu kênh |
| Thanh dưới cùng | `layout/workspace_nav.xml`: Trang chủ, Bản nháp, Bình luận, Kênh |
| Thẻ, dòng dẫn sang màn khác, nhãn trạng thái, thông báo | `UiKit.card`, `UiKit.linkRow`, `UiKit.setBadge`, `UiKit.setMessage` |
| Chọn một mục trong danh sách ngắn | `UiKit.choose` hoặc `Spinner` với `layout/item_select.xml` |
| Trường nhập | Nhãn nằm trên ô, dùng style mặc định của `TextInputLayout`; không dùng nhãn nổi |
| Nút | Mỗi màn một nút đặc cho việc chính, đặt ở `Widget.SocialPilot.BottomBar`; việc phụ dùng nút viền hoặc nút chữ |

- Màu, cỡ chữ, bo góc và khoảng cách lấy từ `values/prototype_ui.xml`. Không khai báo màu hoặc cỡ chữ trong mã Java.
- Trạng thái luôn có biểu tượng và chữ, không chỉ có màu.
- Không hiện mã nội bộ (UUID, mã phiên bản, mã phiên AI) ở màn chính. Mã đo lường của báo cáo nằm trong hộp thoại nguồn số liệu.
- Chuỗi mới có đủ ở `values`, `values-vi`, `values-en`.
