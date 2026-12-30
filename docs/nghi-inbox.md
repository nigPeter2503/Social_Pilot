# SP041/042 · F6.B1 và F9.B2

## Fixture trên gói QA sạch
Nạp FB r2 bài P với A chưa xử lý và B đã xử lý, bài Q với C chưa xử lý. IG r1 media M có D đã xử lý. Giờ sync P/Q/M lần lượt 09:01/09:02/09:03 +07 ngày 07/12/2026. Đối chiếu tập ID, bỏ lọc giữa các bước.

- [ ] Mở Inbox thấy A B C D. FB trả A B C, IG trả D. P trả A B, Q trả C, M trả D.
- [ ] Đã xử lý trả B D, chưa xử lý trả A C. FB + P + chưa xử lý trả A. Q + đã xử lý rỗng.
- [ ] Đánh dấu A đã xử lý, dòng biến khỏi bộ lọc chưa xử lý của P. Toàn bộ đã xử lý trả A B D.
- [ ] Refresh hai lần cùng payload, mỗi ID đúng một dòng, A vẫn đã xử lý. Ghi giờ thành công từng thread. Cho M lỗi mạng lượt sau, M giữ giờ thành công cũ và cảnh báo.
- [ ] Máy bay, đóng tiến trình rồi mở lại. Đọc P/Q/M, kiểm đủ ID, dấu A và từng giờ vừa ghi. Refresh lỗi không đổi giờ. Lặp VI và EN, kiểm nhãn offline, lỗi, rỗng và thời gian theo locale. Thu hồi quyền IG trong fake, D biến mất kể cả sau mở lại.

## Chỉ nghiệm thu trên APK chung với quyền thật
- [ ] Ghi SHA, thiết bị, revision và quyền. Chép cặp channel/post/comment cùng giờ sync từ nguồn độc lập cho FB và IG, lập tập ID thực theo từng bộ lọc trước khi chạy lại các bước trên. Chụp trước/sau hai lần refresh và restart offline, che nội dung cá nhân. Không gửi reply. Thiếu quyền hoặc thiếu thread thì ghi chặn.
