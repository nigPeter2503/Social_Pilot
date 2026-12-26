# SP-012 — Hợp đồng dữ liệu Room


## Đối chiếu SP-045 ngày07/12/2026

Main đã fetch b5dc95fee71c52e07222c64a8a8c05cc401e19b1 có production v6, chain1→2→3→4→5→6,
exports 1–6;5→6 thuộc SP-026/#126. Snapshot candidate 7 giữ toàn14 roots v6 và đề xuất6→7 trong androidTest.
Đây **không phải ACK cấp slot**, combined Snapshot/projection chưa kiểm. Đạt cần pin base/owner/source-target/
tables/order và combined hay sequential trước đổi AppDatabase production.
[Proposal07/12](sp-045-sp-046-integration-proposal-2026-12-07.md),
[Thiện xác nhận root v6](https://github.com/nigPeter2503/Social_Pilot/pull/119#issuecomment-7474215326).

Issue [#14](https://github.com/nigPeter2503/Social_Pilot/issues/14) · INFRA, F9.B2 · Điều phối Nguyễn Đức Đạt (TV2).

Hợp đồng này mô tả mô hình logic và kế hoạch migration để module owner triển khai trong PR riêng. Tên bảng/cột hiện hữu được giữ theo schema v1. Tên các thực thể còn lại trong tài liệu là tên logic.

## 1. Baseline phải bảo toàn

Baseline `0348982` chỉ có bảng `drafts` trong `socialpilot.db`. [Schema v1](../android/app/schemas/com.socialpilot.app.data.local.AppDatabase/1.json) được giữ làm đầu vào fixture nâng cấp; schema hiện hành được mô tả ở mục 6.

| Cột | Khai báo v1 | Quy tắc tương thích |
|---|---|---|
| `id` | `INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL` | Giữ giá trị và khả năng sinh ID mới. Hai bản nháp cùng topic vẫn là hai dòng độc lập |
| `topic` | `TEXT`, nullable | Bảo toàn dữ liệu đã lưu, kể cả `NULL`. Luồng tạo mới qua repository vẫn validate và trim |
| `createdAt` | `INTEGER NOT NULL` | Giữ epoch millisecond. Khi bằng nhau, dùng `id` để sắp xếp |

[DraftDao](../android/app/src/main/java/com/socialpilot/app/data/local/DraftDao.java) đọc 20 dòng gần nhất theo `createdAt DESC, id DESC`. [DraftRepository](../android/app/src/main/java/com/socialpilot/app/data/repository/DraftRepository.java) ghi epoch ms trên executor. [AppContainer](../android/app/src/main/java/com/socialpilot/app/core/AppContainer.java) dùng builder production `AppDatabase.open()` với chuỗi migration ở mục 6, không dùng destructive fallback.

## 2. Quan hệ và trách nhiệm dữ liệu

```text
Brief 1 ── * BriefSource
Brief 1 ── * BriefChannel * ── 1 Channel
BriefChannel 1 ── * ContentVersion ── 0..1 parent cùng link
ContentVersion 1 ── 0..1 PublishJob ── 0..1 PublishedPost
Channel 1 ── * PublishedPost 1 ── * Comment
Channel hoặc PublishedPost 1 ── * Snapshot 1 ── * MetricSample
AiSession 1 ── * AiAttempt 1 ── 0..1 UsageSettlement
ContentVersion * ── 0..1 ImageRef
```

`PublishedPost` có thể được đồng bộ độc lập với `PublishJob`. `AiAttempt` mang phạm vi kênh và revision khi làm việc cho một kênh, hoặc scope chung tường minh. Bản nháp v1 có thể được ánh xạ sang `Brief` trong một PR sau khi Thiện thống nhất luồng đọc/ghi. Thiết kế v1 chưa có kênh, version hay approval để suy ra các quan hệ đó.

| Dữ liệu | Owner cung cấp → bên dùng | Ownership và vòng đời |
|---|---|---|
| Draft v1, brief, source | Thiện → Đạt, Minh | Độc lập với kết nối kênh. Xóa một kênh chỉ gỡ liên kết tương ứng |
| Link kênh, version, approval, ảnh của version | Thiện → Đạt, Minh | Version thuộc đúng một link. Parent và con trỏ current/approved cùng link. Enqueue chỉ nhận version vừa là current vừa có approval còn hiệu lực. Khi lưu version current mới, đánh dấu cần duyệt lại |
| Channel, credential ref OAuth, publish job | Minh → Thiện, Đạt, Nghị | Scope theo kênh. Minh sở hữu vòng đời kết nối, invalidation, đối soát publish và xóa token |
| PublishedPost | Nghị/SP-041 → Minh/SP-025, inbox và analytics | Root local chung, unique `(channelId, externalPostId)`. Nhập bài có sẵn độc lập PublishJob; SP-025 dùng cùng root khi tích hợp |
| AI session, attempt, checkpoint, usage | Đạt → Thiện, Nghị | Scope chung hoặc scope kênh tường minh. Checkpoint, partial text và log riêng của kênh được dọn khi ngắt. Quyết định giữ tổng chi phí sau ngắt được theo dõi ở mục 7 |
| Comment, sync cursor, snapshot, metric, goal | Nghị → Thiện, Minh | Comment/cursor/snapshot thuộc kênh. Goal mang scope tường minh. Goal cấp kênh được dọn theo kênh, goal độc lập giữ lại |
| ImageRef và nội dung ảnh | Owner tạo ảnh → Thiện, Minh | Ảnh có thể được nhiều version tham chiếu. Dọn file chỉ sau khi xác định không còn reference hoạt động |

Các hợp đồng đang review dùng làm đầu vào đối chiếu: [SP-009 social](https://github.com/nigPeter2503/Social_Pilot/blob/d09819594e5b939d88c810a83cf8165c0abcc12c/docs/social-contract.md), [SP-016 brief/version](https://github.com/nigPeter2503/Social_Pilot/blob/49197859aebef82167d9b4f3dce5c8f460166ad0/docs/sp-016-brief-contract.md), [SP-020 analytics](https://github.com/nigPeter2503/Social_Pilot/blob/bf89da1598ca13fd02e2bd116f4f47a5a07c2555/docs/analytics-data-contract.md). Khi những hợp đồng này đổi, owner đối chiếu field và phạm vi khóa trước khi xin lượt migration.

## 3. Định danh, khóa và index

- Tên bảng mới dùng danh từ số nhiều, chữ thường và dấu gạch dưới khi có nhiều từ. Cột mới dùng `lowerCamelCase` theo schema v1. Ghi tên lưu trữ rõ trong entity khi tên Java có thể đổi độc lập.
- ID local mới là chuỗi opaque, ưu tiên UUID sinh trên thiết bị trước khi enqueue hoặc gọi mạng. Giữ nguyên kiểu `long` và giá trị PK của `drafts.id`. Nếu nhập draft cũ, lưu mapping theo `legacyDraftId` với ràng buộc duy nhất, để mỗi dòng v1 chỉ nhập một lần.
- Giữ external ID và URN đúng dạng provider trả về, kể cả hoa/thường và số 0 đầu. Tránh ép sang số, ghép ID bằng delimiter hoặc dùng display name làm khóa. Khi đã xác nhận semantics tài khoản, Minh dùng tuple `(platform, accountType, externalAccountId)` cho kết nối cùng danh tính. `connectionRevision` đánh dấu đời kết nối. SP-024 commit tombstone DISCONNECTED cùng r để chặn ghi; reconnect/thay grant lên r+1 sau retirement.
- Khai báo FK cho quan hệ bắt buộc có cùng vòng đời và index các cột FK bên con dùng để join/xóa. Dùng composite FK hoặc kiểm tra trong transaction khi cần ràng buộc parent/version/subject thuộc cùng scope. Thành phần khóa nghiệp vụ bắt buộc phải `NOT NULL`. Ghi rõ phạm vi nullable cho cột dùng trong unique index vì SQLite cho phép nhiều giá trị `NULL`.

| Đối tượng | Khóa nghiệp vụ và xử lý trùng | Index truy vấn cần xác nhận cùng owner |
|---|---|---|
| BriefChannel | Unique `(briefId, channelId)` | Tra theo `channelId` khi ngắt kết nối |
| ContentVersion | `versionId` unique. Parent, current và approved đều phải thuộc đúng link; cùng lúc chỉ một current/approved pointer cho link | Lịch sử theo `(briefId, channelId, createdAt)` |
| PublishJob | Unique `(channelId, briefId, approvedVersionId)`. `briefId` là ID draft canonical cho editor mới. Retry/đối soát cập nhật cùng job. Transaction xác minh version đang được duyệt thuộc đúng brief/kênh trước khi enqueue | Theo channel/status và thời điểm retry. `UNKNOWN` phải đối soát trước khi gửi lại |
| PublishedPost | Unique `(channelId, externalPostId)` khi đã có external ID; trạng thái chưa có ID thuộc job đang đối soát | Theo channel và thời điểm đăng |
| Comment | Unique `(platform, channelId, externalCommentId)`. Cùng khóa nhưng khác post là xung đột. Parent chưa sync được biểu diễn riêng với comment gốc | Theo channel/post/time; cursor theo channel, post và query fingerprint |
| Snapshot và sample | Unique `(channelId, subjectType, subjectId, collectionId)`. Retry cùng đợt tái dùng collection ID. Sample unique `(snapshotId, definitionId)` nếu mỗi definition có một sample mỗi đợt. Nếu cần nhiều kỳ, Nghị chốt thêm period key trước khi tạo constraint | Theo scope, subject và observed time; theo definition cho biểu đồ |
| AI attempt và settlement | Unique `requestId` cho mỗi lần dispatch. Retry/fallback tạo ID mới. Reserve và settle theo ID đó, idempotent khi nhận terminal lặp | Theo provider và kỳ ngân sách đã gắn lúc reserve |

Với `Snapshot`, `subjectId` phải là ID của chính channel hoặc post thuộc channel đó, tùy `subjectType`. Khi hiện thực hóa, owner dùng hai quan hệ có FK hoặc tách quan hệ theo kiểu subject. Nếu dùng chung cột đa hình, transaction ghi và xóa phải kiểm soát việc tham chiếu chéo kênh và orphan.

## 4. Ngắt kênh, secret và file

1. Trong transaction, vô hiệu revision cũ và chặn admission mới cho kênh. Mọi callback ghi Room so sánh revision và thực hiện ghi trong cùng transaction. Check revision trước HTTP chưa đủ.
2. Yêu cầu các module hủy công việc của revision cũ. Đạt hủy Future và HTTP Call. Minh và Nghị hủy job/đồng bộ tương ứng. Công việc đã gửi nhưng chưa rõ kết quả đi theo quy tắc đối soát của Minh.
3. Dọn dữ liệu sở hữu riêng theo channel. Dùng cascade với child độc quyền có FK rõ và xóa tường minh với quan hệ nhiều owner, state đối soát hoặc tài nguyên ngoài DB. Giữ root độc lập và link của kênh khác.
4. Dọn token, secret ref và ảnh hết tham chiếu. Với cleanup ngoài DB, module owner định nghĩa trạng thái cần dọn bền vững hoặc cách quét lại an toàn nếu process chết sau commit. Phải kiểm lại quyền sở hữu và reference trước khi retry dọn file.

Ví dụ brief `b1` có link `cA` và `cB`, mỗi kênh có một version. Khi ngắt `cA`, version riêng của A, cursor, comment và snapshot A được dọn, link A được gỡ. `b1`, nguồn chung, version B và ảnh mà B còn tham chiếu vẫn đọc được. Callback A đến từ revision cũ sau khi commit bị bỏ ở điểm ghi. Ngắt kênh xử lý dữ liệu cục bộ và kết nối. Bài đã đăng trên nền tảng vẫn tồn tại.

Room chỉ lưu opaque credential reference khi cần. Key/token nằm trong kho riêng được mã hóa bằng khóa do Android Keystore bảo vệ và được loại khỏi log, backup và export. Provider secret được cấp đúng ranh giới mạng. ImageRef chứa ID hoặc đường dẫn tương đối được quản lý trong vùng riêng của app cùng metadata cần thiết. Tránh lưu absolute path, URL tạm có chữ ký hoặc URL chứa credential.

## 5. Null, provenance và thời gian

- Metric `0` là số đo hợp lệ. Khi thiếu, dùng `value = NULL` và lý do, ví dụ `PERMISSION_REQUIRED`, `UNSUPPORTED`, `NOT_SYNCED` hoặc `PROVIDER_OMITTED`. Response lỗi cập nhật trạng thái lần thử và giữ số đo tốt gần nhất kèm freshness. Tỷ lệ với mẫu số 0 là không tính được. Fixture chỉ vào kho test, có provenance riêng với dữ liệu API thật.
- Lưu thời điểm trong Room dạng UTC epoch millisecond. Ghi riêng thời điểm provider đo và thời điểm thu. Nếu dùng thời điểm thu để thay observed time thiếu, lưu `observedAtBasis = COLLECTION`. Trên wire, giữ định dạng UTC mà contract tương ứng yêu cầu.
- Nhóm ngày/tháng dùng zone IANA đã chọn và khoảng `[start, end)`. Kỳ ngân sách được gắn lúc reserve để settle cùng kỳ khi request đi qua nửa đêm hoặc cấu hình zone đổi. Ví dụ `2026-11-11T17:30:00Z` thuộc ngày 12/11 ở `Asia/Bangkok`.

## 6. Thứ tự migration từ v1 và kiểm thử

Đối chiếu main đã fetch `5fec7587b6e5687eab4673004d30a92fd18e224f` ngày 01/12/2026: AppDatabase vẫn v4 với chuỗi 1→2→3→4; #82 và #118 đã merge. #113 đã vào main qua `2d1f420`; nội dung chờ slot tại SHA cũ được bàn giao Đạt thay thế. PR #87 hiện triển khai v5 bên dưới. Slot được chứng minh bằng ACK/handoff, không suy từ việc merge tài liệu.

Ngày 30/11/2026, main `81b46d03dd60f341b9440984cac7f969d0866096` đã có production v4.
Thiện xác nhận #113 tại `cd4e7ec`; [Đạt bàn giao slot 4→5 cho Nghị](https://github.com/nigPeter2503/Social_Pilot/pull/87#issuecomment-7283247653).
Các điều kiện chờ slot trước đó đã được giải quyết. PR #87 triển khai production v5 theo chuỗi sau.

| Thứ tự | Owner và đầu vào | Schema |
|---|---|---|
| 1→2 | Minh/SP-022, đã vào main | Channel và credential cleanup; giữ drafts |
| 2→3 | Thiện/SP-035, #82 đã vào main | Brief, sources, targets |
| 3→4 | Thiện/SP-036, qua #82 | Content version, current/approved pointers và approval history |
| 4→5 | Nghị/SP-041, #87 | Tạo published_posts trước comments, comment_queries, comment_membership; không thêm Snapshot/MetricSample hoặc publish queue |
| 5→6 | Minh/SP-026, #126 | Thêm `publish_jobs` và `publish_request_keys`. Giữ bảng bài đăng, comment và editor, cùng toàn bộ đường nâng cấp từ v1. |

`AppDatabase.open()` là builder production cho `socialpilot.db`, đăng ký đủ năm migration 1→2→3→4→5→6.
`PublishedPost` là root local chung, unique `(channelId, externalPostId)`, FK Channel.
Comment/query FK đến local post; membership FK query với cascade. Scope platform/channel/revision/post được writer kiểm trong cùng transaction với page/membership/checkpoint/attempt.
Luồng nhập bài có sẵn không cần PublishJob. CommentRoomStore dùng chính AppDatabase; candidate chỉ còn là fixture độc lập. PrototypeDatabase và LedgerDatabase có chuỗi version riêng. Bốn bảng mới rỗng sau upgrade, dữ liệu cũ được giữ.
Sau reconnect hoặc đổi grant, nhập lại cùng bài bằng ownership GET mới rồi gọi `revalidateOwnership` trong transaction. Chỉ cùng owner và revision hiện hành lớn hơn được gắn lại root, giữ local ID và metadata. `upsert`/lookup không tự promote revision. Query/comment/attempt giữ revision riêng; cleanup r không được xóa dữ liệu r+1. [Handoff và regression reconnect](handoffs/sp-041-published-post-input.md#reconnect-cùng-bài--01122026).
Schema exports v1–v5 giữ nguyên; Room processor tạo `6.json` cho SP-026.
[Ma trận production API 23/36 và gate live](sp-041-production-v5-verification-2026-11-30.md).

Mỗi lượt schema có một owner sửa khai báo database, version và chuỗi migration chung. Chủ module đưa entity/DAO, migration, schema export và kiểm thử vào cùng PR. Đạt đối chiếu các đường từ mọi version được hỗ trợ, thứ tự merge và schema mới trên fresh install. Migration cần backfill, đổi ràng buộc hay chuyển ownership dùng migration tường minh. Cấm destructive fallback và xóa database để vượt qua kiểm thử.

| Ca cần chạy trong PR migration | Dữ liệu và điều kiện đạt |
|---|---|
| Fixture v1 | Tạo DB theo `1.json` bằng Room `MigrationTestHelper`. Seed raw SQL với ID 7 và 11 cùng topic/cùng timestamp, ID 42 có topic `NULL`, từng tạo rồi xóa ID 50. Chạy `runMigrationsAndValidate` với migration đích. Kiểm chính xác ID, topic, null, timestamp, thứ tự `42/11/7` khi thời điểm dòng 42 mới hơn, và draft thêm sau upgrade nhận ID lớn hơn 50 |
| Đường nâng cấp | Chạy từng bước và từ mọi version được hỗ trợ đến head mới. So schema upgrade với fresh install. Mở lại DB qua Room builder thật để kiểm tra đăng ký migration và hành vi DAO |
| Integrity và dedupe | Kiểm FK/orphan, insert trùng publish/comment/snapshot, upsert theo đúng scope và rollback khi lỗi giữa transaction. Kiểm parent/version/post thuộc cùng scope |
| Ngắt A khi A/B cùng hoạt động | Seed brief và ảnh chung. Kiểm riêng callback A trước và sau commit invalidation, cleanup ngoài DB retry, giữ version B, chặn attempt A cũ và áp dụng đúng chính sách reconnect đã duyệt |
| Dữ liệu thiếu và ngày | Seed 0, NULL có lý do, stale và fixture. Kiểm group theo timezone, qua nửa đêm, DST, đổi zone và settle kỳ cũ |

Đóng gói schema exports vào assets của instrumentation test khi thêm migration test đầu tiên. Chạy trên API 23 và 36 với revision cố định. PR SP-012 chỉ kiểm nội dung, liên kết, diff và walkthrough thiết kế. Các ca thực thi trong bảng mang trạng thái `NOT_RUN` tại thời điểm bàn giao hợp đồng.

## 7. Bàn giao và quyết định còn mở

### SP-045 và SP-046 · Lượt Snapshot và projection ngày 07/12/2026

Đạt xác nhận thứ tự trên `main` `b5dc95fee71c52e07222c64a8a8c05cc401e19b1`. `AppDatabase` production đang ở v6. Lượt 4→5 thuộc SP-041/#87 và 5→6 thuộc SP-026/#126. Hai lượt tiếp theo dùng cùng `socialpilot.db` và cùng Room builder production.

| Lượt | Owner và nơi triển khai | Base và phạm vi |
| --- | --- | --- |
| **6→7** | Nghị (`@bob35306`), SP-045 trong [#119](https://github.com/nigPeter2503/Social_Pilot/pull/119) | Base v6 đã xác minh tại `b5dc95f`. Đăng ký production bốn bảng Snapshot, DAO, migration, builder và export `AppDatabase/7.json`. Giữ 14 bảng v6 và exports v1–v6. |
| **7→8** | Nghị (`@bob35306`), SP-046 trong [#127](https://github.com/nigPeter2503/Social_Pilot/pull/127) | Giữ lượt tiếp theo cho projection. Base phải là SHA `main` có production v7 sau #119. Đồng bộ #127 lên SHA đó trước khi triển khai migration và export `AppDatabase/8.json`. |

Chọn hai lượt nối tiếp vì [candidate #119](https://github.com/nigPeter2503/Social_Pilot/tree/131da6cdc599657f061a328e3963e87b45e2b187) đã có export v7 gồm đủ root v6 và Snapshot. [Candidate #127](https://github.com/nigPeter2503/Social_Pilot/tree/bc1872f0c98dd6dd9030bfc904a60b27cf8ee7e4) còn dựa trên base production v5 và cần tích hợp exact references cùng cleanup trước khi bind. Nghị là người sửa chuỗi migration cho cả hai lượt, theo thứ tự #119 → #127. Lượt checkpoint/log AI thuộc quyết định riêng sau khi đối chiếu version đã tích hợp.

**Phạm vi FK và index của 6→7.** `metric_definitions` giữ `definitionId` làm khóa chính. `snapshots` tham chiếu `channels` với cascade khi xóa vật lý, unique theo `(source, channelId, subjectType, subjectId, collectionId)` và index tra cứu `(channelId, connectionRevision, source)`. `metric_samples` khóa `(snapshotId, definitionId, periodKey)`, cascade từ `snapshots`, khóa ngoại đến `metric_definitions` giữ `NO ACTION`, index theo `definitionId` và `(snapshotId, observedAt)`. `metric_collection_attempts` tham chiếu `channels` với cascade khi xóa vật lý, khóa `(source, channelId, subjectType, subjectId, collectionId, attemptId)` và index `(channelId, connectionRevision, source, completedAt)`. Đối chiếu trực tiếp DDL và cột với export v7. POST dùng local PublishedPost và xác minh ownership trong cùng giao dịch ghi. Giá trị `subjectId` dùng chung cho CHANNEL và POST, nên giữ kiểm ownership theo loại subject tại DAO. Dùng collection ID mới khi bắt đầu lượt mới ở revision mới và kiểm scope của exact references khi projection đọc lại.

**Phạm vi 7→8.** `analytics_projection_commits` giữ sequence để chọn bản mới nhất, unique `commitId` và index `(queryKey, sequence)`. UUID commit là của toàn frozen query, độc lập với execution/attempt của từng subject. Nghị chốt cách lưu query và tham chiếu chính xác cùng cách tìm các projection phụ thuộc trong cùng Room transaction. Nếu cần bảng chỉ mục tham chiếu riêng, ghi FK, unique key và index trong diff schema #127 trước khi yêu cầu review.

**Retention và cleanup.** Disconnect kênh A tại revision r làm sạch snapshot/attempt của chính `(A, r)` ở mọi namespace. Cascade dọn samples, giữ definitions dùng chung, kênh B và revision r+1. Chặn ghi lại từ job đã retire và chạy lại cleanup an toàn sau restart. Khi #127 có mặt, vô hiệu hóa hoặc xóa toàn projection có tham chiếu `(A, r)` trong cùng transaction với cleanup của nguồn, gồm cả projection nhiều kênh. Publish invalidation sau commit. Chỉ materialize lại từ scope hiện hành đã xác minh. Cleanup định kỳ phải giữ input còn được projection hiệu lực tham chiếu, hoặc vô hiệu hóa projection trong cùng transaction. Chưa thêm TTL mới vào migration. Reconnect giữ định danh root phù hợp, yêu cầu xác minh ownership hiện hành trước khi thu POST và chặn đọc lại projection từ revision cũ.

**Bằng chứng và điều kiện bàn giao.** Đã đối chiếu exports production v1–v6, đủ 14 root của candidate v7 và chạy DDL candidate trên SQLite fixture. Kết quả đạt khi so cấu trúc với fresh export, kiểm FK, dedupe, rollback và dọn revision r mà vẫn giữ B/r+1. File `SnapshotCandidateDatabase/6.json` là export lịch sử có Snapshot nhưng thiếu hai bảng queue. Dùng `AppDatabase/6.json` làm nguồn upgrade. Lượt này chưa chạy migration Room production trên thiết bị. Trong #119, kiểm fresh install, mọi đường 1–6→7, qua `AppDatabase.open()` với dữ liệu editor, publish queue, post/comment, FK, rollback, restart và readback. Trong #127, lặp các đường 1–7→8 sau khi pin SHA v7, kiểm UUID replay, invalidation, retention và cleanup nhiều scope. Thiện kiểm phần consumer và bảo toàn editor/queue. Collector production và T1/T2 tiếp tục chờ persistence, quyền hiện hành và lượt thử được cho phép riêng.

### SP-026 · Nhận job và giữ dấu bắt đầu gửi

`PublishJobDao.admit` dùng dữ liệu Channel và editor trong cùng transaction để
kiểm phiên bản hiện hành đã duyệt và revision còn kết nối. Một bộ
`(channelId, briefId, approvedVersionId)` chỉ có một job. Bảng
`publish_request_keys` giữ từng request ID, kể cả lần bấm lại trỏ về job cũ.
Nếu request ID đã dùng cho đầu vào khác, DAO trả `REQUEST_CONFLICT`.

Người dùng có thể xác nhận thử lại lỗi mạng, xác thực hoặc quyền đã dừng
trước dispatch trong cùng revision. Trong một giao dịch Room, DAO kiểm lại
approval, revision và ID job bị từ chối, thay job đó bằng job `QUEUED` có ID
mới rồi gắn lại các request ID cũ để phát lại request vẫn idempotent. WorkManager
dùng ID mới để xếp lượt chạy và khôi phục sau khi mở lại app. Sau reconnect,
admission chỉ thay job cũ trước dispatch khi người dùng xác nhận đăng mới.
Job đã có dấu dispatch hoặc kết quả đăng vẫn giữ khóa chống trùng.

`claimForDispatch` kiểm lại điều kiện ngay trước lệnh có thể tạo bài, rồi
chuyển nguyên tử `QUEUED` sang `DISPATCHING`. Nó lưu ID của lần gửi và
container Instagram đã chuẩn bị, sau đó trả `PublishRequest` cho adapter.
Sau khi biết Worker cũ đã dừng, gọi `markInterrupted` để chuyển lần gửi
dang dở sang `UNKNOWN`. Job này chỉ được đối soát.

`recordResult` kiểm ID lần gửi, kênh và revision còn hiệu lực trước khi ghi.
Khi có ID bài, lưu `PUBLISHED_URL_PENDING` trước khi tra permalink. Lỗi đọc
link giữ nguyên ID. Khi mở lại app, WorkManager tiếp tục đọc permalink và xác
minh ownership theo revision đã lưu, kể cả khi editor đang ở phiên bản mới.
Chỉ chuyển sang `SUCCESS` khi link khớp ID bài đã lưu.
Sau #87, `PublishJobDao.complete` dùng `PublishedPostRepository` trên cùng
Room để upsert bài và đánh dấu `SUCCESS` trong một transaction. Job chỉ nhận
đầu vào đã xác minh ownership từ adapter. Job giữ `localPostId` do repository
trả về. Ca fixture chèn lỗi lúc cập nhật job để kiểm rollback cả bản ghi
`PublishedPost`. Dấu vết tối thiểu của revision đã ngắt thuộc SP-024.

Minh nhận lượt 5→6 cho SP-026 theo quyết định ngày 01/12/2026. Hai bảng và
DAO được đăng ký trong `AppDatabase`. Ca kiểm chuyển trạng thái và rollback
dùng schema production v6 trên dữ liệu thử. Ca migration kiểm từ v1–v5,
giữ dữ liệu editor và comment.

Editor xếp hàng bản ảnh Facebook đã duyệt và theo dõi kết quả riêng từng
kênh. WorkManager giữ một việc cho mỗi job và chờ có mạng. Worker kiểm bản
duyệt, revision, ảnh và quyền Page trước lệnh tạo bài. Nếu mở lại app sau
khi đã ghi dấu gửi mà chưa biết kết quả, job đi vào `UNKNOWN`. Khi có post
ID, mọi lượt thử tiếp theo chỉ đọc và xác minh permalink. Instagram từ
editor còn cần cung cấp URL HTTPS của đúng JPEG đã duyệt. Adapter #125 là
đầu vào của đường gửi trong bản tích hợp.

### SP-033 và SP-034 · Lượt 9→10 cho phiên agent

Đạt giữ lượt 9→10 trong [#158](https://github.com/nigPeter2503/Social_Pilot/pull/158). Base là v9 của SP-026, đã vào `main` tại [`90e6a57b`](https://github.com/nigPeter2503/Social_Pilot/commit/90e6a57b) qua [#166](https://github.com/nigPeter2503/Social_Pilot/pull/166). `9.json` của nhánh trùng với bản trên `main`.

| Bảng | Vai trò | Khi ngắt kênh A tại revision r |
|---|---|---|
| `agent_sessions` | Snapshot của phiên theo brief, kèm revision của brief và version cha. Phiên đã xóa chỉ còn dấu không có nội dung | Bỏ nhánh A có revision từ r trở xuống, giữ nhánh B |
| `agent_steps` | Metadata của từng attempt, ghép ledger qua `requestId` | Xóa dòng của A có revision từ r trở xuống |
| `agent_step_content` | Đầu vào của người dùng và kết quả đã lọc cho từng attempt, không có chỉ dẫn hệ thống | Xóa cùng bước tương ứng |
| `agent_retired` | Dấu kênh đã ngắt, không chứa nội dung | Giữ mốc revision lớn nhất và thời điểm ngắt đầu tiên |

- Trong transaction ghi, store kiểm nhánh còn thuộc revision đang có trong `channels`. Callback của revision cũ bị từ chối cả khi dấu ngắt đã được dọn. `REAUTH_REQUIRED` vẫn giữ phiên đã lưu, `DISCONNECTED` thì không.
- `firstDisconnectUtcMs` chỉ nhận giờ UTC đáng tin và không đổi khi ngắt hoặc kết nối lại. App chưa có nguồn giờ này nên giá trị là null. Dữ liệu vẫn được xóa ngay, dấu ngắt ở trạng thái chờ và không bị dọn theo giờ máy.
- `pruneRetired` dọn dấu đủ 30 ngày từ lần ngắt đầu. Chưa có nơi gọi trong production vì còn chờ nguồn UTC backend của Minh.
- Xóa phiên hoặc ngắt kênh không giải phóng khoản đang giữ trong ledger.

**Thứ tự các lượt sau.** Đạt xác nhận agent 9→10, alt text của SP-039 10→11, reply dùng chung của SP-043/SP-044 11→12, mục tiêu của SP-048 12→13, báo cáo tuần của SP-050 13→14. Mỗi số chỉ có hiệu lực khi lượt liền trước đã vào `main`. Owner lấy SHA và export của lượt đó làm base.

### SP-039 · Lượt 10→11 cho alt text theo phiên bản

Bảng `version_media` có khóa chính và khóa ngoại `versionId`, xóa theo `content_versions`. Mỗi dòng giữ tham chiếu ảnh, SHA-256, MIME, kích thước, số byte và `altText` có thể null. Hai phiên bản dùng chung ảnh vẫn có mô tả riêng. Phiên bản cũ không có dòng nào, app không tự điền hash hay mô tả.

Editor ghi qua `VersionMediaStore`. Mỗi lời gọi là một transaction và dùng lại kiểm tra của `EditorDao`.

| Việc | Hàm | Kết quả |
|---|---|---|
| Đọc | `find` | Null khi phiên bản không có ảnh hoặc chưa đo ảnh |
| Sửa chữ hoặc đổi ảnh | `saveVersion`, `saveGeneratedVersion` | Giữ ảnh thì giữ mô tả. Đổi ảnh thì bỏ mô tả |
| Người dùng nhập mô tả | `describe` | Tạo phiên bản con chưa duyệt. Để trống là xóa mô tả |
| Nhận gợi ý của AI | `describeGenerated` | Như trên, kiểm thêm revision kết nối |
| Khôi phục | `restoreVersion` | Sao chép mô tả, không sao chép approval |

Brief, phiên bản hiện hành hoặc kết nối đã đổi thì không tạo phiên bản nào. `VersionMedia` chỉ được lập từ số đo của ảnh cuối. Chưa gửi alt text tới Meta khi Minh chưa xác nhận payload và khả năng của từng kênh.

| Người nhận | Phần cần xác nhận trước khi triển khai |
|---|---|
| Minh | Mapping danh tính external, publish tuple và revision guard. [SP-024](https://github.com/nigPeter2503/Social_Pilot/issues/26) áp dụng N1 giữ dấu vết tối đa 30 ngày. Bàn giao quy tắc đối soát cho queue production |
| Thiện | Bảo toàn draft v1, brief/link/version/approval, kế hoạch đọc hoặc nhập dữ liệu cũ và thời điểm chọn PR migration đầu tiên |
| Nghị | Khóa comment, scope post/snapshot, period key khi có nhiều kỳ, null/provenance và dữ liệu cần dọn theo kênh |
| Đạt | Giữ lịch cấp version và review đường nâng cấp. SP-024 giữ chi phí để tính trần và đối soát sau khi gỡ định danh kênh. Khi cấu hình cleanup cho checkpoint, giới hạn ở revision đã ngắt. Bàn giao convention `requestId`, scope và thời gian cho [SP-013](https://github.com/nigPeter2503/Social_Pilot/issues/15) |

Khi mở PR migration, ghi schema revision, owner giữ lượt, nguồn và đích version, FK/index thay đổi, rollback hoặc cách xử lý lỗi, kết quả kiểm thử nâng cấp và người tiêu thụ cần review. [Quy trình phối hợp](../CONTRIBUTING.md#6-phối-hợp-phần-dùng-chung)
