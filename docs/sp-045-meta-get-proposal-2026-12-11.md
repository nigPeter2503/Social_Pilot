> Kết quả tiếp tục11/12: proxy đã sửa, cùng ngân sách đã dùng7/7 đúngphase; metadata và followerT1/T2 PASS, offline restart exact readback PASS. [Báo cáo hiện tại](sp-045-seven-get-resume-2026-12-11.md). Nội dung dừng/đề xuất bên dưới giữ theo capture lịch sử.

> Trạng thái mới11/12: người dùng đã duyệt đúng7 GET/3URL. Lượt thực thi dừng trướcM1 vì proxy probe mở chưa đạt; dùng0/còn7. [Báo cáo hiện tại](sp-045-seven-get-2026-12-11.md). Nội dung đề xuất/capture bên dưới là lịch sử trước phê duyệt.

# SP-045 — ngân sách Meta GET đề nghị duyệt · 11/12/2026

**Đề xuất mới: tối đa 7 GET, 0 được duyệt, 0 đã dùng.** Đây là đề nghị để người dùng duyệt sau lượt UI/offline; không phải quyền thực thi. Ngân sách 4 GET owner→reach verify→T1→T2 trước đó đã dùng hết và không chuyển sang đề xuất này. Không retry, redirect, pagination, batch, fallback, `/me`, debug-token, refresh-token hay GET ngầm khác.

Mục tiêu: bổ sung provider metadata độc lập cho media hiện hành và follower mới trên cùng clone liên tục, không gọi lại reach đã có T1/T2. Không cần chi GET để bắt đầu human review #119. Lượt này đã tra tài liệu công khai, chưa gọi Graph với credential.

Source production được đề nghị dùng: `0e672b9952cf0c173d0cb944611202c1e3d1fa9d` (publication tài liệu sau đó giữ cùng production tree). Delta production so với live3117e35 chỉ là `activity_main.xml` lưu lựa chọn ngôn ngữ theo LocaleManager; metric Java/schema không đổi. Harness metadata mới phải được pin/test riêng, không mở thêm endpoint.

## URL và ngân sách chính xác

| Nhóm | URL HTTPS GET duy nhất | Phase | Tối đa |
| --- | --- | --- | ---: |
| IG metadata | `https://graph.facebook.com/v27.0/18111630677338097?fields=id%2Cowner%7Bid%7D%2Cmedia_type%2Cmedia_product_type` | M1: độc lập đọc exact media/owner/type/product | 1 |
| Facebook follower | `https://graph.facebook.com/v27.0/1427548503779474?fields=id%2Cfollowers_count` | F1 verify, F2 T1, F3 T2; mỗi phase một GET | 3 |
| Instagram follower | `https://graph.facebook.com/v27.0/17841459976957663?fields=id%2Cfollowers_count` | I1 verify, I2 T1, I3 T2; mỗi phase một GET | 3 |
| **Tổng** | **3 URL chính xác, 7 phase** | **Không có GET insights mới trong đề xuất** | **7** |

Chỉ có thể duyệt từng nhóm: metadata1, follower Facebook3, follower Instagram3; không chuyển số dư giữa nhóm/phase/URL. Duyệt tổng7 không cho phép gọi endpoint khác. Không sử dụng quyền mở rộng “bao nhiêu cũng được” làm budget thực thi.

Thứ tự: M1 → F1 → I1 → F2 → I2 → F3 → I3. Chỉ chạy các nhóm đã được duyệt. Verify không là T1, không tạo sample/attempt. Mỗi T2 ít nhất60 giây sau collectedAt của T1 cùng kênh và phải ở thời điểm thực mới. Không coi khoảng này là lịch sử nhiều ngày/missed schedule. Không chạy các phase sau khi có stop condition; số GET chưa dùng được giữ chưa dùng, không retry.

## Phạm vi clone và preflight

- Chỉ `SP045_Live` trên D, package `com.socialpilot.app.manualqa`; không AVD/app gốc. Không dùng AVD fixture `SP045_Review23/36` cho Meta.
- Kiểm source production, APK app/test hash/chữ ký, schema v7, root counts và Room trước live. Baseline dữ liệu clone là [readback sau UI](evidence/sp-045/pre-review-2026-12-11/clone-after-ui.json): 14 bảng root, PublishedPost Facebook1/Instagram1, hai snapshot/attempt reach trên Instagram, chưa có follower collection. Root Instagram `2f50c408-b7ad-4410-95e4-7a5a683b8add`, external media18111630677338097. Không tạo root trùng/xóa DB; giữ nguyên reach T1/T2 hiện có.
- Facebook Channel `177aaa57-8803-4f30-ae25-68f82da5a07b` / provider1427548503779474; Instagram Channel `38f06776-583a-44d1-8c70-1ef90b264a90` / provider17841459976957663. Revision1, Graphv27.0, credential đọc được/chưa hết hạn, scopes phù hợp, current grant identity khớp receipt, pending publish0. Digest/expiry đối chiếu [preflight đã lọc](evidence/sp-045/live-2026-12-11/preflight.json), không xuất credential/reference/session material.
- App APK đang lưu trong clone có baseline `323242EFB9ACE5E41809E27EB24FACB50EF515621211344CCF21C6A0A884E7D0`, diagnostic test `A0457481F771B75174FD5DFFC254ADC5D6B4252D610A3DD7780642439AA99F6F`. Source UI mới chỉ sửa saved-state radio ngôn ngữ, không đổi metric Java/schema; không gán capture3117e35 thành live test trên source mới. Đề xuất7GET sẽ dùng source production của publication UI/offline cuối và harness metadata đã kiểm, cùng signer `f51587a94475ef68f9be08d490ac03f16a8aad1d85a469ec9aaa8141b4b3332d`, cài `-r` giữ dữ liệu trên clone. Metadata URL mới chưa có phase trong APK cũ; trước live phải có fake tests/build/hash/signature và zero-GET transition preflight, pin source/app/test hashes vào receipt rồi đối chiếu toàn bộ root/grant/Room. Không dùng ngân sách để thử harness. Chỉ cho phép delta UI radio đã ghi trong báo cáo và harness metadata exact1GET; source khác, signer khác hoặc dữ liệu/grant khác baseline phải dừng và báo, không tự chuyển budget.
- Ngay trước live lặp `https://sp045-probe.invalid/` qua proxy Android10.0.2.2:18888: gate đóng fail closed; gate mở quan sát CONNECT rồi403. Gate mặc định deny, arm một phase/nonce/HTTPS target, tối đa một request. Client exact method/URL, no retry/redirect; host một tunnel SNI/phase, audit lọc. Counters admitted/network/sent + host audit phải khớp; không suy whole-app0IO từ metric-client counters.

## Kỳ vọng và điều kiện dừng

M1 phải trả exact id/owner và media_type hợp lệ; media_product_type được ghi theo dữ liệu thực hoặc thiếu có reason. `media_type` là IMAGE/VIDEO/CAROUSEL_ALBUM theo [IG Media reference](https://developers.facebook.com/documentation/instagram-platform/reference/instagram-media). Không yêu cầu caption/media_url/permalink/username hoặc tải media. Nếu owner/id mismatch, media_type thiếu/không hiểu, dừng và báo; không suy từ insights. Metadata là bằng chứng độc lập trong báo cáo, không tự thêm comment/metric capability. Code hiện chỉ có enum `UNVERIFIED_CALLER_INPUT`; không đổi thành VERIFIED chỉ bằng cập nhật tài liệu. Nếu cần tiêu thụ media proof trong production, thiết kế/test contract đó riêng trước khi claim.

F1/I1 phải kiểm exact account/current grant và giá trị số hợp lệ trước cấp capability tương ứng. F2/I2 và F3/I3 tạo collection UUID thực mới, GAUGE/FOLLOWER_COUNT, giữ source/API/definition/status/observedAtBasis. Thiếu data không thành0; permission failure không thànhAVAILABLE. Scopes/read access không được xác nhận bằng việc tài liệu có endpoint; phải dựa current credential và response thật. [Page reference](https://developers.facebook.com/docs/graph-api/reference/page/) định nghĩa followers_count; [IGUser reference](https://developers.facebook.com/docs/graph-api/reference/shadow-ig-user) mô tả field tương ứng.

Dừng toàn bộ phần live khi source/account/grant/revision/API/URL khác preflight, expired/unreadable credential, pending publish khác0, owner sai, provider từ chối quyền, proxy/gate/counter bất thường. Không sửa/quay vòng credential, revoke scope, thử account khác, sai token hoặc media lạ để cố tạo lỗi. Rate limit/timeout cũng không retry trong budget này.

## Bằng chứng giao và phần không được mở bởi7 GET

Sau capture: đóng gate, offline/restart clone; Room readback exact collection/snapshot/attempt IDs, timestamps/source/definition/status. Bảo toàn reach cũ, ghi ngân sách approved/used/unused theo phase/URL, host audit, missing/null/gap reasons; so sánh clone-only với app tích hợp. Không nhập/backfill dữ liệu vào app gốc/main. Không token/Authorization/Keystore/cursor/raw user DB trong repo.

Không hứa rằng cả7 GET phải thành công hoặc làm toàn ticket Done. Các ca provider thật thiếu quyền/lỗi và lịch sử schedule nhiều ngày không được bảo đảm bằng những request thành công này; không có tài khoản/endpoint test lỗi được chốt để đề nghị thêm. Fixture offline đã kiểm các nhánh lỗi; nghiệm thu failure thật cần một phạm vi test hợp lệ riêng nếu reviewer yêu cầu. Không tự mở rộng ngân sách.

Human consumer review +2 approvals, mainv7 integration/normal merge, SP046 production7→8 vẫn là gate độc lập. Không comment/request review/merge/Issue close/Done theo đề xuất này. [Gói review](sp-045-pre-review-2026-12-11.md) và các báo cáo UI/offline mới phân biệt rõ source/capture.
