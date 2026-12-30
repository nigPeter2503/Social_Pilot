# SP056 → SP057 · phụ lục [ma trận](evidence/sp-056/matrix.json)

Validator verify-sp-056.cjs xác nhận 33 B + 11 N = 44 bắt buộc (19 một phần, 20 chưa kết luận, 5 bị chặn), 2 tùy chọn riêng. RC trống, chưa khóa, nghiệm thu 0.

## Đối chiếu PR theo từng task · 30/12/2026

Kiểm thử dưới đây thuộc từng head và từng gói QA. Kết quả GitHub Actions của head được dẫn riêng. Các ca offline dùng dữ liệu mô phỏng.

| PR / task | Head hoặc nguồn đối chiếu | Đầu ra và kiểm chứng |
|---|---|---|
| [#215 · SP-050](https://github.com/nigPeter2503/Social_Pilot/pull/215) | [`f38a1e56` · CI](https://github.com/nigPeter2503/Social_Pilot/commit/f38a1e56f4fb0eca6f64a8d612ea0c2e4cf763b4/checks) | Room 13→14 lưu channel/revision trên report để dọn cả report có toàn bộ mẫu bị loại. Ca hồi quy thất bại trên mã cũ rồi đạt sau sửa. JVM 1.150 đạt. API 37 đạt 7 ca Report và 11 ca migration/lifecycle. Ca restart bỏ qua trong lượt thường đã đạt với seed/dừng tiến trình/recover riêng. |
| [#191 · SP-046](https://github.com/nigPeter2503/Social_Pilot/pull/191) | [`8fbff6a3` · CI](https://github.com/nigPeter2503/Social_Pilot/commit/8fbff6a3e78d31f43ccc954ca475b1e6e8cc5b54/checks) | Follower trả 500 sau khi đã xếp job bài, kết quả Refresh vẫn tính job đã xếp. Ca hồi quy thất bại trên mã cũ rồi đạt sau sửa. JVM 1.154 đạt. API 37 đạt 18 ca binding bài, 9 ca follower recovery và 2 ca UI, thêm giao thức restart seed/dừng tiến trình/recover riêng đã đạt. |
| [#212 · SP-042](https://github.com/nigPeter2503/Social_Pilot/pull/212) | [`5d79ebd4` · CI](https://github.com/nigPeter2503/Social_Pilot/commit/5d79ebd47519ba4cee11d128588c47296088d5bf/checks) | Checklist có ID trùng giữa FB/IG, loading, rỗng và thiếu quyền VI/EN, kèm mẫu ghi tập ID và giờ sync. Chờ APK chung và hai thread thật. |
| [#214 · SP-048](https://github.com/nigPeter2503/Social_Pilot/pull/214) | [`673490c0` · CI](https://github.com/nigPeter2503/Social_Pilot/commit/673490c0362c7525dbce2f8ddb8d3a3829b7fd48/checks) | Chạy lại 12 ca Goal/form offline API 37 với APK khớp receipt. Chờ baseline và current thật cho cùng scope, revision và định nghĩa follower. |
| [#207 · SP-043](https://github.com/nigPeter2503/Social_Pilot/pull/207) | [`0f5c5b76` · CI](https://github.com/nigPeter2503/Social_Pilot/commit/0f5c5b763a40f09451796c441cd1feaa4e722354/checks) | Validator corpus v3 đạt, gồm 56 ID classifier và 4 ID chỉ kiểm an toàn. Corpus classifier chưa có nhãn chuẩn Khen và Spam. Chờ chốt tiêu chí 60/60 theo TaskBrief, permit đúng tập và reply đọc lại trên hai kênh. |
| [#210 · SP-066](https://github.com/nigPeter2503/Social_Pilot/pull/210) | [`d5f440de` · CI](https://github.com/nigPeter2503/Social_Pilot/commit/d5f440de87c7aa1c42e5e8f36ad118416a759770/checks) | Đối chiếu IG-01–13, gồm giờ hai mốc theo xác nhận owner. Đủ để trình chốt khảo sát. Quyền nguồn và snapshot production chờ tích hợp. |
| [#211 · SP-056](https://github.com/nigPeter2503/Social_Pilot/pull/211) | [Head hiện hành](https://github.com/nigPeter2503/Social_Pilot/pull/211/commits) · [CI](https://github.com/nigPeter2503/Social_Pilot/pull/211/checks) | Validator ma trận và đối chiếu mã phiếu quay. Chờ common RC, SP-052 và ký xác nhận hai máy. |

Hai gói code đã đối chiếu SHA256 của app APK và test APK với bản cài. Lint trên mỗi head có 0 lỗi và 166 cảnh báo. Giữ riêng ca restart thực hiện theo hai giai đoạn và các lượt kiểm fixture trước đó.

## Điều kiện bàn giao sang SP-057

| Bên bàn giao | Cần có trên cùng bản RC |
|---|---|
| Minh | Android SHA, backend SHA, JAR hash, HTTPS/callback và quyền trên đúng account/kênh. |
| Thiện | APK/hash/signer, kết quả cài mới và nâng cấp, hai máy có xác nhận, video mở lại được với mốc giờ theo từng mã. |
| Đạt | Kết quả SP-052 cho những ca liên thông, phục hồi, migration và bảo mật; bằng chứng module thuộc phạm vi phụ trách. |
| Nghị | Đối chiếu 44 mã với kết quả thật, liên kết từng receipt và phiếu quay, ghi rõ mã bị chặn. Giữ 2 ca tùy chọn riêng và lấy giờ thực từ người thực hiện. |

[SP-052](https://github.com/nigPeter2503/Social_Pilot/issues/54) · [SP-056](https://github.com/nigPeter2503/Social_Pilot/issues/58) · [SP-057](https://github.com/nigPeter2503/Social_Pilot/issues/59) · [Phiếu quay hai máy](nghi-video.md)

## Bằng chứng lịch sử

Các SHA dưới đây là mốc lịch sử của #208 và các PR liên quan.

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
