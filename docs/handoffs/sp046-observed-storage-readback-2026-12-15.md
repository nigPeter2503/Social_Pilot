# SP046 observed 0.2 — mapping, storage và readback đề xuất

**HANDOFF_READY / PROPOSED, không phải runtime 0.2.** Đối chiếu code tại `c935b84e2ffcd65c2f45df53af28779eda1ffeca`, main `5937fa642b7597f98fb462dd4e1828729f395e7a`. Production0.1 **ALREADY_IMPLEMENTED** tại head này: shared Room/projection/default binding và migration7→8, giữ phạm vi review độc lập. Tài liệu này không sửa shared DTO/registry/AppContainer/builder/export, không chọn migration number, không chạy DDL trên DB và không cấp collection/live.

Nguồn quyết định: [Đạt storage/lifecycle](https://github.com/nigPeter2503/Social_Pilot/pull/127#issuecomment-7709697728), [Thiện readback](https://github.com/nigPeter2503/Social_Pilot/pull/127#issuecomment-7728241134), [Thiện xác nhận production0.1 c935b84e](https://github.com/nigPeter2503/Social_Pilot/pull/127#issuecomment-7728657481). Lịch version trong comment Đạt chỉ là dự kiến. ACK semantics/readback đã có; phần chờ là quyết định storage/runtime, không hỏi lại ACK chung.

## Symbol và authoritative mapping

Các đường dẫn dưới đây tính từ root repository; file/symbol hiện hữu, cột `observed_*` đều **đề xuất mới**. Không có collector0.2 sản xuất; `Sp045ProjectionCollector` là tuyến0.1, chỉ cung cấp seam/source inventory để thiết kế.

| Field collector/draft → nguồn có thẩm quyền | Kiểu/null/reason | Cột đề xuất | Readback0.2 |
|---|---|---|---|
| `Sp046ObservedConsumerDraft.VERSION`, `Metric.definitionId/definitionVersion/unit`; policy `E_ID`, `RATE_ID` + API suffix | contract0.2.0; hai ID đã pin trong [draft](../contracts/sp046-observed-consumer-0.2.0-draft.json), definitionVersion1 chỉ là definition observed đã định nghĩa, không phải producer content stamp; COUNT/PERCENT | attempts.contractVersion, metrics.definitionId/definitionVersion/unit | Hiển thị đúng contract/definition/version/unit/VI–EN label. Không đổi default0.1 hoặc lấy cache version khác |
| `MetricJob.scope` / `Snapshot.Scope.platform/account/externalAccountId/channelId/connectionRevision`; channel hiện hành trong transaction | enum + String + long; thiếu/mismatch ⇒ không admit. `account` là account type, externalAccountId là account identity | attempts.platform/accountType/accountId/channelId/connectionRevision | Full typed scope; không dùng displayName hoặc native post một mình |
| `Sp046ObservedPolicyProposal.Scope.grantDigest/apiVersion`; current grant producer trước collect/commit | SHA256 digest, API string bắt buộc. Snapshot.Scope không chứa grant digest; **WAIT** current-grant authoritative mapping từ Minh, không suy từ token/cache | grantDigest/providerApiVersion, scopeKey | Scope0.2 phải có digest/API; không log grant/token. Digest thiếu ⇒ unavailable/admission blocked |
| `Context.localPostId/externalPostId`; `MetricJob.PostTarget.postId` native → `SnapshotDao.Transaction.localPostId` → PublishedPost ownership | local/native String; phải resolve đúng channel/account/revision | localPostId/nativePostId | Giữ cả hai, UI không suy native từ local |
| `Snapshot.snapshotId`, `Snapshot.Key.collectionId/subjectType/subjectId`; `CollectionAttempt.attemptId` | UUID opaque do producer cấp; collection ≠ snapshot ≠ projection commit ≠ observed attempt. Failed collection có thể không có snapshot | inputs.snapshotId/collectionId/sourceAttemptId/subjectType/subjectId | Exact source refs, không sinh ID nguồn giả, không dùng observed attempt thay snapshot |
| `Snapshot.source`, `MetricSample.source/sourceRef`, `Observation.source` | API_THAT/MO_PHONG tách namespace; sourceRef bắt buộc cho input đã có | attempts.source; inputs.source/sourceRef | Không đổi fixture thành API/live chỉ do namespace. Giữ provenance/source restriction |
| `MetricSample.definition`, `MetricDefinition` immutable opaque adapter ID/metricKey/unit/entityType/measurementKind/aggregation/providerMetricName/filter/window/components | Raw registry không có numeric definitionVersion riêng; ID có version suffix không đủ để tự cấp version cho consumer mới. Raw definition payload giữ nguyên | inputs.rawDefinitionId/rawDefinitionJson/rawUnit/measurementKind | So khớp `rawDefinition(kind, api)` trong policy; giữ semantic payload, không diễn giải lại lifetime |
| `MetricSample.observedAt/observedAtBasis/collectedAt/providerPeriodStart/End/periodEvidenceRef/requestedPeriodStart/End`, Snapshot.collectionStartedAt/collectedAt | UTC epoch ms; provider period/request fields nullable theo nguồn. COLLECTION required trong observed draft. Không lấy UI clock làm event time | inputs.observedAt/collectedAt/observedAtBasis/providerPeriodStart/End/requestedPeriodStart/End/periodEvidenceRef; attempts.startedAt/completedAt | Đọc nguyên mốc gốc, nullable reason, client window không phải provider atomic snapshot |
| `Observation.kind/entityId/value/missingReason`; `CollectionAttempt.Outcome` error/adapterStatus/retryAfterAt | Long≥0 hoặc null có reason; input thiếu không fabricate row AVAILABLE. Không bỏ outcome thất bại khi không có snapshot | inputs.inputKind/valueInteger/missingReason/outcomeJson; metrics.valueText/nullReason/leafStatus | `0` giữ0; missing/zero follower/outside-window có reason riêng; E và rate độc lập |
| `Candidate.engagementObservationWindow/rateObservationWindow`, `Metric.status`, snapshot.status | Window nullable khi chưa có input; leaf AVAILABLE/UNAVAILABLE, aggregate PARTIAL không là leaf state. max span30000ms | metrics.windowStart/windowEnd/leafStatus; attempts.aggregateState | E mới hợp lệ + rate null ⇒ PARTIAL; rate last-good cũ ở cache riêng có attempt/time/error/stale |

Symbol: [collector0.1](../../android/app/src/main/java/com/socialpilot/app/data/local/analytics/Sp045ProjectionCollector.java), [frozen collection](../../android/app/src/main/java/com/socialpilot/app/data/repository/metrics/FrozenMetricCollection.java), [Snapshot](../../android/app/src/main/java/com/socialpilot/app/data/local/snapshot/Snapshot.java), [MetricSample](../../android/app/src/main/java/com/socialpilot/app/data/local/snapshot/MetricSample.java), [CollectionAttempt](../../android/app/src/main/java/com/socialpilot/app/data/local/snapshot/CollectionAttempt.java), [definition](../../android/app/src/main/java/com/socialpilot/app/data/local/snapshot/MetricDefinition.java), [draft shape](../../android/app/src/metricTest/java/com/socialpilot/app/core/Sp046ObservedConsumerDraft.java), [policy](../../android/app/src/metricTest/java/com/socialpilot/app/core/Sp046ObservedPolicyProposal.java).

## DDL đề xuất, không phải migration

Hiện có trong [SnapshotSchema](../../android/app/src/main/java/com/socialpilot/app/data/local/snapshot/SnapshotSchema.java): `metric_definitions(definitionId,payload)`, `snapshots(snapshotId,channelId,connectionRevision,source,subjectType,subjectId,collectionId,payload)`, `metric_samples(snapshotId,definitionId,periodKey,observedAt,payload)` và `metric_collection_attempts`. Projection0.1 có `analytics_projection_commits`, `analytics_projection_executions` và bảng plan liên quan; không tái sử dụng chúng cho payload0.2. Tất cả `observed_*` dưới đây chưa tồn tại. Tên/cột/FK còn cần Đạt chốt.

```sql
CREATE TABLE observed_attempts (
  attemptId TEXT NOT NULL PRIMARY KEY, -- UUID bền vững do observed admission cấp
  scopeKey TEXT NOT NULL, -- canonical typed tuple của toàn scope bên dưới
  source TEXT NOT NULL CHECK(source IN ('API_THAT','MO_PHONG')),
  platform TEXT NOT NULL, accountType TEXT NOT NULL, accountId TEXT NOT NULL,
  channelId TEXT NOT NULL, connectionRevision INTEGER NOT NULL,
  grantDigest TEXT NOT NULL, providerApiVersion TEXT NOT NULL,
  localPostId TEXT NOT NULL, nativePostId TEXT NOT NULL,
  contractVersion TEXT NOT NULL,
  generation INTEGER NOT NULL, attemptOrder INTEGER NOT NULL,
  startedAt INTEGER NOT NULL, completedAt INTEGER,
  state TEXT NOT NULL CHECK(state IN ('PENDING','COMPLETED','FAILED','CANCELLED','INTERRUPTED','RETIRED')),
  errorCode TEXT, aggregateState TEXT,
  UNIQUE(scopeKey, attemptOrder),
  FOREIGN KEY(channelId) REFERENCES channels(channelId) ON DELETE CASCADE
);
CREATE INDEX index_observed_attempts_scope_started
  ON observed_attempts(scopeKey, startedAt, attemptId);
CREATE INDEX index_observed_attempts_channel_revision
  ON observed_attempts(channelId, connectionRevision, state);

CREATE TABLE observed_metrics (
  attemptId TEXT NOT NULL, definitionId TEXT NOT NULL,
  definitionVersion INTEGER NOT NULL, unit TEXT NOT NULL,
  valueText TEXT, nullReason TEXT,
  leafStatus TEXT NOT NULL CHECK(leafStatus IN ('AVAILABLE','UNAVAILABLE')),
  windowStart INTEGER, windowEnd INTEGER,
  PRIMARY KEY(attemptId, definitionId, definitionVersion),
  CHECK((leafStatus='AVAILABLE' AND valueText IS NOT NULL AND nullReason IS NULL)
     OR (leafStatus='UNAVAILABLE' AND valueText IS NULL AND nullReason IS NOT NULL)),
  CHECK((windowStart IS NULL AND windowEnd IS NULL)
     OR (windowStart IS NOT NULL AND windowEnd IS NOT NULL AND windowEnd>=windowStart)),
  FOREIGN KEY(attemptId) REFERENCES observed_attempts(attemptId) ON DELETE CASCADE
);
CREATE INDEX index_observed_metrics_definition
  ON observed_metrics(definitionId, definitionVersion, unit, attemptId);

CREATE TABLE observed_inputs (
  attemptId TEXT NOT NULL, definitionId TEXT NOT NULL,
  definitionVersion INTEGER NOT NULL, ordinal INTEGER NOT NULL CHECK(ordinal>=0),
  inputKind TEXT NOT NULL, source TEXT NOT NULL,
  subjectType TEXT NOT NULL, subjectId TEXT NOT NULL,
  snapshotId TEXT, rawDefinitionId TEXT, rawPeriodKey TEXT,
  collectionId TEXT NOT NULL, sourceAttemptId TEXT,
  sourceRef TEXT NOT NULL, rawDefinitionJson TEXT NOT NULL,
  rawUnit TEXT NOT NULL, measurementKind TEXT NOT NULL,
  valueInteger INTEGER, missingReason TEXT, outcomeJson TEXT,
  observedAt INTEGER NOT NULL, collectedAt INTEGER NOT NULL,
  observedAtBasis TEXT NOT NULL,
  providerPeriodStart INTEGER, providerPeriodEnd INTEGER,
  requestedPeriodStart INTEGER, requestedPeriodEnd INTEGER, periodEvidenceRef TEXT,
  PRIMARY KEY(attemptId, definitionId, definitionVersion, ordinal),
  CHECK((valueInteger IS NULL AND missingReason IS NOT NULL)
     OR (valueInteger IS NOT NULL AND valueInteger>=0 AND missingReason IS NULL)),
  CHECK(collectedAt>=observedAt),
  CHECK((snapshotId IS NULL AND rawDefinitionId IS NULL AND rawPeriodKey IS NULL)
     OR (snapshotId IS NOT NULL AND rawDefinitionId IS NOT NULL AND rawPeriodKey IS NOT NULL)),
  FOREIGN KEY(attemptId,definitionId,definitionVersion)
    REFERENCES observed_metrics(attemptId,definitionId,definitionVersion) ON DELETE CASCADE,
  FOREIGN KEY(snapshotId,rawDefinitionId,rawPeriodKey)
    REFERENCES metric_samples(snapshotId,definitionId,periodKey) ON DELETE NO ACTION
);
CREATE INDEX index_observed_inputs_raw_ref
  ON observed_inputs(snapshotId,rawDefinitionId,rawPeriodKey);
CREATE INDEX index_observed_inputs_collection ON observed_inputs(source,collectionId);
```

`scopeKey` đề xuất canonical UTF8 typed tuple `(source,platform,accountType,accountId,channelId,revision,grantDigest,API,localPostId,nativePostId,contractVersion)` với tuple gốc lưu cạnh key; không delimiter/display label. `attemptOrder` được cấp tăng trong transaction cùng scope, không dựa UUID ordering/wall clock. Definition/version/unit thêm vào key readback của **từng metric**. `valueText` lưu COUNT long dạng thập phân hoặc PERCENT đúng representation của draft, không nhận là precision mới. Không đưa hai proposal definition vào raw `metric_definitions` trước quyết định registry.

Ordinal xác định theo kind/raw-ref trong từng metric; E có3 refs khi đủ, rate có4 khi đủ và có thể tham chiếu lại cùng raw refs của E. Failed outcome chưa có snapshot giữ sourceAttemptId/collection/source/error; không dựng snapshot ID. Nếu không có đủ authoritative raw definition/time/sourceRef, giữ lỗi cấp attempt thay vì tạo input hợp lệ giả. `rawDefinitionJson` giữ definition semantics của outcome, `rawDefinitionId` ở composite FK chỉ có khi raw sample đã tồn tại; missing count có raw sample vẫn giữ FK. FK nguồn **NO ACTION** bảo vệ bản đang được tham chiếu; cascade chỉ từ attempt→metric→inputs. Xóa raw snapshot khi còn last-good/reference phải thất bại hoặc được trì hoãn, không cascade mất provenance. FK tới source attempt composite hiện có cần đủ source/channel/subject/collection/attempt; cột sourceAttemptId riêng chưa đủ FK: **WAIT Đạt chọn composite columns hay ref archive**, không giả FK một cột.

## Transaction, latest và last-good

Đề xuất admission transaction đọc current scope/grant/ownership, cấp UUID+order và generation, ghi PENDING. Completion transaction đọc lại cùng source refs trong shared store, xác nhận current grant/revision/ownership/generation và newest admitted order; ghi mỗi metric/outcome/input nguyên tử, không có output nửa chừng. `latestAttempt` được xác định từ admission order theo full scope+metric definition/version/unit; outcome đến muộn không được thay latest. `lastGood` là **metric AVAILABLE gần nhất có đủ refs**, không phải cả attempt gần nhất. Có thể derive query, chưa thêm bảng pointer. Nếu Đạt chọn pointer/CAS thì phải FK composite đến metric và cùng transaction, không tự thêm migration.

| Chuyển / input | Latest / transaction oracle | Last-good / readback oracle |
|---|---|---|
| Admit n+1 khi n đang chạy | n+1 là latest PENDING; callback n có thể chỉ ghi diagnostic nếu policy cho phép, không promote | Good n−1 giữ nguyên, có cached/stale và mốc cũ |
| n+1 E=10, follower0 | Ghi E AVAILABLE10; rate UNAVAILABLE/null ZERO_DENOMINATOR; aggregate PARTIAL | Good E=n+1; good rate cũ giữ riêng, không đặt rate cũ vào attempt n+1 AVAILABLE |
| follower thiếu | E giữ nếu hợp lệ; rate null MISSING_COMPONENT | Không thay null thành0 hoặc dùng follower lịch sử |
| post window0..30000, follower30001 | E AVAILABLE nếu riêng E≤30000; rate null OBSERVATION_WINDOW_EXCEEDED | Good rate không đổi; window rate và refs thật vẫn hiện |
| ba counters window0..30000 / 0..30001 | Biên30000 hợp lệ,30001 E/rate null OBSERVATION_WINDOW_EXCEEDED | Không widen window hoặc sửa timestamp |
| cancellation/disconnect/generation đổi trước complete | Invalidate generation trước, không promote callback cũ. Hủy latest vẫn có outcome CANCELLED/RETIRED nếu được giữ, không resurrect scope | Không biến cache thành dữ liệu hiện hành của r+1 |
| lỗi storage sau metric insert trước inputs | Rollback cả completion, không đổi latest terminal payload/last-good | PENDING cũ hoặc trạng thái interrupt khi recover, không partially AVAILABLE |
| restart PENDING | Load UUID/state/refs, mark/reconcile INTERRUPTED theo quyết định owner, không gọi lại collector | Read-only cache giữ attempt/error/stale; không cấp lượt mới |
| read offline / query cùng UUID | Chỉ đọc, không collect/promote/rewrite time | Giữ0, >100%, null/reason; replay không tạo input/attempt mới |

Last-good query chỉ nhận metric AVAILABLE thuộc attempt COMPLETED đã vượt qua completion guard; callback superseded chỉ có diagnostic/state INTERRUPTED với error SUPERSEDED, không được insert metric AVAILABLE. FAILED/CANCELLED/RETIRED không là nguồn good. Cách lưu diagnostic này cũng cần Đạt chốt, không coi enum đề xuất là production contract.

`aggregateState` tính từ **hai leaf cùng attempt**: cả hai AVAILABLE→AVAILABLE; chỉ E AVAILABLE→PARTIAL; cả hai unavailable→UNAVAILABLE. Không có aggregate AVAILABLE ghép E mới với rate cũ. Proposal policy chỉ so sánh cùng full scope/definition/source, ordered non-overlapping windows; net observed counter change khác weekly delta. Không cộng lifetime/observed totals thành tuần/nhóm hoặc đổi mẫu số sang impression.

## Lifecycle và quyết định còn thiếu

Ngắt A/r: vô hiệu generation/ticket trước, transaction dọn đúng A và revision≤r; B và A/r+1 giữ nguyên. Reconnect r+1 có scopeKey mới dù account/post giống nhau; cache r chỉ hiện nếu chính sách cho phép và luôn gắn scope retired, không attach vào current. Đổi contract/definition/version/unit dùng readback key mới, không tái dùng good cũ như cùng metric. Không lưu/cấp credential từ read cache.

**WAIT Đạt**: chốt tên/cột/FK/index cuối, state enum và admission order/CAS; cách giữ current refs và last-good khi còn kết nối; giới hạn retention/cleanup và xử lý raw source đã bị yêu cầu xóa; chọn giữ archive refs hay chặn prune; FK source-attempt composite; trạng thái attempt dở/reconcile và error taxonomy. Không tự đặt TTL hay số ngày. Nếu phải xóa quyền nguồn khi disconnect, invalidation và xóa references/output/raw đúng scope cùng chính sách owner, không để FK NO ACTION thành lý do giữ nội dung trái chính sách. **WAIT Minh**: grant digest/current ownership producer và quyền/retention nguồn. **WAIT Nghị sau quyết định**: collector/Room/binding0.2 và focused/Room/restart/readback; Thiện nhận runtime để kiểm readback đã ACK. Live luôn gate riêng.

## Ca nghiệm thu thiết kế, tất cả NOT_RUN trên runtime0.2

| ID | Input cụ thể | Oracle độc lập | Trạng thái |
|---|---|---|---|
| O01 rollback | A/r, attempt n; inject storage failure sau metrics trước ordinal2 | Không có metric/input mới n sau rollback; last-good trước đó y nguyên | NOT_RUN |
| O02 restart | PENDING UUID u/order2 persisted; kill trước completion; mở cache | UUID u còn state dở/interrupted theo quyết định; provider call count không tăng; good/order1 hiện stale | NOT_RUN |
| O03 A/B | A/r và B/r có good; retire A/r, callback A đến sau; B đọc lại | Không resurrect A; B refs/value/error nguyên; không xóa r+1 | NOT_RUN |
| O04 out-of-order | Admit u1 rồi u2, complete u2(E10/follower20) rồi u1(E1/follower2) | Latest và good hợp lệ của u2:10/50%; u1 không promote | NOT_RUN |
| O05 independent good | u1 E3/rate150%; u2 E10/follower0 | Latest u2 E10/rate null ZERO_DENOMINATOR/PARTIAL; cached rate150% gắn u1, không AVAILABLE trong u2 | NOT_RUN |
| O06 windows | R2,C3,S5 tại0..30000, follower20 cùng window; lặp với cuối30001; trường hợp chỉ follower ngoài | 30000→10/50%; counters30001→null/null; chỉ follower30001→10/null/PARTIAL | NOT_RUN |
| O07 missing/zero | R=C=S=0,follower2; sau đó follower missing; sau đó thiếu SHARE | 0/0% AVAILABLE; 0/null MISSING_COMPONENT PARTIAL; null/null MISSING_COMPONENT | NOT_RUN |
| O08 keys | Same account/post nhưng r+1, hoặc contract/definition mới | Không reuse good r/version cũ; không auto collect | NOT_RUN |
| O09 retention | raw sample đang được inputs của good tham chiếu; prune source | FK/ref policy bảo toàn readback hoặc xóa có phối hợp theo quyết định; không orphan | NOT_RUN |

Kiểm trong lượt này: đọc contract/symbol/source, kiểm local links và `git diff --check`; [validator ví dụ0.1](../contracts/verify-analytics-examples.cjs) có thể chạy để xác nhận baseline, **không kiểm DDL/state0.2**. Chưa có validator thiết kế storage0.2; không tạo DB phụ/test-only để nhận production-ready. Android/device không chạy lại cho thay đổi tài liệu này.
