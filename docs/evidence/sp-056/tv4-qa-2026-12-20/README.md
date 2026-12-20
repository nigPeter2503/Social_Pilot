# SP-056 · Bằng chứng QA TV4 đã đối chiếu ngày 20/12/2026

SP-057 và SP-058 có thể tra [supplement.json](supplement.json) để lấy đúng SHA công bố, SHA nguồn chạy và phạm vi từng kết quả. Các lượt kiểm chạy trên các ứng viên riêng và dùng chúng ở mức QA.

| Evidence | Hạng mục | Kết quả đối chiếu | Còn thiếu để nghiệm thu |
|---|---|---|---|
| E095 | F6.B1, F6.B4, F9.B2 | Inbox main qua 12 lượt API36, gồm đọc lại cache fixture sau khi PID đổi. Hai ca Composer qua, chuyển từ FB r1 sang IG r2 đúng scope và chặn gợi ý/duyệt khi thiếu authority. | Cache thật trên đúng bản cài Samsung, quyền hiện tại theo kênh, gửi và đọc lại đúng comment. |
| E096 | F7.N3 | Hồi quy API36 ghép sai request: 50% ở tập S1 và 125% ở S2. Reader từ chối ghép chéo, cache S2 và nguồn baseline/actual giữ đúng. Log xanh ghi 6 ca store và 2 lượt phục hồi sau process death. | Metric thật, slot schema và ca SP-049 tạo/sửa/đọc trên app tích hợp. |
| E097 | F6.B3, F6.B4, F6.B5, F7.N2 | 8 lượt diễn tập, gồm 4 phân loại, 2 reply nháp, 2 báo cáo đủ/thưa. Chốt tiền qua ledger mô phỏng. 0 lượt gọi provider, 0 USD thật, 0 reply gửi. | Model, giá và nhãn chuẩn từ Đạt, nguồn thật theo kỳ, quyền kênh và ca kiểm trên RC chung. |
| E098 | SP-052/E01, F1.B1 | Minh báo 2/2 callback OAuth quay lại đúng app và hiển thị đúng kênh trên Samsung, APK debug và backend Render cùng nguồn `72c31abe`. | Gắn kết quả vào RC chung và kiểm các phần E01 còn thiếu. [SP-052](https://github.com/nigPeter2503/Social_Pilot/issues/54#issuecomment-7882378406) · [SP-053](https://github.com/nigPeter2503/Social_Pilot/issues/55#issuecomment-7882349938) |
| E099 | F6.B1, F9.B2 | Trên cùng APK Samsung, FB và IG đều ở revision 1, quyền đọc `UNVERIFIED`, Room chưa có truy vấn hoặc dòng cache. | Tạo truy vấn đầu tiên, xác nhận quyền đọc và kiểm đồng bộ rồi đọc offline. [Preflight #44](https://github.com/nigPeter2503/Social_Pilot/issues/44#issuecomment-7882498977) |

E095 đối chiếu hai nhóm fixture với các bộ đếm riêng. Ca Inbox main không có bộ đếm provider toàn app. E096 dùng SHA của bản có mã hồi quy để truy log. Log đỏ ghim bản trước sửa, log xanh mang SHA checkout gốc từ runner. E097 dùng 4 ca calibration bằng output mô phỏng. Kết quả này kiểm đường chấm và ledger, còn đánh giá chất lượng model chờ chạy thật theo protocol đã duyệt.

[Biên nhận Samsung](samsung.json) tách kết quả callback khỏi bước kiểm đầu vào Inbox.

**E100** ghi lượt đọc thật sau khi cấp lại OAuth trên máy ảo API 37. Một bài Facebook và một bài Instagram đều đồng bộ đủ 4 bình luận, checkpoint `COMPLETE`, quyền `READ_COMMENTS=AVAILABLE`. Sau khi mở lại tiến trình khi ngắt mạng, cả hai vẫn đọc được đúng 4 bình luận đã lưu với 0 GET. Lượt đầu đã xác minh quyền và lưu bài, nhưng đồng bộ dừng do kích thước trang vượt giới hạn. Lượt chạy lại dùng giới hạn sẵn có của app và giữ đúng hai bài đã xác minh. Kết quả dùng cho F6.B1 và F9.B2 ở mức QA trên máy ảo. [Biên nhận E100](emulator.json)

Chạy `node docs/verify-sp-056.cjs` và `node docs/evidence/sp-056/tv4-qa-2026-12-20/verify.cjs` từ checkout #153. Có thể truyền ba đường dẫn checkout theo thứ tự #149, #150, #151 để so byte của các hiện vật lịch sử với commit công bố. Ma trận có 44 mục bắt buộc, 2 optional, 0 đạt chính thức. RC chưa khóa và video chưa quay.
