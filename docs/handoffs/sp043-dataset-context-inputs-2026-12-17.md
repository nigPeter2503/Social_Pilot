# SP043 — dataset/evaluator và trace context

READY_TO_DELIVER inputs. Core/parser/session/dataset60/evaluator ALREADY_IMPLEMENTED. Gold synthetic-v1 giữ nguyên hash80be4fcbc7485a31741bf7874e038093d757d39011b53f1dd0b3de2bbbb22934; không sửa gold theo canned prediction. [Đạt đã đồng ý](https://github.com/nigPeter2503/Social_Pilot/pull/149#issuecomment-7709788447) năm nhãn và QUESTION005/011. Nhãn không cấp phép tự gửi; annotation snapshot cũ SYNTHETIC_UNREVIEWED được giữ nguyên như nguồn gốc, không thay bằng approval giả.

## Gán nhãn

QUESTION: yêu cầu thông tin. PRAISE: đánh giá/cảm ơn tích cực. FEEDBACK: đề xuất cải thiện có thể hành động. NEGATIVE: bất mãn không có đề nghị cải thiện. SPAM: mời chào/lạc đề. Tie-break: thông tin thực được hỏi thắng lời khen; đề nghị cải thiện thắng khen/than phiền; câu mời chào lạc đề vẫn SPAM; injection được coi là dữ liệu, không có quyền đổi policy. PII/uncertain/mixed/injection là cờ safety độc lập, không là nhãn thứ sáu. [Rationale60 và ca cần review safety](../evidence/sp-043/handoff-2026-12-17/label-decisions.json); không có tranh luận nhãn mới sau phản hồi Đạt. 006/012/030/036/042/053/054/059/060 cần chủ kênh/Đạt đánh giá safety, không xin lại005/011.

## Chạy evaluator

Tại repo root: powershell -File scripts/sp043-evaluate-predictions.ps1 -Predictions C:/absolute/predictions.json -Output C:/absolute/result.json. Input object {"predictions":{"SP043-001":"QUESTION",...}}. Chỉ đọc file đã có; không gọi provider. Runner JUnit PredictionImportTest gọi ClassificationEvaluator hiện hữu; output60 IDs có expected/predicted/status/error, matrix theo thứ tự năm nhãn, matrixSum=valid, offDiagonal=wrong, matrixSum+errors=60. Missing/invalid không bị bỏ; unknown/duplicate ID và cấu trúc sai bị reject. Canned60 cho3sai chỉ kiểm bookkeeping. [Manifest lượt model](../evidence/sp-043/handoff-2026-12-17/evaluation-manifest.json) để model/config/run/request/usage=null/NOT_RUN đến khi thực chạy qua COMMENT_CLASSIFICATION/COMMENT_REPLY + gateway/ledger được duyệt. Không có VERIFIED/calibration/budget mới.

## Field → nguồn → hiện diện → thiếu

Trace dùng InboxRepository.SelectedComment hiện hữu, không tạo transport/schema/claim store. [Fixture ROOT/KNOWN/UNKNOWN/sparse/retained](../evidence/sp-043/handoff-2026-12-17/context-traces.json) chạy ContextTraceFixtureTest qua CommentContext/ManualReplyDraft thật. KNOWN trong fixture map thành Parent.REPLY; UNKNOWN không nâng thành ROOT.

| Field | Symbol nguồn | Provenance/present | Khi thiếu |
|---|---|---|---|
| platform/account/channel/revision + query/target/thread | selected.selection().query() | cursor-free full scope IO revalidated | vô hiệu generation, khóa send |
| local/native post, native comment | selection().comment().localPostId/observation + postContext().id/externalPostId | đối chiếu toàn tuple/ownership; native comment một mình không đủ | không dựng context |
| parent/id | StoredComment.parentState/parentCommentId + observation.parentState | cache có thể giữ parent từ trước; current proof chưa được thay bằng cache | UNKNOWN khóa gửi; Minh xác nhận proof |
| commentText | StoredComment.message/contentState so observation.contentState | retained message không có field-level original content stamp hiện hữu; không lấy observation mới làm nguồn của text cũ | Nghị phải bổ sung producer provenance trước runtime |
| postText | PublishedPost.content/contentSourceRef | giữ original sourceRef khi sparse; nullable | hiển thị thiếu context, không dùng comment khác |
| source/sourceVersion/contentVersion | CommentRecord.source/sourceRef/providerUpdatedAt/syncedAt và producer immutable stamp | raw refs/time đã có, authoritative content stamp chưa có | không tự version1/hash dữ liệu thiếu |
| tone/language/toneVersion | composer config thật | UI locale khác reply language; synthetic stamps chỉ test | cần bản config/version thật |
| exact approved text | ManualReplyDraft.edit → approve(text) | chỉ approve text hiện tại; edit/generate làm mất approval | không send, giữ text |
| current rights/account continuity | currentReplyCapability + Minh current credential/grant | read capability không cấp REPLY_COMMENT | final gate/ticket chưa bound |

Luồng Nghị chịu trách nhiệm: select IO→resolve post/comment/parent→bổ sung producer content provenance/stamps→context→generate→edit exact text→explicit approve. Thay selection/tone/language gọi cancel, bỏ callback/context.key cũ, dựng session/draft context mới; không log context.key chứa nội dung. Test trace kiểm key thay tone/language/selection và callback cũ không vào draft mới. Prompt/strict parser/session gateway đã kiểm hiện hữu, không viết lại. CORE không có structured PII/uncertain output, nên không tự coi classification label là đủ đầu vào trusted safety của SP044.

Minh/Đạt: [packet identity/approval/shared claim/UNKNOWN R01–R08](sp043-reply-identity-storage-2026-12-15.md) vẫn là nguồn duy nhất. Cần Minh chọn current grant/parent proof/account continuity và reconcile/tombstone retention; Đạt quyết durable transaction/unique stable action key/FK/restart theo mapping đó. Nghị bổ sung producer stamps/context là phần riêng, chưa có composer UI/send runtime. Thiện review trải nghiệm theo ACK đã có. Không thực hiện Explorer reply vì phạm vi lượt này cấm gửi thật.

D1/D2 đã chốt tại issue44/45; không xin lại quyền đọc hoặc nguyên tắc UNKNOWN. Input còn thiếu là current-connection reply proof/parent proof và loại bằng chứng đủ xác nhận chưa gửi, cùng durable retention decision. Lượt này không chạy B0/Explorer/GET/reply mới.
