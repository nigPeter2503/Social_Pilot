> Đính chính đầu vào sau D1: user xác nhận chỉ gửi Messenger, chưa từng nhìn thấy số share; khi kiểm canonical post link thì “không thấy hiện”. **Không có UI count dương đã quan sát để kết luận API mất dữ liệu.** [Điều tra và giới hạn kết luận](sp-046-shares-input-investigation-2026-12-12.md). API count vẫn UNKNOWN;8/22GET,14slots khóa, không GET mới.

> Hiện hành sau D1 ngày12/12: **đã dùng1/1GET, tổng8/22;14slots vẫn khóa**. HTTP200 exact post/owner, attachment photo122117042601532657, shares ABSENT→PROVIDER_OMITTED; đã dừng, offline/restart bảo toàn và restore/tắt clone. [Report/budget/readback hiện hành](sp-046-shares-object-d1-2026-12-12.md). Các đề xuất/trạng thái phía dưới là capture trước D1, không phải quyền retry hoặc mở phase sau.

> Hiện hành: đã chuẩn bị [SHARES_OBJECT_D1 trực tiếp trên clone](sp-046-shares-route-2026-12-12.md), không cần app secret/backend hoặc chờ Minh cho bước này. Một URL mới, tối đa1GET **chưa duyệt/chưa dùng**;7/21 và14slots khóa giữ nguyên. Harness mới chỉ build/unit, chưa cài/chạy live; metadata OAuth vẫn là proposal riêng tùy chọn.

# SP-046: tiếp nhận đối chiếu Channel/OAuth của Minh

Ngày đối chiếu: 12/12/2026, Asia/Saigon. [Phản hồi mới nhất của Minh](https://github.com/nigPeter2503/Social_Pilot/issues/48#issuecomment-7638957161) lúc 06:39:45, bổ sung [phản hồi trước](https://github.com/nigPeter2503/Social_Pilot/issues/48#issuecomment-7638804641) lúc 06:33:17. Đây là đầu vào cho SP-046, chưa phải approval chạy Graph hoặc bằng chứng đã sửa omission.

## Kết quả đối chiếu offline

| Nội dung | Kết luận và giới hạn |
|---|---|
| Grant hiện hành | Minh nối cùng revision1 từ hai capture 10/12 qua NEW_VS 11/12. Đã đọc lại [SP045 preflight](evidence/sp-045/seven-get-resume-2026-12-11/preflight-grants.json) tại `2026-12-10T19:28:36.464Z` và [inventory cuối NEW_VS](evidence/sp-046/confirmed-target-2026-12-11/final-grants.json) tại `2026-12-11T16:40:18.677Z`: exact Channel/Page/revision/Graph/grant digest, scopes và hạn local khớp. Mốc 19:13:16.521Z là đối chiếu bổ sung do Minh báo. Không suy thời điểm cấp OAuth từ các thời điểm đọc này. |
| Token principal/app/validity | PAGE/bearer và credentialStatus SUCCESS local không chứng minh provider `type`, `profile_id`, `app_id` hoặc `is_valid`. Các trường này chưa có capture nối với chính credential revision1. |
| Hồ sơ tháng 11 | [SP010](evidence/sp-010-permission-token-lifecycle-2026-11-12.md) có Page/app1650819950076669/validity và data-access expiry `2027-02-10T05:24:56Z`; current grant có hạn `2027-03-02T15:07:52Z`. Cùng Page/app lịch sử chưa đủ nối hai grant. Không lấy nhãn token “Không bao giờ” tháng 11 áp cho revision1. |
| Mode/role/targets/tasks/access | [SP018](facebook-comments-metrics-verification.md) có Development/Developer, granular Page targets và tasks trong capture tháng 11. Chưa có capture tương ứng lần cấp revision1, access level/entitlement hoặc SHA backend đã triển khai lúc cấp. SHA APK/harness chỉ định danh nguồn đo Android. Minh là đầu mối OAuth/SP010; SP018 thuộc Nghị. |
| Loại bài/object local | Read-only trên bản sao DB đã có sau NEW_VS: job SUCCESS khớp root/post/revision và image version. Source APK `0e672b9` đi qua Page `/photos` và lưu `post_id`. Đây là lineage local của Page photo post, chưa có independent provider media classification; giữ `UNVERIFIED_CALLER_INPUT`. Không đổi ID theo prefix permalink khác. |
| Backend | Source kiểm Page ID/content task, `is_valid` và app ID lúc exchange; không lưu đủ granular targets/tasks/principal/deployment để phục dựng runtime revision1. Đây là khoảng trống bằng chứng, chưa xác lập lỗi OAuth hay parser. |

Không đọc credential/Keystore, boot clone hoặc gọi Graph trong lượt này. Không sửa Android/backend/schema, không đổi grant hoặc dữ liệu. Kiểm tra DB trước đó là bản sao private có sẵn, hash trước/sau không đổi; chỉ đưa [bản tóm tắt đã lọc](evidence/sp-046/oauth-follow-up-2026-12-12/results.json) vào repo. Không gọi đây là fresh provider validation ngày 12/12.

## Một GET metadata được đề xuất riêng, chưa được duyệt

| Phase | Endpoint và tham số | Ngân sách | Kết quả cần đọc |
|---|---|---|---|
| `OAUTH_METADATA_READONLY` | `GET https://graph.facebook.com/v27.0/debug_token?input_token=<EXACT_REV1_CREDENTIAL_URLENCODED_IN_MEMORY>` | Tối đa 1 GET, approved0/used0, không retry/redirect | Provider metadata có trả tại thời điểm kiểm; phân biệt present/missing/null/mismatch. |

URL trên là **template**, không phải URL có thể thực thi đã lưu. Chỉ `input_token` được gắn trong bộ nhớ với credential revision1/digest hiện hành. Xác thực app chỉ tại backend/host bảo mật do Minh quản lý; app secret không đưa vào Android, câu lệnh, file hoặc repo. App ID cấu hình thực tế phải được Minh xác nhận qua nguồn cấu hình/deploy an toàn; không mặc định lấy app ID tháng 11. Cách vận chuyển input từ clone sang runtime bảo mật **chưa được xác minh**, chưa có runner được arm. Không yêu cầu người dùng gửi token qua chat.

Đây là runtime khác đường metric GET trên clone, nên đề xuất phải được duyệt rõ cả runtime và ngân sách trước khi thực thi. [Contract đề xuất](contracts/sp046-oauth-metadata-proposal.json) ghi bindings/preflight/output/stop rules. Giữ clone SP045_Live/manualqa làm nguồn credential duy nhất; không lấy app/AVD gốc, không reconnect hoặc dùng credential khác để vượt preflight.

Trước GET: xác minh lại source/APK/signer, DBv7/14root/pending0/Room, exact account/revision/Graph/scopes/expiry/digest; listener trước boot, proxy và probe đóng fail-closed/mở CONNECT403. Runtime thực gửi cũng phải qua gate được kiểm chứng riêng; client khóa exact endpoint/query, một request; host chỉ khóa CONNECT/SNI, không nhìn được path TLS. Chưa có bằng chứng route/counters của backend runner. Không đạt hoặc chưa có secure credential binding thì **0 GET và dừng**.

Chỉ lưu whitelist metadata và booleans app/Page/target-match, timestamps và request counters/audit đã lọc. Không lưu user ID, full target lists, response/error thô, token, URL đã gắn secret hoặc headers. `expires_at=0`, missing và null là ba trạng thái khác nhau; không tự kết luận token vĩnh viễn. Provider có thể không trả Page binding/targets; thiếu vẫn là UNKNOWN. Invalid/mismatch/permission failure thì dừng; không tự thử endpoint khác.

Dù metadata hợp lệ, ca này không tạo capability grant, journal, sample/attempt, T1/T2 hoặc AVAILABLE; không khôi phục mode/role/tasks/deployment tại thời điểm cấp, không chứng minh `shares.count` khả dụng và không mở lại các phase đã khóa.

## Việc tiếp theo và người cung cấp

| Ai / phần việc | Đầu vào còn cần |
|---|---|
| Minh — SP010/OAuth | Configured app ID và nguồn deploy; có/không secure access đúng credential revision1; route/gate một request cho runtime bảo mật. Dashboard/deploy capture đã có kèm ngày: mode/role/access/entitlement/tasks; mục không có ghi UNKNOWN. Không reconnect/đổi quyền để tạo bằng chứng thay thế. |
| Người dùng — ngân sách SP046 | Nếu chọn quan sát metadata: duyệt riêng tối đa1GET `OAUTH_METADATA_READONLY` theo contract, gồm runtime bảo mật. Chưa có phê duyệt mới trong lượt này. |
| Nghị — SP046, phối hợp Minh | Packet hỏi Meta đã cập nhật với omission, local photo lineage và metadata gap; [draft chưa gửi](sp-046-provider-inputs-2026-12-11.md). Nếu metadata không giải thích được omission, cần Meta xác nhận field/object/entitlement/semantics; không lặp shares GET khi đầu vào chưa đổi. |
| Nghị — SP020/046 | Raw inputs T1/T2 thật, independent compatible observedAt/basis/bounds, supported equivalent impression hoặc definition mới được chấp thuận; 1GET debug không thay các đầu vào này. |
| Thiện — consumer SP020/046 | ACK binding production458ac44/DTO0.1.0, filter/formula/null/freshness/cancel/lifecycle; không dùng UI count thay measurement hoặc tự tính lại. |

Ngân sách hiện hành **7/21 GET đã dùng, 6 slots cũ và 8 phase mới khóa**, không thay đổi. SP046 chưa hoàn tất numeric real E/ER; PR127 giữ Draft. Kiểm tra lượt này chỉ JSON/link/secret/diff; các JVM/device/live results cũ giữ nguyên source và ngày, không tính là chạy lại. Không gửi comment/request review/escalation, merge hoặc đóng Issue.
