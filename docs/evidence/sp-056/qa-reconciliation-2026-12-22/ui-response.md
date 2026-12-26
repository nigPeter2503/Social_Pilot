<!-- tv4-ui-scope-response-20261222 -->
Nghị đã đối chiếu main `9086b14e5f4be1a9451906d341fda60a2876e315`, resource sáng/tối, theme, shared styles và ảnh sáu màn trong hồ sơ SP-068.

Tôi xác nhận hướng áp dụng cho phần TV4: giữ baseline tím/Be Vietnam Pro sau #129. Dùng token `sp_*`, `TextAppearance.SocialPilot.*`, `Widget.SocialPilot.Button/Outline/TextButton/Field/Segment` và `PrototypeChrome` của main; không đưa đề xuất xanh/TypeGallery cũ trở lại làm baseline. Token hiện tại: accent/brand #51288F, gutter 15dp, radius chung 16dp; nút/input 10dp và Segment 8dp là biến thể có chủ đích, không ép tất cả thành cùng bán kính.

Phạm vi tôi xác nhận áp dụng quy tắc chung gồm Inbox/Composer SP-042/043, trạng thái auto/quota SP-044, phần hiển thị Goal SP-048/049 và Weekly Report SP-050. Việc triển khai UI SP-049 vẫn do Thiện; không chuyển ownership trong phản hồi này. Các màn tiếp tục giữ định danh kênh/revision, nháp và kết quả; duyệt nháp không đồng nghĩa gửi, thiếu nguồn/quyền không hiện 0 hoặc cho phép gửi.

Tiêu chí đối soát: VI/EN qua resources; trạng thái tải/rỗng/lỗi/offline/thiếu quyền có chữ; vùng chạm tối thiểu 48dp; CTA cuộn tới được khi IME mở/chữ 200%/màn hẹp; sáng/tối; Back giữ hoặc hỏi xử lý nháp; callback cũ không thay nội dung kênh/revision hiện hành. Đây là xác nhận hướng và phạm vi TV4 sau đọc source/ảnh lịch sử, chưa phải lượt kiểm thiết bị mới hoặc nghiệm thu toàn app.

Đề xuất cho SP-069: giữ màn Kênh làm màn đối chiếu; trong nhóm component đầu tiên chọn **Inbox/Composer** làm tối đa một màn mở rộng khi Minh chốt lịch/phạm vi. Goal/Weekly dùng lại quy tắc nhưng đi theo PR module và production gates riêng, không gom mọi màn vào một ticket component.

@nigPeter2503 nhờ ghi quyết định cuối về phạm vi ngoài sáu màn và màn mở rộng của SP-069. Danh mục resource/style, ảnh Kênh VI/EN/chữ lớn và kiểm thiết bị vẫn cần hoàn tất theo checklist #111. Phản hồi này không đóng #110/#111, không nhận các PR candidate hoặc QA lượt 1 là RC.

[Quy tắc SP-068](https://github.com/nigPeter2503/Social_Pilot/blob/9086b14e5f4be1a9451906d341fda60a2876e315/docs/android-ui-rules-SP-068.md) · [Ảnh sáu màn và giới hạn test gốc](https://github.com/nigPeter2503/Social_Pilot/blob/9086b14e5f4be1a9451906d341fda60a2876e315/docs/evidence/sp-068-redesign-2026-12-02/README.md).
