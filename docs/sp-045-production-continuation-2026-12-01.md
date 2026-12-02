# SP-045 · Tiếp tục production trên main v5 · 01/12/2026

Owner Tô Lãng Nghị (TV4). Worktree `Social_Pilot-SP045-production`, branch `feat/sp-045-production-snapshots`.
Candidate đầu vào sạch `a56ea013c36ff3ccbd2ba03ac40672df20e3582f`; runtime cũ `23cf3c6` được tái sử dụng.
Fetch mạng thành công và `ls-remote` xác nhận main **`8f1438f8a1a861d5bfd79a92b260ddc2e581ede5`**; baseline người dùng không đổi.
Source sau kiểm chứng được commit tại **`438fa9b106bde7d9132917bf7ab4c13eec4c9993`**, đã tích hợp ancestry main và kiểm Git tree giữ nguyên cây được kiểm. Manifest hiện hành pin source này; JSON kết quả thiết bị giữ trạng thái working tree tại lúc thu bằng chứng. Theo yêu cầu tiếp theo của người dùng, gói được chuẩn bị push/cập nhật PR #119 và nhờ Đạt/Thiện review. Hồ sơ 30/11 là lịch sử, không dùng số test cũ làm kết quả mới.

## Diff đã thực hiện

- Ghép main mới; giải quyết conflict AppContainer bằng cách giữ `AppDatabase.open()`, CommentRoomStore, `publishedPosts`, comment Worker/cleanup, editor, Channel và AI của main cùng conditional Snapshot collector/retirement hook đã có. AppDatabase production vẫn v5, exports v1–v5 và migrations 1→2→3→4→5 khớp main.
- `RoomPostOwnership` dùng repository/DAO SP-041 trên chính AppDatabase của transaction Snapshot, kiểm cả namespace và scope hiện hành. Không còn giả định thiếu PublishedPost production. Không hardcode UUID của install khác.
- Sau reconnect, lookup cũ chưa được cấp quyền: caller gọi ownership GET/import/revalidate của SP-041 ở revision mới trước collection. Root giữ local ID, snapshot revision cũ vẫn bị chặn. Test kiểm root khác kênh, namespace khác, invalidation giữa sample và attempt gây rollback.
- Candidate test ghép **toàn bộ root v5** với bốn bảng Snapshot; `PROPOSED_5_6` chỉ nằm trong androidTest. Room processor export `SnapshotCandidateDatabase/6.json` riêng, không tạo `AppDatabase/6.json`. Kiểm migration thực qua Room candidate, giữ PublishedPost/comment/query/checkpoint/membership v5, rollback DDL khi migration lỗi.
- Follower binding hỗ trợ Page grant legacy thiếu graphApiVersion bằng v27.0 theo SP-022/SP-018; version tường minh vẫn phải khớp. READ_COMMENTS không cấp READ_FOLLOWER_COUNT/READ_POST_METRICS. Post target thiếu không chặn follower đã có grant.
- Worker dùng DAO Room thật được kiểm riêng với provider mô phỏng; giữ retry deadline và collection identity qua reopen. Các ca WorkManager/ngắt/restart mô phỏng cũ được chạy lại khi phù hợp.

## Quyết định schema còn thiếu

Đã đọc `CONTRIBUTING.md`, taskbrief TV4 W2–3/W4–5, contract Room/social/analytics, handoff SP-041 và SP-046 trên main.
GitHub read-only: comments #47/#88/#87/#113 và reviews #88/#113 không có ACK cấp Snapshot 5→6.
[Handoff Đạt](https://github.com/nigPeter2503/Social_Pilot/pull/87#issuecomment-7283247653) chỉ cấp **4→5 cho SP-041**;
[bàn giao 01/12](https://github.com/nigPeter2503/Social_Pilot/pull/87#issuecomment-7307335278) tiếp tục tách slot Snapshot/quyền metric.

**Đạt/Thiện cần xác nhận** source v5, target v6 hoặc thứ tự mới nếu có module khác giữ lượt; owner, base SHA, thứ tự merge/FK và phạm vi projection SP-046. Chưa tự cấp slot. Sau ACK, chuyển proposal vào AppDatabase, đăng ký bốn entity + `snapshotQueries()`/`snapshotChannels()`, thêm migration vào `open()`, export production rồi kiểm fresh và mọi upgrade. Default collector/daily subscription chưa bật khi gate chưa đủ.

## Kiểm chứng build/JVM/lint

JDK Temurin 21.0.13+9, Gradle 8.13 offline, Android compile/target 36, min23, Room 2.8.5. APK app và androidTest build đạt. **732/732 JVM, 48 suite, 0 failure/error/skip**; lint **0 lỗi/9 warning**. Analytics validator **75/75**, Instagram và Draft validators PASS. Các số này từ lượt chạy 01/12 trên cây đã ghép main, không phải số 428 ngày 30/11.

Lệnh từ `android`: `gradlew.bat --offline --no-daemon --console=plain :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest`. Harness dùng API24+ lộ khi chạy API23 (`List.stream`, `Map.getOrDefault`, Comparator helpers và `List.sort` trong SimulatedSnapshotDao dùng chung). Đã thay bằng vòng lặp/get/comparator và Collections.sort tương thích, giữ nguyên assertions/thứ tự/minSdk; JVM được chạy lại sau sửa fixture. [Build cuối](evidence/sp-045/continuation-2026-12-01-build.txt). Hai log đỏ: [stream/getOrDefault](evidence/sp-045/continuation-2026-12-01-api23-harness-red.txt), [fixture Comparator](evidence/sp-045/continuation-2026-12-01-api23-worker-red.txt). Đây là lỗi test harness/fixture đã sửa, không gán thành lỗi production baseline. Không dùng lỗi UI API37 lịch sử làm kết quả lượt này.

## Kiểm chứng thiết bị API23/36

Thiết bị `emulator-5590` API23 và `emulator-5592` API36. **Mỗi API 68/68 PASS, 0 fail/skip**, cộng **2/2 pha Room offline process-death PASS** = **70 invocation/API**. Không sửa install live API37 `emulator-5554`. Provider trong các ca candidate/binding/Worker là **MO_PHONG/FAKE**, dù có ca kiểm namespace API_THAT; không phải dữ liệu Meta thật. [Log API23](evidence/sp-045/continuation-2026-12-01-api23.txt) · [Log API36](evidence/sp-045/continuation-2026-12-01-api36.txt) · [Kết quả JSON](evidence/sp-045/continuation-2026-12-01-results.json) · [Manifest hash nguồn](sp-045-file-manifest.json).

| Nhóm ca, mỗi API | Kết quả | Phạm vi chứng minh |
|---|---|---|
| SnapshotRoomDeviceTest | 18/18 | Fresh candidate v6; từ v1/2/3/4/5 qua chain thật đến v5 rồi proposal 5→6, Room validate; giữ draft IDs/NULL/UTC/sequence, Channel/Brief/version/approval và cả bốn bảng v5; FK/dedupe/source/period/last-good/atomic rollback/cleanup/reconnect/reopen. Một method lặp đủ năm đường upgrade. |
| ChannelMetricBindingDeviceTest | 7/7 | Scoped credential/capability/version; follower 0/replay, 401 diagnostic trước REAUTH, grant comment không cấp metric, post thiếu root không chặn follower và Page version legacy. Transport FAKE. |
| MetricRoomWorkerDeviceTest | 2/2 | Worker thật + Room candidate + provider mô phỏng; retry deadline/collection/attempt bền qua reopen; replay không gọi lại provider, reconnect chặn Work input revision cũ. |
| MetricWorkDeviceTest (chọn năm ca không cần phase ngoài) | 5/5 | WorkManager manual/daily durable identity, retry/deadline/input period, cancel running/queued revision và giữ B/r+1. Store của nhóm này là RAM mô phỏng, không gộp thành bằng chứng Room. |
| Builder/migration production và hồi quy main | 36/36 | CommentMigration 5 + BriefMigration 4 + EditorPersistence 5 + ChannelRepository 20 + ProductionCommentWiring 1 + ProductionMetricWiring mới 1. Builder `socialpilot.db` v5 giữ comment và trả DEPENDENCIES_UNAVAILABLE cho Snapshot; subscription bị chặn. |
| SnapshotRoom processDeathReadback, queue rồi resume | 2/2 invocation | Tắt Wi-Fi/data, force-stop giữa hai process; assert PID khác, snapshot/collection/attempt/giá trị 0 đọc lại nguyên; bật lại mạng sau kiểm. Đây là candidate DB, không phải Snapshot production. |

Production builder v5 được kiểm riêng với comment/editor/Channel migration của main và gate Snapshot unavailable. Candidate fresh/1–5→6 không đồng nghĩa production v6 đã được cấp slot hoặc đăng ký. Full instrumentation mọi UI và production Snapshot builder/migration/T1/T2 chưa được nghiệm thu trong lượt này.

## Bàn giao SP-046 và live

Schema/DAO/query, khóa sample/attempt và quy tắc query nằm trong [handoff](handoffs/sp-045-analytics-input.md#continuation-2026-12-01). `SnapshotDao` là kho subject; execution UUID trên các subject không chứng minh commit projection toàn dashboard. SP-046 cần commit riêng gắn frozen query/namespace/scopes và input references trong cùng transaction; chưa tự bind DAO này thành AnalyticsSource đạt contract.

PublishedPost production đã có trên main; dùng [mapping 01/12](handoffs/sp-041-production-posts-2026-12-01.json) chỉ để đối chiếu install đó, rồi lookup/import bằng scope hiện hành trên máy chạy. READ_COMMENTS live SP-041 là API_THAT lịch sử của task đó; grant follower/metric bài ở SP-045 **chưa xác minh**, không kết luận bị từ chối hoặc đã cấp. POST wire binding còn chờ attestation đúng target/query/version/metric; ChannelMetricProvider hiện giữ đóng đường này.

**SP-045 T1/T2 NOT_RUN**, không có snapshotId/collectionId/readback production, 0 Meta request lượt này. Follower độc lập với bài. Sau slot + production migration/readback + app READ_FOLLOWER_COUNT đủ điều kiện: thu T1, lưu IDs/scope/revision/definition/window/observed basis/timestamps/sourceRef; mở lại offline đối chiếu, rồi T2 thật tương thích. POST thêm ownership và per-metric grant. Không dùng Explorer/fixture hoặc bù lịch sử ngày đã lỡ.
