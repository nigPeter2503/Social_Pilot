> Phương án numeric đã chuẩn bị: [observed engagement/window30s và rate theo currentPagefollowers](sp-046-numeric-options-2026-12-12.md), definition riêng/chưaaccept/defaultoff; prototype850JVM/44Node PASS, realproposalE1→1 nhưng realrate chưa có follower cùngwindow. Đề xuất6GET mới/2URL, approved0/used0; vẫn17/23,6slots target khác khóa. Cần policy/DTOdecision và liveharness triểnkhai-review trước arm.

> Hiện hành12/12: đã hoàn tất [QA dữ liệu thật → Roomv8/default binding/repository/DTO và consumer boundary](sp-046-completion-2026-12-12.md) trênAPI23/36:6phase replay +30regression PASS, JVM840/lint0error71warning,0GET mới. UUID/query/input refs bền sau restart; shares1→1, E/ER giữnull đúngguard. Minh không còn là đầu vào bắt buộc cho raw/RoomQA; actualSP047 screen/personalACK và human approvals chưa có. Các capture/trạng thái bên dưới giữ lịch sử.

> Hiện hành12/12 sau PUBLIC_VS: **9/9phase PASS, tổng17/23GET,6slots khác target khóa**; real rawT1/T2 reactions0/comments0/shares1, offline restart exact và production JVM replay PASS. NumericE/rate vẫn null vì alignment/definition-denominator chưa đủ. [Kết quả,3tiêu chí Issue48 và đầu vào còn thiếu](sp-046-public-share-live-2026-12-12.md). Các trạng thái “chưa có approval/chưa GET/shares missing” phía dưới là lịch sử, không phải kết quả hiện tại.

> Kế hoạch tiếp theo đã chuẩn bị: [PUBLIC_VS +8phase cũ có điều kiện](sp-046-public-share-control-2026-12-12.md). Chỉ đề nghị thêm1GET; tối đa9request nếu được cho mở8slots sau verify dương. **Chưa duyệt/chưa có UI counter dương mới/chưa chạy**; ngân sách hiện8/22 và14slots khóa giữ nguyên.

> Đính chính đầu vào sau D1: user xác nhận chỉ gửi Messenger, chưa từng nhìn thấy số share; khi kiểm canonical post link thì “không thấy hiện”. **Không có UI count dương đã quan sát để kết luận API mất dữ liệu.** [Điều tra và giới hạn kết luận](sp-046-shares-input-investigation-2026-12-12.md). API count vẫn UNKNOWN;8/22GET,14slots khóa, không GET mới.

> Hiện hành sau D1 ngày12/12: **đã dùng1/1GET, tổng8/22;14slots vẫn khóa**. HTTP200 exact post/owner, attachment photo122117042601532657, shares ABSENT→PROVIDER_OMITTED; đã dừng, offline/restart bảo toàn và restore/tắt clone. [Report/budget/readback hiện hành](sp-046-shares-object-d1-2026-12-12.md). Các đề xuất/trạng thái phía dưới là capture trước D1, không phải quyền retry hoặc mở phase sau.

> Hiện hành: đã chuẩn bị [SHARES_OBJECT_D1 trực tiếp trên clone](sp-046-shares-route-2026-12-12.md), không cần app secret/backend hoặc chờ Minh cho bước này. Một URL mới, tối đa1GET **chưa duyệt/chưa dùng**;7/21 và14slots khóa giữ nguyên. Harness mới chỉ build/unit, chưa cài/chạy live; metadata OAuth vẫn là proposal riêng tùy chọn.

> Cập nhật 12/12/2026: đã nhận [đối chiếu của Minh](https://github.com/nigPeter2503/Social_Pilot/issues/48#issuecomment-7638957161). Cùng grant revision1 khớp từ SP045/NEW_VS; metadata tháng 11 chưa nối được với credential hiện hành. [Báo cáo và đề xuất riêng1GET debug_token](sp-046-oauth-follow-up-2026-12-12.md): approved0/used0, runtime bảo mật/binding chưa sẵn sàng. Không Graph GET mới;7/21 và14slots khóa giữ nguyên.

# SP-046: xử lý shares thiếu và đầu vào để hoàn tất

## Hiện hành sau approval9GET và NEW_VS

User đã duyệt ngân sách hiện hành9GET/3URL. **NEW_VS đã dùng1GET, HTTP200 exact ID nhưng shares ABSENT → PARTIAL/PROVIDER_OMITTED, dừng**. Tổng7/21,8phase mới và6slots cũ khóa; không retry hoặc tự dùng tiếp. Root/grant/journal/history giữ nguyên, không sample/attempt/T1 mới; clone offline/tắt và test baseline restored.

[Báo cáo hiện hành và đối chiếu Issue48](sp-046-confirmed-target-2026-12-11.md) · [Provider inputs/escalation draft chưa gửi](sp-046-provider-inputs-2026-12-11.md) · [Results](evidence/sp-046/confirmed-target-2026-12-11/results.json). Phần không cần GET đã làm: build/JVM828/61, harness806/59, lint0/74, Node26/26, loopback6/6, fixture75 và replay2account; tự review correctness, packet đã lọc. Chưa xác lập production bug mới cần sửa trong phạm vi rà.

Còn đầu vào Provider cho share omission/count, independent compatible alignment, equivalent supported impression/định nghĩa mới và ACK Thiện. Nghị sở hữu kỹ thuật; Minh xác nhận metadata/config OAuth khi cần, không tự reconnect; user không cần gửi token hoặc tự tạo proof. **Không đề xuất GET lặp lại khi đầu vào chưa đổi.** Chưa đủ nghiệm thu numeric real E/ER, PR127 giữ Draft/chưaDone.

**Toàn bộ các trạng thái “hiện hành” bên dưới là capture trước NEW_VS.** Proposal9GET “chưa duyệt” ở các capture cũ đã được approval receipt mới thay thế; kết quả thực tế là dùng1/9 rồi dừng.

## Hiện hành sau RESOLVE_L1 và xác nhận target

**Đã dùng1/1 GET L1 được duyệt, tổng6/12; sáu slots cũ frozen.** HTTP200, owner đúng, candidate `1427548503779474_122117042619532657`, permalink numeric, **shares ABSENT** nên L1 failed và đã dừng. User sau đó xác nhận **“Đúng bài tôi đã gửi”**; mapping chọn target đã có xác nhận user, chưa có provider pfbid proof/count. Root `abbd6400-7e2c-414a-9158-568b230f9f76` đã tồn tại, không import; không grant/journal/sample/attempt/T1 mới. Clone offline/restart readback exact, baseline test restore và clone/gate đã tắt.

[Báo cáo hiện hành, ba URL exact và thứ tự chín phase](sp-046-resolve-l1-2026-12-11.md) · [Proposal9GET chưa duyệt](contracts/sp046-confirmed-target-collection-proposal.json) · [Results/source](evidence/sp-046/resolve-l1-2026-12-11/results.json). Đề xuất **NEW_VS chạy trước**, đạt mới NEW_VR/VC rồi sáu T1/T2; thiếu/null/mismatch/quyền/proxy bất thường thì dừng. Approved0/used0 cho9GET này. Không gọi thêm bằng quyền L1 hoặc chuyển sáu slots cũ.

| Ai / SP | Đầu vào còn cần để hoàn thành |
|---|---|
| Bạn — chọn target/budget SP018/045/046 | Đã xác nhận đúng numeric target. Còn quyết định budget mới tối đa9GET/3URL; không cần token hoặc import root. |
| Nghị — SP018/045/046 | Provider count hợp lệ của đúng bài, verify rồi rawT1/T2 và readback sau restart. Shares omission chưa có nguyên nhân xác minh. |
| Nghị — SP020/046 | Independent proof và compatible observedAt/basis/bounds; không sửa clock/tag của các GET tuần tự. |
| Nghị; Minh nếu cần OAuth — SP018/066/020 | Equivalent supported impression hoặc định nghĩa rate mới được chấp thuận. Không alias views/reach; Insights cần kiểm quyền/task riêng. |
| Thiện — SP020/046 consumer | ACK binding production458ac44/DTO0.1.0, filter/formula/null/freshness/cancel/lifecycle. |

Source test-only `aebc31c`: JVM823/60, harnessv7 801/58, lint0error/74warning, Node22/22 và proxyloopback6/6 PASS. Source mới thực chạy preflight/probes/L1/offline restart; production458ac44 không đổi, API23/36 88+6/API vẫn là lịch sử source đó. Numeric real E/ER chưa đạt; chínGET không bảo đảm alignment/impression. Chi tiết ba tiêu chí Issue48 và follower evidence riêng ở báo cáo hiện hành. Chưa Done, không gửi review/merge/đóngIssue.

## Lịch sử trước khi L1 được duyệt và thực thi

Phần dưới giữ nguyên proposal/đánh giá tại thời điểm trước L1; mọi “chưa GET”, “5/11”, “xin duyệt1GET” hoặc “chưa resolve numeric ID” bên dưới đã được thay bằng trạng thái hiện hành ở trên.

**Không sửa missing thành0 và không lặp thêm VS trên bài cũ.** VS/VS2 đã chứng minh provider không cung cấp `shares`; chưa chứng minh được nguyên nhân hoặc số share thật. Giữ null/gap, không AVAILABLE, không sample giả. Hướng tiếp theo là ánh xạ đúng bài mới bạn đã chọn rồi verify riêng trên target đó. Chưa gọi Meta GET mới trong lượt này; vẫn **5/11 đã dùng**, sáu slots cũ bị khóa trên bài cũ.

## Đầu vào bạn đã cung cấp

- [Link bài mới nhất do bạn gửi](https://www.facebook.com/permalink.php?story_fbid=pfbid0ksiaWjsF5JFcbeiAxb6pdgEbtvdBfcAAyLoCVM9ACWH8smqMJU5CTAx9oFqu13cql&id=61595979737773): `pfbid0ksiaWjsF5JFcbeiAxb6pdgEbtvdBfcAAyLoCVM9ACWH8smqMJU5CTAx9oFqu13cql`, public Page ID `61595979737773`.
- Bạn xác nhận **“Có share >0, đúng Page đã kết nối”**. Đây là đầu vào chọn bài, chưa phải measurement/grant của API.
- Clone đang pin Graph Page ID `1427548503779474`, Channel `177aaa57-8803-4f30-ae25-68f82da5a07b`, revision1/v27.0. Không có mapping public ID/pfbid trong artifacts đã lọc. Không suy public ID khác là tài khoản khác, cũng không tự coi chúng tương đương hoặc ghép/giải mã pfbid thành numeric post ID.

Bạn **không cần gửi token, quyền bí mật, raw DB hoặc tự chạy Graph Explorer**. Link và xác nhận Page/share đã đủ để đề xuất discovery giới hạn bên dưới. Thời điểm/số share UI cụ thể chỉ là bổ sung tùy chọn, không nhập vào snapshot. Bài khác `1427548503779474_122117042619532657` có sẵn trong clone không được tự chọn thay link bạn vừa gửi.

## Phần không cần GET đã hoàn tất

- Hai regression mới kiểm chứng đúng giới hạn thực tế: owned post không có raw collection vẫn là NOT_SYNCED, không lấy journal verification làm count/T1; ba component có clock lệch vẫn INCOMPATIBLE_PERIOD dù cùng collection và alignment tag. Không sửa hoặc làm tròn provenance để tạo compatibility giả.
- Bổ sung resolver/proposal offline: parse đúng pfbid/public Page ID; kiểm exact pinned owner, numeric ID prefix, permalink pfbid, single row và share count hợp lệ. HTTP/error/missing/null/wrong identity đều fail closed. Chỉ xuất metadata cho phép, không raw count/text/cursor/token trong permalink. Resolver không có network/credential/DB access và không tạo root/grant/measurement.
- Generator chỉ lập ba URL/9phase sau khi numeric ID đã biết; không tạo endpoint bằng pfbid đoán, không đổi tên VS3 hoặc chuyển sáu slots cũ sang bài mới. Proposal luôn approved0/used0, không phải quyền gọi API.
- Cập nhật phần hiện hành của [consumer handoff](handoffs/sp-046-dashboard-contract.md), [source/query handoff](handoffs/sp-046-source-query-proposal.md) và [review draft chưa gửi](sp-046-review-request-draft.md); bỏ blocker hiện hành sai “đợi main v7/chưa integrate v8”, giữ phần lịch sử bên dưới.
- Build app/JVM/lint trên source test-only `c4c2ff01ba0491e998abfbaa5d9fbc3b4d771190`: **817tests/59suites**,0failure/error, lint0error/74warning PASS; **18/18 Node protocol/resolver PASS**. Production Java/schema/formula/DTO không đổi. Không boot clone/cài APK. Live evidence vẫn sourceb0ed3a7; API23/36 88+6 là source458ac44, không gọi là chạy lại.

## GET hiện xin duyệt: đúng1 request để ánh xạ target

[Proposal máy đọc được](contracts/sp046-replacement-target-proposal.json) · [Resolver và generator offline](../scripts/sp046-target-resolution.cjs).

| Phase | Exact URL | Max GET | Mục đích |
|---|---|---:|---|
| RESOLVE_L1 | `https://graph.facebook.com/v27.0/1427548503779474/published_posts?fields=id%2Cfrom%7Bid%7D%2Cpermalink_url%2Ccreated_time%2Cshares&limit=1` | **1 mới** | Lấy tối đa1 published post của Page đang pin, numeric ID, owner, permalink, thời điểm và shape shares để đối chiếu đúng link. Không import root/verify grant/collect. |

[Meta Page reference](https://developers.facebook.com/docs/graph-api/reference/page/) mô tả `published_posts` là các bài đã publish của Page và `link` là public Page URL; [Page Post reference](https://developers.facebook.com/docs/graph-api/reference/page-post/) có `from`, `permalink_url`, `created_time`, `shares`. `limit=1` là giới hạn dữ liệu, **không tự chứng minh item trả về chính là bài user chọn**. Bắt buộc provider permalink có đúng pfbid đã cung cấp và owner đúng1427548503779474. Không theo paging/cursor, không fallback bài thứ hai hoặc đi tìm Reels/edge khác.

Nếu Graph trả permalink chỉ có numeric ID nên chưa đối chiếu được pfbid, dừng và đưa ID/link đã lọc để bạn xác nhận. Nếu empty/more-than-one-row, owner/post mismatch, shares absent/null/invalid, permission/auth/rate/transport/counter anomaly, dừng sau request này. Không tự retry hoặc mở phase tiếp.

Trước GET phải kiểm đúng clone SP045_Live/manualqa, pin source/APK/signature, DBv7/14tables/grant/scopes/expiry/root/journal/Room/pending0; listener deny-default trước boot, online policy route và closed/open CONNECT403 probes. Chỉ arm exact URL này một lần. Tắt gate/offline/readback/restore harness sau đó; giữ app/AVD gốc và dữ liệu clone.

**Budget:** nếu duyệt và dùng hết bước này, tổng thực dùng tối đa **6 GET** (5cũ+1mới). Tổng ceiling gồm sáu slots cũ đang frozen là12; sáu slots đó không được chuyển mục đích. Đề xuất này **không cấp** root import hoặc chín GET verify/T1/T2 tiếp theo.

Sau khi RESOLVE_L1 ánh xạ được numeric ID đúng, tôi mới lập **ba URL exact cho target đó**, mỗi URL3GET: verify1 + T1/T2 hai lần = **9 GET mới**, order NEW_VR→NEW_VC→NEW_VS→NEW_T1R/C/S→NEW_T2R/C/S. Mỗi T2 ít nhất60giây sau T1 tương ứng; all verify bắt buộc pass. Đây mới là dự toán, **chưa phải ngân sách xin duyệt hay quyền thực thi** vì hiện chưa biết numeric ID. Nếu đủ cả discovery1+9sau, phần đổi bài tốn tối đa10GET mới, cộng5đã dùng thành15thực gọi; sáu slots cũ vẫn frozen. Không hứa đạt numeric E/ER chỉ bằng số GET này.

## Vì sao đổi bài chưa đủ để hứa hoàn thành SP-046

Calculator hiện yêu cầu compatible definition/scope/source/version, **cùng observedAt/basis/bounds** và independent alignment evidence. Snapshot mapper giữ nguyên clock provider/collection đã lưu. Các endpoint riêng gọi tuần tự có observedAt khác nhau; gán cùng collection ID hoặc nhãn “đã approve” không làm chúng tương thích. Vì vậy data raw mới có thể nghiệm thu từng metric, nhưng chưa tự mở numeric engagement. Không đồng bộ clock bằng cách sửa timestamp, không tự bỏ điều kiện compatibility.

Rate dùng `100*(reaction+comment+share)/impression`. [Meta Insights reference](https://developers.facebook.com/docs/graph-api/reference/insights/) ghi `post_impressions` deprecated trên v25 và yêu cầu `read_insights`/Page task phù hợp cho Insights. Grant capture hiện tại không có `read_insights`; không ảnh hưởng counter URL/discovery trên nhưng sẽ là đầu vào riêng nếu chọn nguồn Insights mới. Không có URL tương đương impression đã xác minh để xin GET lúc này; views/reach không thay denominator trong definition cũ.

Nếu muốn connector có common provider observation/window hoặc công thức khác, cần thiết kế/định nghĩa mới có bằng chứng, kiểm thử và chấp thuận phạm vi trước khi làm. Không giảm tiêu chí numeric thật thành “Done vì null đúng” một cách ngầm định.

## Ai cần cung cấp gì để hoàn tất

| Người | SP/phần | Đầu vào còn cần | Bạn cần làm gì |
|---|---|---|---|
| Bạn | Chọn bài và ngân sách SP018/045/046 | Link/Page/share đã đủ; còn quyền **1GET RESOLVE_L1**. Nếu permalink chỉ numeric, xác nhận ID trả về sau read. | Duyệt URL/phase/1GET nếu muốn resolve. Không cần gửi token. |
| Nghị | SP018/045/046 | Provider owner/ID/share proof của đúng bài; raw T1/T2 sau các verify hợp lệ, sau đó Room/offline readback và replay phù hợp. | Sau resolve, duyệt budget exact cho bài đã biết nếu chọn tiếp. |
| Nghị | SP020/046 | Nguồn có measurement-window/observedAt tương thích và independent proof; hoặc đề xuất connector/semantics mới để review. | Không cần tự viết proof kỹ thuật; đây là việc của Nghị. |
| Nghị; Minh nếu cần OAuth/Insights mới | SP018/066/020, contract OAuth | Supported equivalent impression hoặc định nghĩa rate khác; nếu dùng Insights, quyền/task/grant phải đúng. Không dùng budget discovery cho Insights. | Cần quyết định mục tiêu rate giữ definition/null khi unsupported hay yêu cầu metric mới; không tự coi quyết định đó là nghiệm thu xong. |
| Thiện | SP020/046 consumer | ACK binding production458ac44, formula/filter/null/freshness/cancel/query lifecycle của DTO0.1.0. | Không cần bạn làm thay ACK của Thiện. |

Ba tiêu chí Issue#48: fixture/time-zone và missing/zero/definition policies có tests; typedDTO/source handoff đã cập nhật. Follower replay và live omission là evidence thật riêng, không biến thành numeric post engagement/rate. Numeric phần này còn blocked như bảng trên. SP047 UI và SP048 ngoài phạm vi; PR#127 vẫnDraft/chưaDone, không tự comment/requestreview/merge/đóngIssue.
