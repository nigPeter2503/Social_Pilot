# SP056 → SP057 · phụ lục [ma trận](evidence/sp-056/matrix.json)

Các SHA dưới đây là mốc lịch sử của #208 và các PR liên quan.

Validator verify-sp-056.cjs xác nhận 33 B + 11 N = 44 bắt buộc (19 một phần, 20 chưa kết luận, 5 bị chặn), 2 tùy chọn riêng. RC trống, chưa khóa, nghiệm thu 0.

| Nguồn Git từ 5f4e1d16 | Phạm vi và kết quả |
|---|---|
| aedabbf4 | Khảo sát và delta, không thêm ca đạt |
| faecfa15 | Reply hoàn quota trước transport khi có bằng chứng từ chối |
| e5826240 | Goal cô lập lỗi đọc từng mục |
| c589346b | Report Room13→14, DAO, cleanup và rollback. Tổng chung cả nhánh theo follow-check.log và follow-final-qa/retry.log tại máy TV4 gồm 1150 JVM đạt, lint 0 lỗi 166 cảnh báo. LOW_MEMORY trước khi hoàn tất lượt đầu, chạy lại 24 đạt, 0 lỗi, bỏ qua 1 Goal restart. Hash APK đầu ra chưa xác minh bản cài |
| [#191](https://github.com/nigPeter2503/Social_Pilot/pull/191) 66eb4bcb | Theo hồ sơ TV4, ba locale, CI 4/4 lần đọc trước, chờ review đúng SHA |
| [#207](https://github.com/nigPeter2503/Social_Pilot/pull/207) aa9cf74d | Theo hồ sơ TV4, runner offline 1176 JVM đạt, 56 nhãn chỉ kiểm định dạng, chưa gọi model, chưa biết lỗi/bỏ qua riêng và CI cuối |

Không cộng các lượt khác SHA. Đạt chỉ chuyển từng mã sang báo cáo sau SP052 trên RC chung với quyền thật, đọc lại, hai máy, video và xác nhận. Giữ nguyên receipt.

- Mốc main 5f4e1d16 đã có packet #188, Inbox #190, journal #204, Goal Room13 #205 và Reply factory #206. Còn thiếu xác nhận quyền nguồn và kết nối runtime.
