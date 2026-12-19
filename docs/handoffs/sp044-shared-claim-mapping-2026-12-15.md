# SP044 — binding thiết kế vào shared reply claim

**HANDOFF_READY, docs-only**. Source policy `3fb9111917c9dc0209b4783c1cb5e91df28ed100`. **Định nghĩa gốc duy nhất** của action identity, ReplyDraft/Approval/Attempt/ActionClaim và dispatch/UNKNOWN/retention nằm tại [SP043 packet commit4b85e1ad04f51c7be0cd2e28197559495f95e0f3](https://github.com/nigPeter2503/Social_Pilot/blob/4b85e1ad04f51c7be0cd2e28197559495f95e0f3/docs/handoffs/sp043-reply-identity-storage-2026-12-15.md). Packet này chỉ map consumer044 vào định nghĩa đó, không tạo tuple thứ hai, không merge branch149. Thay phần đề xuất unique theo approved decision trong [draft lịch sử](../sp-044-auto-reply-policy.md).

Nguồn owner: [Đạt quota/claim/FAQ](https://github.com/nigPeter2503/Social_Pilot/pull/151#issuecomment-7709790305), [Thiện final gate đã ACK](https://github.com/nigPeter2503/Social_Pilot/pull/151#issuecomment-7727855276), [Minh đối chiếu149/151](https://github.com/nigPeter2503/Social_Pilot/issues/54#issuecomment-7728684036). Không xin ACK lại; cần quyết định storage/producer/retention cụ thể.

## Mapping consumer và phần hiện hữu

| Symbol thực tại AutoReplyPolicy | Storage/producer dự kiến | Gate còn thiếu |
|---|---|---|
| `Config.disabled(channel,scope,revision)` | PolicyRevision có opt-in=false mặc định, max10; version hiệu lực, zone IANA | OFF **ALREADY_IMPLEMENTED**; không bật chỉ nhờ ELIGIBLE/synthetic |
| `Config.channel/scope/connectionRevision/version` | Current scope và policy revision đọc từ trusted durable producer | scope string chưa chứa authoritative account/post/parent tuple; cần producer mapping SP043 trước stable action claim |
| `Config.evaluationVersion`, `Input.evaluationReviewed/pii/uncertain/label` | Evaluation artifact/version/approver và classifier flags có provenance | Bộ60 synthetic/canned predictions/parser bookkeeping không chứng minh threshold/calibration/model quality. Không dùng self-score AI làm quyền |
| `Config.approvedFaq/faqVersion`, `Input.faqId/faqVersion/content` | ApprovedFAQ thật có exact answer/hash/version/người duyệt/thời điểm/source; policy pin version | Chưa có FAQ thật/approval. Chỉnh FAQ/tone/content làm decision/approval cũ không dùng được, không làm action key mới |
| `Decision.contextKey/content/configVersion/connectionRevision` | ReplyDecision lưu exact proposal + stamps/FAQ/evaluation + stableActionKey, request trace | DecisionID/contextKey không là unique anti-duplicate. contextKey có nội dung/phiên bản và không ghi nguyên văn ra log |
| `Input.prior` với NEVER/SUCCESS/UNKNOWN/IN_FLIGHT | Query shared ReplyActionClaim/ReplyAttempt của149, dùng cùng canonical action | Không có durable producer; thiếu marker không mặc định NEVER khi có thể đã dispatch. Manual/auto không có hai claim riêng |
| `Input.quotaUsed`, `Config.dailyLimit/zoneId` | QuotaBucket stable owner/localDate/zone + reservation liên kết shared attempt | Không nhận quota/day do caller tự khai; recheck/reserve+claim atomic. Mapping stable account/channel và policy zone cần Đạt chốt |
| `stillEligible(old,current,latest)` | Final transaction re-resolve config/context/grant/rights/ownership/parent/evaluation/FAQ/quota + exact approval | Pure method chỉ gate, không transaction hoặc transport ticket. Opt-out tăng version/invalidate generation trước late callbacks |

File thực: [policy](../../android/app/src/main/java/com/socialpilot/app/domain/autoreply/AutoReplyPolicy.java), [test-only FakeDispatcher](../../android/app/src/test/java/com/socialpilot/app/domain/autoreply/AutoReplyPolicyTest.java). Fake hiện claim `channel/contextKey`, quota `channel/day` trong RAM lock; đó là fixture policy/concurrency, **không** chứng minh ổn định qua content/config/reconnect hoặc restart persistence. Không đưa fake vào runtime hoặc thêm fake port khác để nhận hoàn tất.

## Handoff transaction và lifecycle

Áp dụng claim/state/retention gốc SP043: transaction đọc current config+typed scope+credential/REPLY_COMMENT+ownership+verified parent+context/source/content/tone stamps+FAQ/evaluation versions; gọi stillEligible trên exact proposed bytes; reserve quota và shared unique action claim + attempt trong **cùng transaction**. UNIQUE(decisionId) không đủ khi config/FAQ/reconnect tạo decision mới. UNIQUE(draftId,approvedVersion) chỉ bổ sung cho exact approval, không thay action key. Current grant/dispatch ticket phải phối hợp invalidation với transport trước HTTP; không nối boolean/fake gate thành send thật.

Ngay khi có thể dispatch: UNKNOWN giữ qua crash/restart/reconnect, giữ quota reservation/marker. Chỉ hoàn reservation khi có proof chắc chắn chưa dispatch theo taxonomy Minh/Đạt chốt; timeout/cancel/list-empty/thiếu replyId không đủ. Có replyId đối soát đúng thread khi được phép. Retry chỉ sau proof owner chốt + user confirmation, không tự xóa UNKNOWN. Ngắt A vô hiệu generation/tickets trước cleanup đúng A/revision; B giữ nguyên; r+1 không vượt marker cũ. Nội dung và duplicate marker có lifecycle khác nhau như packet gốc; retention tối thiểu/TTL còn WAIT, không đặt số ngày.

Ngày quota theo local calendar/IANA zone đã chốt; reconnect/config/FAQ không reset ngày/quota. Trần reply/ngày (N≤10 trong policy hiện tại) **khác** trần chi AI qua gateway/ledger. Không gọi AI dù quota reply còn nếu model/prices/budget không đủ. FAQ/evaluationReviewed thật, quyền gửi và durable claim vẫn là các gate riêng.

## Ca bàn giao SP044 (runtime NOT_RUN)

| Ca | Input | Oracle cần kiểm khi có adapter | Trạng thái |
|---|---|---|---|
| A01 |2worker, quota còn1, cùng comment hoặc2comment | Chỉ1 shared attempt/reservation/dispatch thắng; không quota vượtN | NOT_RUN |
| A02 | Config1 ELIGIBLE, đổi OFF/config2 trước claim | Final gate deny; no claim/dispatch; B không bị hủy theo A | NOT_RUN |
| A03 | FAQ1→2 hoặc edit text sau decision, reconnect r+1 | Exact content/versions đánh giá lại; prior UNKNOWN/SUCCESS vẫn khóa cùng action | NOT_RUN |
| A04 | Dispatch có thể xảy ra, timeout rồi process death | UNKNOWN/hold còn sau reopen; không worker auto resend hoặc refund | NOT_RUN |
| A05 | N giảm từ10→2 lúc used/reserved2, đổi calendar day sau đó | Claim mới bị chặn ngày hiện hành; ngày mới bucket mới nhưng marker cũ không mất | NOT_RUN |
| A06 | Input label QUESTION/PRAISE nhưng thiếu approved FAQ/calibration/PII proof/rights/budget | OFF hoặc deny reason đúng; không evaluationReviewed do60 synthetic | NOT_RUN |

Kiểm: đọc source/decisions, local links và diff; không chạy lại Android/device cho docs. Không thêm worker/persistence/send/runtime quota. Câu hỏi đóng cho Đạt/Minh ở packet gốc, draft chưa gửi. WAIT Đạt transaction/FK/ticket/quota identity/zone và retention; Minh account continuity/parent/current rights/UNKNOWN proof+xóa; chủ kênh FAQ version/hash/người duyệt; Đạt/chủ đánh giá giao calibration; model VERIFIED/giá/budget và binding runtime vẫn WAIT.
