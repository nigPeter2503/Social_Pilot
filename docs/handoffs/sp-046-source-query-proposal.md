> Hiện hành 11/12/2026 sau RESOLVE_L1: main `6939a62` đã có schema v7; SP-046 production schema v8/migration7→8, default Provider/registry/shared store/planner và formula binding đã implement/QA. Production source `458ac44`; DTO/query **0.1.0** giữ nguyên. [Trạng thái và đầu vào hiện hành](../sp-046-completion-inputs-2026-12-11.md) · [manifest](../sp-046-current-verification.json).
>
> Live clone v7 đã dùng6/12GET: L1 HTTP200 owner đúng/numeric permalink nhưng shares ABSENT, đã dừng. User xác nhận numeric target1427548503779474_122117042619532657 đúng bài đã gửi; chưa provider pfbid proof/count. Rootabbd6400 đã có, không import/grant/sample/attempt/T1 mới; sáu slots cũ frozen. Proposal9GET/3URL (NEW_VS trước) chưa được duyệt. Consumer không lấy journal/verify làm measurement; missing raw vẫn NOT_SYNCED, receipt verify giữ PROVIDER_OMITTED riêng. Numeric E/ER chưa đạt: cần raw inputs, independent alignment có observedAt/bounds tương thích và supported denominator. Thiện cần ACK binding production458ac44, không tự tính lại trong UI. Lượt L1 đã chạy trên test-only sourceaebc31c: JVM823/60, harnessv7 801/58, Node22/22, lint0/74 PASS; source mới thực chạy preflight/probes/L1/offline readback, baseline test restore và clone/gate tắt. API23/36 88+6/API giữ lịch sử production458ac44. [L1 và exact budget tiếp theo](../sp-046-resolve-l1-2026-12-11.md).
>
> **Toàn bộ các mốc “hiện hành” theo ngày/SHA cũ bên dưới là lịch sử, không phải blocker main-v7 hiện tại.** Bản này chưa được gửi thành comment/request review.

# SP-046 — Source port và query đề xuất

## Hiện hành · 01/12/2026 · continuation production

Main fetch/remote **`8f1438f8a1a861d5bfd79a92b260ddc2e581ede5`**, AppDatabase **v5**.
SP-046/#89 đã merge tại `8ca0a07`, SP-041/#87 tại `8af857a`: Channel,
PublishedPost/comment DAO, migration và binding production đã có. Không còn chờ hai PR này.
Phần ngày 30/11/23/11 dưới đây giữ làm lịch sử ở SHA đã ghi.

Continuation `feat/sp-046-production-projection` thêm `RoomAnalyticsSource`, projection
entity/DAO candidate, `SnapshotProjectionInputs`, publication qua ChannelRepository monitor
và factory có điều kiện trong AppContainer. [Transaction, gate và kiểm chứng mới](../sp-046-production-integration-2026-12-01.md).
Commit lưu UUID riêng cho toàn exact query/namespace/scopes, full payload và input refs
nguyên tử; read/deserialization không cấp UUID. Replay không promote commit cũ.
`prepareCached(query)` là bước đăng ký query trên IO từ cache local, không collector;
chỉ cấp/lưu commit đầu khi query chưa tồn tại. Repository gọi trước cache read, reattach
giữ nguyên commit/errors. DTO/query consumer 0.1.0 không đổi.

SP-045 candidate đối chiếu `bfa61be7` có Room adapter nhưng **chưa vào main**; chưa có
slot Snapshot/projection trên database chung. Factory mặc định trả
`DEPENDENCIES_UNAVAILABLE`, không RAM fallback. Đạt/Thiện cấp slot kết hợp; Nghị/SP-045
giao DAO/collector bridge và hook materialize/invalidate/cleanup query sau background hoặc
metadata commit. Thiện ACK source revision mới; T1/T2 và reconciliation live **NOT_RUN**.

## Lịch sử contract · 30/11/2026 và trước đó

**Cập nhật contract 30/11/2026:** `AnalyticsSource.Attempt` bắt buộc nhận `attemptId`
của commit source; repository kiểm khóa này **và** metadata/multiset lỗi theo giá trị.
DTO/query consumer draft 0.1.0 không đổi. [Regression và kiểm chứng local](../sp-046-attempt-identity-verification-2026-11-30.md).
Các SHA, số test và trạng thái ở phần ngày 23/11 bên dưới là lịch sử tại revision đó.

**Source contract sau fix `0573ca9`, kiểm consumer tại `aa5d592`, 23/11/2026.** Java DTO/query draft 0.1.0 giữ nguyên; chưa phải Room schema/DAO. Thiện đã ACK consumer ở `2012752`/`c2da648`, chưa ACK phần source transaction/PARTIAL này. [Bằng chứng và gate](../sp-046-consumer-verification-2026-11-23.md).

Triển khai độc lập dùng `domain/analytics/AnalyticsSource.java`, `AnalyticsCalculator.java`
và `data/repository/analytics/{AnalyticsProjector,DefaultAnalyticsRepository}.java`.
Không nối vào AppContainer. Source MO_PHONG duy nhất nằm trong `src/test`.
DTO/AnalyticsRepository giữ nguyên chữ ký và semantics so với draft 0.1.0 đã ACK;
chú thích đã đổi mã task con sang ticket SP-046, nên không khẳng định byte-identical.

## API cần nối khi mở gate

- `readCached(query) -> Batch`: một snapshot đọc nhất quán của registry, Channel,
  metadata PublishedPost theo **local ID**, toàn bộ normalized samples tốt còn hiệu lực
  cho đúng query/revision/window và attempt state mới nhất. Kết quả này phải tồn tại
  qua lần tạo repository mới; không được chỉ chứa phần vừa đọc của attempt `PARTIAL`.
  Query thành công không có hàng khác với lỗi đọc; lỗi trả `SourceFailure` có
  `DashboardError` đã chuẩn hóa. `available=false` chưa có projection dùng được.
- `refreshProjection(query) -> Batch`: chạy trên IO executor, bàn giao cho coordinator
  collector/Worker của SP-045 khi tích hợp; không có HTTP, lịch thu hoặc Worker trong phần repository/query của SP-046.
  Coordinator tạo khóa commit mới, ghi atomically khóa đó cùng các sample thành công
  và attempt/errors trước khi trả;
  batch trả về có thể chỉ chứa sample mới. Repository đọc lại `readCached(query)` và
  chỉ publish khi hai kết quả cùng `attemptId` đã lưu, metadata và multiset lỗi theo giá trị;
  nó không project batch attempt thiếu lịch sử. Timestamp/state/offline/errors giống nhau
  không chứng minh hai kết quả thuộc cùng attempt.
  Readback không available hoặc attempt không khớp trả FAILED/CACHE_READ_FAILED,
  giữ projection tốt trước đó nếu có. So attempt không kiểm chứng tính đầy đủ của DAO:
  integration test phải đối chiếu từng sample/ID cũ và mới trong transaction/readback.
  Lỗi một bài/metric không xóa sample tốt cũ hoặc sample mới thành công của bài/metric
  khác. Source/DAO chọn mẫu theo scope/revision, local entity, definition semantics,
  measurement window và namespace; disconnect loại revision cũ.
- `watch(invalidated) -> Cancelable`: đăng ký nhanh, không IO/refresh; báo sau commit
  thay đổi projection hoặc Channel. Repository reload đúng query đang observe.
- `withCurrentScopes(scopes, action) -> boolean`: kiểm Channel hiện CONNECTED, đúng
  platform/channel/revision và ownership của projection, serialize action với
  invalidation/reconnect. Không dùng preflight tách khỏi publication. Adapter thật
  cần cùng coordination boundary với invalidation của Minh; không giữ Room write
  transaction qua callback UI/network. Callback này chỉ chạy nền, consumer phải nhanh.
- `production(source, staleAfterMillis, io, callbackWorker, clock)`: namespace chỉ
  API_THAT. Threshold dương bắt buộc, hai executor nền do composition root sở hữu;
  không truyền executor chạy inline/UI. Callback được serialize. `close()` gỡ watch,
  hủy việc riêng, xóa cache trong bộ nhớ; executor vẫn do caller quản lý.

### Khóa commit và đối chiếu storage port trên main

`Attempt(String attemptId, Long lastSuccessAt, Long lastAttemptAt, SyncState state,
boolean offline, List<DashboardError> errors)` thay constructor source port cũ; không có
overload tự sinh khóa khi đọc dữ liệu cũ. Null/rỗng bị từ chối. Mọi nơi dựng/copy đã đổi
trong cùng bản sửa: `AnalyticsFixture`, `SimulatedAnalyticsSource`, các test repository,
projector và consumer. `AnalyticsRepository`, `DashboardQuery`, `DashboardData` và
analytics fixtures chuẩn không đổi.

Khóa opaque xác định một commit projection cho **đúng toàn query, namespace và các
Channel/scope/revision**. Source/coordinator cấp UUID mới cho mỗi execution/commit mới,
kể cả khi clock/result không đổi; replay chính commit giữ nguyên khóa. UUID không dựa
vào counter của repository/process, nên không reset theo vòng đời instance. Không chia
một khóa cho các attempt/query/scope độc lập; không dùng timestamp, hash metadata,
object identity hoặc UI generation thay khóa commit. Empty projection cũng có khóa
ổn định do source cấp, không cấp lại trong `readCached`.

Source lưu khóa trong cùng transaction với sample thành công và attempt/errors rồi
trả cùng khóa qua refresh và readback nhất quán. Deserialize/copy phải dùng nguyên khóa
đã lưu; không gán khóa của refresh cho projection cũ. Repository tiếp tục kiểm metadata
và multiset `(scope, operation, localFailure, retryAfterAt, error.code, error.nextAction)`:
`SocialError` mới dựng cùng giá trị được nhận, đổi code vẫn bị loại dù khóa đúng.
Unavailable/sai khóa/sai metadata trả FAILED/CACHE_READ_FAILED, giữ giá trị, timestamps
và provenance tốt trước đó. Readback đúng publish đầy đủ trước terminal callback.

Đã đọc [CollectionAttempt](../../android/app/src/main/java/com/socialpilot/app/data/local/snapshot/CollectionAttempt.java),
[SnapshotDao](../../android/app/src/main/java/com/socialpilot/app/data/local/snapshot/SnapshotDao.java)
và `SnapshotWriter` từ SP-045 trên main `5127ff8`, đối chiếu lại ở `81b46d0`.
`CollectionAttempt` lưu attempt ID theo
`Snapshot.Key`/subject/collection; redelivery dùng cùng ID, execution mới dùng ID mới.
Coordinator hiện có thể dùng một execution UUID cho nhiều subject keys: ID đó đứng một
mình không chứng minh commit projection của một dashboard query. Khi nối source thật,
cần lưu riêng revision/UUID commit của projection tổng hợp cùng ánh xạ các attempt đầu
vào trong transaction, hoặc chứng minh một commit tương đương ở đúng ranh giới query.
Không sửa schema/version hay tự coi `SnapshotDao` đã có trường projection revision.

SP-022/Channel và SP-066 đã vào main. Tip `81b46d0` còn nhập SP-035/SP-036:
`AppDatabase` hiện version 4, có migrations 1→2→3→4; không còn là Room v1.
Vẫn cần kiểm grant từng operation/query/media/version,
Snapshot DAO/AnalyticsSource và binding production, PublishedPost local ownership cùng
T1/T2; storage port SP-045 chưa phải Room production. `SimulatedAnalyticsSource` cấp UUID
ngay tại synchronized RAM commit; đọc lại giữ nguyên UUID và error copy giữ khóa. Test
tạo lại source/repository chỉ dùng history RAM được truyền lại, không kiểm process death,
disk persistence, transaction rollback hay migration. Các bằng chứng Room v1/“chờ Channel”
cũ bên dưới cần đọc theo SHA/ngày lịch sử, không thay bằng kết quả nghiệm thu mới.

Batch bất biến; Definition ID pin nghĩa/provider filter/unit/subject/kind/aggregation.
Derived ENGAGEMENT pin đúng ba component definition ID (reaction/comment/share),
ENGAGEMENT_RATE pin thêm impression ở vị trí thứ tư. Không dò tên gần giống, không
đổi like/views thành reaction/impression. Kind chưa được xác minh dùng UNVERIFIED.
`alignmentId` phải tham chiếu bằng chứng cùng measurement window đã review; cùng
collectionId không đủ. Provenance chỉ nhận nguồn đã che, không token/reference bí mật,
body thô hoặc URL credential. Port không có trường credential.

Mapping SP-045 tại `b6a59ee`: follower Instagram là GAUGE/COUNT/LATEST; reach là
CUMULATIVE/COUNT/DISTINCT_TOTAL/LIFETIME theo từng media. Aggregation/window được
pin bởi definition ID/registry; port hiện chưa có enum aggregation riêng. Không dùng
reach cho tổng unique giữa bài hoặc mẫu số ER, không thay impression bằng views.
Payload SP-066 `eda55ac` trên main là evidence mapping; replay không thành API_THAT
trong history app. [Manifest reconciliation](../sp-046-reconciliation-manifest.json).

## DAO/query projection đề xuất cho SP-045 (lưu snapshot)

Các tên bảng dưới đây là placeholder thiết kế, **không chạy SQL**, không chọn version.
Đạt xác nhận tên thật và slot trước khi chuyển thành `@Query`/migration. Truyền scope
tuple với bind arguments; danh sách scope/cohort dùng bind table/CTE phù hợp giới hạn
SQLite, không ghép chuỗi ID. UUID/local IDs/URN giữ nguyên case và toàn chuỗi.

```sql
-- Snapshot selection includes the measured end boundary.
SELECT sample.*, snapshot.*, definition.*
FROM metric_sample AS sample
JOIN snapshot ON snapshot.snapshot_id = sample.snapshot_id
JOIN channel ON channel.channel_id = snapshot.channel_id
JOIN metric_definition AS definition ON definition.definition_id = sample.definition_id
WHERE channel.platform = :platform AND channel.channel_id = :channelId
  AND channel.connection_revision = :connectionRevision
  AND channel.connection_status = 'CONNECTED'
  AND snapshot.platform = channel.platform
  AND snapshot.connection_revision = channel.connection_revision
  AND snapshot.source = 'API_THAT' AND sample.source = snapshot.source
  AND snapshot.subject_type = :subjectType AND snapshot.subject_id = :localSubjectId
  AND sample.definition_id IN (:pinnedDefinitionIds)
  AND sample.observed_at >= :start AND sample.observed_at <= :end
ORDER BY sample.observed_at, sample.collected_at, snapshot.snapshot_id;

-- Latest follower uses all earlier cache, still subject/definition/scoped and as-of end.
-- Same joins/guards as above; subject CHANNEL must equal channel_id.
-- WHERE observed_at <= :end; descending time/receipt/id, keep latest good before failed attempt.

-- Post metadata ownership, independent of provider/native ID or PublishJob:
SELECT post.* FROM published_post AS post JOIN channel ON channel.channel_id = post.channel_id
WHERE post.id IN (:fixedLocalPostIds) AND post.channel_id = :channelId
  AND channel.platform = :platform AND channel.connection_revision = :connectionRevision
  AND channel.connection_status = 'CONNECTED';

-- Separate event filter (never reuse this strict end predicate for snapshot delta):
-- post.published_at >= :start AND post.published_at < :end
```

Đề xuất index, cần EXPLAIN QUERY PLAN trên schema và dữ liệu thật:

| Quan hệ | Index/constraint cần review |
|---|---|
| Channel | PK local channel ID; identity tuple theo HO-CHANNEL; lookup revision/status |
| Snapshot | `(platform, channel_id, connection_revision, source, subject_type, subject_id, snapshot_id)`; business unique theo contract collection |
| MetricSample | `(snapshot_id, definition_id, observed_at, collected_at)` hoặc index bắt đầu definition/observed nếu plan cần; unique thêm provider period key khi một collection có nhiều kỳ |
| PublishedPost | local PK + FK Channel; unique `(channel_id, external_post_id)`; metadata/event index `(channel_id, published_at, id)` |
| Attempt/projection commit | unique durable attemptId + exact scope/revision/query/namespace binding; ghi atomically với sample và attempt/errors; lastSuccessAt tách lastAttemptAt/error |

Không dùng INNER JOIN thiếu hàng để che orphan/ownership corruption: source adapter phải
phân biệt integrity failure với query rỗng. Snapshot POST phải FK đúng PublishedPost
cùng Channel; CHANNEL phải trỏ đúng Channel. FK, revision check, sample+attempt writes
và rollback cần transaction thật của SP-045 (lưu snapshot và collector/Worker), không được suy ra từ in-memory source.
Đối chiếu schema fresh/migrate và EXPLAIN còn **NOT_RUN**.

## Quy tắc projection đang chạy

1. Lọc exact namespace, scope, subject, local cohort và registry definition. Mẫu khác
   registry/namespace làm lỗi đọc, không empty success. Mẫu khác scope/revision/subject
   bị loại. Card lấy follower tốt mới nhất <= end; lỗi lần thử thuộc attempt riêng.
2. Trong [start,end], chọn đầu/cuối thực của **mỗi component**. Hai mốc phải tăng,
   cùng definition/unit/kind/source/API version/observedAtBasis/provider period.
   Component E/ER cần alignment evidence, collection, timestamp/basis/kind và provider
   period khớp. Không đặt tolerance. PERIOD/UNVERIFIED chưa có policy query interval
   thì trả null/INCOMPATIBLE_PERIOD; engine không trừ PERIOD khác kỳ.
3. Chỉ cộng/xếp các bài có cùng cặp actual bounds và vector provenance semantics
   của các component. Nếu các bài có số nhưng khác cặp, loại **tất cả** bài xung đột,
   không tùy ý chọn một bài làm mốc. Các bài thiếu baseline bị loại riêng; subtotal
   còn lại có PARTIAL_COVERAGE. Mốc 00:15 giữ 00:15. Không bịa baseline 0 cho bài mới.
4. Top và group tách từng scope; rank bắt đầu 1 trong từng scope. Value giảm, publishedAt
   giảm/null cuối, rồi platform/channel/post tăng. Long so sánh chính xác quá 2^53.
   Primary topic duy nhất, format hoặc publish hour theo IANA zone; thiếu vào UNKNOWN.
   Không multi-label. Group ER = sum(delta E)/sum(delta impression), không trung bình ER.
5. Temporal coverage xét cặp đo, cohort coverage xét included/total/exclusions riêng.
   Local ID không resolve được có exclusion INCOMPATIBLE_SCOPE; weekly subtotal ghi
   cả phần cohort chưa resolve. Group không đoán metadata cho local ID chưa resolve.
   Chart grid một ngày lịch từ requestedStart theo zone: ngày không mẫu có gap/null/
   NOT_SYNCED, provenance rỗng; ngày có mẫu giữ timestamp thật. Mẫu đúng end giữ riêng.
6. Count dùng Long/addExact/subtractExact, ratio BigDecimal DECIMAL128 rồi Double hữu hạn.
   Không làm tròn UI. Overflow trả null, engine diagnostic COUNT_OVERFLOW. Do draft DTO
   chưa có OVERFLOW, bridge hiện trả INVALID_TARGET. Đề xuất Thiện ACK bổ sung reason
   riêng; chưa thay enum chung. Chưa đồng nghĩa hoàn tất policy lỗi production.
7. Freshness threshold truyền bắt buộc. 48h chỉ ở fixture. Card theo sample tốt; phép
   tính nhiều mốc theo timestamp thu cũ nhất của input thực được dùng, tránh che mẫu cũ.
   SourceSnapshotIds lấy từ input, subtotal chỉ dùng provenance của các bài được cộng.
8. Cache key gồm toàn query và namespace cố định của repository. Observe không refresh;
   LOADING/terminal tuần tự nền, initial UNAVAILABLE khác EMPTY. Source error giữ last
   good, lastSuccessAt/provenance và cập nhật lastAttemptAt/offline; freshness tính lại.
   Reattach không xóa lỗi attempt mới bằng trạng thái source cũ hơn. Cancel idempotent,
   chặn delivery đã queued; cancel khi loading khôi phục cache đọc được. Attempt mới
   cùng query thắng attempt cũ. Consumer đổi query phải cancel hai handle và check UI
   generation theo draft. Revision guard kiểm ở publication/callback dưới source lock.

## Artifact còn cần người xác nhận

- **Thiện:** consumer đã ACK `2012752`/`c2da648`; đối chiếu bản PARTIAL `aa5d592`, review overflow reason, derived metric
  interval/definition semantics, chart daily grid, rank per scope và stale threshold.
- **Minh:** Channel identity/scoped lookup, revision/invalidation serialization và ownership.
- **Nghị/SP-045 (lưu snapshot) + Đạt:** DAO/schema thật, period keys/FK, slot/base/version/order,
  consistent read/watch/attempt persistence và query-plan/migration/device tests.

Các API/SQL trên là gói review local, không phải ACK hay nghiệm thu tích hợp/live.
