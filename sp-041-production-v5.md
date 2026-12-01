# SP-041 production Room v5

- [x] Đối chiếu remote #87, main v4 và bàn giao #113; giữ checkout sạch ban đầu.
- [x] Ghép main, giữ assets/BOM/fixture/processor và chuỗi schema v1–v4.
- [x] Thêm migration 4→5, export bằng Room và nối repository/Worker qua production builder.
- [x] Kiểm migration mọi version, bảo toàn dữ liệu và hành vi Room/cleanup/restart.
- [x] Chạy assembleDebug, testDebugUnitTest, lintDebug, assembleDebugAndroidTest; PASS trên API 23/36.
- [x] Ghi gate Meta live riêng từng provider (NOT_RUN do thiếu grant/target), cập nhật verification và PublishedPost handoff, soạn trả lời Đạt.

Không merge PR, đóng #43 hoặc đăng comment GitHub. Kết quả cũ/candidate/skip không được tính PASS production hiện tại.
