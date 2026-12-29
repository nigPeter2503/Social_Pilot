# Đối chiếu SP066
[Ma trận IG-01–13](api-verification/instagram/verification-manifest.md) và [bàn giao](handoffs/tv4-coordination-sp066-2026-12-18.md) đủ để đề nghị chốt khảo sát #91 theo PR95. IG-01–11 có bằng chứng phản hồi gồm cả lỗi unsupported. Owner xác nhận binding IG-12 và hai mốc T1/T2 ngày 21/11/2026 cho IG-13. Cả hai lần có follower 1 và reach 0. Thiện đã ACK mapping. Không suy ra xu hướng tuần hoặc quyền production từ hai mẫu.

## SP056 và đầu vào SP057
- Mốc main 5f4e1d16 đã có packet #188, Inbox #190, journal #204, Goal Room13 #205 và Reply factory #206. Còn thiếu xác nhận quyền nguồn và kết nối runtime.
- [#191](https://github.com/nigPeter2503/Social_Pilot/pull/191) tại 66eb4bcb đã giải conflict ba locale, CI 4/4 ở lần đọc trước. Cần đối chiếu review đúng commit.
- [#207](https://github.com/nigPeter2503/Social_Pilot/pull/207) tại aa9cf74d đồng bộ giá và kiểm thử runner offline. 1176 JVM đạt. CI cuối chưa xác minh. Fixture 56 nhãn chỉ kiểm định dạng. Chưa gọi model.
- Giữ nguyên 44 ca bắt buộc gồm 19 một phần, 5 bị chặn, 20 chưa kết luận và 0 nghiệm thu. Hai ca tùy chọn tách riêng. Đạt cần nhận kết quả từng ca SP052 trên RC chung, máy thứ hai, video có mốc thời gian và xác nhận trước khi khóa báo cáo.
