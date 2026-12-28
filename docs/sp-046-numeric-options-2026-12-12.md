> **Follow-up12/12:** Thiện ACKed [consumer semantics](https://github.com/nigPeter2503/Social_Pilot/pull/127#issuecomment-7650007611) and [0.1.0 read/cache binding](https://github.com/nigPeter2503/Social_Pilot/pull/127#issuecomment-7650609739). Nghị prepared [0.2.0 test-only DTO draft](handoffs/sp-046-observed-consumer-0.2.0-draft.md); Dat/final versioned decision still pending, default0.1.0 unchanged. New tests856JVM/45NodePASS; no new device or GET. [Report](sp-046-thien-followup-2026-12-12.md). Historical text below does not negate these ACKs.

# SP-046: phương án numeric engagement và rate theo follower

**Khuyến nghị để nhóm xem xét:** giữ legacy aligned engagement/impression-rate như hiện tại; thêm hai definition riêng cho **tổng tương tác quan sát** và **tương tác quan sát trên follower Page hiện tại**. Đây là proposal, chưa phải quyết định thay hợp đồng hoặc production metric. Lượt này0GraphGET, budget thực tế17/23,6slots target khác vẫn khóa.

## So sánh phương án

| Phương án | Đánh giá | Quyết định lượt này |
|---|---|---|
| Giữ aligned E và impression-rate hiện hành | An toàn về nghĩa; rawtimestamps hiện lệch, denominator chưa supported. | Giữ nguyên production/null guards; chưa có numericrealE/ER. |
| Dùng `post_media_view` làm denominator mới | Có field được Meta nêu thay thế; nghĩa play/display khác impressions. Saved Facebook grant hiện không có `read_insights`; `instagram_manage_insights` không thay quyền này. Điều kiện Insights100likes cũng chưa được xác minh cho target; follower1 không chứng minh likecount. | Không chọn cho ngân sách này; không xin impression/Insights GET hoặc reconnect. [Insights](https://developers.facebook.com/docs/graph-api/reference/insights) · [Deprecation](https://developers.facebook.com/documentation/pages-api/platforminsights/page/deprecated-metrics). |
| **Observed engagement / current Page followers** | Page `followers_count` đã có field và SP045 từng đọc được; không dùng impression hoặc Insights. Cần definition/label/window riêng. | Chuẩn bị prototype, parser, protocol và6GET proposal; chờ decision+budget trước runtime. [Page reference](https://developers.facebook.com/docs/graph-api/reference/page/). |

## Definition đề xuất, không thay thế legacy âm thầm

- `proposal-fb-observed-engagement-total-top-level-window30s-v1-v27.0`: `R_total + C_toplevel_total + S_total`, là tổng ba counter quan sát trong một local collection envelope tối đa30giây.
- `proposal-fb-observed-engagement-per-current-page-follower-window30s-v1-v27.0`: `100 × observed_engagement / followers_count_current_Page`.
- Rate là **tỷ lệ tương tác tích lũy trên quy mô follower hiện tại**, không phải impression-rate, follower growth-rate, xác suất một follower đã tương tác hoặc số engagement phát sinh trong tuần. Có thể vượt100%; không clamp hoặc đổi mẫu số. Follower0 → null/ZERO_DENOMINATOR, không0%.
- 30giây là **policy vận hành được đề xuất**, không phải SLA Meta hoặc giới hạn sai số về provider measurement. Window giữ `[min(observedAt), max(collectedAt)]` của tất cả inputs, `observedAtBasis=COLLECTION`; provider có thể cập nhật counter trễ, không có bound provider-staleness được chứng minh.
- Field expansion gom nhiều nested queries trong một response, giảm HTTPcalls và chênh lệch nhận dữ liệu; **không chứng minh provider atomic snapshot**. Response mới có receipt thật; không sửa timestamps của samples cũ, không gán reviewed alignment cho legacy. [Field expansion](https://developers.facebook.com/docs/graph-api/guides/field-expansion).
- Comment filter chỉ`toplevel`; tổng count phải lấy summary explicit, không lấy độ dài array. `stream` gồm reply là definition khác. [Object comments](https://developers.facebook.com/docs/graph-api/reference/object/comments).
- DTO candidate cần own definition ID, observation window, provenance/source, label về quan sát và nullreason. DTO0.1.0/default registry/Room schema hiện hành không đổi. Không lấy giá trị proposal để đánh AVAILABLE hoặc nghiệm thu alignedE/ER.

Net observed change T1→T2 có thể tính khi hai windows theo thứ tự và cùng scope/source/definitions. Đây là biến động counter quan sát giữa hai envelope; không tự gọi là weeklynewengagement hoặc cộng các lifetime totals qua nhiều lần đo. Weekly/group/cross-channel comparison cần policy đồng nhất và review riêng trong quyết định contract.

## Đã làm không cần GET

[Prototype test-only](../android/app/src/metricTest/java/com/socialpilot/app/core/Sp046ObservedPolicyProposal.java) kiểm scope/account/revision/grant/API/definition/source, missing/null, exactinteger/overflow, envelope30s, denominator0 và provenance. Parser chỉ xuất numeric aggregate, chặn nested provider error, saiID, body quá64KiB và dataarray có reaction/comment row. Không lưu rawpayload/cursor/token; không cấp quyền hoặc ghiRoom.

[10JVM cases](../android/app/src/test/java/com/socialpilot/app/core/Sp046ObservedPolicyProposalTest.java) và [5Node cases mới](../scripts/sp046-observed-follower-protocol.test.cjs) PASS. Build/unit **850/64suite**, lint0error/71warning, AndroidTestcompile và toàn bộ44Node PASS. Chỉ compile/JVM, chưa cài/rerun device/harnessv7; API23/36 completionQA trước đó giữ đúng source7decccb.

[Offline replay](evidence/sp-046/numeric-proposal-2026-12-12/proposal-replay.json): dùng đúng rawcapture thật, candidate observedE=1 ởT1 vàT2/net0, window17,810/17,977giây. Realrate vẫnnull/MISSING_COMPONENT vì chưa có follower cùng window. Fixture MO_PHONG riêng `(2+3+5)/20×100=50%`, không gắnAPI_THAT hoặc dùng follower lịch sử cách hànggiờ làm denominator. Legacy production E/ER không thay đổi.

## Hai URL và ngân sách mới cần duyệt

[Contract máy đọc được](contracts/sp046-observed-follower-six-get-proposal.json): **0approved/0used cho6GET mới**. Chỉ dùng đúng hai URL sau, mỗiURL tốiđa3GET:

```text
B = https://graph.facebook.com/v27.0/1427548503779474_122117042619532657?fields=id%2Creactions.limit(0).summary(true)%2Ccomments.limit(0).filter(toplevel).summary(true)%2Cshares
F = https://graph.facebook.com/v27.0/1427548503779474?fields=id%2Cfollowers_count
```

URL B mở rộng postID/shares và hai edge summaries; `.limit(0)` yêu cầu không lấy userrows. Exact combination/shape này **chưa thử live**; provider không chấp nhận thì dừng, không đổi query hoặc thử lại. MộtHTTPGET có nested graph work, **không đồng nghĩa một billing/rate-limit unit củaMeta**. Không following cursor/paging.

| Thứ tự / phase | URL | TốiđaGET mới | Tác động và gate |
|---|---|---:|---|
| 1 `BUNDLE_VERIFY` | B | 1 | Exactpost, numericR/C/S đầyđủ/khôngerror; chỉ diagnostic verify, khôngsample/attempt/T1/grant. |
| 2 `FOLLOWER_VERIFY` | F | 1 | ExactPage và follower>0; khôngsample/attempt/T1/grant. |
| 3 `T1_BUNDLE` | B | 1 | Collection thật counterR/C/S, timestamps receipt thật. |
| 4 `T1_FOLLOWER` | F | 1 | Follower thật cùng envelope≤30s; zero/missing/error thì dừng. |
| 5 `T2_BUNDLE` | B | 1 | Thờiđiểm thật≥60s sauT1_BUNDLE, không giảclock. |
| 6 `T2_FOLLOWER` | F | 1 | ≥60s sauT1_FOLLOWER, cùng envelopeT2≤30s; offline/restart/readback sau cùng. |

Nếu duyệt mới6 thì ceiling29, dùng tốiđa23/29 nếu đủsáupha;6slots khác target vẫn khóa. Không dùng lại phần dư cũ, không resetNEW_VS/D1/PUBLIC_VS, không retry/redirect/discovery/owner import/Insights/impression/views/debug_token/write.

Clone vẫnSP045_Live/manualqa/DBv7, đúngPage1427548503779474/Channel177aaa57/revision1/v27/currentgrantf3fc29dc... và rootabbd6400. Source/APK/signer/scopes/expiry/14root/pending0/Room phải khớp savedbaseline sau9phase đã chạy; listener→boot, proxy10.0.2.2:18888, closedfail-closed/openCONNECT403 probe sátlive. Mỗi phase max1 exactURL, counters/audit đãlọc; không suywholeapp0IO hoặc host thấy encryptedpath. Dừng mọi phase sau khi thiếu/null/ID-grant mismatch/lỗiquyền/zeroFollower/overflow/windowquá30s/proxy-counter bấtthường.

## Phần còn cần trước thực thi

1. **Đạt/Thiện và ownercontract:** chốt có chấp nhận hai definition mới, observation semantics/envelope30s và follower denominator/label hay không; không coi chúng là exact alignedE/impressionER. Xác định DTO/version và cách so sánh tuần/nhóm để tránh cộng lifetime totals.
2. **Người dùng:** duyệt riêng tốiđa6GET/2URL/6phase trên nếu chọn phương án; phê duyệt HTTP budget không tự là ACK contract hoặc bằng chứng provider atomicity.
3. **Nghị/Codex:** sau decision, gắn policy vào opt-in clone harness/collection/Room/readback với source/APK/signature pin và test phù hợp. Hiện có arithmetic/parser + host protocol offline; **chưa có live instrumentation collector**, `runtime.ready=false`. Phải hoàn tất/built/reviewed harness này trước arm, không chạy code chưa sẵn sàng chỉ vì budget đã có.

[Host protocol](../scripts/sp046-observed-follower-protocol.cjs) chặn thiếubudget, thiếuversionedcontractACK hoặc chưacóbuilt/pinnedruntime; thứtự/nonce/counters/T2/pairwindow đều kiểm. Mặcđịnh khôngnetwork, khônghostlistener và khôngtạo quyền từproposal.

Không cần Minh cấp thêm quyền theo route được đề xuất; nếu preflight phát hiện credential/grant/task khác thì dừng và báo, không tự reconnect. Chưa gửi requestreview/merge/đóngIssue/đánhDone. Comment yêu cầu policy sẽ được gửi vàoPR127 sau publication theo chỉđạo củauser; link thực nằmtrongworkspace receipt/masterplan sau khi gửi.
