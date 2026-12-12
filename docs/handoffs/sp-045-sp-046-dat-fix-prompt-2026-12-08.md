# Prompt kiểm lại SP-045 và fix theo review Đạt · 08/12/2026

Tiếp tục Social_Pilot, owner Tô Lãng Nghị (TV4). Đọc CONTRIBUTING/AGENTS, master plan, evidence và các review dưới đây.
Kiểm status/branch/HEAD/main/PR heads/CI hiện hành trước khi sửa; giữ thay đổi người dùng và nhánh lịch sử.
Thực thi kiểm tra và sửa lỗi có bằng chứng, không chỉ lập kế hoạch. Không mặc định mọi checklist dưới đây đã PASS.

## Baseline và trạng thái đã đồng bộ

- Main đã đọc: b5dc95fee71c52e07222c64a8a8c05cc401e19b1, AppDatabase v6. Đọc lại remote trước khi dùng gate.
- SP-045: Social_Pilot-SP045-production / feat/sp-045-production-snapshots. **Source mới đã commit: 51dc09ff48d1691fe2b2fb7ba1b211a046f3df9a**.
  Capture parent/head được Đạt review: cc25866de2518acabdbc6c8c47ae0494d8ff8f5d; source migration v7 trước đó b339ba0.
  HEAD sau đó có thể có commit tài liệu; pin bằng git rev-parse và API PR #119, không gọi cc25866 là head mới mãi.
- Source overlay của lượt kiểm: a0054f89f56bcd6b5dc671da85f1aa735ad31893596c322fd0291f3520cd11e6. Từng source blob trong manifest đã đối chiếu với commit mới.
  Manifest/result capture-time giữ nguyên trạng thái tại lúc chạy; current manifest và publication.json pin source commit mới.
- SP-046: Social_Pilot-SP046-production / feat/sp-046-production-projection, head ee716c1021a08b012bfb5e4d9db1e8488d4934e4,
  source 37055c1b5929a308a26fbd235b471f2a0b4f138e. **Hai P2 chưa được sửa; checkout #127 không đổi ở lượt SP-045 vừa rồi.**
- [Đạt #119](https://github.com/nigPeter2503/Social_Pilot/pull/119#pullrequestreview-6237101861): không có finding code chặn
  trong phạm vi migration v7 đã kiểm. P3 title/body **đã sửa và readback** sang production v7/6→7 tại cc25866.
  Khi push head tiếp theo phải cập nhật source/head/evidence trong body, không tự coi review cũ là review code mới.
- [Đạt #127](https://github.com/nigPeter2503/Social_Pilot/pull/127#pullrequestreview-6237096602),
  [P2 thiếu plan](https://github.com/nigPeter2503/Social_Pilot/pull/127#discussion_r4838199827),
  [P2 cohort](https://github.com/nigPeter2503/Social_Pilot/pull/127#discussion_r4838199841).

## Phần SP-045 vừa làm — cần kiểm lại trước khi mở rộng live

Đã thêm ChannelMetricProvider.verifyFollower, AppContainer.metricAccess và MetricLiveInstrumentedTest.
Probe là thao tác xác minh riêng; ordinary collection vẫn chặn UNVERIFIED. Chỉ phản hồi số hợp lệ theo current
scope/revision/credential/prior capability mới được ghi AVAILABLE. Probe không phải sample T1. Harness tách inventory,
verify, collect, readback; wire phase yêu cầu budget dương; collection identity lưu trước execution để tái dùng.
**POST binding vẫn null/chưa hoàn thiện**, không phải người dùng cần cấp lại quyền Meta.

Kết quả đã chạy trên đúng source: build app/test APK PASS, JVM755/755 (50 suites), lint0 lỗi/73 warning;
API23/API36 mỗi88 ca +2 pha offline/restart PASS, thêm1 inventory QA riêng/API (91 invocations/API).
Analytics75/75, IG/Draft/schema validators PASS. Provider FAKE/MO_PHONG, kể cả namespace API_THAT.
Các số82+2 của source b339ba0 và43+2 của Đạt/API37 là lịch sử/kiểm độc lập, không cộng vào kết quả mới.
Evidence: docs/sp-045-capability-continuation-2026-12-08.md và docs/evidence/sp-045/capability-2026-12-08/.

### Checklist kiểm lại phần vừa làm

- [x] Đối chiếu source blob/APK SHA với manifest; source commit51dc09f khớp cây đã chạy test. Commit tài liệu không thay code.
- [x] Đọc actual logs: [83,5,1,1] mỗi API; inventory QA thêm1/API,0 request,0 Channel. Không lấy QA rỗng làm grant của install thật.
- [ ] Rà contract verifyFollower: gọi trên IO; lỗi đọc DB trước probe/callback, cancel và callback muộn phải có hành vi rõ.
  Kiểm callback không nằm trong Room transaction; không tự tạo sample/attempt T1 từ probe.
- [ ] Bổ sung/đối chiếu ca concurrent probe, cancel trước HTTP và khi callback đến; đổi credential/reference/expiry,
  disconnect/reconnect hoặc permission decision mới trong lúc GET. Kết quả cũ không ghi đè quyết định mới, B/r+1 còn nguyên.
- [ ] Rà temporary probe binding chỉ tồn tại trong explicit verification và pin đúng account/channel/revision/version/token;
  metadata/READ_COMMENTS/Explorer/fixture không được tự promote capability. Giữ timestamp capability UTC theo contract.
- [ ] Rà toàn bộ startup của harness, nhất là SocialPilotApplication.onCreate và WorkManager restore:
  **onCreate hiện có đường enqueue PublishJobWorker cho job chưa xong**. Chứng minh/isolate việc inventory/readback không
  kích hoạt publish hoặc IO ngoài phạm vi trước khi chạy online. Counter providerRequests của client metric không tự
  chứng minh toàn application không có request. Ca QA vừa chạy có queue rỗng; pending-publish case chưa được chứng minh.
- [ ] Test allowlist/budget với thiếu/0/âm/vượt budget, non-GET, host khác, redirect,503/retry; không vượt số request
  đã cho phép. Report phải phân biệt provider operation/attempt với request thật và không chứa token/cursor/secret.
- [ ] Kiểm journal/label: retry và process death giữ collectionId/startedAt/attempt/snapshot; T2 dùng label mới sinh ID mới;
  revision đổi phải dừng so sánh và tạo collection mới. Readback không gửi HTTP hoặc cấp grant.
- [ ] Kiểm lỗi401/permission/network/storage giữ last-good,0/null/reason và diagnostic đúng thứ tự; không trả empty success.
- [ ] Chạy kiểm phù hợp nếu sửa code: Gradle app/JVM/lint/test APK, focused probe/harness rồi production regression API23/API36;
  giữ fresh/mọi1–6→7, editor/queue/post/comment, FK/rollback, cleanup và offline/restart. Ghi số thực chạy/source mới.

Không chỉ đánh dấu checklist theo test cũ: ca nào chưa có coverage phải ghi NOT_RUN hoặc thêm regression có ý nghĩa.
Nếu tìm được lỗi, tái hiện root cause trước, sửa tối thiểu, kiểm lại và cập nhật evidence; không nới guard để có PASS.

## Runtime/live — trạng thái chính xác và bước tiếp

Người dùng xác nhận quyền Meta Developers đã có; không yêu cầu Minh cấp lại ACK chung. Trên Pixel_9 phát hiện install
com.socialpilot.app.manualqa0.1.0, không có package mặc định lúc preflight. Inventory trên install này trả Process crashed;
chưa đọc được current Channel/revision/credential. Chưa xác định nguyên nhân crash, không kết luận token hết hạn/thiếu quyền.
AVD đã được mở read-only, chặn guest TCP bằng proxy local không lắng nghe; không clear/upgrade app gốc hoặc dump secret.
Original userdata giữ nguyên size/mtime. Harness QA v7 chạy được không thay bằng chứng runtime của manualqa.

1. Kiểm lại source/harness theo checklist trên và giải quyết startup side effects trước mọi lượt online.
2. Khôi phục inventory trên đúng package/APK/test APK/signature/schema hiện hành, thu log crash tối thiểu đã che;
   không copy token/Keystore hoặc hardcode install IDs cũ. Chỉ đề nghị đăng nhập lại khi runtime chứng minh cần.
3. Sau current persistence/readback và phạm vi/trần request được cho phép, verify follower rồi collect T1,
   thu T2 thật sau đó; đọc lại sau restart, tính expected độc lập và so actual/coverage/exclusions theo đúng IDs.
4. Nối POST target binding riêng với PublishedPost ownership và từng metric/query/media/version; follower độc lập POST.

**Real verification/T1/T2 NOT_RUN,0 Meta requests.** Không lấy probe/fixture/Meta Explorer làm hai mốc app thật.

## SP-046 / #127: hai P2 phải có regression đỏ → xanh

### P2 1: UUID thiếu frozen plan vẫn thay latest

Files: `RoomAnalyticsSource.resumeProjection/commit`, `Sp045ProjectionCollector.collect`, `SnapshotProjectionInputs.read`, `DurableProjectionPlanner.restore`.

- Tái hiện: tạo projection hợp lệ; resume UUID mới chưa có execution plan hoặc UUID có plan đã bị mất. Hiện collect báo SourceFailure, source đổi thành Refresh rồi commit; mapper cho phép plan null và đọc history không đóng băng, làm UUID mới trở thành latest.
- Sửa: xác thực durable plan trước execution; với durable UUID chưa commit, bắt buộc đọc lại plan hợp lệ trong chính transaction materialize. Không cho thiếu/hỏng plan rơi vào đường cache registration không plan.
- Phân biệt cache registration, durable execution mới và replay đã commit. Replay commit đã tồn tại phải trả payload/UUID cũ, không promote sequence và không bắt tạo lại plan đã hoàn tất. Lỗi provider của một plan hợp lệ vẫn commit lỗi + retained-good theo contract; thiếu plan là lỗi storage/identity, không phải empty success.
- Test: missing UUID, deleted plan, malformed plan, race mất plan giữa collect/materialize; assert không insert commit mới, sequence/latest/payload cũ nguyên vẹn và không HTTP với plan thiếu. Giữ test replay đã commit, valid-plan provider failure, rollback và restart.

### P2 2: background job ngoài cohort chặn follower hợp lệ

Files: `DurableProjectionPlanner.prepareMaterialization`, `RoomAnalyticsSource.materializeAffected`, Snapshot/PublishedPost ownership ports.

- Tái hiện: query follower kênh A có cohort rỗng; background job chứa follower và một PublishedPost ownership đúng A/revision nhưng ngoài cohort. Hook thêm cả job, persist ném `Frozen plan post ownership mismatch`, follower mới không materialize.
- Sửa: chiếu từng job lên từng registered query. Resolve external post sang local PublishedPost dưới current scope trong transaction; chỉ giữ target thuộc cohort/query phù hợp. Giữ nguyên collectionId, startedAt, scope, version, business period và subject attempt references cho phần được giữ. Không biến projection follower thành phụ thuộc một bài ngoài cohort.
- Query không có target liên quan phải được bỏ qua, không tạo execution/commit rỗng. Xử lý các query phù hợp độc lập; giữ ownership guard ở đăng ký plan và materialize. Không nới cohort hoặc mở historical sample window để vượt guard.
- Test: mixed follower+post với cohort rỗng; hai cohort khác nhau cùng kênh; query không có target; foreign/stale/missing ownership; giữ exact IDs cho target liên quan, post-window attempts, B/r+1 và metadata-only hook.

### Gate tích hợp và đầu ra #127

- Chỉ triển khai production 7→8 sau khi main thực sự có v7 của #119, pin exact SHA đó rồi đồng bộ #127.
- Ghép hai head hiện tại có conflict `AppContainer.java` và `docs/handoffs/sp-045-analytics-input.md`; hòa giải giữ wiring hai bên, không chọn nguyên một phía.
- Sau gate, đăng ký cùng AppDatabase/socialpilot.db, export8; kiểm fresh và mọi 1–7→8 qua builder thật, editor/queue/Snapshot, hai P2 trên, exact refs, hooks sau commit, cleanup/retention và consumer.
- Cập nhật body đúng source `37055c1`/head mới; không lấy 27 candidate cases hoặc ACK cũ làm nghiệm thu production/live.


## Thứ tự và đầu ra

Ưu tiên kiểm lại SP-045 source51dc09f, sửa các lỗi được chứng minh và hoàn thiện runtime follower. Hai P2 #127 có thể sửa
candidate riêng trước gate, nhưng không tự merge #119 hoặc đăng ký production7→8 trước main có v7 và pin exact SHA.
Giữ14 rootv6/exports1–6 và toàn editor/queue/Snapshot; không TTL mới, không runtime analytics DB thứ hai.

Bàn giao root cause/diff/source SHA, lệnh/expected/actual/log/test counts và phần NOT_RUN; current manifests/plan/PR body
phải cùng revision, lịch sử capture giữ riêng. CI của cc25866/ee716c1 không thay CI head mới. Không tự đóng issue/merge;
không mở rộng SP-048 goal write, SP-047 UI hoặc báo cáo AI.
