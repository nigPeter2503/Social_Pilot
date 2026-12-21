# SP-046 shares investigation · 11/12/2026

**Chưa đủ bằng chứng để kết luận nguyên nhân phía Meta. Parser đọc đúng `shares.count`; không có lỗi mapping được tái hiện.** Evidence live chỉ giữ normalized `PARTIAL / PROVIDER_OMITTED`, không giữ raw response. Vì vậy cách diễn đạt chính xác là provider không cung cấp **giá trị count dùng được**, chưa xác định riêng `shares` bị bỏ, `shares=null`, thiếu `count` hay `count=null`. Không khôi phục response cũ bằng suy đoán.

Lượt này **0 Meta GET mới**, ngân sách đang có vẫn duyệt10/dùng4, sáu collection slots bị chặn bởi VS. Không boot clone, không thay app/test APK đang lưu trên clone, không đụng dữ liệu gốc. [Assessment audit](evidence/sp-046/shares-offline-2026-12-11/assessment.json) · [Results](evidence/sp-046/shares-offline-2026-12-11/results.json) · [Source manifest](evidence/sp-046/shares-offline-2026-12-11/source-manifest.json) · [Live evidence bất biến](sp-046-live10-proxy-resume-2026-12-11.md).

## Đã kiểm tra vì sao shares thiếu

| Kiểm tra | Kết luận dựa trên bằng chứng |
|---|---|
| URL và parser | Đúng post/version, `fields=id,shares`, đọc `shares.count`; require exact echoed post ID. Cả bốn dạng thiếu/null đều trả null/PROVIDER_OMITTED, explicit integer0 mới là giá trị0. |
| Ownership/grant | O1 đã HTTP200 exact owner; đúng local root và grant hiện hành. VR/VC thành công trên cùng target. Không quan sát auth/permission denial ở VS; không có căn cứ yêu cầu OAuth lại. |
| Provider wire shape | Evidence cũ không có HTTP status/raw shape; normalized PARTIAL không xác định được một trong bốn dạng thiếu/null. Không báo đã đọc raw response nếu không có. |
| Journal và collection | VS không verified/không tạo journal AVAILABLE; chỉ reaction/comment có evidence. Verify không phải T1. Không có collection/sample/attempt mới để replay thành engagement. |

[Meta Page Post v27 reference](https://developers.facebook.com/docs/graph-api/reference/page-post/) vẫn mô tả `shares` là struct có `count`; phần đã đọc không đưa bảo đảm “thiếu trường =0” cho trường hợp hiện tại. Một [trả lời cộng đồng từ2016](https://stackoverflow.com/questions/23859556/facebook-graph-api-endpoint-for-getting-likes-shares-comments-for-posts) ghi nhận posts chưa được share có thể bị lược cả trường. Đây là **giả thuyết hợp lý, chưa được chứng minh** cho bài/token/v27 hiện tại, không đủ để đổi production từ null thành0. Không dùng URL-node engagement hoặc đếm sharedposts làm metric tương đương của Page-post shares.

Giới hạn denominator cũng được kiểm lại qua [Meta Insights reference](https://developers.facebook.com/docs/graph-api/reference/insights/): `post_impressions` được ghi deprecated trên v25; media views/unique viewers có định nghĩa riêng. Không đề xuất GET vào impression đã deprecated để “thử xem”, không alias views/reach thành impression. [Research receipt](evidence/sp-046/shares-offline-2026-12-11/research.json) phân biệt nguồn chính thức, nguồn lịch sử và điều chưa được chứng minh. Chỉ đọc tài liệu public qua browser/search, không gọi authenticated Graph API.

## Các phần offline đã hoàn tất

- Test-only response-shape observer trong source **`3217ed225356b55d0110b8cd2e55de3e23e2c845`**: peek tối đa64KiB+1 từ **chính response đang được request budget cho phép**, không request phụ. Chỉ xuất HTTP status, object/invalid/oversized, id MATCH/MISMATCH, error present và fixed labels của shares/count. Không lưu ID/provider text/numeric count/header/cursor/body; không làm mới phase đã dùng hoặc bỏ no-retry guard.
- Bốn ca JVM mới kiểm chẩn đoán/redaction/oversized/identity; ba ca adapter kiểm bốn dạng omitted, explicit0 khác string0 và permission failure có exact scoped evidence. Không đổi production mapping, generic capability, formula, DTO0.1.0 hay schema.
- Chạy lại audit dữ liệu thật đã lọc: root ownership/persisted journal/4phase ledger và sáu snapshot/sáu attempt lịch sử; không đưa giá trị từ verify thành measurement. `node scripts/sp046-share-investigation.cjs` chỉ đọc file, không network/process/credential/DB. Audit kiểm proposal không tự approve, không reset10GET, không chuyển sáu slots collection sang verify.
- Chạy toàn bộ JVM và các regression null/missing/permission, definition/scope/alignment/denominator, time-zone/DTO/repository hiện có; giữ fixture được gắn nhãn MO_PHONG. Existing calculator case `missingShareRetainsOriginalReasonAndInputSources` và projector case `componentNeverCollectedKeepsDefinitionAndNotSyncedReason` đạt, không cần sửa production để giữ null/gap.
- Chuẩn bị [proposal VS2 và sáu phase có điều kiện](contracts/sp046-share-followup-proposal.json), bảng budget bên dưới và thứ tự preflight/proxy đã sửa. Proposal vẫn **PROPOSED_NOT_AUTHORIZED**, không phải receipt mới cho phép IO.

| Context thực thi ở source mới | Kết quả |
|---|---|
| Current branch app/test assemble + JVM/lint | **811 tests/58 suites**,0failure/error, lint0error/74warning PASS |
| Source v7 pin140a2ad + sáu overlay có hash khớp | **791/56**,0failure/error, test assemble/lint0error/74warning PASS |
| Offline protocol regression | 7/7 PASS |
| Device/Meta trên harness mới | NOT_RUN; candidate test APK build/signature verified, chưa cài clone |

[Current build](evidence/sp-046/shares-offline-2026-12-11/current-build.txt) · [v7 build](evidence/sp-046/shares-offline-2026-12-11/harness-v7-build.txt) · [test totals](evidence/sp-046/shares-offline-2026-12-11/tests.json). Lỗi setup ban đầu thiếu ANDROID_HOME và fixture permission mới thiếu exact proof được giữ ở logs riêng; sửa environment/fixture, hai build cuối PASS. Bằng chứng live4GET thuộc source `ec7713e`, API23/36 88+6 là source458ac44; không gắn chúng thành ca live/device chạy trên source mới. Production Java/schema vẫn giữ source458ac44, live clone vẫn v7.

## GET đề xuất để người dùng duyệt

**Đề xuất tăng thêm đúng1 GET cho VS2**, một lần verify share mới có filtered shape; không tự retry phase VS đã thất bại. Đồng thời xin cho phép **kết quả VS2 thành công** mở gate sáu phase collection gốc chưa dùng. VS cũ, receipt, prefs và host ledger không bị reset/viết lại thành PASS. Nếu chỉ duyệt VS2, sáu phase vẫn chờ quyền mở gate bằng kết quả mới.

| Exact URL | Phase | GET mới xin thêm | Slots cũ được dùng có điều kiện |
|---|---|---:|---:|
| `https://graph.facebook.com/v27.0/1427548503779474_122109617565532657?fields=id%2Cshares` | VS2; T1S,T2S | **1** cho VS2 | 2 cho T1S/T2S |
| `https://graph.facebook.com/v27.0/1427548503779474_122109617565532657/reactions?summary=true&limit=1` | T1R,T2R | 0 | 2 |
| `https://graph.facebook.com/v27.0/1427548503779474_122109617565532657/comments?summary=true&filter=toplevel&limit=1` | T1C,T2C | 0 | 2 |

Tổng lượt tiếp theo tối đa **7 GET/3 URL =1mới+6slots cũ**; cộng4đã dùng thành **11 GET cộng dồn**, không cấp lại gói10 hoặc rerun O1/VR/VC/VS. Order `VS2→T1R→T1C→T1S→T2R→T2C→T2S`; mỗi phase1GET, mỗi T2 ít nhất60giây sau T1 tương ứng. Đây là tăng1so với ceiling10cũ, phải chờ user duyệt rõ ràng trước khi làm.

VS2 chỉ tạo query verification evidence nếu normalized SUCCESS với exact post/current grant và nonnegative integer count (explicit0 được chấp nhận, missing không suy0). Missing/null/invalid/permission/auth/rate/transport/gate/counter mismatch → dừng, không T1/T2, không request tiếp. Nếu chỉ dùng VS2 và nó không đạt, tổng cộng dùng5GET; sáu collection slots vẫn chưa dùng và không chuyển mục đích.

Trước mọi live: pin new test-only source/APK/signature manifest (khác capture cũ), current account/r1/v27/scopes/expiry/grant, root `60566544-6472-4283-a303-1b5b13f885fa`, hai journal VR/VC, DBv7/14tables/pending0/Room baseline. Listener deny-default trước boot, đưa clone về online dưới gate, kiểm Android policy route, closed fail-closed/open CONNECT403. Chỉ arm một exact HTTPS URL/nonce, không redirect/retry/pagination/follower/denominator/discovery. Sau collection dừng/offline/process restart/readback exact IDs/timestamps/source/definition/status/null reason và bảo toàn dữ liệu cũ.

Protocol hiện có vẫn khóa `used-VS` và original phase order, nên không thể chạy VS2 bằng cách đổi tên args/reset prefs. Nếu user duyệt phương án này, phải có protocol host/client riêng gắn approval mới rồi kiểm offline trước IO; proposal không hạ gate hiện có. Candidate observer đã chuẩn bị, chưa tuyên bố toàn bộ VS2 transport path đã live-test.

## Còn thiếu để hoàn thành SP-046

| Phần | Đầu vào của ai/SP nào | Còn cần |
|---|---|---|
| Shares | Nghị, SP018/045/046; user duyệt nếu dùng GET | Bằng chứng provider count/omission semantics có thể xác minh; VS2 chỉ giúp phân biệt shape và có thể vẫn omitted. Người quản trị Page có thể cung cấp quan sát UI sẵn có để hỗ trợ giả thuyết, không thay provider measurement/grant. Không tự share/tạo bài để ép field xuất hiện. |
| Raw T1/T2 | Nghị, SP018/045/046 | All-required verification gate đạt và quyền mở sáu phase gốc bằng VS2 nếu thành công; không lấy owner/verify làm T1. |
| Numeric engagement | Nghị, SP020/046 | Compatible component data + independent measurement-window alignment. Cùng target/collection/time gần nhau không tự là proof. |
| Numeric rate | Nghị, SP018/066/020 | Equivalent supported impression denominator, hoặc quyết định phạm vi nghiệm thu null/unsupported có căn cứ. Chưa có exact supported-equivalent URL để xin GET; không tiêu request vào deprecated metric/alias. |
| Consumer input | Thiện, SP020/046 | ACK formula/filter/null policy/lifecycle trên binding hiện tại; không thể tự ký thay consumer. Phần UI dashboard thuộc SP047. |

Issue#48: fixture/time-zone và DTO/query đã có kiểm chứng; null/denominator/scope policy đạt offline và live omission được ghi đúng. Real numeric engagement/rate vẫn chưa đạt vì các đầu vào trên. Follower replay lịch sử vẫn riêng, không chứng minh raw post engagement. Không có phần sản xuất nào có thể hoàn tất các đầu vào thật này chỉ bằng giả lập. PR giữDraft, khôngDone/comment/requestreview/merge/Issueclose trong lượt này; CI/reviews kiểm lại trên publication head cuối.
