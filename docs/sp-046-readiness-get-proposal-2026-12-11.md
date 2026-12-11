> Cập nhật sau duyệt10GET: phiên thực thi dừng ởpreflight do thiếu exact local post, used0/10. [Kết quả và gate hiện tại](sp-046-live10-2026-12-11.md). Các trạng thái proposal/approved0 bên dưới và trong fileđềxuất là capture trướcủyquyền; xem authorization của phiên mới.

# SP-046 — phần Nghị đã làm và ngân sách GET đề nghị · 11/12/2026

**Chưa gọi Meta GET mới; đề xuất này chưa được duyệt.** Source Android giữ `458ac4477fe74f64993f90589f0427e6452bbc71`, publication trước lượt này `a167f7ae1c385d06a753d30efd2278636bb2f9c2`. Các thay đổi lượt này là kiểm toán offline, công cụ kiểm đề xuất/ledger và tài liệu; không đổi Android/contract/schema/grant. [Đề xuất máy đọc được](contracts/sp046-meta-get-proposal.json) · [Audit](evidence/sp-046/readiness-2026-12-11/offline-audit.json) · [Kết quả](evidence/sp-046/readiness-2026-12-11/results.json).

## Phần Nghị đã hoàn tất không cần GET

| Nguồn / owner | Đầu vào đã xử lý cho SP-046 | Kết luận |
| --- | --- | --- |
| Nghị/SP-020 + SP-046 | Công thức pin raw IDs/filter/version; hai biến thể comment riêng, typed discovery, denominator/null/zero policy; collector grouped cohort, Room readback và callback lifecycle | Code/offline PASS. Không tự chốt filter thay consumer, không suy alignment hoặc đổi mẫu số. |
| Nghị/SP-045 | Hai cặp follower thật đã lọc có exact IDs/timestamps/revision/definition/source, replay production8/default binding | FB1→1 vàIG1→1: delta0/growth0; không thêm lần thu thật. Snapshot/attempt/query commit identities được giữ. |
| Nghị/SP-018 | Đọc lại evidence Explorer Facebook: reaction1, comment top-level/stream khác nhau sau reply; share không có trong response | Evidence cũ không có timestamp thu/HTTP status đầy đủ và không phải current clone grant. Share là null/PROVIDER_OMITTED, không phải0. Không nhập Explorer JSON vào production history. [Báo cáo gốc](facebook-comments-metrics-verification.md). |
| Nghị/SP-066 | Đối chiếu input IG follower/reach cũ | Không có đủ reaction/comment/share/impression cho công thức reaction-based; không dùng reach làm impression hoặc likes làm reaction. |
| Nghị/SP-018/SP-020 | Rà public documentation về impression và measurement window | Đã xác định giới hạn provider; không còn coi “chỉ thiếu một GET impression” là đường mở ER. |
| Nghị/SP-046 | Bộ kiểm offline đề xuất và ledger | Chỉ dùng fs/assert/crypto, không fetch/HTTP/ADB/credential/DB hoặc thực thi shell. Kiểm7ca cả happy-path và fail-closed; không phải executor hay lời duyệt. |

Kiểm tra source Android đã có JVM798/56suites, lint0/74; API23/36 mỗi88suite+6restart PASS tại source458ac44. Không báo là chạy lại Android trong lượt tài liệu/tooling này. [Evidence source đó](sp-046-engagement-offline-2026-12-11.md).

## Giới hạn đã xác định, không cần tiêu GET để phát hiện lại

Ngày11/12/2026, public [Meta deprecated metrics](https://developers.facebook.com/documentation/pages-api/platforminsights/page/deprecated-metrics) liệt kê `post_impressions*` bị ngừng hỗ trợ từ15/11/2025 trên mọi version. [Reference Insights](https://developers.facebook.com/docs/graph-api/reference/insights/) cũng đánh dấu `post_impressions` deprecated trên version lớn hơn25 và định nghĩa `post_media_view` là lượt nội dung được phát/hiển thị. Đây là thông tin tài liệu công khai, không phải kết quả Graph GET hay target-specific grant trong app. Không tự đổi capability từUNVERIFIED thànhUNSUPPORTED chỉ từ tài liệu; không đổi definition hoặc grant đã lưu. Mẫu số views là metric khác, muốn đổi công thức phải có quyết định phạm vi/definition riêng.

[Comments reference](https://developers.facebook.com/docs/graph-api/reference/object/comments/) phân biệt filter `toplevel` và `stream`; không suy chúng cùng nghĩa vì một response có số đếm bằng nhau. Gói đề nghị chỉ dùng **toplevel**, là một trong hai definition đã có; stream không có ngân sách.

**Alignment:** các raw GET riêng lẻ được adapter ghi nhận khi response đến, có thể khác observedAt. Calculator hiện đòi exact collection/scope/entity/version/kind, clocks/basis/bounds tương thích và alignment reference độc lập. Không sửa timestamp, không đặt tolerance hoặc hash collection thành proof. Gói10GET dưới chỉ thu raw component evidence, **không hứa trả numeric E/ER**. Muốn E có số còn cần measurement-window evidence tương thích; muốn ER theo impression còn thiếu denominator được hỗ trợ tương đương. Nếu không có bằng chứng đó, null/reason là hành vi đúng và chưa được ghi numeric acceptance PASS.

## Đề nghị duyệt tối đa10 Meta GET, đúng4 URL

Target lịch sử: Page`1427548503779474`, post`1427548503779474_122109617565532657`, clone Channel`177aaa57-8803-4f30-ae25-68f82da5a07b`, revision1, Graphv27.0. [PublishedPost SP041](handoffs/sp-041-production-posts-2026-12-01.json) có post này nhưng Channel/local ID khác clone hiện tại; **không copy local ID đó**, bắt buộc local readback scope/ownership trước chạy. Chưa boot clone trong lượt này nên chưa khẳng định current preflight khớp.

| Mã URL | URL chính xác | Owner | Verify | T1 | T2 | Tổng tối đa |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| O | `https://graph.facebook.com/v27.0/1427548503779474_122109617565532657?fields=id%2Cfrom%7Bid%7D` | 1 | 0 | 0 | 0 | 1 |
| R | `https://graph.facebook.com/v27.0/1427548503779474_122109617565532657/reactions?summary=true&limit=1` | 0 | 1 | 1 | 1 | 3 |
| C | `https://graph.facebook.com/v27.0/1427548503779474_122109617565532657/comments?summary=true&filter=toplevel&limit=1` | 0 | 1 | 1 | 1 | 3 |
| S | `https://graph.facebook.com/v27.0/1427548503779474_122109617565532657?fields=id%2Cshares` | 0 | 1 | 1 | 1 | 3 |
| **Tổng** | **4 URL** | **1** | **3** | **3** | **3** | **10** |

Thứ tự: **O1 → VR → VC → VS → T1R → T1C → T1S → T2R → T2C → T2S**. Mỗi phase tối đa1request, không retry/redirect/pagination. T2 từngmetric cách receive timestamp của T1 tương ứng ít nhất60giây thật; đây là khoảng cách thu để phân biệt T1/T2, không phải alignment tolerance. T1/T2 mỗi đợt giữ collection identities thật nhưng không đồng nhất clocks. Verify chỉ journal/quyết định đúng target, không sample/attempt/T1. Owner chỉ xác nhận exact id/from, không cấp metric/comment grant.

O1 phải khớp exact post vàfrom Page hiện hành. VR/VC/VS phải đạt đầy đủ shape/binding và current grant trước các phase sau; thiếu metric ởverify không tạoAVAILABLE và dừng. Đặc biệt shares bỏ trống sẽ dừng tạiVS, tối đa4GET đã dùng; không tiêu tiếp6GET để giả rằng share=0. Lỗi quyền/auth,429,transport, identity/revision/source/version/URL/grant mismatch hoặc proxy/counters bất thường đều dừng. Dữ liệu thiếu ởcollection được giữ null/reason theoadapter, không thành0. Ngân sách là mức tối đa, không bắt buộc tiêu hết.

Không có follower GET, stream/like/reach/view/impression, IG/LinkedIn, `/me`, list-posts, debug_token, request ghi hoặc Graph batch. Không dùng `analytics.refresh()` vì default query có thể tự kèm follower. Chỉ chạy từng post operation qua harness có budget guard, duy trì mọi grant guard hiện có; không bỏ admission để ép request.

## Gate thực thi sau khi được duyệt

1. Dùng đúng clone liên tụcSP045_Live trênD vàpackage`com.socialpilot.app.manualqa`; giữ app/AVD gốc. Read-only snapshot/backup local trước mọi thayAPK/migration, không reset/clear/uninstall hoặc đụng dữ liệu người khác.
2. Pin source/app+testAPK hash và signer, databaseversion cùng14root counts, Channel/account/revision/Graphversion, scopes/credential expiry, currentgrantdigest, ownedlocalpost, pendingpublishjobs0 vàRoomreadback. Savedclonebaseline làv7; sourceSP046 làv8. **Không âm thầm thayAPK/nâng DB**: phải lập riêng receipt source/APK/schema và bảo toàn roots nếu cần chuyển clone sangv8; khác baseline đã chốt thì dừng trước GET. Projection replay offline dùng đúng sourcev8 và IDs đầu vào, không được coi là collection trênv8 nếu chỉ thu bằngv7.
3. Ngay trước live, proxyAndroid`10.0.2.2:18888`; probe đóng failclosed; probe mở phải thấy hostCONNECT và403 rồi đóng. Arm đúng URLHTTPS từngphase, tối đa1request; đối chiếu admitted/network/sent và hostaudit đã lọc. Không suy0IO toànapp từcounter metricclient; CONNECT chỉ xác nhậnhost/port, guardclient phải kiểm path/query chính xác.
4. Capability verifier/harness phải được pin và kiểm offline cho đúngFBowner/query trước arm. Tool mới ở lượt này chỉ auditfile, **không gọi mạng và không tự tạo grant**. Nếu buildharness/APK đổi, ghi hash/signature và retest guard trước phaseđầu; không lấy approval cũ củaSP045 làm quyền mới.
5. Giữ approved/used theoURL+phase, collection/snapshot/attempt IDs vàtimestamps, definition/source/status, nullreason, filteredhostaudit. Không lưu token,Authorization,Keystore,cursor/rawDB hoặc comment/reaction rows; chỉ giữ metadata đã lọc. SauT2 đónggate, offlineforce-stop/restart vàRoomreadback exact; replay vào sourceSP046 và đốichiếu từngrawdelta, coverage/exclusions. Không suy numeric E/ER từ một ledger đủ10dòng.

## Việc chưa thể làm tiếp khi chưa có đầu vào

- **Nghị/SP018→SP045:** current ownedpost/metricgrants và rawT1/T2. Cần ngân sách mới nếu phải thu lại; gói trên là đề xuất10GET, approved0/used0.
- **Nghị/SP020/SP046:** independent measurement-window evidence choE. Input phải giải quyết clocks/bounds thật; nếu vẫnkhác endpoint nhận ởthờiđiểmkhác thì giữnull. Combinedrequest hoặc policy khác cần thiết kế và ngân sáchURL riêng, không nằm trong4URL này.
- **Nghị/SP018/SP066/SP020:** denominator tươngđươngimpression hoặc xácnhận giới hạn khônghỗtrợ; GETcũ khônggiảiquyết. Đổi sang rate theo views/reach/likes là thayđổiđịnhnghĩa, chưa được tựlàm.

Không cần chờ dashboardSP047 để hoàn thiện repositorySP046. UI/ACK/review không được dùng để che thiếu data/providerproof. Không tựmerge, đóngIssue, đánhdấuDone hoặc gửicomment/requestreview.

Chạy lại audit: `node scripts/sp046-offline-readiness.cjs`; chạy negative tests: `node --test scripts/sp046-offline-readiness.test.cjs`. Output là đánhgiáoffline, không phải duyệt hay thựcthiGET.
