> Hiện hành12/12: đã hoàn tất [QA dữ liệu thật → Roomv8/default binding/repository/DTO và consumer boundary](sp-046-completion-2026-12-12.md) trênAPI23/36:6phase replay +30regression PASS, JVM840/lint0error71warning,0GET mới. UUID/query/input refs bền sau restart; shares1→1, E/ER giữnull đúngguard. Minh không còn là đầu vào bắt buộc cho raw/RoomQA; actualSP047 screen/personalACK và human approvals chưa có. Các capture/trạng thái bên dưới giữ lịch sử.

# SP-046: public-share verify, raw T1/T2 và offline readback · 12/12/2026

**9/9 phase PASS; đã dùng tổng17/23 GET,6slots khác target vẫn khóa.** Shares hiện được API trả numeric1 và lưu Room thật ở cảT1/T2. Chưa hoàn tất numeric engagement/rate hoặc toàn bộ SP046.

## Phê duyệt, nguồn và đối tượng

User duyệt thêm1GET PUBLIC_VS và cho tiếp8slots confirmed target nếu đạt, sau đó báo “rồi hiện chia sẻ là1 rồi bắt đầu làm SP-046 đi”. [Receipt](evidence/sp-046/public-share-live-2026-12-12/approval.json) giữ nguyên3URL/9phase, old NEW_VS/D1 used/failed và6slots target khác; không reset hoặc retry. Counter1 được ghi USER theo ngữ cảnh ca Feed gốc; giờ08:42:46Z/15:42:46VN là lúc bắt đầu lượt xử lý, **không giả là giờ UI do user cung cấp**. App mode hiện tại, account role và public reachability ngoài app roles chưa capture; không dùng kết quả này để xác nhận Development là nguyên nhân omission trước đó.

Live harness source **76b6ce796949ed0997071eb476a7f533afd55d27**; production projection source458ac44/schema8 giữ nguyên. Clone liên tục SP045_Live/manualqa trênD: giữ app source0e672b9/APK/DBv7; không cài production8 hoặc migrate clone, không boot/ghi app-AVD gốc. [Source/APK/signer manifest](evidence/sp-046/public-share-live-2026-12-12/source-manifest.json) · [hash/signature preflight](evidence/sp-046/public-share-live-2026-12-12/hash-signature-preflight.json). Build manifest installed=false là capture trước cài; installed-baseline/restored và runtime receipts tách riêng.

Post1427548503779474_122117042619532657, Page1427548503779474, Channel177aaa57-8803-4f30-ae25-68f82da5a07b/revision1/Graphv27.0, local rootabbd6400-7e2c-414a-9158-568b230f9f76. Grant/scopes/expiry và14root mọi cột/6snapshot6attempt cũ khớp saved baseline trước GET; pending publish0. Không owner import/owner GET mới; dùng lại D1 owner proof khi root/grant không đổi. Media vẫn IMAGE/UNVERIFIED_CALLER_INPUT; metric GET không nâng thành verified.

## Request và kết quả thật

[Exact3URL/9phase/GET ledger](evidence/sp-046/public-share-live-2026-12-12/phase-ledger.json): S3GET, R3GET, C3GET; mỗi phase admitted/network/sent1/1/1. PUBLIC_VS trả HTTP200/exactID/shares.count1; chỉ tạo scoped journal, không sample/attempt/T1. NEW_VR và NEW_VC cũng verify thành công trước khi thu dữ liệu. Sáu raw reads đều COMPLETE, không null/gap/reason mới; values0 là numeric provider response, không thay omission bằng0.

| Metric | Value | collectedAt giờ Việt Nam ngày12/12 | observedAtBasis |
|---|---:|---|---|
| T1 COMMENT_COUNT | 0 | 15:47:26.315 | COLLECTION |
| T1 REACTION_COUNT | 0 | 15:47:17.682 | COLLECTION |
| T1 SHARE_COUNT | 1 | 15:47:35.492 | COLLECTION |
| T2 COMMENT_COUNT | 0 | 15:48:53.453 | COLLECTION |
| T2 REACTION_COUNT | 0 | 15:48:44.732 | COLLECTION |
| T2 SHARE_COUNT | 1 | 15:49:02.709 | COLLECTION |

T1 collection `9c0844a6-5ac9-43d9-89ba-8857de25c378`, snapshot `20224e48-f3c1-4f15-ac1b-8d4e95ac43dc`; T2 collection `d4343305-77be-4bd4-8875-3d56a6d67d25`, snapshot `1474c42c-0022-46ae-81a6-ef25ea2917b8`. Mỗi matching T2 cách T1 thực tế≥60giây; không sửa clock hoặc gán shared timestamp. [Full exact IDs/timestamps/definitions/source/attempt status](evidence/sp-046/public-share-live-2026-12-12/collection-readback.json).

Listener deny-default được mở trước boot. Proxy10.0.2.2:18888, hostloopback6/6 PASS; probe đóng ConnectException1/0/0, probe mở hostCONNECT sp045-probe.invalid403 với1/0/0, lặp sát PUBLIC_VS. [Proxy evidence](evidence/sp-046/public-share-live-2026-12-12/proxy-result.json) · [Host audit](evidence/sp-046/public-share-live-2026-12-12/host-audit.jsonl):9TLS reservations/9upstream/no errors. Host chỉ kiểmCONNECT/SNI/max1; exact path/query khóa ởclient, không nhìn encrypted path. No retry/redirect/paging/follower/Insights/debug_token/Photo/target follow; không suy0IO toàn app từ metric counters.

## Offline, bảo toàn và projection replay

Gate đóng; wifi/data tắt/airplane on; force-stop rồi2instrumentation process khácPID. Room readback exact IDs/timestamps/source/definition/status. Sáu snapshot/sáu attempt cũ và2journals cũ giữ nguyên; thêm đúng2snapshot/6samples/6attempts và3current-root query journals. Mười bốn root tables giữ dữ liệu mọi cột, **chỉ capabilitiesJson của Channel có3scoped journals được duyệt**; không tuyên bố mọi root columns bất biến sau verify. [Preservation](evidence/sp-046/public-share-live-2026-12-12/preservation.json) · [Journal readback](evidence/sp-046/public-share-live-2026-12-12/persisted-journal-readback.json).

Validator offline ban đầu viết nhầm FB_COMMENTS thay vì enum FB_COMMENTS_TOPLEVEL. Đã giữ first failure, sửa đúng whitelist label theo PostRequest.Query và kiểm lại trên chính before/after archives; không boot/install/GET hoặc sửa dữ liệu để chạy lại. [Correction receipt](evidence/sp-046/public-share-live-2026-12-12/preservation-validator-correction.json). Cleanup đã restore baseline testAPK đúng hash, clone offline/tắt/gateclosed; originalimage length/mtime unchanged, không claim fullimagehash. [Cleanup](evidence/sp-046/public-share-live-2026-12-12/cleanup.json).

[Replay source](evidence/sp-046/public-share-live-2026-12-12/PublicShareReplay.java) nạp6sample đã lọc vào production AnalyticsProjector/SnapshotReading/EngagementDefinitions, giữ actualIDs/observedAt/basis/source và alignment=null. [Replay output](evidence/sp-046/public-share-live-2026-12-12/projection-replay.json): raw shares1→1/delta0; numericE=null/INCOMPATIBLE_PERIOD; rate=null/INCOMPATIBLE_DEFINITION. Repeat output/provenance exact, wrongcohort và namespace bị chặn. Đây là **JVM projection-port replay**, không phải chạy production Room8 trên clone hoặc tạo durable projection commit; replay attemptID được đánh dấu DIAGNOSTIC_ONLY, không mạo danh source commit/provider attempt.

Source76 đã có JVM840/63/harnessv7 818/61/AndroidTest compile/lint0error74warning PASS trong preparation. Lượt live không sửa Android/backend/schema và không chạy lại Gradle;39/39Node và6/6proxy loopback chạy lại PASS. API23/36 88+6/API/fixture75 là history source458, không gán cho lượt này.

## Ba tiêu chí Issue48 và phần còn thiếu

| Tiêu chí | Bằng chứng | Còn thiếu |
|---|---|---|
| Fixture tính tay, dữ liệu thật, múi giờ | Fixture75/history source458; rawT1T2 0/0/1 thật + Room restart; projection replay Asia/Ho_Chi_Minh. | Numeric real E/ER chưa đạt; cần independent compatible observedAt/basis/bounds, không lấy collectionID làm alignment. |
| Mẫu số0/thiếu quyền không thành0%; không trộn definition | Guards/regression đã có; replay giữ rate null/INCOMPATIBLE_DEFINITION, không alias views/reach hoặc suy lỗi quyền từ omission. | Chưa có verified supported impression/equivalent denominator và definition/alignment được chấp thuận; lượt này không chạy live permission-denial case. |
| Typed DTO/query cho Thiện/F3.N4, UI không tính lại | DTO/query0.1.0/binding458ac44 đã implement/QA; real capture replay có provenance/null reasons. | Thiện cần consumer ACK binding/filter/formula/null/freshness/cancel/lifecycle; handoff không tự là ACK. |

Follower evidence riêng: SP045 FB/IG lịch sử1→1, replay2account delta0/growth0% theo tuần Asia/Ho_Chi_Minh; **0followerGET mới**, không dùng nó thay postE/ER. Chưa chứng minh ca follower tăng/giảm khác0 hoặc chuỗi nhiều tuần mới.

Nghị/SP046 còn chốt và chứng minh alignment/semantics cùng supported denominator hoặc đề xuất definition mới để nhóm chấp thuận; Minh/SP010 hỗ trợ metadata/quyền nếu phương án provider cần, không tự reconnect/đổi grant. Thiện/SP020-SP046 cung cấp consumer ACK. Không cần thêm share/reaction/comment GET để lặp ca raw đã đạt; bất kỳ URL mới cần proposal/budget riêng sau khi xác định được API/semantics phù hợp. Public visibility ngoài app roles vẫn chưa xác minh, tách khỏi kết quả rawcount hiện có.

PR127 giữDraft/chưaDone; cần human re-review haiP2 cũ,2approvals đúng publication head và CI/checks theo CONTRIBUTING. Không comment/request review/merge/Issueclose hoặc sửa SP047/048. Publication head/CI/reviews được đọc lại và lưu workspace receipt/master plan sau push; các capture lịch sử giữ nguyên.
