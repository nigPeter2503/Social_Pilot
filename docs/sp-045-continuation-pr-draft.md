# Draft PR · SP-045

## Bản soạn hiện hành · 01/12/2026

Refs #47. Main đã fetch `8f1438f8`, production v5; #88/#89/#87 đã merge. Candidate `a56ea01` được ghép main, giữ production builder/comment/editor/Channel/AI và thêm PostOwnership qua repository SP-041 trên cùng Room transaction. Proposal 5→6 nằm trong test database riêng cùng export, không tự cấp slot. Đã chuẩn bị regression upgrade từ v1–v5, giữ dữ liệu post/comment/checkpoint, rollback, reconnect và Worker/Room.

Kiểm chứng mới, kết quả từng môi trường và gate tại [evidence 01/12](sp-045-production-continuation-2026-12-01.md). Source đã kiểm/commit `438fa9b`; cập nhật PR #119 và nhờ Đạt/Thiện review theo yêu cầu tiếp theo của người dùng. Không còn blocker thiếu PublishedPost production; còn ACK slot Snapshot, đăng ký production, grant từng operation/metric và T1/T2. Execution subject không thay commit projection SP-046.

## Bản soạn lịch sử · 30/11/2026

Tiêu đề: `feat(analytics): persist snapshot candidate and bind follower collection [SP-045]`

Refs #47. Tiếp nối #88 đã merge, từ main `81b46d0`; runtime `23cf3c6`, harness test cuối `36dfa5e` sửa chờ WorkManager độc lập với thứ tự query. Nhánh `feat/sp-045-production-snapshots`. Chưa đăng PR hoặc yêu cầu review.

SnapshotDao trước đây chỉ có implementation trong RAM ở test. Bản này thêm entity/SQL DAO/Room adapter và DDL chưa gán version, giữ replay/partial retry/last-good, đọc history nhất quán và chặn stale writes cùng transaction với Channel. Follower binding dùng credential/capability/API version đúng Channel; auth diagnostic được commit trước khi cập nhật reconnect. Thêm periodic trigger 24 giờ đi chung chain refresh, durable dispatch identity và hook SP-024 cancel/await/cleanup đúng revision, giữ AI/image/ledger/publish hooks.

**Giới hạn cần review rõ:** AppDatabase production vẫn v4, chưa đăng ký Snapshot vì chưa có slot riêng. Default app vẫn DEPENDENCIES_UNAVAILABLE; không mở collector bằng database prototype. POST chưa bật khi thiếu PublishedPost/grants. T1/T2 thật vẫn NOT_RUN. #113 dành đề xuất slot SP-041, không cấp slot SP-045. Không đóng #47 bằng PR candidate này.

Kiểm chứng local: build app/androidTest, 428 JVM/35 suite, lint 0 lỗi/8 warning; Room candidate 14 và FAKE binding 4 ca đạt API37; Worker 5 ca thường lệ đạt, hai kịch bản restart/offline 4 invocation đạt; Room process-death/offline readback đạt. Analytics75/Facebook55/Instagram validators/Draft fixture đạt. Full suite mới 96 PASS/4 FAIL/3 skip; main nguyên bản 77 PASS/4 FAIL/3 skip, cùng bốn method lỗi (hai tương tác SampleRepository/WorkManager, hai Espresso API37 InputManager); SampleRepository cô lập 3/3 PASS. API23/36 và migration/live production chưa chạy.

Review dự kiến Đạt + Thiện theo brief và CONTRIBUTING, khác tác giả; chưa có approval/CI cho nhánh này. Đề nghị kiểm registry/period key/FK/rollback, candidate DDL/ownership, cleanup cùng r, gate schema và mapping query commit SP-046. [Evidence](sp-045-production-continuation-2026-11-30.md) và [handoff](handoffs/sp-045-analytics-input.md#persistence-candidate-2026-11-30).
