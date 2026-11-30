# Draft PR · SP-045

Tiêu đề: `feat(analytics): persist snapshot candidate and bind follower collection [SP-045]`

Refs #47. Tiếp nối #88 đã merge, từ main `81b46d0`; runtime `23cf3c6`, harness test cuối `36dfa5e` sửa chờ WorkManager độc lập với thứ tự query. Nhánh `feat/sp-045-production-snapshots`. Chưa đăng PR hoặc yêu cầu review.

SnapshotDao trước đây chỉ có implementation trong RAM ở test. Bản này thêm entity/SQL DAO/Room adapter và DDL chưa gán version, giữ replay/partial retry/last-good, đọc history nhất quán và chặn stale writes cùng transaction với Channel. Follower binding dùng credential/capability/API version đúng Channel; auth diagnostic được commit trước khi cập nhật reconnect. Thêm periodic trigger 24 giờ đi chung chain refresh, durable dispatch identity và hook SP-024 cancel/await/cleanup đúng revision, giữ AI/image/ledger/publish hooks.

**Giới hạn cần review rõ:** AppDatabase production vẫn v4, chưa đăng ký Snapshot vì chưa có slot riêng. Default app vẫn DEPENDENCIES_UNAVAILABLE; không mở collector bằng database prototype. POST chưa bật khi thiếu PublishedPost/grants. T1/T2 thật vẫn NOT_RUN. #113 dành đề xuất slot SP-041, không cấp slot SP-045. Không đóng #47 bằng PR candidate này.

Kiểm chứng local: build app/androidTest, 428 JVM/35 suite, lint 0 lỗi/8 warning; Room candidate 14 và FAKE binding 4 ca đạt API37; Worker 5 ca thường lệ đạt, hai kịch bản restart/offline 4 invocation đạt; Room process-death/offline readback đạt. Analytics75/Facebook55/Instagram validators/Draft fixture đạt. Full suite mới 96 PASS/4 FAIL/3 skip; main nguyên bản 77 PASS/4 FAIL/3 skip, cùng bốn method lỗi (hai tương tác SampleRepository/WorkManager, hai Espresso API37 InputManager); SampleRepository cô lập 3/3 PASS. API23/36 và migration/live production chưa chạy.

Review dự kiến Đạt + Thiện theo brief và CONTRIBUTING, khác tác giả; chưa có approval/CI cho nhánh này. Đề nghị kiểm registry/period key/FK/rollback, candidate DDL/ownership, cleanup cùng r, gate schema và mapping query commit SP-046. [Evidence](sp-045-production-continuation-2026-11-30.md) và [handoff](handoffs/sp-045-analytics-input.md#persistence-candidate-2026-11-30).
