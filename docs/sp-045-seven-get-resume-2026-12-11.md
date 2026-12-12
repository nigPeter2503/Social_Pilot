# SP-045 — proxy đã sửa, hoàn tất đúng7 GET · 11/12/2026

**Đã dùng7/7 GET được duyệt, còn0; đúng3URL/7phase, không retry/redirect.** Đây là phần tiếp tục cùng ngân sách đã dừng trướcM1, không cộng thêm7. [Results/phase ledger](evidence/sp-045/seven-get-resume-2026-12-11/results.json) · [Host audit](evidence/sp-045/seven-get-resume-2026-12-11/host-audit.jsonl) · [Source/APK](evidence/sp-045/seven-get-resume-2026-12-11/source-apk-integrity.json).

## Proxy: nguyên nhân và sửa

Emulator -http-proxy bọc kết nối tới proxy Android10.0.2.2:18888 thành **CONNECT127.0.0.1:18888**. Gate cũ chỉ hiểu CONNECT đích443, trả403 ở lớp ngoài; client chưa gửi được CONNECT .invalid bên trong nên ConnectException. Audit chẩn đoán đã tái hiện đúng authority này.

Gate mới tháo đúng **một lớp CONNECT local**, không tạo upstream cho lớp đó, rồi kiểm CONNECT HTTPS/SNI/phase/nonce/URL receipt và giới hạn1 như cũ. Lớp local dư/đích sai/Graph chưa arm vẫn fail closed. Giữ proxy emulator và Android; không bỏ lớp chặn. [6/6 regression socket local](evidence/sp-045/seven-get-resume-2026-12-11/proxy-regression.txt) gồm trực tiếp, nested, fragmented, Graph chưa arm, wrapper dư và sai port; không Meta/upstream. Fresh Android probe ngay trướcM1: closed ConnectException1/0/0; open IOException1/0/0, host thấy đúng CONNECTsp045-probe.invalid rồi403. Host validator cũng được sửa theo contract: adapterStatus SUCCESS, capability AVAILABLE; sample lấy status từ attempt, không đọc field status không tồn tại trên sample. Không thử validator bằng GET thêm.

Host chỉ kiểm SNI/tunnel và ghi URL được arm; client kiểm exact HTTPS GET URL. Counters admitted/network/sent là của client được đo; không tuyên bố toàn app/AVD0IO.

## Source và preflight

Android harness **140a2ad134243b7db0d3c9641ff71fbaf7debec2**, production **0e672b9952cf0c173d0cb944611202c1e3d1fa9d**. Lượt này chỉ sửa host gate/orchestration, không sửa/cài lại APK Android, production Java/schema/resource không đổi. Hash APK thực cài và signer đối chiếu lại với manifest đã seal. Không gọi capture3117e35 hay66UI executions cũ là test mới. JVM778/54suites và lint0/74 đã PASS trên140a2ad ở lượt chuẩn bị; không chạy lại Android build khi source không đổi.

Preflight trước live khớp receipt: đúngSP045_Live/manualqa trênD, DBv7/14root counts, FB/IG account/revision1/v27.0/scopes/expiry/credential/current grant digest, pendingpublish0 và exact reach Room readback. SauF1/I1, Room vẫn0 follower snapshots/attempts mới: verify không làT1. Sau reboot offline, grants/root counts/PublishedPost/pending0 vẫn khớp; chỉ follower capability AVAILABLE và4 collection follower mới là thay đổi dự kiến. Không import/backfill vào app gốc/main; dữ liệu chỉ trên clone, main vẫnv6.

## Kết quả từng phase

| Phase | Exact URL | Duyệt/dùng | Kết quả |
| --- | --- | --- | --- |
| M1 | `https://graph.facebook.com/v27.0/18111630677338097?fields=id%2Cowner%7Bid%7D%2Cmedia_type%2Cmedia_product_type` | 1/1 | 200; đúng media/owner; IMAGE/FEED |
| F1 | `https://graph.facebook.com/v27.0/1427548503779474?fields=id%2Cfollowers_count` | 1/1 | verify SUCCESS; không T1 |
| I1 | `https://graph.facebook.com/v27.0/17841459976957663?fields=id%2Cfollowers_count` | 1/1 | verify SUCCESS; không T1 |
| F2 | `https://graph.facebook.com/v27.0/1427548503779474?fields=id%2Cfollowers_count` | 1/1 | collection SUCCESS; follower1 |
| I2 | `https://graph.facebook.com/v27.0/17841459976957663?fields=id%2Cfollowers_count` | 1/1 | collection SUCCESS; follower1 |
| F3 | `https://graph.facebook.com/v27.0/1427548503779474?fields=id%2Cfollowers_count` | 1/1 | collection SUCCESS; follower1 |
| I3 | `https://graph.facebook.com/v27.0/17841459976957663?fields=id%2Cfollowers_count` | 1/1 | collection SUCCESS; follower1 |

Cả7phase admitted/network/sent=1/1/1; host7reserved/7connected, khôngTLS_DENIED/upstream failure. M1 xác minh độc lập exact media18111630677338097, owner17841459976957663, media_type IMAGE/media_product_type FEED. Không cấp thêm POST/comment grant. Proof chỉ trong báo cáo: production enum vẫn UNVERIFIED_CALLER_INPUT, không tự tạo VERIFIED hoặc đổi journal cũ.

## Hai thời điểm follower thật trên cùng clone

| Kênh/account | T1 (giờ VN) | T2 (giờ VN) | Khoảng cách | Giá trị |
| --- | --- | --- | ---: | --- |
| FACEBOOK/1427548503779474 | 2026-12-11 02:30:06 | 2026-12-11 02:31:43 | 96817ms | 1→1 |
| INSTAGRAM/17841459976957663 | 2026-12-11 02:30:10 | 2026-12-11 02:31:46 | 96574ms | 1→1 |

[Exact collection/snapshot/attempt IDs và timestamps](evidence/sp-045/seven-get-resume-2026-12-11/follower-reconciliation.json). Mỗi Channel có2collection UUID khác nhau; source API_THAT, definition FOLLOWER_COUNT/GAUGE/LATEST/v27.0, observedAtBasis COLLECTION, attempts SUCCESS. Đối chiếu số học theo từng account cho delta0; không chạy lại AnalyticsCalculator hay gộp hai nền tảng. Không có null/gap mới vì response đủ data; không biến thiếu dữ liệu thành0.

Sau đóng gate/radio và reboot offline: readback exact IDs/timestamps/source/definition/samples/attempts cả4 follower trên PID mới, cộng hai collection reach cũ/local root giữ nguyên. Room count Facebook2snapshots/2attempts, Instagram4/4 (2reach cũ+2follower mới). Các file restart-* là readback0GET. Clone/listener đã dừng, original userdata size/mtime không đổi; không xuất rawDB/token/Authorization/Keystore/cursor.

## Đối chiếu riêng ba tiêu chí Issue47

1. **Hai thời điểm thật + nguồn/định nghĩa:** có reachT1/T2 lịch sử source3117e35 và followerT1/T2 mới trên clone liên tục/source140a2ad; có metadata media/owner/type độc lập. Đây là bằng chứng clone, chưa là nghiệm thu trên mainv7 hoặc lịch sử nhiều ngày. Follower6GET/source076a16f ở clone đã bỏ vẫn là lịch sử riêng, không đếm lại thành lượt mới.
2. **Thiếu quyền/data/missed schedule giữ null/gap; follower theo account; reach riêng impression:** fresh follower đã đối chiếu đúng từngaccount; reach giữ definition riêng, không gọi impression. Fixture/contract coverage giữ theo packet trước. Lượt này không gặp lỗi quyền/data nên không có live failure/null/gap mới; không gây lỗi bằng token/account/endpoint khác. Missed schedule nhiều ngày chưa chạy.
3. **Dedup/backoff/delete hook/migration/đối chiếu nền tảng:** tests offline trước đã có coverage; lần này kiểm lạiv7reopen/root preservation và exact restart readback. Không gọi lại6→7 là migration mới, không thử delete/revoke/backoff lỗi quyền trên dữ liệu thật. App tích hợp/mainv7 còn chờ quy trình merge/nghiệm thu.

## Còn thiếu gì để review và hoàn tất

**Đã sẵn sàng human review phần implementation/UI/offline và bằng chứng live trong phạm vi được duyệt; không còn blocker proxy hoặc ngân sách của7phase này.** Cần consumer confirmation Channel/OAuth và2human approvals trên publication head cuối, cùng CI xanh đúng head. Sau review cần normal merge/mainv7 integrated acceptance và cập nhật tracker theo ủy quyền riêng. Chưa Done.

Reviewer cần chốt liệu fixture-only coverage lỗi quyền/data/missed schedule cùng metadata proof chỉ ở báo cáo đã đủ cho phạm vi bàn giao. Nếu yêu cầu test provider lỗi thật/lịch sử nhiều ngày hoặc đưa proof metadata vào production contract, cần scope/thiết kế tương ứng; GET mới phải có exactURL/budget riêng, không dùng lại7 đã hết. Không tự thay shared enum/interface ngoài phạm vi đã duyệt.

Không comment/request review, merge, đóng Issue/Done hoặc sửaPR127/SP046production7→8/SP047/048.
