> Phương án numeric đã chuẩn bị: [observed engagement/window30s và rate theo currentPagefollowers](sp-046-numeric-options-2026-12-12.md), definition riêng/chưaaccept/defaultoff; prototype850JVM/44Node PASS, realproposalE1→1 nhưng realrate chưa có follower cùngwindow. Đề xuất6GET mới/2URL, approved0/used0; vẫn17/23,6slots target khác khóa. Cần policy/DTOdecision và liveharness triểnkhai-review trước arm.

> Hiện hành12/12: đã hoàn tất [QA dữ liệu thật → Roomv8/default binding/repository/DTO và consumer boundary](sp-046-completion-2026-12-12.md) trênAPI23/36:6phase replay +30regression PASS, JVM840/lint0error71warning,0GET mới. UUID/query/input refs bền sau restart; shares1→1, E/ER giữnull đúngguard. Minh không còn là đầu vào bắt buộc cho raw/RoomQA; actualSP047 screen/personalACK và human approvals chưa có. Các capture/trạng thái bên dưới giữ lịch sử.

> Hiện hành12/12 sau PUBLIC_VS: **9/9phase PASS, tổng17/23GET,6slots khác target khóa**; real rawT1/T2 reactions0/comments0/shares1, offline restart exact và production JVM replay PASS. NumericE/rate vẫn null vì alignment/definition-denominator chưa đủ. [Kết quả,3tiêu chí Issue48 và đầu vào còn thiếu](sp-046-public-share-live-2026-12-12.md). Các trạng thái “chưa có approval/chưa GET/shares missing” phía dưới là lịch sử, không phải kết quả hiện tại.

> Đính chính đầu vào sau D1: user xác nhận chỉ gửi Messenger, chưa từng nhìn thấy số share; khi kiểm canonical post link thì “không thấy hiện”. **Không có UI count dương đã quan sát để kết luận API mất dữ liệu.** [Điều tra và giới hạn kết luận](sp-046-shares-input-investigation-2026-12-12.md). API count vẫn UNKNOWN;8/22GET,14slots khóa, không GET mới.

> Hiện hành sau D1 ngày12/12: **đã dùng1/1GET, tổng8/22;14slots vẫn khóa**. HTTP200 exact post/owner, attachment photo122117042601532657, shares ABSENT→PROVIDER_OMITTED; đã dừng, offline/restart bảo toàn và restore/tắt clone. [Report/budget/readback hiện hành](sp-046-shares-object-d1-2026-12-12.md). Các đề xuất/trạng thái phía dưới là capture trước D1, không phải quyền retry hoặc mở phase sau.

> Hiện hành: đã chuẩn bị [SHARES_OBJECT_D1 trực tiếp trên clone](sp-046-shares-route-2026-12-12.md), không cần app secret/backend hoặc chờ Minh cho bước này. Một URL mới, tối đa1GET **chưa duyệt/chưa dùng**;7/21 và14slots khóa giữ nguyên. Harness mới chỉ build/unit, chưa cài/chạy live; metadata OAuth vẫn là proposal riêng tùy chọn.

# SP-046: Provider inputs và escalation draft, chưa gửi

Mục tiêu là làm rõ field omission và semantics còn thiếu mà không lặp lại GET hoặc đưa bí mật ra ngoài. Bản này là tài liệu để Nghị/Minh dùng, không phải tin nhắn đã gửi hoặc budget mới.

## Đầu vào Minh đã trả · 12/12/2026

[Comment mới nhất](https://github.com/nigPeter2503/Social_Pilot/issues/48#issuecomment-7638957161) xác nhận cùng grant từ SP045 ngày10/12 qua NEW_VS11/12; chưa có provider principal/app/validity/granular targets/tasks nối current revision1. Mode/role/access level và backend deploy lúc cấp chưa có capture. Metadata Page/app/expiry tháng11 chỉ là lịch sử, không thay proof hiện hành. Nghị đã đối chiếu grant/scopes/expiry của hai receipt, và local job/image/source cho thấy Page photo-post lineage; independent provider media classification vẫn chưa có. [Báo cáo/đầu vào còn thiếu](sp-046-oauth-follow-up-2026-12-12.md).

Đề xuất riêng **OAUTH_METADATA_READONLY, tối đa1GET debug_token**, approved0/used0; runtime bảo mật và cách bind đúng credential clone chưa xác minh. Đây chưa phải lệnh chạy hoặc quyền dùng slots khóa. Cần approval rõ runtime/budget và preflight/proxy; không reconnect hay chuyển app secret vào Android. [Contract đề xuất](contracts/sp046-oauth-metadata-proposal.json).

## Điều đã xác minh và điều chưa biết

- Target `1427548503779474_122117042619532657`, owner1427548503779474, Graphv27.0, Channel177aaa57/revision1; user xác nhận đúng bài; tiền đề UI shares>0 đã đính chính: chỉ gửi Messenger, sau khi kiểm không thấy counter. Rootabbd6400 đã có. L1 owner/numeric permalink có provider readback; chưa có provider pfbid mapping riêng.
- L1 published_posts và NEW_VS direct `?fields=id%2Cshares` cùng trả HTTP200, đúng ID/owner tương ứng, không error, **shares ABSENT**. Grant/scopes/expiry không đổi, không tạo journal/measurement. [L1](sp-046-resolve-l1-2026-12-11.md), [direct verify](sp-046-confirmed-target-2026-12-11.md).
- Tài liệu [Post v27](https://developers.secure.facebook.com/docs/graph-api/reference/post/) vẫn mô tả `shares.count`; đây không phải bảo đảm response mọi post/grant sẽ có trường hoặc chứng minh vì sao case này thiếu. Không suy zero, unsupported cố định, post mismatch hay permission fault từ omission.
- [Sharedposts reference](https://developers.facebook.com/docs/graph-api/reference/object/sharedposts) trả danh sách Post nodes và có giới hạn permission/privacy. Danh sách visible không tự là total count cùng definition; không dùng edge này/pagination làm fallback hay gọi bằng slots đang khóa.
- Source [FacebookGraphClient](../backend/src/main/java/com/socialpilot/oauth/facebook/FacebookGraphClient.java) lấy `page.access_token` và kiểm Page ID lúc exchange. Source tĩnh không chứng minh toàn bộ entitlement/principal runtime hiện tại của clone. `tokenType=Bearer` cũng không tự phân biệt Page/User token. Không đọc/gửi secret hoặc tự gọi debug_token.

Minh có thể xác nhận từ metadata/config hiện có: app mode, access level của scopes áp dụng, Page task và feature entitlement liên quan, principal loại Page/User nếu metadata cũ có. Phân biệt “đã biết”, “không có capture” và “cần provider xác nhận”; không tự reconnect/đổi grant. Nếu grant/revision thay đổi, baseline phải được xử lý riêng trước bất kỳ lần thử mới nào.

## Alignment và denominator: kết quả nghiên cứu không GET Graph

[Page Insights reference](https://developers.facebook.com/docs/graph-api/reference/insights/) đánh dấu `post_impressions` deprecated above v25; v27 hiện dùng không có bằng chứng denominator tương đương cho definition cũ. `post_media_view` đo nội dung được phát/hiển thị, không tự đồng nhất với impression. Các metric paid/organic liệt kê riêng chưa chứng minh phép cộng cho đúng total. Không dùng reach/views hoặc tổng suy đoán để mở ER.

Code hiện tại yêu cầu cùng scope/entity/source/version, compatible definition, exact observedAt/basis/bounds, collection và independent alignment. Default Provider chủ đích trả null alignment; mapper giữ clock thật. Tài liệu đã đọc chưa cung cấp proof cho ba counters tuần tự là cùng measurement window. Post `updated_time` là thời điểm nội dung thay đổi, không tự là timestamp quan sát cả ba counters. Không sửa timestamp, round clock hoặc gán collection/tag để tạo proof.

| Hướng | Việc có thể chuẩn bị ngay | Điều kiện để triển khai tiếp |
|---|---|---|
| Giữ definition hiện tại | Packet omission, tests null/zero/definition, provider questions và checklist input đã xong. | Provider count/window proof và supported equivalent impression. Chưa đủ để nghiệm thu numeric E/ER. |
| Nguồn/connector có observation window rõ | Nghị xác định contract/provenance cần giữ; chưa có endpoint/proof phù hợp để gọi. | Evidence semantics độc lập, thiết kế có kiểm thử, quyền đúng và budget exact riêng. Một HTTP response chung cũng chưa tự chứng minh provider snapshot atomic. |
| Định nghĩa rate hoặc semantics mới | Nêu khác biệt nghiệp vụ, ID/version/unit/window/provenance mới và ảnh hưởng consumer để quyết định. | Người phụ trách yêu cầu chấp thuận thay đổi nghĩa; không silently thay impression bằng views hoặc hạ điều kiện compatibility. |

## Escalation draft cho Provider — chưa gửi

> Graph v27.0 trả HTTP200 cho Page post `1427548503779474_122117042619532657`. Request được kiểm soát `https://graph.facebook.com/v27.0/1427548503779474_122117042619532657?fields=id%2Cshares` trả exact ID nhưng không có trường shares, không có error. Page owner đã được đọc riêng; người quản lý xác nhận đúng bài, nhưng đã đính chính chỉ gửi Messenger và không thấy numeric share counter trên UI; không cáo buộc API làm mất count dương đã quan sát. Grant còn hạn/scopes ổn định; không có retry hoặc paging. Xin xác nhận: điều kiện field/loại post và Page token/task/access-level nào áp dụng; omission trong case này mang nghĩa gì; có supported equivalent total share count cùng semantics không; có provider observation/window nào được bảo đảm để phối hợp counters không? Local publish job SUCCESS/image version và source APK dùng Page /photos, lưu post_id; D1 đã bổ sung provider photo attachment readback; stored mediaVerification chưa đổi. Cùng grant revision1 đã đối chiếu từ10/12 qua11/12. Provider principal/app/validity/granular targets/tasks của chính revision1 chưa được capture; metadata tháng11 chưa nối được. Xin phân biệt field availability, grant entitlements và count semantics; chưa xác lập lỗi OAuth hoặc unsupported cố định. D1 ngày12/12/2026 lúc07:26:21.836Z dùng đúng1GET fields=id,from{id},parent_id,attachments.limit(1){type,target{id}},shares: HTTP200, exact post/owner, parent_id ABSENT, một photo attachment target122117042601532657 và shares ABSENT; không provider error. Đây là provider attachment readback độc lập với local publish lineage, chưa xác định UI share counter thuộc photo hay feed story. Không gọi photo/story tiếp. Xin làm rõ field omission và object/count semantics của case này. Credentials/headers/raw user data đã được loại khỏi packet.

Không gửi token, Authorization, Keystore, cursor hoặc raw DB. Không gửi draft này bằng tool khi chưa được chỉ định gửi. Metadata app cụ thể nếu Provider cần do Minh bổ sung qua kênh được phép; tài liệu hiện tại không invent app ID hoặc kết luận entitlement.

Đã bổ sung proposal metadata1GET riêng ngày12/12 ở trên, chưa được duyệt và chưa có runtime binding. Prior ceilings/consumption không reset. Khi có đầu vào provider mới, Nghị lập exact URL/phase/max GET và preflight phù hợp để xin quyền riêng; tám phase mới còn khóa không phải quyền retry.
