# SP-046: Provider inputs và escalation draft, chưa gửi

Mục tiêu là làm rõ field omission và semantics còn thiếu mà không lặp lại GET hoặc đưa bí mật ra ngoài. Bản này là tài liệu để Nghị/Minh dùng, không phải tin nhắn đã gửi hoặc budget mới.

## Điều đã xác minh và điều chưa biết

- Target `1427548503779474_122117042619532657`, owner1427548503779474, Graphv27.0, Channel177aaa57/revision1; user xác nhận đúng bài có UI shares>0. Rootabbd6400 đã có. L1 owner/numeric permalink có provider readback; chưa có provider pfbid mapping riêng.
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

> Graph v27.0 trả HTTP200 cho Page post `1427548503779474_122117042619532657`. Request được kiểm soát `https://graph.facebook.com/v27.0/1427548503779474_122117042619532657?fields=id%2Cshares` trả exact ID nhưng không có trường shares, không có error. Page owner đã được đọc riêng; người quản lý xác nhận đúng bài đang thấy share>0 trong UI. Grant còn hạn/scopes ổn định; không có retry hoặc paging. Xin xác nhận: điều kiện field/loại post và Page token/task/access-level nào áp dụng; omission trong case này mang nghĩa gì; có supported equivalent total share count cùng semantics không; có provider observation/window nào được bảo đảm để phối hợp counters không? Credentials/headers/raw user data đã được loại khỏi packet.

Không gửi token, Authorization, Keystore, cursor hoặc raw DB. Không gửi draft này bằng tool khi chưa được chỉ định gửi. Metadata app cụ thể nếu Provider cần do Minh bổ sung qua kênh được phép; tài liệu hiện tại không invent app ID hoặc kết luận entitlement.

Không có GET bổ sung được đề xuất trong bản này; prior ceilings/consumption không reset. Khi có đầu vào provider mới, Nghị lập exact URL/phase/max GET và preflight phù hợp để xin quyền riêng; tám phase mới còn khóa không phải quyền retry.
