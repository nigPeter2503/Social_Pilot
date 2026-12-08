**Publication update:** source commit **b339ba01c586874d773b83dd944e5e71fb1ba0c9** now pins the tested Android tree. User authorized push and short review comments; CI for the new PR head must be read separately. Capture-time manifests/results remain historical evidence.

# Draft cập nhật #119 và bàn giao · 08/12/2026 · CHƯA GỬI

Tiêu đề đề xuất: **feat(analytics): register shared Snapshot production v7 [SP-045]**

Refs#47. Theo ACK Đạt, đăng ký bốn bảng Snapshot/DAO và migration6→7 trên AppDatabase/socialpilot.db, export v7;
giữ14 root v6/exports 1–6/editor/queue/PublishedPost/comment. Builder production kiểm fresh và từng1–6→7.
POST ownership/revision và definition/sample/attempt giữ cùng transaction; cleanup A/r mọi namespace giữB/r+1/definitions.

Source commit **b339ba01c586874d773b83dd944e5e71fb1ba0c9**, capture-time overlay **52846e65c0be422510f7ab9ef996581925741527d832832a5468fccacafd1d56**; source đã commit như trên.
Khi chuẩn bị commit/publish, pinSHA mới khớp [source-manifest](evidence/sp-045/production-v7-2026-12-08/source-manifest.json);
CI4/4 tại131da6c là published-head cũ, CI cây mới NOT_RUN. New local:755 JVM, lint 0 errors / 73 warnings;
API23/API36 mỗi 82+2 PASS FAKE; analytics75/IG/Draft/schema validators PASS.0 Meta requests, T1/T2 NOT_RUN.
[Evidence](sp-045-production-v7-2026-12-08.md). Production v8 không nằm trong diff này.

## Draft comment Đạt/Thiện

@dat532006 @PhuocThien06: SP-045 đã triển khai local production6→7 theo ACK, schema/export/builder và các đường1–6→7
đã kiểm API23/API36, giữ editor/queue/post/comment. Source/diff và bằng chứng ở trên. Nhờ review revision production mới
về FK/index/atomic write/retired cleanup,0/null/reason và seam consumer. Sau quy trình publish/review/merge được cho phép,
pin exact main v7 SHA cho #127; không cần cấp lại slot và chưa kết luận hoàn tất ticket.

## Draft comment Minh

@nigPeter2503: persistence/readback v7 local đã kiểm bằng FAKE. Nhờ bàn giao current Channel/revision/API version và
READ_FOLLOWER_COUNT; POST thêm local target ownership đúng install và READ_POST_METRICS theo từng metric/query/media/version.
Không gửi secret vào comment. Follower độc lập POST. T1/T2 vẫn NOT_RUN đến khi có quyền và phạm vi/số request live được duyệt.

Không push/comment/request review/merge/đóng issue trong phiên này. Các draft07/12 dưới đây giữ làm lịch sử.

---

# SP-045 · Bản nháp cập nhật PR #119 · 07/12/2026

CHƯA GỬI. Head local sẽ bao gồm commit tài liệu sau source đã kiểm f6abcf6fd197e9e33ca12e05cc04c5482f80c07e.

## PR body đề xuất

Refs #47. Candidate Snapshot đã đồng bộ main b5dc95fee71c52e07222c64a8a8c05cc401e19b1,
bảo toàn production AppDatabase v6, migrations 1→2→3→4→5→6, editor/comment/Channel/publish queue.
Slot5→6 thuộc SP-026/#126. Proposal6→7 nằm trong test-only candidate, chưa có ACK và không đăng ký production.

Candidate7 giữ nguyên đủ14 entity root v6 +4 bảng Snapshot. Migration từ từng root1–6, rollback và queue
readback được kiểm mới. FrozenMetricCollection nhận exact query/scopes/jobs/definitions/namespace, gọi
coordinator/store chung; giữ collection identity, retained-good và references attempt của từng subject,
kể cả execution sau requestedEnd. Kỳ nghiệp vụ không bị đổi thành khoảng đọc query; query commit UUID
vẫn là trách nhiệm SP-046. Có proposal/collector patch riêng cho #127, không chép #127 vào PR này.

Source đã kiểm: f6abcf6fd197e9e33ca12e05cc04c5482f80c07e. Build app/test APK PASS;
JVM 755/755,50 suites,0fail/error/skip; lint 0 lỗi/73 cảnh báo. API23/API36 mỗi API 80/80 ca + 2/2 pha
offline/force-stop PASS. Analytics75/75, Instagram mock/sanitized và Draft validators PASS.
Provider FAKE/MO_PHONG; 0 Meta requests. Full UI/combined projection/production Snapshot/live T1/T2 NOT_RUN.

Gate: Đạt pin base/owner/version/tables/order (combined hay sequential); sau đó Nghị đăng ký production
và kiểm all upgrades/readback. #127 cần rebase v6, durable frozen planner, exact attempt refs trong query
commit transaction và hooks/retention. Minh pin grant/target/revision/API version; live cần ủy quyền thử riêng.
Default collector/subscription giữ DEPENDENCIES_UNAVAILABLE; không dùng candidate để đóng #47.

Evidence: docs/sp-045-production-continuation-2026-12-07.md; docs/sp-045-current-verification.json;
docs/sp-045-file-manifest.json; docs/handoffs/sp-045-analytics-input.md#continuation-2026-12-07.
CI4/4 trên head remote cũ bfa61be không là CI của head local mới. Cần hai human approvals cho cây công bố.

## Nhờ Đạt chốt ACK schema (bản nháp, chưa gửi)

@dat532006: Nhờ Đạt xác nhận slot Snapshot/projection trên base **b5dc95fee71c52e07222c64a8a8c05cc401e19b1**,
production **v6**, slot 5→6 đã thuộc SP-026/#126. Đề xuất một lượt **6→7** do Nghị triển khai, phạm vi4 bảng
Snapshot + analytics_projection_commits của #127 trên cùng AppDatabase; hoặc Đạt pin hai lượt nối tiếp
và owner từng lượt. Nhờ ghi rõ base SHA, owner, source→target, bảng/FK/index, thứ tự tích hợp #119/#127,
retention/cleanup và reviewer. Candidate7 hiện chỉ có Snapshot +14 roots v6; chưa phải combined/production.
Nếu base/slot đã đổi, nhờ ghi SHA/version mới. Xác nhận phía brief/editor của Thiện không được coi là ACK slot.

## Nhờ Đạt/Thiện review sau công bố (bản nháp, chưa gửi)

@dat532006 @PhuocThien06: Nhờ review cây mới dựa main v6 và source **f6abcf6**:
upgrade1–6→candidate 7, queue/editor preservation, rollback, ownership/reconnect/revision/namespace,
Worker replay/deadline/cancel và bridge retained-good/subject-attempt. Hai API đều80+2 PASS, HTTP FAKE;
production Snapshot và T1/T2 chưa chạy. Nhờ Thiện đối chiếu consumer handoff, Đạt chốt slot/base/order.
Patch collector #127 là proposal riêng chưa compile/runtime; cần review exact references/retention/hooks
khi ghép schema chung. Chưa xin đóng issue/nghiệm thu production chỉ dựa candidate.

---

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
