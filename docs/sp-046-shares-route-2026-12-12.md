> Đính chính đầu vào sau D1: user xác nhận chỉ gửi Messenger, chưa từng nhìn thấy số share; khi kiểm canonical post link thì “không thấy hiện”. **Không có UI count dương đã quan sát để kết luận API mất dữ liệu.** [Điều tra và giới hạn kết luận](sp-046-shares-input-investigation-2026-12-12.md). API count vẫn UNKNOWN;8/22GET,14slots khóa, không GET mới.

> Hiện hành sau D1 ngày12/12: **đã dùng1/1GET, tổng8/22;14slots vẫn khóa**. HTTP200 exact post/owner, attachment photo122117042601532657, shares ABSENT→PROVIDER_OMITTED; đã dừng, offline/restart bảo toàn và restore/tắt clone. [Report/budget/readback hiện hành](sp-046-shares-object-d1-2026-12-12.md). Các đề xuất/trạng thái phía dưới là capture trước D1, không phải quyền retry hoặc mở phase sau.

# SP-046: đường chẩn đoán shares không phụ thuộc backend OAuth

## Kết luận hiện hành

Có thể chuẩn bị và thực hiện bước đọc object **ngay trên SP045_Live/manualqa bằng Page credential hiện hành**, không cần Minh cung cấp app secret hoặc vận chuyển token sang backend. Bước này vẫn cần duyệt riêng URL/budget mới. Chưa có Graph GET mới hoặc bằng chứng đã giải quyết omission; tổng vẫn7/21,14slots khóa.

Đã rà các vị trí config thông thường trong21 checkout dưới D:/CNTT/mobile và biến môi trường của tiến trình kiểm tra: chưa thấy giá trị cấu hình app ID/secret để xác thực debug_token. BuildConfig sinh ở checkout SP046 dùng HTTPS127.0.0.1 mặc định; không chứng minh cấu hình APK clone, remote deploy hoặc app đã cấp revision1. Đây là giới hạn của các vị trí đã kiểm, không phải kết luận máy/remote không có secret. Không đọc credential, Keystore hoặc raw DB trong lượt này. [Kết quả đã lọc](evidence/sp-046/shares-route-2026-12-12/results.json).

Vì request shares của app dùng credential local, metadata OAuth là nhánh chẩn đoán tùy chọn, không phải điều kiện bắt buộc để chuẩn bị object read. Không tự đổi quyền/reconnect hoặc coi token PAGE/bearer local là provider validity. [Phản hồi Minh và giới hạn](sp-046-oauth-follow-up-2026-12-12.md) giữ nguyên giá trị lịch sử.

## Các giả thuyết và bằng chứng

| Giả thuyết | Đối chiếu và hành động |
|---|---|
| Parser làm mất shares | NEW_VS đã quan sát response HTTP200/exactID/noerror/**shares ABSENT** trước adapter. Chưa xác lập lỗi mapping; không sửa null thành0 hoặc AVAILABLE. |
| Lấy nhầm photo ID thay post ID | Job/root/image version local khớp; source APK lưu `post_id` từ Page `/photos`. [Meta Page Photos](https://developers.secure.facebook.com/docs/graph-api/reference/page/photos/) phân biệt `id` và `post_id`; bằng chứng local hỗ trợ đúng loại ID. Chưa có parent/attachment readback độc lập cho bài hiện hành. Không tự ghép PageID+photoID. |
| UI đang biểu diễn object/share context khác | [Photo node](https://developers.facebook.com/docs/graph-api/reference/photo/) có `page_story_id`; Photo và Page Post là hai object khác nhau. Chưa biết quan hệ photo/feed/parent thực trả của target. Đây là giả thuyết cần object read, chưa phải nguyên nhân đã chứng minh. |
| Thiếu quyền hoặc field bị bỏ cố định | [Post reference v27](https://developers.secure.facebook.com/docs/graph-api/reference/post/) vẫn liệt kê `shares.count`. HTTP200 thiếu field chưa cô lập permission/entitlement/zero/privacy. Không mặc định phải thêm PPCA/Advanced/read_insights. |
| Đếm `/sharedposts` để thay total | Không phù hợp: [Page Feed reference](https://developers.secure.facebook.com/docs/graph-api/reference/page/feed/) nêu shares có thể bao gồm bài đã xóa/không nhìn thấy do privacy. Danh sách visible không bảo đảm cùng total; không gọi/paging edge này. |
| Dùng Insights share/story metric thay thế | [Insights](https://developers.facebook.com/docs/graph-api/reference/insights/) yêu cầu read_insights/pages_read_engagement và ANALYZE; grant hiện hành không có read_insights. Story action metrics chưa chứng minh tương đương shares.count. Không thử endpoint/alias này bằng budget đang khóa. |

## Đề xuất ưu tiên: đúng1 GET SHARES_OBJECT_D1

```text
https://graph.facebook.com/v27.0/1427548503779474_122117042619532657?fields=id%2Cfrom%7Bid%7D%2Cparent_id%2Cattachments.limit(1)%7Btype%2Ctarget%7Bid%7D%7D%2Cshares
```

Đọc id/owner, parent nếu có, tối đa một attachment type/target và shares shape/count nếu explicit. [Field expansion](https://developers.facebook.com/docs/graph-api/guides/field-expansion) cho phép lồng fields/limit trong cùng một call; không follow attachment target, media URL hoặc paging. [Story Attachment v27](https://developers.facebook.com/docs/graph-api/reference/story-attachment/) và [Target](https://developers.facebook.com/docs/graph-api/reference/story-attachment-target/) mô tả type/target/id được yêu cầu. Một network GET không phải tuyên bố chỉ có một truy vấn nội bộ ở Meta. Không phải retry URL NEW_VS cũ: thêm metadata để kiểm giả thuyết object, với quyền/budget riêng.

[Contract](contracts/sp046-shares-object-proposal.json): **proposed1, approved0, used0**. Chỉ phase này, không kèm debug_token hoặc collection. Nếu được duyệt, ceiling cộng dồn là22, dùng tối đa8;14slots cũ vẫn khóa. Không retry/redirect, không follower GET, không đổi target/grant/quyền. Parent/attachment thiếu là UNKNOWN, không suy identity khác; shares thiếu/null/error thì dừng. Invalid counts, lỗi quyền kể cả nested field error, owner/ID mismatch hoặc proxy/counter bất thường đều dừng.

## Phần đã chuẩn bị và kiểm chứng offline

- Test-only [plan/decoder](../android/app/src/metricTest/java/com/socialpilot/app/core/Sp046SharesObjectPlan.java) và [clone harness](../android/app/src/androidTest/java/com/socialpilot/app/core/Sp046SharesObjectLiveTest.java): mặc định skip; cần approval riêng, exact history NEW_VS used/failed,8phase chưa dùng và receipt D1 chưa dùng. Consume trước IO; exact method/URL, limit1, no retry/redirect. Không tạo root/grant/journal/sample/attempt hoặc gọi collector.
- Chỉ xuất whitelist IDs/type/count/shape/reason/timestamps/counters. Không xuất token, headers, raw response/error, caption, media URL hoặc cursor. Count chẩn đoán không phải T1/sample; kể cả explicit0/positive cũng không mở phase cũ hoặc tự gán AVAILABLE/media verification.
- [Host protocol](../scripts/sp046-shares-object-protocol.cjs) từ chối proposal approved0 và approval cũ, target/grant/URL/budget khác, receipt đã tiêu hoặc nonce hết hạn. Host gate chỉ thấy CONNECT/SNI; client mới khóa được path/query HTTPS.
- JVM nhánh834/62 và harnessv7 812/60 PASS; compile AndroidTest cả hai tree; lint nhánh0error/74warning; Node29/29 PASS. Test APK manualqa được hash/signature kiểm tra, **chưa cài/chưa chạy trên clone**. Đây là unit/compile evidence, không phải runtime preflight/probe hoặc reproduction mới của omission. [Source/artifact manifest](evidence/sp-046/shares-route-2026-12-12/source-manifest.json).

Sau approval mới, vẫn phải pin source/APK/signer và kiểm preflight saved baseline/DBv7/14root mọi cột/grant/scopes/expiry/pending0/Room; listener→boot, Android proxy10.0.2.2:18888 và probe đóng fail-closed/mở CONNECT403. Host gate phải bind protocol mới/receipt D1 trước arm. Chưa chạy những bước runtime này trong lượt offline; mismatch thì0GET và dừng. Sau một response: đóng gate, offline/restart và preservation readback, restore test APK baseline/tắt clone; lưu host audit và admitted/network/sent, không suy0IO toàn app.

## Quyết định sau D1

1. Có explicit count đúng object: chỉ lưu diagnostic evidence; lập bước verify/collection phù hợp riêng sau khi đánh giá metadata và quyền mở lại phase. Không tự biến GET này thành T1.
2. Có parent/attachment nhưng shares vẫn thiếu: ghi quan hệ và UNKNOWN; không tự gọi object khác. Chỉ đề xuất URL tiếp khi có ID/basis cụ thể và được duyệt.
3. Không giải thích được omission hoặc metadata thiếu/lỗi quyền: dừng; cần Provider làm rõ hoặc target khác được chọn/duyệt. Metadata pass không bảo đảm shares sẽ có.

SP046 vẫn cần rawT1T2 thật, independent compatible observedAt/basis/bounds, supported denominator/definition được chấp thuận và consumer ACK Thiện. Không alias views/reach, sửa clocks hoặc lấy UI share>0 thay số đo. PR127 giữ Draft; không gửi comment/escalation/request review, merge hoặc đóng Issue trong lượt này.
