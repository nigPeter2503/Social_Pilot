> Hiện hành12/12 sau PUBLIC_VS: **9/9phase PASS, tổng17/23GET,6slots khác target khóa**; real rawT1/T2 reactions0/comments0/shares1, offline restart exact và production JVM replay PASS. NumericE/rate vẫn null vì alignment/definition-denominator chưa đủ. [Kết quả,3tiêu chí Issue48 và đầu vào còn thiếu](sp-046-public-share-live-2026-12-12.md). Các trạng thái “chưa có approval/chưa GET/shares missing” phía dưới là lịch sử, không phải kết quả hiện tại.

# SP-046: mẫu share Feed và kế hoạch verify/tiếp tục

## Mẫu đối chứng người dùng chuẩn bị

Nếu muốn tự tạo mẫu, chia sẻ **bài gốc** [1427548503779474_122117042619532657](https://www.facebook.com/1427548503779474/posts/122117042619532657) lên Feed với audience Công khai. Dùng thao tác chia sẻ bài gốc; gửi Messenger, Story, mở ảnh rồi share riêng hoặc upload lại ảnh không xác nhận cùng counter của bài Feed. [Meta Share Dialog](https://developers.facebook.com/documentation/sharing/reference/share-dialog) mô tả việc publish story lên timeline; không bảo đảm mọi loại send/share dùng chung counter.

Sau đó mở lại **bài gốc trên Feed**, đọc số lượt chia sẻ đang hiển thị. Gửi cho Nghị: đã share Feed công khai, **số nguyên >0 thực thấy** và **giờ kiểm tra theo Việt Nam**. Chỉ hành động share hoặc nhãn “>0” suy đoán chưa đủ. Nếu vẫn không thấy counter hoặc thấy0, **chưa gọi GET**; không yêu cầu user gửi token, tin nhắn riêng hoặc ảnh có thông tin cá nhân. Codex chưa tạo/share/publish bài bằng tool.

UI observation được ghi là USER, không phải provider sample; cần kiểm trong15phút trước arm, sau mốc D1 `2026-12-12T07:26:21.836Z`. Đây là guard độ mới của ca thử, không phải SLA cập nhật counter của Meta. Không giả định UI count bằng count API tại timestamp khác.

## Ngân sách đề xuất: thêm1GET, mở khóa8slots đã duyệt có điều kiện

Hiện tại: **approved22/used8,14slots khóa**. [Contract](contracts/sp046-public-share-resume-proposal.json) có **new approved0/used0**, chưa mở phase nào. Đề nghị thêm đúng1GET PUBLIC_VS và cho phép tiếp8phase đã có ngân sách nếu verify mới đạt. Không cấp lại8GET hoặc chuyển6slots của target cũ; failed NEW_VS và D1 giữ nguyên used/failed, không reset/retry.

Ba URL duy nhất:

```text
S = https://graph.facebook.com/v27.0/1427548503779474_122117042619532657?fields=id%2Cshares
R = https://graph.facebook.com/v27.0/1427548503779474_122117042619532657/reactions?summary=true&limit=1
C = https://graph.facebook.com/v27.0/1427548503779474_122117042619532657/comments?summary=true&filter=toplevel&limit=1
```

| Thứ tự / phase | URL | Tối đa GET | Nguồn ngân sách / tác động |
|---|---|---|---|
| 1 PUBLIC_VS | S | 1 mới | API phải trả exact ID và numeric count dương; verify đúng root/grant, chỉ thêm scoped FB_SHARES journal; không sample/attempt/T1. |
| 2 NEW_VR | R | 1 cũ | Verify reactions, không measurement. |
| 3 NEW_VC | C | 1 cũ | Verify top-level comments, không measurement. |
| 4 NEW_T1R | R | 1 cũ | Raw reactions T1. |
| 5 NEW_T1C | C | 1 cũ | Raw comments T1. |
| 6 NEW_T1S | S | 1 cũ | Raw shares T1. |
| 7 NEW_T2R | R | 1 cũ | Raw reactions T2, thực tế≥60giây sau matching T1R. |
| 8 NEW_T2C | C | 1 cũ | Raw comments T2, thực tế≥60giây sau matching T1C. |
| 9 NEW_T2S | S | 1 cũ | Raw shares T2, thực tế≥60giây sau matching T1S. |

Tối đa **9 request sắp tới**, nhưng chỉ thêm **1** vào ceiling: nếu duyệt thì approved23; chạy đủ9 thành used17/23,6slots khác target vẫn khóa. Tối đa3GET mỗi URL; không redirect/retry/paging/owner import/Photo/follower/Insights/debug_token. Nếu user chỉ duyệt PUBLIC_VS, không cho mở8phase, thì chạy tối đa1 và dừng; host/app cùng kiểm cờ release.

PUBLIC_VS là verify mới có điều kiện dữ liệu khác, không retry NEW_VS hoặc D1. Chỉ “đã chia sẻ công khai” mà chưa thấy counter dương thì vẫn0GET. API count0/thiếu/null/error/mismatch cũng không đạt positive control; guard chặn response trước verifier journal commit, không biến thành AVAILABLE. Raw response được giữ nguyên khi đạt; không dựng response hoặc dùng UI value thay số Meta trả.

## Gate thực thi và bằng chứng

- Pin source/APK/signer của harness mới, giữ production app APK và clone liên tục **SP045_Live/manualqa/DBv7**. Exact Page1427548503779474, Channel177aaa57-8803-4f30-ae25-68f82da5a07b, revision1, Graphv27.0, rootabbd6400 và current grant digest/scopes/expiry;14root mọi cột/Room/pending0 phải khớp baseline sau D1 trước GET đầu tiên. Owner proof D1 dùng lại khi scope/grant/root không đổi; metric GET không tự chứng minh media.
- Listener trước boot; proxy Android10.0.2.2:18888; probe đóng fail-closed/mở host CONNECT sp045-probe.invalid403 sát live. Mỗi phase arm exact client URL/nonce/max1 và host CONNECT/SNI/max1, không tuyên bố host thấy path/query TLS. Ghi admitted/network/sent và host audit đã lọc; không suy0IO toàn app từ metric counters.
- Verify phải có callback verified=true, journal current-root/current-grant/definition readback đúng và zero new sample/attempt. Phase tiếp chỉ mở khi phase trước đạt và user đã cho phép nối8slots; mọi lỗi/missing/null/mismatch/quyền/proxy/counter bất thường thì dừng toàn bộ phần còn lại, không chuyển slot sang URL khác.
- Sáu raw GET dự kiến tạo **2 collection IDs /2 post snapshot IDs**, mỗi T1/T2 merge3metric samples, và6attempt IDs; giữ riêng actual timestamps/source/definition/status. Không đặt chung timestamp. Host T2 gate đọc receivedAt từ report T1 đúng phase/PID/nonce/counters đã đối chiếu, không tự điền bằng clock host hoặc file mtime.
- Sau cùng hoặc khi fail: đóng gate, offline/force-stop→process mới, Room readback exact IDs/timestamps/source/definition/status, giữ dữ liệu cũ. Chỉ scoped journal được duyệt và các sample/attempt thực chạy là delta hợp lệ; không tuyên bố14root toàn cột không đổi nếu capabilitiesJson đã thêm journal hợp lệ. Restore test APK baseline, tắt clone; không viết AVD/app gốc.

[Plan/harness](../android/app/src/metricTest/java/com/socialpilot/app/core/Sp046PublicSharePlan.java) · [Host protocol](../scripts/sp046-public-share-protocol.cjs) · [Build/test/source evidence](evidence/sp-046/public-share-preparation-2026-12-12/results.json). Mặc định opt-in tắt; source mới chỉ compile/unit/lint, test APK chưa cài và chưa thực thi runtime preflight/probes/GET.

## Phần SP046 tiếp tục được và giới hạn

Nếu đạt đầy đủ, Nghị đối soát rawT1T2/journals/Room và replay DTO/query/filter bằng dữ liệu thật. **Collection chung không chứng minh measurement alignment**; default alignment vẫn null khi thiếu independent compatible observedAt/basis/bounds. ChínGET này không cấp impression và không bảo đảm numeric E/ER hoàn thành. Supported denominator/definition được chấp thuận, consumer ACK Thiện và2human approvals đúng head vẫn cần. Giữ IMAGE/UNVERIFIED_CALLER_INPUT trong persisted input khi chưa có media proof được chấp nhận; không alias views/reach hoặc sửa clocks.

Người dùng chỉ đang yêu cầu chuẩn bị. Chưa có approval mới, chưa mở8slots và chưa gọi Graph; các receipt/budget/capture cũ giữ nguyên lịch sử.
