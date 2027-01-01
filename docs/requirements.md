# Theo dõi yêu cầu F1–F9

> **[Bàn giao TV4 ngày 01/01/2027](handoffs/tv4-2027-01-01.md)** · Minh giao Nghị toàn quyền thao tác thật trên Facebook Page và Instagram Professional của đồ án. Nghị tự quyết nội dung và xác nhận từng đích. Xem biên bản để tra điều kiện UTC, AI và phần việc còn lại của Đạt, Thiện. Quyết định này thay các yêu cầu cũ về việc xin Minh duyệt từng lượt.

Mốc nghiệm thu và bàn giao nội bộ trước đây là **03/12/2026**. Kế hoạch cũ yêu cầu chủ module nộp kết quả kiểm thử trên bản ứng viên ngày 01–02/12. TV4 tổng hợp từng mã cùng revision, bằng chứng và người xác nhận. Nhóm chỉ ghi hoàn thành 100% khi 44/44 mã cam kết đạt và đủ tám nhóm sản phẩm bàn giao. [Taskbrief 24/11–03/12](TaskBrief/W4-W5/week-4-5-taskbrief.md)

Phạm vi hai kênh theo [quyết định ngày 20/11](SocialPilot_Proposal_Java.md#doi-kenh). 44 yêu cầu bắt buộc và 2 Optional. Chưa có tổng nghiệm thu mới trên RC. Main 40c4f808 đã có Room 14 và collector. Reply, Goal và Report còn thiếu kết nối khi chạy. Các dòng dưới theo dõi nghiệm thu, không đo phần trăm code đã viết.

| Mã | Yêu cầu | Trạng thái |
|---|---|---|
| F1.B1 | Kết nối Facebook Page và Instagram Professional qua OAuth — Bắt buộc | Chưa nghiệm thu |
| F1.B2 | Màn hình Kênh của tôi — Bắt buộc | Chưa nghiệm thu |
| F1.B3 | OAuth và vòng đời token — Bắt buộc | Chưa nghiệm thu |
| F1.B4 | Ngắt kết nối và xóa dữ liệu — Bắt buộc | Chưa nghiệm thu |
| F2.B1 | Orchestrator và sub-agent — Bắt buộc | Chưa nghiệm thu |
| F2.B2 | Đủ các bước của từng nhánh — Bắt buộc | Chưa nghiệm thu |
| F2.B3 | Sinh ảnh riêng và template — Bắt buộc | Chưa nghiệm thu |
| F2.B4 | Tiến độ và stream — Bắt buộc | Chưa nghiệm thu |
| F2.B5 | Hủy và cô lập lỗi — Bắt buộc | Chưa nghiệm thu |
| F2.B6 | Nhật ký agent — Bắt buộc | Chưa nghiệm thu |
| F3.B1 | Topic và brief — Bắt buộc | Chưa nghiệm thu |
| F3.N1 | Nhập URL có trích nguồn — Bắt buộc | Chưa nghiệm thu |
| F3.N2 | Nhập topic bằng ảnh — Mở rộng Optional | Chưa nghiệm thu |
| F3.N3 | Share extension — Bắt buộc | Chưa nghiệm thu |
| F3.N4 | Gợi ý topic — Bắt buộc | Chưa nghiệm thu |
| F4.B1 | Duyệt trước khi đăng — Bắt buộc | Chưa nghiệm thu |
| F4.B2 | Preview sửa tay và giới hạn — Bắt buộc | Chưa nghiệm thu |
| F4.B3 | Viết lại đoạn và sinh lại ảnh — Bắt buộc | Chưa nghiệm thu |
| F4.N1 | Lịch sử phiên bản — Bắt buộc | Chưa nghiệm thu |
| F4.N2 | Ba phương án mở đầu — Bắt buộc | Chưa nghiệm thu |
| F4.N3 | Alt text — Bắt buộc | Chưa nghiệm thu |
| F5.B1 | Đăng đa kênh và trạng thái — Bắt buộc | Chưa nghiệm thu |
| F5.B2 | Hàng đợi offline — Bắt buộc | Chưa nghiệm thu |
| F5.B3 | Không đăng trùng — Bắt buộc | Chưa nghiệm thu |
| F5.B4 | Retry và báo lỗi — Bắt buộc | Chưa nghiệm thu |
| F5.B5 | Link bài gốc — Bắt buộc | Chưa nghiệm thu |
| F6.B1 | Inbox hợp nhất — Bắt buộc | Chưa nghiệm thu · Cần bài thật đúng revision và kiểm offline |
| F6.B2 | Đồng bộ comment — Bắt buộc | Chưa nghiệm thu · Đã có worker, cần chứng minh phân trang và chống trùng |
| F6.B3 | Phân loại AI — Bắt buộc | Chưa nghiệm thu · Cần kiểm corpus và permit trước đợt AI có phí |
| F6.B4 | Soạn sửa và gửi trả lời — Bắt buộc | Chưa nghiệm thu · Nghị tự duyệt đích, còn thiếu nối sender và đọc lại |
| F6.B5 | Tự trả lời giới hạn — Bắt buộc | Chưa nghiệm thu · Chưa nối executor và clock, mặc định tắt |
| F6.N1 | Thông báo và mở comment — Mở rộng Optional | Chưa nghiệm thu |
| F7.B1 | Số liệu từng bài — Bắt buộc | Chưa nghiệm thu · Đối chiếu collector với bài thật |
| F7.B2 | Snapshot và đường tăng trưởng — Bắt buộc | Chưa nghiệm thu · Cần các mẫu riêng biệt đúng kỳ |
| F7.B3 | Dashboard — Bắt buộc | Chưa nghiệm thu · Đã nối repository, cần so khớp số liệu thật |
| F7.N1 | Phân tích theo nhóm — Bắt buộc | Chưa nghiệm thu · Kiểm tra phạm vi nhóm và tính tương thích của mẫu |
| F7.N2 | Báo cáo tuần AI — Bắt buộc | Chưa nghiệm thu · Room 14 đã có, thiếu nguồn đúng kỳ và kết nối runtime |
| F7.N3 | Mục tiêu tăng trưởng — Bắt buộc | Chưa nghiệm thu · Có form và schema, thiếu kết nối nguồn và cặp đo |
| F8.B1 | Ít nhất hai nhà cung cấp — Bắt buộc | Chưa nghiệm thu |
| F8.B2 | Kiểm tra và bảo vệ key — Bắt buộc | Chưa nghiệm thu |
| F8.B3 | Chọn model theo tác vụ — Bắt buộc | Chưa nghiệm thu |
| F8.B4 | Token và chi phí — Bắt buộc | Chưa nghiệm thu |
| F8.N1 | Trần ngân sách và dừng agent — Bắt buộc | Chưa nghiệm thu |
| F8.N2 | Provider dự phòng — Bắt buộc | Chưa nghiệm thu |
| F9.B1 | Giao diện VI và EN — Bắt buộc | Chưa nghiệm thu |
| F9.B2 | Dùng offline — Bắt buộc | Chưa nghiệm thu |
