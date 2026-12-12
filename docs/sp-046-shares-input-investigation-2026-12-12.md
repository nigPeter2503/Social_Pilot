> Hiện hành12/12 sau PUBLIC_VS: **9/9phase PASS, tổng17/23GET,6slots khác target khóa**; real rawT1/T2 reactions0/comments0/shares1, offline restart exact và production JVM replay PASS. NumericE/rate vẫn null vì alignment/definition-denominator chưa đủ. [Kết quả,3tiêu chí Issue48 và đầu vào còn thiếu](sp-046-public-share-live-2026-12-12.md). Các trạng thái “chưa có approval/chưa GET/shares missing” phía dưới là lịch sử, không phải kết quả hiện tại.

> Kế hoạch tiếp theo đã chuẩn bị: [PUBLIC_VS +8phase cũ có điều kiện](sp-046-public-share-control-2026-12-12.md). Chỉ đề nghị thêm1GET; tối đa9request nếu được cho mở8slots sau verify dương. **Chưa duyệt/chưa có UI counter dương mới/chưa chạy**; ngân sách hiện8/22 và14slots khóa giữ nguyên.

# SP-046: kết luận điều tra đầu vào shares sau D1

## Đã xác định được gì

**Tiền đề “UI có share>0 nhưng API làm mất count dương” không đúng với bằng chứng hiện có.** User đã đính chính theo thứ tự: “gửi mess”; “Chỉ đã gửi Messenger, chưa nhìn thấy con số lượt chia sẻ”; sau yêu cầu mở canonical post link để kiểm tra thì trả lời “không thấy hiện”. Đây là user-reported UI check sau D1, không phải ảnh/provider readback hoặc số0.

D1 vẫn là observation độc lập: HTTP200 exact post/owner, photo attachment122117042601532657, shares ABSENT, không provider error. User action Messenger và field vắng chưa xác định count thực; không có positive counter nào đã được nhìn thấy để cáo buộc API làm mất dữ liệu dương. **Nguyên nhân sai lệch kỳ vọng đã xác định: dùng một thao tác gửi Messenger làm bằng chứng cho một numeric share counter. Cơ chế nội bộ khiến Meta omit field trên grant này chưa được chứng minh.**

[User clarification](evidence/sp-046/shares-object-d1-2026-12-12/user-input-clarification.json) · [Offline assessment](evidence/sp-046/shares-object-d1-2026-12-12/test-input-assessment.json) · [D1 và bảo toàn](sp-046-shares-object-d1-2026-12-12.md).

## Các giả thuyết đã đối chiếu

| Hướng | Bằng chứng / kết luận |
|---|---|
| App parser làm mất field | Wire decoder sourcef657 đọc ngay response của chính GET, trước mọi metric adapter. Field thật sự ABSENT; không xác lập lỗi mapping. |
| Sai owner hoặc dùng photo ID làm post ID | D1 exact post1427548503779474_122117042619532657/owner1427548503779474, photo target là ID riêng. Source publish lưu post_id, DB/root khớp. Điều này xác nhận object đã đọc; không tự chứng minh pfbid mapping hoặc mọi media classification. |
| UI có count dương khác API | **Tiền đề đã rút lại.** User chỉ gửi Messenger; sau đó kiểm đúng link cũng không thấy counter. Hai nguồn chưa cung cấp numeric count để đối soát, không phải chứng minh count0. |
| Gửi Messenger luôn được tính, hoặc luôn bị loại khỏi Post shares | Không tìm được contract hiện hành khẳng định một trong hai. [Share Dialog](https://developers.facebook.com/documentation/sharing/reference/share-dialog) nói về publish story lên timeline; hành động này khác bằng chứng chỉ gửi message. Không nâng sự khác nhau đó thành luật về toàn bộ share counters. |
| Meta đã bỏ shares hoàn toàn ở v27 | [Post reference](https://developers.secure.facebook.com/docs/graph-api/reference/post/) vẫn định nghĩa shares.count. Không thấy entry bỏ field này trong [v26 changelog](https://developers.facebook.com/documentation/development/graph-api/changelog/version26.0) và [v27 changelog](https://developers.facebook.com/documentation/development/graph-api/changelog/version27.0) đã đọc. Đây không loại trừ undocumented behavior/bug; chưa có căn cứ sửa thành unsupported cố định. |
| Field bị bỏ khi không có recorded shares | [Case Graphv13 năm2022](https://stackoverflow.com/questions/71305754/facebook-graph-api-does-not-return-shares-but-comment-count-and-like-count-are-o) ghi nhận pattern omission khi chưa có shares; một lượt share của người khác làm field xuất hiện. Đây là case cộng đồng lịch sử, không phải cam kết v27 hoặc bằng chứng count của bài hiện tại bằng0. |
| Do privacy nên không thấy danh sách share | [Page Feed reference](https://developers.secure.facebook.com/docs/graph-api/reference/page/feed/) cho biết count có thể gồm cả posts đã xóa/không thấy vì privacy. Không được suy danh sách visible bằng total, hoặc cứ share kín là total0. Không thử sharedposts; Photo sharedposts đã deprecated từv8 theo [reference](https://developers.facebook.com/docs/graph-api/reference/object/sharedposts/). |
| Thiếu quyền/app mode/token principal | Current metadata chưa capture đầy đủ; D1 không trả lỗi quyền. Chưa đủ để quy nguyên nhân cho quyền hoặc đề nghị reconnect/PPCA/Advanced. Không suy is_valid/granular target từ status local hoặc việc một số fields đọc được. |

Nghiên cứu đã phân biệt Page Post shares, Photo/page_story_id, danh sách sharedposts và URL engagement. Chúng không phải cùng một metric; không gọi root URL engagement, Insights hay scraper bên ngoài làm fallback. Blog nói “share count bị bỏ” dẫn tới community thread không đọc được không được dùng làm authoritative proof cho case này.

## Xử lý đã thực hiện

- Đính chính provider packet/PR draft/current manifests: không còn mô tả một UI count dương đã được quan sát. Các receipt/comment/capture cũ giữ nguyên lịch sử; clarification mới supersede tiền đề đó, không sửa raw observation D1.
- Thêm [offline input audit](../scripts/sp046-share-test-input.cjs) và6test cases: phân biệt chưa kiểm UI, đã kiểm nhưng không thấy counter, count UI0, count UI dương ở post hoặc photo. User input không bao giờ được gán thành provider count/AVAILABLE/sample. **35/35 Node PASS** gồm29protocol cases cũ; Android/backend/schema không đổi, không cần Gradle rerun cho phần JS này.
- Giữ diagnostic count UNKNOWN/gap/PROVIDER_OMITTED, không suy0 hoặc sửa denominator/formula. API/UI không cung cấp một con số không chứng minh lỗi provider hay quyền.
- Không gọi thêm Graph sau D1. Tổng vẫn **8/22**,14slots khóa; clone đã restore/offline/tắt, gate đóng. Không gửi packet/comment/request review.

## Bằng chứng cần để chốt sâu hơn hoặc có số đo shares

Trước một GET mới, cần mẫu đối chứng có **numeric share counter thực sự được nhìn thấy trên đúng post/feed**, kèm context và thời điểm. Có thể dùng một share đã tồn tại; nếu muốn tự tạo một share công khai thì đó là hành động của user, chưa được tự thực hiện bằng tool. Hành động share hoặc gửi Messenger tự nó không thay được quan sát counter.

Khi đã có đầu vào đó, Nghị mới pin một phase/URL/budget chẩn đoán riêng và tested runner; không retry D1, không tự chuyển14slots. Nếu public numeric counter vẫn mâu thuẫn với API sau đối chiếu cùng object/grant, lúc đó mới có positive control để phân biệt count availability, mapping, quyền và lỗi provider. Nếu cần fresh token metadata, debug_token là approval riêng và cần secure authentication; chưa gọi.

SP046 vẫn thiếu raw postT1/T2/count cùng definition, independent compatible observedAt/basis/bounds, supported denominator hoặc definition được chấp thuận và consumer ACK Thiện. Việc tìm ra sai lệch đầu vào không tự hoàn tất E/ER, cấp grant hoặc thay2human approvals. [Đối chiếu ba tiêu chí Issue48](sp-046-shares-object-d1-2026-12-12.md#đối-chiếu-ba-tiêu-chí-issue48).
