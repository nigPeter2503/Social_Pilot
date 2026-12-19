# SP-041 · Mở inbox, lọc cache và chọn comment để reply

**Đối chiếu SP-046 ngày 01/12/2026:** SP-041/#87 đã merge `8af857a`; main đã fetch
`8f1438f8a1a861d5bfd79a92b260ddc2e581ede5` có AppDatabase production v5 và
PublishedPost/comment DAO/binding. Các mô tả candidate/chưa merge/v4 bên dưới giữ làm
lịch sử tại SHA tương ứng. SP-046 dùng local lookup trên database chung, không hardcode
UUID của [mapping live 01/12](sp-041-production-posts-2026-12-01.json). Revalidate root r+1
không cấp quyền dùng snapshot r; READ_COMMENTS không cấp quyền metric. [Integration hiện hành](../sp-046-production-integration-2026-12-01.md).

## Worker chờ rate limit dài · 01/12/2026

Sau nhận xét P2 của Minh, giới hạn background retry dùng bốn lỗi fetch liên tiếp đã lưu trong `CommentAttempt`, không dùng số lần WorkManager đánh thức. WAIT/OFFLINE không tiêu ngân sách lỗi; coordinator vẫn chặn HTTP trước `retryAt` và resume đúng cursor ở lượt hẹn sau hạn. Trang commit thành công reset bộ đếm; foreground refresh có thể phục hồi sau hạn. Work Data, schema và API cache giữ nguyên. [Tái hiện và kiểm chứng Worker](../sp-041-worker-retry-verification-2026-12-01.md).

## Nghiệm thu live và mapping root · 01/12/2026

Hai grant app thật đã CONNECTED/READ_COMMENTS AVAILABLE ở revision 1. Facebook post `1427548503779474_122109617565532657` → local `3e31f36a-3d22-453c-b79c-5641389b2ab9`; IG media `18111630677338097` → local `cd5ae96d-4995-4559-9c5c-eb4da051c8f3`. [Mapping theo Channel/revision](sp-041-production-posts-2026-12-01.json) · [Evidence live](../sp-041-live-verification-2026-12-01.md).

Facebook 2 trang/4 ID, Instagram 4 trang/4 ID comment gốc; refresh không trùng và offline sau restart giữ nguyên IDs/checkpoint, Facebook còn nguyên sau lượt IG. Đây là API_THAT từ app OAuth và socialpilot.db v5, không phải fixture/Explorer. UUID chỉ có nghĩa trong install đã kiểm; consumer phải lookup/import bằng scope hiện hành, không hardcode các UUID vào máy khác. READ_COMMENTS không cấp quyền metric/reply. SP-045 tiếp tục nhận slot Snapshot/grant metric riêng; inbox nhận API/cache đã kiểm, không coi evidence dữ liệu này là kiểm UI SP-042.

## Reconnect cùng bài · 01/12/2026

Tiếp tục trên candidate PR #87 `61742018c906ba273d1d601fd5e7d1e2430be0fb`, merge-base `9991c9d`; main đã fetch `5fec7587b6e5687eab4673004d30a92fd18e224f`. Source đã kiểm được commit tại `30acd12ad50f1fdd897acaa3d6d62af783c213fa`, gồm fix reconnect `596f140` và OAuth/live harness; công bố trên PR #87 theo yêu cầu người dùng, chưa merge. Slot 4→5 đã có [ACK Thiện trên #113](https://github.com/nigPeter2503/Social_Pilot/pull/113#pullrequestreview-6115074469) và [bàn giao Đạt](https://github.com/nigPeter2503/Social_Pilot/pull/87#issuecomment-7283247653). Không còn chờ Brief/Version hoặc slot SP-041. Main vẫn v4; production v5 nằm trong candidate #87.

SP-045/SP-025 và inbox tiếp tục dùng `container.commentAccess.importPost(container.publishedPosts, currentScope, externalPostId)` trên IO. Sau reconnect/thay grant, phải gọi lại import cho **chính bài cũ**: ownership GET mới xác minh owner đúng revision hiện hành trước khi gọi `PublishedPostRepository.revalidateOwnership(Ownership, verifiedAt)`. API mới chỉ nhận ownership, không nhận nội dung mới. Trong transaction, chỉ root cùng platform/account type/channel/external account/post và revision thấp hơn được gắn lại revision mới; local ID, metadata và provenance từng field giữ nguyên. Root khác owner hoặc nguồn fixture bị từ chối; invalidation trước commit làm rollback. Consumer không tự dựng attestation từ request.

`upsert`, `upsertAll` và lookup giữ guard cũ: không tự nâng revision của root còn giữ lại. Callback/query/attempt r không được dùng quyền r+1. Cleanup retry r chỉ xóa comment/query/membership r, giữ root dùng chung, cache/work r+1 và kênh B. Snapshot phải mang revision riêng; local post ID ổn định không cấp quyền đọc snapshot của revision cũ.

Inbox tạo lại query từ Channel/revision mới sau import; checkpoint cũ không được chuyển sang query mới. `loadCached`, `refresh`, Worker và các trạng thái offline/permission/freshness giữ API hiện hữu. Kiểm chứng mới, ca tái hiện và giới hạn Meta live ở [báo cáo 01/12](../sp-041-continuation-2026-12-01.md). Các số kiểm chứng 30/11 bên dưới thuộc SHA cũ.

## Bàn giao production v5 ngày 30/11/2026 cho SP-042/043, SP-051, SP-045 và SP-025

Base tích hợp cuối `9991c9d` (ban đầu `81b46d0`), PR head đầu vào `236cc71`, code sau đồng bộ `4d000ad`. Đạt đã bàn giao slot 4→5 sau xác nhận #113 của Thiện. `AppDatabase.open()` mở `socialpilot.db` v5 với đủ migration 1→2→3→4→5. `container.publishedPosts` và `container.comments()` luôn được cấp từ CommentRoomStore trên cùng AppDatabase với Channel, Draft, Brief và Editor. Application cung cấp cùng repository cho Worker sau cold start. [Báo cáo production và log](../sp-041-production-v5-verification-2026-11-30.md) · [Gate Meta live riêng](../sp-041-live-manifest.json).

PublishedPost là root local chung có FK Channel và unique `(channelId, externalPostId)`. Luồng `importPost` xác minh ownership bằng GET rồi upsert trong transaction kiểm revision, không cần PublishJob. Comment/query trỏ về local post, membership trỏ query. Không tích hợp Snapshot/MetricSample hoặc publish queue trong lượt v5. Các kết quả candidate và blocker của các ngày trước bên dưới chỉ là lịch sử tại SHA được ghi.

| Người nhận | Cách dùng trên schema có DAO |
|---|---|
| Minh/SP-025 và SP-045 | Trên luồng IO lấy `channel = container.channels.find(channelId)`, tạo `scope = PublishedPostScope.from(channel.info)`. Gọi `container.commentAccess.importPost(posts, scope, externalId)` cho bài đã có. Facebook GET kiểm `id` và `from.id`, Instagram GET kiểm `id` và `owner.id`. Phải có READ_COMMENTS đã xác nhận trên đúng revision. Dùng `posts.lookupByExternalId(scope, externalId)` để tra `result.post.id` sau `FOUND`. Chiều ngược lại dùng `lookupByLocalId`. Một ID lặp trong cùng kênh trả lại local ID ban đầu. |
| SP-042 và Thiện/SP-051 | Lấy repository qua `container.comments()` trên luồng IO. Gọi `loadCached(query, ALL/HANDLED/UNHANDLED)`, `refresh(query, callback)`, và `cancel()` trên handle khi rời màn hình. Query đầu truyền cursor null. Mốc fresh của container là 5 phút kể từ trang terminal. Render rows cùng lỗi hoặc trạng thái offline, đọc lại sau callback. |
| SP-043 | Giữ `row.localPostId`, `row.observation.scope` (platform/channelId/revision), `row.observation.postId/commentId` và `row.parentCommentId` khi KNOWN. Kiểm lại revision và REPLY_COMMENT khi thao tác ở SP-043. Với GET replies, adapter cần comment cha đã lưu đúng kênh, revision và local post. |
| WorkManager | `CommentSyncWorker.enqueue(context, repo, query)` dùng network constraint, unique fingerprint và revision. Sau cold start, Application cung cấp cùng repository qua AppContainer. Chỉ gọi `afterInvalidation(channel, r)` sau khi owner commit tombstone `DISCONNECTED` tại chính revision r, hoặc commit revision lớn hơn r. `CONNECTED r` và `REAUTH_REQUIRED r` chưa chứng minh retirement và bị từ chối. Hook cancel và chờ WorkManager, hủy HTTP rồi dọn đúng r; lỗi cancel/cleanup giữ dữ liệu để retry cùng tuple. SP-024 chỉ reconnect lên r+1 sau cleanup thành công. |

**Query Meta.** API `v27.0`, Facebook Page dùng Page ID và `FB_TOPLEVEL/FB_STREAM` (pageSize tối đa 2 theo cấu hình đợt này). Instagram Professional dùng IG user ID, media ID và `IG_COMMENTS` (pageSize 1 theo IG-03). Revision Facebook legacy thiếu version dùng mặc định Page v27.0 của SP-022. Version tường minh khác trả lỗi scope. Grant, target và role phải gắn với lần nghiệm thu thực.

**Ví dụ fixture trên thiết bị.** Trang đầu chứa `c1`, trang hai bị 403 chưa phân loại. Kỳ vọng cache có 1 row, paging MORE, chưa có `lastCompleteSyncAt`. Sau mở lại Room, Worker dùng lại cursor, nhận `c1,c2` và trang terminal. Kỳ vọng đọc offline được 2 row và mốc hoàn tất. Kết quả từng môi trường nằm trong báo cáo. Payload omitted, deleted và parent UNKNOWN vẫn có trạng thái riêng.

## Hồ sơ lịch sử ở các SHA trước SP-022

Các mô tả AppDatabase v1, store RAM và những phụ thuộc của ngày 23/11 dưới đây chỉ áp dụng cho SHA ghi trong mỗi mục.

**Cập nhật 23/11/2026:** mã `f57cf55`, base main `a351435`, chạy mới **244/244** JVM, assemble/lint đạt (0 lỗi, 6 cảnh báo). Đã nhận payload SP-066 từ `eda55ac` và kiểm replay comment/parent/terminal/rollback. Store vẫn RAM; AppDatabase production v1. **Chưa có PublishedPost local ID production để SP-045 ghi snapshot POST.** Minh giao Channel DAO/revision/grant và policy SP-024; Đạt giao slot sau khi đối chiếu v2/v3 của Thiện. [Báo cáo/gate](../sp-041-production-readiness-2026-11-23.md) · [Manifest live NOT_RUN](../sp-041-live-manifest.json). Các kết quả 239 test bên dưới là lịch sử của revision cũ.

Nghị bàn giao API cho SP-042/043 và Thiện/SP-051. Các chữ ký và ca kiểm bên dưới áp dụng cho mã `a192d58003b2f7f6886587ac2adcfd7c133e24d1` của PR #87. JVM và thiết bị dùng store giao dịch **trong RAM** (`MO_PHONG`). Ứng dụng còn chờ Channel/DAO, Room và manifest đối chiếu provider thật để nghiệm thu dữ liệu. [Evidence Worker/cache](../sp-041-worker-cache-ig-fb.md)

## Chọn bài và tạo query

Lấy platform, loại account, channelId nội bộ, externalAccountId và connectionRevision dương từ Channel hiện hành. Tra `PublishedPostRepository.lookupByLocalId(scope, localPostId)` hoặc `lookupByExternalId(scope, externalPostId)` và dùng `LookupResult.post.externalPostId` khi `FOUND`. Adapter cần `CommentAdapter.Binding` xác minh ownership của bài và quan hệ với target trong cùng scope. Lấy pageSize trong giới hạn của binding, version từ cấu hình đã kiểm.

| Nguồn | Account và query | Post và target |
|---|---|---|
| Instagram Professional | `Account.INSTAGRAM_PROFESSIONAL`, `Query.IG_COMMENTS` | externalAccountId là IG user ID, postId là media ID. Với `Target.POST`, targetId bằng media ID. Với `Target.COMMENT`, giữ media ID ở postId và truyền ID comment cha vào targetId để đọc replies. |
| Facebook Page | `Account.FACEBOOK_PAGE`, `Query.FB_TOPLEVEL` hoặc `Query.FB_STREAM` theo filter provider | externalAccountId là Page ID, postId là ID bài Facebook. Target POST dùng lại ID bài, target COMMENT dùng ID comment đã bind. |

Facebook và Instagram truyền threadId = null, apiVersion dạng `vN.N`. Nhánh LinkedIn trong code dùng `LINKEDIN_MEMBER`/`LINKEDIN_ORGANIZATION`, `LI_COMMENTS`, post URN, thread URN đã xác minh, comment URN đầy đủ nếu đọc replies và version YYYYMM. `historyFrom` là mốc bao gồm, epoch ms hoặc null. Pull luôn truyền cursor null. Coordinator khôi phục cursor từ checkpoint của queryFingerprint, trong đó có cả target, filter provider, pageSize, historyFrom và revision. Bộ lọc handled dưới đây chỉ dùng khi đọc cache. [CommentPageRequest](../../android/app/src/main/java/com/socialpilot/app/data/remote/social/CommentPageRequest.java)

## Mở inbox → đọc cache → kéo làm mới → đọc lại

Ví dụ IG dùng `channel` kiểu `ChannelInfo`, `post` kiểu `PublishedPost` đã tra đúng scope và `repo` kiểu `CommentRepository` dùng chung với Worker. Ví dụ dùng version và pageSize của fixture. `showIfCurrent` là hàm của màn hình, chuyển sang main thread và kiểm phiên màn hình/query trước khi vẽ. Các lần đọc cache chạy trên IO.

```java
CommentPageRequest q = new CommentPageRequest(
        CommentPageRequest.Account.INSTAGRAM_PROFESSIONAL, channel.channelId,
        channel.connectionRevision, channel.externalAccountId, post.externalPostId,
        CommentPageRequest.Target.POST, post.externalPostId, null,
        CommentPageRequest.Query.IG_COMMENTS, 2, null, "v27.0", null);
CommentStore.Handled filter = CommentStore.Handled.ALL;
CommentRepository.View first = repo.loadCached(q, filter);
showIfCurrent(q, first);

// Khi người dùng kéo làm mới, giữ handle theo vòng đời của màn hình.
Cancelable pull = repo.refresh(q, (CommentSyncCoordinator.Result result) -> {
    CommentRepository.View updated = repo.loadCached(q, filter);
    showIfCurrent(q, updated);
});
// Khi đóng/đổi query, vô hiệu phiên hiển thị cũ rồi gọi:
pull.cancel();
```

`loadCached(CommentPageRequest, CommentStore.Handled)` trả một `View` đồng bộ. Đổi giữa `ALL`, `HANDLED`, `UNHANDLED` bằng cách đọc lại. `refresh(CommentPageRequest, CommentSyncCoordinator.Callback)` trả `Cancelable`. Callback nền `complete(Result)` trả kết quả lượt pull với `state()/reason()/error()/retryAt()`. Dữ liệu hiển thị nằm trong `View.rows()`. Hủy handle gỡ listener đó, listener khác cùng query vẫn có thể nhận kết quả. Khi cần vẽ spinner, đọc lại trong lúc pull đang chạy. Consumer tự kích hoạt đọc lại sau pull, đổi filter hoặc khi biết Worker đã chạy. Repository hiện chưa cung cấp observer cache, API đánh dấu handled hay cờ handled cho từng row của danh sách ALL. [Repository](../../android/app/src/main/java/com/socialpilot/app/data/repository/comment/CommentRepository.java) · [Coordinator](../../android/app/src/main/java/com/socialpilot/app/data/repository/comment/CommentSyncCoordinator.java) · [Cache](../../android/app/src/main/java/com/socialpilot/app/data/local/comment/CommentCache.java)

| SP-042/Thiện-SP-051 đọc từ View | Cách hiển thị |
|---|---|
| `LOADING` | Hiện tiến trình cùng các rows đang có. |
| `EMPTY` | Đã hoàn tất sync, online và bộ lọc hiện tại rỗng. `NO_CACHE` là chưa có checkpoint. `PARTIAL` là có checkpoint chưa hoàn tất, xem thêm paging/paginationReason. |
| `OFFLINE_CACHED` / `OFFLINE_NO_CACHE` | Báo offline. Trường hợp đầu giữ danh sách hoặc kết quả rỗng đã biết. Cache vẫn có thể tồn tại khi bộ lọc hiện tại trả 0 hàng. |
| Lỗi trang sau | Khi online, `ERROR` có thể đi cùng rows trang trước và `paging() == MORE`. Khi offline trạng thái ưu tiên offline. Giữ rows, đọc `failure()/error()/retryAt()` để hiện lỗi và thời điểm thử lại. `lastAttemptAt()` ghi lần thử, `lastCompleteSyncAt()` và `freshness()` theo lần hoàn tất. |
| Cần kết nối lại | Kiểm `connection() == REAUTH_REQUIRED` hoặc `error() != null` và `error().nextAction == RECONNECT` kể cả lúc offline. Truy cập revision đã nghỉ có thể trả `ERROR` với rows rỗng. Thiếu quyền có action `RESOLVE_PERMISSION` riêng. |

**SP-042** hiển thị `StoredComment.authorDisplayName`, `message/contentState` (AVAILABLE, OMITTED, DELETED), `createdAt/timeMissingReason`, `parentState/parentCommentId` và `needsRefresh`. Các field trên row giữ metadata đã biết khi provider trả sparse. Cache sắp theo createdAt giảm dần, ngày thiếu xuống cuối, rồi commentId. **SP-043** lấy FK `row.localPostId`, ID bài/media và comment phía provider từ `row.observation.postId/commentId`, parent từ `row.parentCommentId` khi `parentState == KNOWN`. UNKNOWN giữ nguyên quan hệ chưa rõ. Lưu selection cùng `row.observation.scope` (platform/channelId/connectionRevision). Quyền tại lúc đọc nằm ở `row.observation.replyCapability` (operation, availability, reasonCode, verifiedAt). Trước gửi, SP-043 phải đối chiếu lại Channel đang kết nối, revision và capability `REPLY_COMMENT/AVAILABLE` từ binding hiện hành, cùng nội dung đã duyệt. API inbox cung cấp selection và quyền đã quan sát. API gửi reply và đối soát sau mất phản hồi thuộc SP-043.

**Ca đối chiếu tại mã bàn giao.** Trong `CommentSyncTest`, `instagramWorkerResumesEachQueryAndDeduplicatesOverlappingPages` dựng lại coordinator, resume bốn query và dedup. `instagramPageTwoNetworkLossKeepsFirstPageThroughWorkerRetry` và `nextPage429PreservesCacheAndHonorsDeadlineAcrossRestart` kiểm giữ dữ liệu, chờ hạn và resume đúng cursor. `lateInstagramPageCannotAdvanceCheckpointAndFacebookJobSurvivesCleanup` kiểm response IG đến muộn và job Facebook vẫn chạy. 239/239 JVM tại `a192d58`. Instrumentation 3/3 trên Pixel 9 API 37 x86_64 dùng mã ứng dụng và harness của `c1f197d`. [Test JVM](../../android/app/src/test/java/com/socialpilot/app/data/remote/social/CommentSyncTest.java) · [Evidence thiết bị](../sp-041-worker-cache-ig-fb.md)

## SP-041 · Hồ sơ PublishedPost v0.1.0

Owner: Tô Lãng Nghị / TV4. **MO_PHONG harness; chưa tích hợp Room/Channel production.**
Không thay Social v1, Analytics draft-4 hoặc Room contract đã có. Chữ ký dưới đây
là API module đề xuất để Minh/Đạt và consumer review, chưa có ACK.

## API đã có code độc lập

Package `com.socialpilot.app.data.local.publishedpost`:

```java
PublishedPostRepository.forProduction(PublishedPostStore store); // chỉ nhận API_THAT
PublishedPostRepository.forSimulation(PublishedPostStore store); // chỉ nhận MO_PHONG
WriteResult upsert(PublishedPostInput input);
WriteResult upsertAll(List<PublishedPostInput> inputs);
LookupResult lookupByExternalId(PublishedPostScope scope, String externalPostId);
LookupResult lookupByLocalId(PublishedPostScope scope, String localPostId);
```

`PublishedPostScope` chứa platform, accountType (PAGE/PERSON/ORGANIZATION), channelId,
connectionRevision dương và externalAccountId. Không chứa displayName/credential.
ID/URN giữ nguyên chuỗi; không parse số/cắt ID/suy ownership từ prefix.

`PublishedPostInput.Ownership` là kết quả binding **tin cậy từ caller**, chứa đúng
scope, externalPostId và evidenceRef đã che. Constructor không chứng minh ownership
ngoài provider. Minh phải cung cấp lookup/mapping đã xác minh; không được tạo binding
bằng cách sao chép request không tin cậy. Input còn có metadata nullable, receivedAt
epoch ms, providerUpdatedAt nullable, source và sourceRef nhãn evidence. Không nhận
token/tokenReference/raw response. Caller normalize trước khi gọi, chạy trên IO executor.

`WriteResult.status=COMMITTED` chỉ sau transaction commit; entries có action
INSERTED/UPDATED/UNCHANGED/STALE và row ID local ổn định. STALE là no-op có chủ đích,
không cập nhật watermark hoặc provenance. Batch có lỗi trả entries rỗng và rollback
tất cả insert/update, kể cả batch nhiều kênh. Không có PublishJob hoặc approval FK.

Lookup trả FOUND với post; MISSING chỉ khi Channel/scope hợp lệ và không có row.
Các status CHANNEL_MISSING, SCOPE_MISMATCH, DISCONNECTED, AUTH_REQUIRED,
OWNERSHIP_CONFLICT, METADATA_CONFLICT, PROVENANCE_REJECTED và STORAGE_ERROR giữ
ý nghĩa riêng; failure không chứa post hoặc exception/message/SQL thô. Local ID
của kênh khác hoặc revision cũ không được trả ra ngoài scope. API synchronous,
không tự gửi HTTP, không tự retry, không ghi log.

## Transaction port cần Minh/Đạt bàn giao

`PublishedPostStore.transaction(Work<T>)` phải gọi `RoomDatabase.runInTransaction`
trên **cùng AppDatabase** với Channel. `Transaction.channel(channelId)` đọc projection
ChannelState `{scope,status}` ngay trong transaction. Invalidation/disconnect,
reconnect/account replacement và mọi post writes dùng cùng database transaction
boundary. Không nối bằng lookup OAuth ngoài Room rồi ghi post ở transaction khác.

`byExternalId(channelId, externalPostId)` và `byLocalId(id)` là DAO nội bộ; không
phơi ra UI/consumer để bypass guard. `insert` dùng ABORT; `update` giữ PK và business
key, bắt buộc affectedRows=1. Adapter store phải ném lỗi constraint/IO/commit và
rollback; không nuốt lỗi trả null. Repository kiểm Channel trước xử lý và trước
kết thúc transaction. Port mới bảo đảm serialization, FK và durability thực tế.

Cùng khóa `(channelId, externalPostId)` giữ ID UUID ban đầu. Khác channel tạo row
riêng. Row đã lưu khác identity/platform/account/revision/source bị từ chối, không
chuyển subject hoặc tự nhận lại sau reconnect. SP-024/Minh cần chốt cleanup root
riêng kênh, tách khỏi publish tombstone N1 chưa duyệt. Harness mô phỏng xóa post
độc quyền khi disconnect; đây chưa phải hook cleanup production đã ký nhận.

## Merge metadata đề xuất

- Null/vắng cùng nghĩa omitted/unknown: giữ content/permalink/publishedAt đã biết.
  Chuỗi content rỗng là giá trị thật. Không có lệnh xóa metadata ngầm.
- Khi cả hai có providerUpdatedAt, so timestamp provider; nếu không, so receivedAt.
  Response nhỏ hơn watermark là STALE, kể cả receipt mới hơn nhưng provider cũ hơn.
- Cùng version và field đã biết khác nhau: METADATA_CONFLICT, rollback batch,
  caller cần refresh/đối soát; cùng version được bổ sung field trước đó null.
- Khi đã biết providerUpdatedAt, response không có provider timestamp chỉ được bổ
  sung field thiếu, không thay field đã biết. Field khác trả METADATA_CONFLICT.
  Response mới có provider timestamp được ưu tiên theo timestamp provider.
- receivedAt lưu max của các response đã accept; không thay publishedAt. Giữ
  providerUpdatedAt đã biết khi response omitted. Quy tắc này bảo thủ, chưa có ACK
  mapping/version provider. Không khẳng định giải quyết thứ tự chỉnh sửa khi provider
  không cấp version đáng tin cậy; khi cả hai thiếu, receipt order là fallback tường minh.
- sourceRef/ownershipEvidenceRef là evidence response/binding cuối được accept.
  contentSourceRef/permalinkSourceRef/publishedAtSourceRef giữ evidence từng field
  khi omitted, không gán response sparse thành nguồn của metadata cũ.
- Canonical permalink chỉ nhận HTTPS, có host, không userinfo/query/fragment/port.
  URL có credential/signed query bị từ chối; caller phải cung cấp canonical public
  URL đã xác minh hoặc omitted. Không tự strip URL hay bịa permalink. Đây là giới
  hạn draft: link Facebook dạng query cần mapping canonical được Minh xác nhận.
- SourceRef/evidenceRef chỉ nhận nhãn allowlist; không nhận URL/Bearer. Không có
  trường credential hoặc response thô. Caller phải giữ secret ngoài normalized
  content/ID/evidence, không nhét credential vào trường văn bản. toString redacted;
  lỗi storage trả mã cố định. API_THAT do trusted caller xác nhận, không do enum
  tự chứng minh; harness test policy không phải thu API thật.

## Room draft và gate

[Entity](../drafts/sp-041-published-post/PublishedPostEntity.java.template),
[DAO](../drafts/sp-041-published-post/PublishedPostDao.java.template),
[SQL](../drafts/sp-041-published-post/migration.sql.template) là template **không compile,
không execute, không có version**. FK Channel không bị bỏ; placeholder chưa biết
tên class/table/PK. Dự kiến FK channelId → Channel PK, CASCADE cho root sync độc quyền,
unique `(channelId,externalPostId)` BINARY, index `(channelId,publishedAt,id)` hỗ trợ
lookup/channel cleanup/thời điểm. Cần Đạt/Minh xác nhận cascade và coexist với SP-025.
Không backfill post từ Draft, fixture hoặc PublishJob không có ID provider.

Minh cần bàn giao commit/schema Channel, tên/kiểu PK, scoped DAO lookup, identity
tuple, revision bền vững không tái dùng, trạng thái kết nối, lifecycle cleanup và
ownership evidence của bài. Đạt cần pin base/schema SHA, owner giữ slot, source/target
version, thứ tự Channel → PublishedPost với slot Brief/version liên quan và mọi
migration path hỗ trợ. Chưa có các artifact này trên checkout/refs đã đọc.

Sau khi nhận: resolve template, viết RoomStore mapper, đăng ký entity/DAO/migration
đúng slot trong AppDatabase/builder, export schema bằng annotationProcessor hiện hữu,
kiểm fresh install và mọi upgrade path. Migration test seed v1 ID 7/11/42, topic
NULL, deleted sequence 50; kiểm thứ tự và next ID >50; thêm FK/unique/index/rollback,
restart/reconnect và device API 23/36. Không destructive fallback.

## Consumer

- **SP-041 (lưu comment/checkpoint):** lookup native post ID bằng scope; dùng post.id làm FK, giữ native
  ID cho CommentPageRequest.postId/CommentRecord.postId. Comment DTO hiện hữu chỉ có
  platform/channel/revision; bổ sung account/identity từ binding Channel tin cậy,
  không đoán từ ID. Adapter comment đã bàn giao giữ nguyên; post↔thread LinkedIn vẫn cần evidence riêng.
  Khi lưu page/checkpoint, lookup và write phải trong cùng transaction hoặc store
  adapter dùng chung Transaction, không gọi lookup public rồi ghi transaction khác.
- **SP-045 (lượt metric bài T1):** resolve row cùng scope trước gắn snapshot POST. Không lấy external
  ID từ kênh khác làm local FK. Fixture không được nhập lịch sử production.
- **Minh/SP-025:** dùng cùng `(channelId,externalPostId)` để upsert/reconcile bài
  đã đăng; giữ local ID. PublishJob association nếu cần thuộc slot/task khác.

Facebook SP-018 có refs Page/bài ở hồ sơ FB-01/02/09, chưa bind revision app hiện
hành. LinkedIn SP-019 LI-01–09 live NOT_RUN; post/thread fixture chỉ MO_PHONG. Task
này không seed bất kỳ ref spike nào vào database và không dựng ID quan hệ suy đoán.
