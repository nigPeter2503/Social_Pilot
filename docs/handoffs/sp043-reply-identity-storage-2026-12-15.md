# SP043 + SP044 — định danh hành động, approval, claim và UNKNOWN

**HANDOFF_READY / PROPOSED**, bản gốc tại SP043/PR149. Source đối chiếu `f054f34e3c900512cc2253fb2c944bbec1d8fa4a` (SP043) và `3fb9111917c9dc0209b4783c1cb5e91df28ed100` (SP044). Core generation/exact text approval của SP043 và OFF/final recheck của SP044 **ALREADY_IMPLEMENTED** tại các SHA này; không nhận tài liệu này là composer/worker/Room/send mới. PR151 dẫn commit của bản gốc này, không chép định nghĩa hoặc merge branch149.

Nguồn: [Đạt SP043](https://github.com/nigPeter2503/Social_Pilot/pull/149#issuecomment-7709788447), [Thiện context/composer](https://github.com/nigPeter2503/Social_Pilot/pull/149#issuecomment-7727854870), [Minh D2 đã chốt nguyên tắc](https://github.com/nigPeter2503/Social_Pilot/issues/45#issuecomment-7685339621), [Đạt SP044](https://github.com/nigPeter2503/Social_Pilot/pull/151#issuecomment-7709790305), [Thiện final gate](https://github.com/nigPeter2503/Social_Pilot/pull/151#issuecomment-7727855276), [Minh đối chiếu chung](https://github.com/nigPeter2503/Social_Pilot/issues/54#issuecomment-7728684036). ACK consumer và D2 không phải quyền gửi hay quyết định schema. Không tự cấp migration number theo lịch dự kiến.

## Field có thật và khoảng trống producer

| Field → symbol/file thật | Hiện có / mapping dự kiến | Thiếu / điều kiện chặn |
|---|---|---|
| `InboxRepository.SelectedComment(selection,postContext,currentReplyCapability)`; `select()` | Revalidate query/Room row trong read transaction và current channel revision; consumer nhận selection+post | Selected capability là dữ liệu đọc, không là write ticket/current credential; phải recheck lúc claim/dispatch |
| `selection.query`: `CommentPageRequest.platform/account/externalAccountId/channelId/connectionRevision/apiVersion` | platform, account.type, externalAccountId → `CommentContext.platform/accountType/accountId`; giữ channel/revision riêng | Mapping account ổn định qua reconnect/xóa/tạo lại channel cần Minh/Đạt xác nhận; displayName/tokenReference không là identity |
| `StoredComment.localPostId`, `observation.postId/commentId` và `postContext.id/externalPostId/scope` | local+native post phải khớp ownership; nativeCommentId opaque giữ nguyên, LI dùng full composite URN | Room `comments` PK(platform,channelId,commentId), localPostId là FK; **không có localCommentId riêng**. Không fabricate UUID local comment; dùng composite Room key cho local reference |
| `query.query/queryFingerprint/target/targetId/threadId`, `StoredComment.observationQuery` | queryFingerprint/target/thread giữ provenance selection; FB/IG threadId=null theo query contract, LI cần mapped thread URN | Query fingerprint chứa pageSize/history/revision, không thể là stable action identity. thread/targetId không được mất ở adapter context dù `CommentContext` chỉ có query/target/thread, chưa có targetId riêng |
| `StoredComment.parentState/parentCommentId`; raw `CommentRecord.parentState` | ROOT→ROOT/null; KNOWN→REPLY/parent ID; UNKNOWN→UNKNOWN. Retained parent có thể đến từ observation trước | Không coi retained parent là fresh ownership proof; needsRefresh/conflict/UNKNOWN chặn. Minh cần xác nhận parent thuộc đúng post/channel hiện hành; không lấy parent từ một comment khác |
| `StoredComment.message/contentState/needsRefresh`; raw `observation.providerUpdatedAt/syncedAt/source/sourceRef` | Nội dung hiển thị có thể retained khi sparse payload; original source refs/timestamps cần giữ | `providerUpdatedAt` nullable, `syncedAt` là receipt, không là immutable authoritative content/sourceVersion. StoredComment chưa giữ riêng contentSourceRef cho message retained; không hash payload thiếu để nhận stamp có thẩm quyền |
| `PublishedPost.content/contentSourceRef/providerUpdatedAt/receivedAt/sourceRef/ownershipEvidenceRef` | Có post text nullable và provenance từng field; `SelectedComment.postContext` cũng có thể null | Thiếu text/nguồn/version thì MISSING_CONTEXT, không điền rỗng/version1. `receivedAt` không thay provider content revision; retained field giữ nguồn riêng |
| `CommentContext.source/sourceVersion/contentVersion/toneVersion/postText/commentText/tone/language` | Các field bắt buộc có từ trusted producer/config; `key()` gồm tuple/content để guard callback | Chưa có producer immutable source/content stamp và tone config version thực. `key()` chứa text, không ghi log; không dùng làm anti-duplicate key |
| `AutoReplyPolicy.Config.version/evaluationVersion/faqVersion/approvedFaq/zoneId`, `Input.*` | Config version dùng hiệu lực, FAQ/version dùng exact answer; Decision giữ contextKey/content/configVersion/revision | Config là pure input, chưa durable/approved FAQ metadata. `evaluationReviewed=true` fixture không là calibration; cần bản đánh giá thực đã duyệt |

Files: [SelectedComment/select](../../android/app/src/main/java/com/socialpilot/app/data/repository/comment/InboxRepository.java), [query](../../android/app/src/main/java/com/socialpilot/app/data/remote/social/CommentPageRequest.java), [StoredComment](../../android/app/src/main/java/com/socialpilot/app/data/local/comment/StoredComment.java), [raw observation](../../android/app/src/main/java/com/socialpilot/app/data/remote/social/CommentRecord.java), [Room entities](../../android/app/src/main/java/com/socialpilot/app/data/local/commentsync/CommentTables.java), [post metadata](../../android/app/src/main/java/com/socialpilot/app/data/local/publishedpost/PublishedPost.java), [context](../../android/app/src/main/java/com/socialpilot/app/domain/commentai/CommentContext.java), [draft](../../android/app/src/main/java/com/socialpilot/app/domain/commentai/ManualReplyDraft.java), [service](../../android/app/src/main/java/com/socialpilot/app/data/commentai/CommentAiService.java). SP044 policy file được ghim trong packet PR151 riêng.

## Identity đề xuất dùng chung, chưa chứng nhận ổn định

Canonical tuple đề xuất, fixed-position JSON UTF8 với null có kiểu:

```text
["reply-action/0.1", sourceNamespace, platform, accountType,
 canonicalExternalAccountId, nativePostId, canonicalThreadId,
 verifiedParentKind, verifiedParentNativeId, nativeCommentId, "REPLY_COMMENT"]
```

`sourceNamespace` tách fixture/API; platform/accountType/account native chuẩn tách người sở hữu; native post/thread/parent/comment xác định đích hành động. FB/IG thread null chỉ khi producer xác nhận query không dùng thread riêng; ROOT có parent null chỉ sau xác minh ROOT. LI phải full thread/composite comment URN, không cắt số. Parent UNKNOWN không được canonicalize thành ROOT. Cùng native comment mà parent/thread conflict ⇒ quarantine/block mapping, không cấp action key mới để gửi lại.

Hash SHA256 canonical tuple có thể dùng làm index nhưng phải giữ tuple/version hoặc tombstone representation đã owner duyệt để kiểm conflict. Không hash dữ liệu thiếu rồi nhận identity hợp lệ. Không đưa localPostId/local Room comment key/channelId/revision/config/FAQ/tone/language/content/approval vào action key: những thứ này có thể đổi trong reconnect/reimport/edit, không làm hành động đã gửi trở thành mới. Giữ chúng trong scope/approval/decision và recheck quyền hiện hành. Không đưa mode MANUAL/AUTO: SP043 và044 tranh **cùng claim** trên cùng đích/hành động, không gửi trùng qua hai module. Nếu nghiệp vụ cho phép nhiều reply khác nhau cho một comment, owner phải định nghĩa hành động bổ sung và cách reconcile; packet này không tự mở luật đó.

Phân biệt: action key sống qua reconnect/config/FAQ; scope hiệu lực `(platform,accountType,accountId,channelId,connectionRevision,grant/ownership)` thay đổi khi kết nối đổi; draftId/decisionId/attemptId/sessionId/logical requestId/gateway requestId dùng trace, không là duplicate identity. `CommentAiService` đã tạo session UUID riêng; requestId do gateway cấp, mapping durable trace còn là đề xuất. Không dùng requestId thay action key. `scope` string của AutoReplyPolicy chưa phải typed canonical proof.

**WAIT Minh/Đạt** authoritative account continuity + parent/thread mapping (đặc biệt channel bị xóa/tạo lại, native ID khác namespace). Cho đến khi có producer mapping này không thể nhận stable action identity đã IMPLEMENTED hoặc cấp send. Missing account/parent/context ⇒ chặn, không fallback queryFingerprint, commentId đơn lẻ hoặc displayName.

## Core → storage đề xuất của Đạt

Mọi bảng dưới đây đều **đề xuất**, chưa có entity/DAO/shared registration. Existing tables chỉ chứa comment/post/query/cache, không có ReplyDraft/Approval/Attempt hay tombstone durable.

| Core / nguồn | Storage đề xuất, PK/unique/index | Quy tắc transaction/readback |
|---|---|---|
| `ManualReplyDraft.context/text/state/generation` | ReplyDraft PK draftId; scope tuple + Room local refs + stableActionKey (nullable khi mapping thiếu), contentRevision, exactText, source/content/tone stamps, language, generation/state; index(channelId,revision,state) | Đổi text/tone/language/selection tăng revision/generation, invalidate approval/suggestion; không ghi state mới cho callback cũ |
| `approve(userConfirmedText)` khóa exact text | ReplyApproval PK(draftId,approvedVersion), FK draftId, exactText + approvedHash + hashAlgorithm/encoding + contentRevision + stamps + confirmedBy/confirmedAt | So cả bytes/version/stamps của nội dung hiện tại; không chỉ hash bằng label. Đề xuất UTF8 SHA256 exact text, không trim/normalize sau approve. Edit hoặc context đổi ⇒ không reusable |
| `send(Gate,Transport)` in-process lock | ReplyAttempt PK attemptId; FK approval(draftId,approvedVersion); UNIQUE(draftId,approvedVersion); stableActionKey, dispatchPhase, outcome, providerReplyId, evidence refs, claim time, scope/generation, trace; index(channelId,revision,state) | Core lock/fake transport không là durable guarantee. Attempt append/transition phải atomic với claim; uniqueness draft version chỉ bổ sung, không chống reconnect/config/new decision |
| Shared action claim mới | ReplyActionClaim PK stableActionKey; canonical identity/tombstone representation, currentAttemptId FK, outcome/dispatchPhase, reconciliation status/evidence/user confirmation, version for CAS | Claim UNIQUE theo action, dùng chung manual/auto. SUCCESS/UNKNOWN/IN_FLIGHT cũ chặn attempt mới. Không unique chỉ decisionId; không xóa claim để retry. Cơ chế retry sau owner-approved proof chưa chốt |
| `Config`, trusted evaluation/FAQ | PolicyRevision PK(channel/configVersion), scope, opt-in, dailyLimit, zone, evaluation ref; ApprovedFAQ PK(faqId,version), answerHash/exact answer, approver/time/source | OFF mặc định; immutable revision. Không nhận input AI/comment là config/approval/FAQ trusted |
| `Decision` + latest Input | ReplyDecision PK decisionId, context tuple/stamps, exact proposed content/hash, policy/FAQ/evaluation versions, reason, source refs, actionKey | ELIGIBLE là đề nghị, không là quyền gửi; không dispatch decision nếu config/selection/content đã đổi |
| daily quota | QuotaBucket PK(stable approved account/channel identity, localDate, IANA zone); used/reserved; CAS/version; ReplyAttempt liên kết reservation | Nguồn ngày từ clock+zone trusted; không nhận caller day. Reserve quota + shared unique claim trong cùng transaction với final recheck. Reconnect/config/FAQ không reset bucket; chỉ ngày mới đổi bucket, tombstone vẫn giữ |

Approval giữ nội dung đã được duyệt chính xác; anti-duplicate giữ hành động độc lập với phiên bản nội dung. Hai draft/version/decision mới không được vượt claim cũ. FK nội dung có thể cascade theo cleanup owner; claim/tombstone giữ qua disconnect không được FK CASCADE vào channel/draft sẽ bị xóa. Cách tách/tối thiểu hóa native identity còn WAIT retention/security owner, không thêm DB/RAM history tạm để giả durable.

Claim transaction đề xuất: (1) resolve current config/scope/grant/REPLY_COMMENT/ownership/parent; (2) exact context/source/content/tone/FAQ/evaluation/approval recheck, generation current; (3) đọc prior shared claim và quota; (4) CAS/create action claim + attempt + reservation cùng commit; (5) cấp dispatch ticket gắn generation/revision/approved bytes; transport phải có invalidation/current gate đồng bộ trước dispatch. Một boolean capability chụp trước HTTP không xử lý được revoke race. Sau dispatch có thể xảy ra thì không được hoàn quota/xóa claim chỉ vì cancel. Đạt/Minh cần chốt linearization/invalidation transport; không nhận provider exactly-once.

## State và bằng chứng gửi

Tên `PRE_DISPATCH`/`MAY_HAVE_DISPATCHED`/`DEFINITE_NOT_DISPATCHED` dưới đây là **phase đề xuất**; không có trong ManualReplyDraft enum. Core REJECTED cũng không tự là proof chưa dispatch.

| Input/sự kiện | Phase/outcome durable đề xuất | Có thể gửi lại? / quota |
|---|---|---|
| Chưa claim, thiếu context/rights/parent/approval | PRE_DISPATCH blocked, không gửi | Sửa đầu vào rồi đánh giá/duyệt mới; không giữ quota |
| Claim thành công, chưa bước qua transport boundary | PRE_DISPATCH/IN_FLIGHT + reservation | Mọi contender bị unique claim chặn; không tự xem timeout là an toàn |
| Gate hủy/revoke trước boundary, có bằng chứng transport chắc chắn chưa dispatch | DEFINITE_NOT_DISPATCHED + bằng chứng | Có thể release quota theo transaction sau owner chốt taxonomy; giữ audit/claim. Đường retry phải qua recheck/approval cần thiết, chưa tự cấp quyền |
| Trước/lúc HTTP dispatch hoặc crash không rõ boundary | MAY_HAVE_DISPATCHED → UNKNOWN | Không hoàn quota, không retry; restart/reconnect/config mới vẫn UNKNOWN |
| Response thành công có provider replyId | SUCCESS + replyId/source evidence | Không gửi lại. Đọc lại **đúng thread/parent/account/post** khi được phép; không chỉ tìm ID trong list khác |
| Timeout/network exception/cancel sau có thể dispatch | UNKNOWN | Không tự gửi lại; không dùng danh sách rỗng/thiếu replyId/timeout làm proof chưa gửi |
| Restart sau claim trước terminal commit | Nếu không có authoritative definite-not-dispatched proof ⇒ UNKNOWN | Reconcile, không hồi sinh pending worker để gửi lại |
| Disconnect A rồi reconnect r+1 | Invalidate tickets trước cleanup; UNKNOWN/SUCCESS action claim còn chặn r+1 | B không bị đổi; quyền mới không xóa lịch sử chống trùng |
| Đối soát có đủ proof owner chốt + user xác nhận | Transition/retry authorization cần owner quyết định, gắn evidence và user receipt | Không tự định nghĩa proof đủ hoặc tự xóa UNKNOWN; attempt/history cũ giữ nguyên |

Minh D2 đã chốt parent UNKNOWN chặn, UNKNOWN qua restart và chỉ retry với đủ bằng chứng + user confirmation. **Chưa chốt loại bằng chứng đủ**: HTTP error/status/list-empty/elapsed time không được tự nâng thành proof. Có replyId phải lưu và đối soát đúng thread; chỉ thực hiện khi có quyền/phiếu chạy riêng, lượt này không GET/write.

## Disconnect: nội dung và dấu chống trùng

Nội dung bài/comment/draft/approval text, model prompt/output, FAQ answer và source refs chứa nội dung phải xóa/vô hiệu đúng scope theo quyền nguồn và chính sách đã chốt. Retained duplicate marker tối thiểu có action identity representation, dispatch phase/outcome UNKNOWN/SUCCESS, evidence/user receipt cần thiết; không cần giữ nguyên prompt/text để chặn trùng. Hash vẫn có thể là dữ liệu liên kết được, không coi hash là miễn retention. Claim không cascade mất theo channel r rồi cho r+1 gửi lại.

**WAIT Minh + Đạt** chọn representation tối thiểu, phạm vi xóa, mối quan hệ với account/channel identity sau reconnect, thời hạn/tình huống giải phóng marker và xử lý user deletion. Không tự đặt số ngày. Nếu retention không cho giữ marker, phải có quyết định rõ cách tiếp tục khóa hành động; không suy mất marker=NEVER. Invalidate generation/ticket trước cleanup A/r≤retired; giữ B và A/r+1, drop late callback, không lưu credential trong marker.

## Ca bàn giao với oracle, chưa chạy durable runtime

| ID | Input | Oracle | Trạng thái |
|---|---|---|---|
| R01 | Same native target/account, manual draftA + auto decisionB, quota slot cuối | Chỉ1 action claim/attempt/reservation thắng; contender không dispatch | NOT_RUN |
| R02 | SUCCESS/UNKNOWN r, reconnect r+1, đổi FAQ/config/content | Action key giữ; prior outcome khóa retry, không reset ngày/quota bởi reconnect | NOT_RUN |
| R03 | Approved exact text v2; sửa1 ký tự/tone/language/stamp trước claim | Old approval/decision không dùng được; no dispatch/charge reservation | NOT_RUN |
| R04 | Claim commit; crash sau transport có thể dispatch; reopen | UNKNOWN bền vững, không auto resend/refund; missing replyId/list-empty không giải khóa | NOT_RUN |
| R05 | A disconnect lúc classify/claim, B pending; callback A đến muộn | A generation/ticket vô hiệu, không late claim; B không đổi; UNKNOWN A còn chặn r+1 | NOT_RUN |
| R06 | Known parent ở cache nhưng current relation UNKNOWN/conflict | Block claim, không normalize ROOT hoặc dùng retained parent làm proof | NOT_RUN |
| R07 |2worker cùng slot N; config giảm N/opt-out sau classify | Recheck current config+quota trong claim tx; tối đa1 thắng nếu còn slot, OFF không thắng | NOT_RUN |
| R08 | definite pre-dispatch cancellation có proof; đối chiếu UNKNOWN không có proof | Chỉ case proof có thể hoàn reservation theo quyết định; UNKNOWN giữ hold; không blind retry | NOT_RUN |

Kiểm trong lượt này: source/owner decisions/local paths/diff. Docs-only không thêm dispatcher port/fake/history/worker, không chạy Android/device. Bộ60 synthetic SP043 là bookkeeping/parser, không chứng minh model quality hoặc cho evaluationReviewed. Model VERIFIED/giá/budget, FAQ thật có version/hash/người duyệt, calibration và current write rights vẫn WAIT.

## Câu hỏi đóng để owner chốt (draft, chưa gửi)

1. **Đạt:** chấp nhận ReplyActionClaim dùng chung SP043/044, PK stable action và UNIQUE(draftId,approvedVersion) bổ sung như trên? Chốt composite scope/FK/claim CAS và transport ticket invalidation; nếu khác, trả tuple/table/transaction thay thế cụ thể.
2. **Minh:** producer nào xác nhận account continuity và ROOT/parent/thread thuộc đúng post/channel hiện hành; input nào là authoritative immutable source/content stamp? Trả mapping/symbol và artifact receipt, không cần ACK lại D2.
3. **Minh:** với UNKNOWN, loại proof nào đủ chứng minh lần trước chưa tạo reply và user receipt nào mở retry? Chốt riêng taxonomy, không dùng list-empty/timeout/thiếu ID.
4. **Minh + Đạt:** đồng ý tách nội dung xóa theo disconnect khỏi marker giữ r+1 bị chặn? Trả field tối thiểu/retention/xóa và trạng thái fail-closed khi marker buộc xóa; không tự đặt TTL.
5. **Đạt/chủ kênh:** giao FAQ thật version/hash/approver và evaluation/calibration đã duyệt; chốt stable quota owner/day/zone. OFF giữ đến khi đủ các gate, reply/day không thay budget AI.
