# Report UI: findings đã sửa

1. Report đang hiển thị bị mất khi về nền rồi quay lại cùng process. Lưu metadata lựa chọn và tải lại lịch sử qua authority hiện tại; nếu authority bị từ chối, không hiển thị dữ liệu cũ.
2. Mở màn lần đầu lại báo đã hủy. Chỉ hủy từ listener khi đã có selection.
3. Locale bắt đầu tuần bằng Chủ nhật chọn sai tuần mặc định vào Chủ nhật. Tính thứ Hai của tuần đã hoàn tất bằng calendar day trong timezone; có ca US/VI và DST.

Đã thấy hồi quy thất bại trước sửa. Sau sửa: 8 device tests/API trên API23 và36, unit/lint trong execution.json. Đã đọc 5 mẫu lời khuyên VI/EN: giữ nguyên cả 5 vì giữ đúng quan sát, giới hạn dữ liệu, giả thuyết, thu thập và review; không biến thành cam kết hiệu quả. Đây là rà soát của author/agent, chưa thay chữ ký review Thiện.

Thiện có thể review source, lời văn và ảnh đính kèm ngay. Minh vẫn cần authority/source/deletion marker và candidate release để chạy production; không còn chờ Nghị duyệt lại dữ liệu demo hoặc giọng trả lời.
