# SP-046: kết quả SHARES_OBJECT_D1

User duyệt riêng tối đa1GET D1. Đã dùng **1/1**, không retry/redirect; tổng SP046 **8/22 GET**,14slots cũ vẫn khóa. Đã dừng sau response thiếu shares, không gọi photo/parent/debug_token/follower hoặc phase collection.

## Đính chính đầu vào sau lượt live

User xác nhận chỉ gửi Messenger, chưa nhìn thấy số lượt share; khi kiểm canonical link sau D1 cũng không thấy counter. Tiền đề UI shares>0 trước đây không còn được hỗ trợ. [Điều tra nguyên nhân sai lệch kỳ vọng và giới hạn kết luận](sp-046-shares-input-investigation-2026-12-12.md). Không suy provider count0 hoặc lỗi quyền từ clarification này.

## Kết quả thật trên clone

| Mục | Provider/readback thực tế |
|---|---|
| URL | `https://graph.facebook.com/v27.0/1427548503779474_122117042619532657?fields=id%2Cfrom%7Bid%7D%2Cparent_id%2Cattachments.limit(1)%7Btype%2Ctarget%7Bid%7D%7D%2Cshares` |
| Nhận response | `1797060381836 ms` = `2026-12-12T07:26:21.836Z` = **14:26:21.836 Asia/Saigon**; đây là clock Android, host audit giữ clock riêng. |
| HTTP / identity | HTTP200, post `1427548503779474_122117042619532657`, owner `1427548503779474`, không có provider error được decoder phát hiện. |
| Metadata | `parent_id` ABSENT; attachments OBJECT, một row được trả theo limit1, `type=photo`, target `122117042601532657`. Không suy chỉ có một attachment tổng cộng hoặc không có parent từ field vắng. |
| Shares | **ABSENT → PROVIDER_OMITTED**, D1 `passed=false`. Không có count0/positive hoặc quyền AVAILABLE mới. |
| Counters / audit | admitted/network/sent **1/1/1**; host1TLS reservation/1upstream,0TLS-denied/upstream-failed. Client khóa method/URL; host kiểm CONNECT/SNI, không nhìn path/query TLS. Không suy0IO toàn app. |
| Tác động | Root/grant/journal/sample/attempt/collection mới đều0. Collection IDs/snapshot IDs/attempt IDs mới `[]`; chưa bắt đầu collection, không tạo cả null sample. Metadata chỉ trong receipt; không sửa stored mediaVerification hoặc production DTO. |

[Response đã lọc](evidence/sp-046/shares-object-d1-2026-12-12/SHARES_OBJECT_D1.json) · [Phase ledger](evidence/sp-046/shares-object-d1-2026-12-12/phase-ledger.json) · [Cumulative host ledger8](evidence/sp-046/shares-object-d1-2026-12-12/cumulative-host-ledger.json) · [Approval](evidence/sp-046/shares-object-d1-2026-12-12/approval.json) · [Audit](evidence/sp-046/shares-object-d1-2026-12-12/host-audit.jsonl).

## Preflight, proxy và bảo toàn

Diagnostic source **f6573d7fdce2d02e8fb22dab59bf626fe81d79da**; source/APK/hash/signer đúng manifest. Clone liên tục **SP045_Live trên D:/manualqa**, app production source0e672b9, DBv7. Channel177aaa57/Page1427548503779474/revision1/Graphv27.0, scopes/expiry/current grant digest và14root mọi cột khớp saved baseline sau NEW_VS; pending publish0 và Room history exact. Không cài appv8 vào clone.

Listener deny-default trước boot; proxy Android10.0.2.2:18888 và route đúng. Có cả lượt probe ban đầu và lượt lặp sát D1: gate đóng ConnectException1/0/0; gate mở thấy CONNECT sp045-probe.invalid/403,1/0/0. Probe không mở Graph upstream. Host loopback6/6 PASS; đó là loopback, không phải6 Meta GET. Ngay trước arm đã đọc lại grant/Room/receipt và so installed APK hash, ready nonce/source/URL/target exact.

Sau response đóng gate, offline/force-stop→hai instrumentation process khác PID:14bảng root mọi cột,2journal cũ,6snapshot/6attempt với IDs/timestamps/source/definition/status exact; receipt D1 `used=true/passed=false/receivedAt=1797060381836` persisted. Đây là process restart, **không phải emulator reboot**. Baseline test APK restored hash exact; production app không đổi, clone offline/tắt/gate đóng. AVD gốc không boot; image length/mtime không đổi, không tuyên bố full-image hash.

[Source/artifact](evidence/sp-046/shares-object-d1-2026-12-12/source-manifest.json) · [Saved baseline](evidence/sp-046/shares-object-d1-2026-12-12/baseline-comparison.json) · [Probe](evidence/sp-046/shares-object-d1-2026-12-12/proxy-result.json) · [Preservation](evidence/sp-046/shares-object-d1-2026-12-12/preservation.json) · [Restart readback](evidence/sp-046/shares-object-d1-2026-12-12/offline-restart-readback.json) · [Cleanup](evidence/sp-046/shares-object-d1-2026-12-12/cleanup.json).

Lượt live dùng nguyên harnessf657; sau live chỉ thêm offline JS input audit/6ca, tổng35Node PASS. Android/backend/schema không đổi. JVM834/62, harnessv7 812/60, Node29/29, lint0error/74warning đã đạt khi chuẩn bị sourcef6573d7, **không chạy lại Gradle trong lượt live**. Mới chạy source này trên clone cho preflight/probes/D1/readbacks và host loopback6ca. API23/36 88+6/API và fixture75/follower calculator replay là history đúng source; không relabel là chạy mới.

## Điều đã làm rõ và phần shares còn thiếu

Provider xác nhận đúng owner/post và trả photo attachment khác ID với feed post. Điều này củng cố local photo-publish lineage, chưa chứng minh UI share counter thuộc object nào hoặc vì sao Post field bị bỏ. Không tự suy lỗi quyền, count0, unsupported cố định, token USER hoặc parser lỗi. Không tự thay stored identity/mediaVerification, không gọi `shares` trên Photo node chỉ vì đã biết photo ID.

Nghị đã cập nhật packet với clarification: không có positive numeric UI counter để cáo buộc mất dữ liệu. Không đề xuất GET photo/story hoặc retry shares khi đầu vào chưa đổi. Phép kiểm tiếp cần một numeric counter thật trên đúng post/context; chỉ lúc đó mới lập riêng URL/budget và tested runner. [Provider packet, chưa gửi](sp-046-provider-inputs-2026-12-11.md) và [báo cáo điều tra](sp-046-shares-input-investigation-2026-12-12.md). Không chốt count0, unsupported hoặc lỗi quyền.

## Đối chiếu ba tiêu chí Issue48

| Tiêu chí | Đã có | Còn thiếu để hoàn tất |
|---|---|---|
| Fixture tính tay + dữ liệu thật; múi giờ chuẩn | Fixture75 MO_PHONG và timezone/calculator replay có evidence lịch sử; D1 có response thật nhưng chỉ là diagnostic metadata, không measurement. | Raw post metric T1/T2 hợp lệ và đối soát numeric E/ER với independent compatible observedAt/basis/bounds; chưa có share count và supported equivalent impression/definition được chấp thuận. |
| Mẫu số0/thiếu quyền không thành0%; không so khác definition | Guards/unit/fixture đã có; D1 thiếu shares không tạo AVAILABLE/measurement/0%. | Chưa có ca provider permission-denial thật trên sourcef657 trong lượt này; HTTP200 omission không phải ca lỗi quyền. Numeric real E/ER vẫn thiếu inputs/alignment/denominator. |
| Typed DTO cho Thiện, query F3.N4; UI không tính lại | DTO/query0.1.0 và production binding458ac44 đã implement/QA, handoff có sẵn. | Thiện ACK binding/filter/formula/null/freshness/cancel/lifecycle và consumer integration; không tự coi handoff là ACK. |

Follower tách riêng: SP045 đã có Facebook/Instagram T1/T2 thật1→1; offline replay lịch sử2account cho delta0/growth0% theo tuần Asia/Ho_Chi_Minh. Không follower GET, sample hoặc calculator rerun mới; chưa có real case tăng/giảm khác0 hoặc bằng chứng tự thu nhiều tuần trong D1. Không dùng follower evidence thay post engagement/rate còn thiếu.

Nghị/SP046 còn provider count/rawT1T2/alignment/denominator và reconciliation; Thiện/SP020-046 còn consumer ACK. Reviewer Đạt/Thiện cần human re-review haiP2 cũ và2approvals đúng publication head theo CONTRIBUTING. PR127 vẫn Draft/chưaDone; không comment/request review/escalation/merge/đóngIssue/SP047/048.
