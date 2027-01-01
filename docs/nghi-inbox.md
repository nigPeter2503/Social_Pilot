# SP041/042 · F6.B1 và F9.B2

## Fixture trên gói QA sạch
Nạp FB r2 bài P với A chưa xử lý và B đã xử lý, bài Q với C chưa xử lý. IG r1 media M có D đã xử lý. Cho A và D cùng chuỗi comment ID `shared-01`. Đối chiếu theo bộ `(channelId, postId, commentId)`, kèm revision của kênh. Giờ sync P/Q/M lần lượt 09:01/09:02/09:03 +07 ngày 07/12/2026. Bỏ lọc giữa các bước.

- [ ] Mở Inbox thấy A B C D. FB trả A B C, IG trả D. P trả A B, Q trả C, M trả D.
- [ ] Đã xử lý trả B D, chưa xử lý trả A C. FB + P + chưa xử lý trả A. Q + đã xử lý rỗng.
- [ ] Đánh dấu A đã xử lý, dòng biến khỏi bộ lọc chưa xử lý của P. Toàn bộ đã xử lý trả A B D. Bỏ đánh dấu A rồi kiểm A trở lại tập chưa xử lý, D vẫn đã xử lý và gắn đúng media IG. Đánh dấu lại A trước bước tiếp theo.
- [ ] Refresh hai lần cùng payload, mỗi bộ ID đầy đủ còn đúng một dòng, A vẫn đã xử lý. Ghi giờ thành công từng thread. Cho M lỗi mạng lượt sau, M giữ giờ thành công cũ và cảnh báo.
- [ ] Máy bay, đóng tiến trình rồi mở lại. Đọc P/Q/M, kiểm đủ ID, dấu A và từng giờ vừa ghi. Refresh lỗi không đổi giờ.
- [ ] Chạy VI và EN. Giữ phản hồi fake ở trạng thái chờ để thấy loading trước khi trả dữ liệu. Cho một thread có quyền sync thành công với danh sách rỗng và giờ sync mới. Thu hồi quyền IG, mở lại Inbox rồi kiểm D bị ẩn, thông báo thiếu quyền xuất hiện và giờ sync IG không tiến lên. Chụp riêng ba trạng thái để phân biệt loading, rỗng đã sync và thiếu quyền. Kiểm thêm nhãn offline, lỗi và định dạng giờ.

## Chỉ nghiệm thu trên APK chung với quyền thật
- [ ] Ghi Android SHA, SHA256 APK, thiết bị/API, kênh, revision, quyền và nguồn đối chiếu. Lập tập ID thật từ một thread FB và một thread IG trước khi thao tác. Lặp lọc và refresh, rồi đọc lại cache sau restart offline. Chụp trước/sau, che nội dung cá nhân. Chỉ dùng thao tác đọc và đánh dấu trên Inbox. Ca thiếu quyền thật chỉ thực hiện khi có tài khoản/bản cài được owner cho phép.

| Ca, ngôn ngữ | Tập ID kỳ vọng | Tập ID thực tế | Giờ sync trước/sau theo thread | Trạng thái và link bằng chứng |
|---|---|---|---|---|
| Lọc, đánh dấu, refresh và restart · VI/EN | | | | |
| Loading, sync thành công với tập rỗng, thiếu quyền · VI/EN | | | | |
