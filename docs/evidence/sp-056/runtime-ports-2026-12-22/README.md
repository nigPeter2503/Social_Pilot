# Tiếp tục phần Nghị tự giải quyết · 22/12/2026

Đã triển khai dedicated Android Keystore reply key và client backend UTC qua port tại
[`f8ccd529`](https://github.com/nigPeter2503/Social_Pilot/commit/f8ccd529a4048d566d0613ff3816e9a05072d096),
push thường vào [#167](https://github.com/nigPeter2503/Social_Pilot/pull/167); remote MATCH.
Đây là candidate chưa nối production. Auto OFF, 44 required (33B+11N), 2 optional riêng,
0 accepted, RC null/unlocked. Không merge/force-push/deploy/Meta/AI/spend.

## Phần mới và phần không làm lại

- Key: provision riêng, lookup không tạo key, journal trước/sau provision, mất key/continuity chặn;
  không export/rotate/delete key production, alias/config chưa duyệt không có default kích hoạt.
- Clock: transport/high-water ports, echo/contract/UTC validation, rollback/overflow/persistence failure
  đều không trả giờ tin cậy. Không dùng giờ máy, HTTPS Date bất kỳ hay bịa route đã deploy.
- [Inventory và đề xuất K1/C1/L1/T1](runtime-proposal.md) đi hết startup → key/clock → authority/context →
  draft/approval → claim/quota → handoff → receipt/UI/recovery → disconnect/TTL/reconcile. Có journal DDL,
  singleton composition/lock order và thứ tự full purge cụ thể để Minh/Đạt review; chưa áp dụng quyền
  retention/retry/quota hoặc cấp số migration thay owner.
- [Manifest nguồn hiện hữu được bổ sung](../../../handoffs/tv4-source-inputs-2026-12-22.json): mapping
  field producer/consumer cho #127, Goal đề xuất hoàn chỉnh và missing coverage P1/P2. Dùng lại schema,
  IDs/contract/input request đã có, không tạo schema manifest thứ hai hoặc giả source IDs.
- Không viết lại M2 lock/settlement/CAS/marker, Goal calculator/revision/storage/readback, Weekly frozen
  validator/citation/VI–EN/template, Inspect-ReplyApk, corpus60/56/8, worksheet/storyboard hay QA72c31abe.

## Kiểm và artifact đúng source

[Execution](final-f8ccd529/execution.json) · [source manifest](final-f8ccd529/source-manifest.json) · [Gradle cuối](final-f8ccd529/gradle-final.log) ·
[JUnit ](final-f8ccd529/junit/) · [lint XML](final-f8ccd529/lint-results-debug.xml) · [QA build](final-f8ccd529/gradle-qa.log) ·
[APK inspection](final-f8ccd529/apk-inspection.json).

Source `f8ccd529a4048d566d0613ff3816e9a05072d096`, Android tree `b7c1d78554ad21b6e37c02eddc39d23245f90607`.
JDK21/Gradle8.13, assembleDebug/testDebugUnitTest/lintDebug/assembleDebugAndroidTest PASS:
**999 JVM / 92 suites / 0 failure / 0 error / 0 skip**, gồm 8 key + 6 clock tests mới; lint0/114.
Không cộng 985/39 M2 hoặc 913 review168 thành lượt kiểm source mới. API37 QA riêng: **17 executions =15 binding/key + seed1/recover1**,0fail/error/skip; PID10135→10343
qua force-stop, mạng OFF. Seed hoàn tất trước force-stop, chưa chứng minh kill lúc generation/HTTP. API23 của Thiện là nguồn riêng.

APK debug candidate `com.socialpilot.app`, version0.1.0/code1, SHA256
`af99ab83094a65e3b1ea7de3f23805d7d3974de1648f62c50b12ebc7ddd637f5`, signer
`f51587a94475ef68f9be08d490ac03f16a8aad1d85a469ec9aaa8141b4b3332d`.
Receipt build nối source/tree/command/toolchain với APK; inspector riêng chỉ chứng minh metadata/chữ ký.
APK lưu local, chưa upload release hay giao Minh cài production; package QA `.qa.replyports` tách riêng.
Thiếu binding nên **candidate/unready**, không thay QA72c31abe hoặc common RC. Không cài đè máy thật.

## Nguồn/Goal/report giao ngay

Goal đề xuất: Page Facebook `1427548503779474`, channel `fadff296-a0d7-456c-b67f-4e37fa6347c1`,
revision2 theo biên nhận owner; currentAuthorityRevision/scopeKey vẫn MISSING. FOLLOWER_LEVEL,
FOLLOWER_COUNT/COUNT, target10, [23/12,30/12/2026), Asia/Ho_Chi_Minh, **PROPOSED_UNAPPROVED**.
Minh chỉ cần chốt kênh/target/kỳ hoặc sửa lựa chọn và giao baseline/current hợp lệ; không tạo GoalDefinition
production từ packet. Baseline phải ở/trước đầu kỳ, cùng scope/version/unit, có freshness/coverage/reset
và source IDs thật. Follower1 đã nhận không tự là baseline. Thiếu nguồn giữ progress UNKNOWN.

| Kỳ | Khoảng nửa mở Asia/Ho_Chi_Minh | Nguồn dùng được cho report tuần | Còn thiếu |
|---|---|---|---|
| P1 | [30/11,07/12/2026) | MISSING | Dataset cùng scope, leaf/snapshot/collection/attempt IDs, definition/version/unit/kind, interval/coverage/provenance/rights |
| P2 | [07/12,14/12/2026) | MISSING_VALIDATED_WEEKLY_COVERAGE | Các point/counter lịch sử đã được inventory; chưa đủ liên kết scope/ownership, interval/coverage/freshness/reset, definitionVersion và quyền nguồn |

Giữ original period manifest tại #152 `276f78ed`, không dựng dataset khác. GET21/12 ngoài cả hai kỳ;
không thay dữ liệu tuần hoặc nối channel lịch sử khác. Owner consent report/AI/delete-at-disconnect đã
nhận, chỉ thiếu chứng cứ current per-source restrictions/linkage/deletion; không xin lại consent chung.
SP050 phụ thuộc nghiệp vụ SP046+SP029, Weekly sau Goal chỉ là thứ tự migration; SP049 vẫn của Thiện.

## Bàn giao theo PR

| PR / source baseline | Nghị đã tự giải quyết trong delta | Minh cần giao/chốt | Đạt cần giao/chốt | Thiện cần giao | Trigger mở bước tiếp |
|---|---|---|---|---|---|
| #167 cbf4ae50 → f8ccd529 | Key/clock ports +14 JVM; inventory; K1/C1/L1/T1 có DDL/lock/purge/test contract | Review authority/HTTPS UTC/lifecycle/retention/history proof | Review namespace/alias/shared DB/lock/quota/DDL, release base/slot | Review lại delta nếu cần; approval cbf4ae50 không áp cho code mới | Chốt từng contract để Nghị nối production; review code không cần chờ runtime |
| #149 890f8cc9 | Dedicated key/clock triển khai trong continuation #167; build candidate/receipt | Current grant/ROOT/context account/channel/revision; preflight exact production APK sau build | Authoritative producer/binding/release/schema/UTC contract | UI VI/EN/restart/recovery đúng APK tích hợp | Contract đủ → Nghị build reply production → Minh preflight → QA/manual đúng phạm vi |
| #151 a75db5f2 | Singleton/lifecycle/quota composition đề xuất cụ thể; AI audit không gọi model | Identity/current permission/clock/lifecycle review | Shared runtime release + project/model/tier/quota/priceRevision/usage/task-specific evaluation permit | UI opt-in/out/quota và ca cấm trên APK chung | Shared/runtime/evaluation/lifecycle/QA đủ mới xét bật auto; hiện OFF |
| #127 f111db19 | Mapping từng nhóm field và producer gaps vào manifest đã có; không viết lại adapter | Authority.current, current per-source linkage/restrictions/deletion/source metadata | Collector0.2/definitionVersion/grantDigest contract và release binding | Consumer latest/last-good/unavailable logs trên binding thực | Source+authority+producer/release đủ → nối collector/DTO |
| #150 f9b60522 | Goal request target10/kênh/kỳ/zone proposed; baseline/current MISSING | Chốt một lựa chọn và giao baseline/current cùng scope/definition | Producer046/release persistence/migration | SP049 save/observe/render progressExact, restart/biên trên common APK | Goal/source+release đủ → nối mapper/DB/UI của đúng owner |
| #152 276f78ed | Coverage/missing P1/P2 và source request tái dùng schema; không tạo nguồn giả | Dataset P1, coverage P2 và provenance/rights/linkage nguồn thật | Producer046/release + AI runtime VERIFIED cho đúng task | UI/history/offline trên bản chung; template đã có | Dataset/runtime/release đủ → report thật; hiện BLOCKED |
| #153 ce7885b7 → evidence delta | Logs/source/test/build receipts, inventory và owner table mới; raw cũ bất biến | Review delta, common RC Android/backend/HTTPS/callback; SP052 expected/actual/ngày/người | SP057 cập nhật đúng source/RC, kết quả owner theo ca | Common APK/hash/signer, máy thứ hai/signoff/video SP058 | Owner evidence cùng RC+SP052+reviews đủ mới khóa ma trận/video |

[Live baseline/reviews/CI và issue inputs](live-baseline.json) đọc bằng GitHub API account bob35306.
Main vẫn `9086b14e`; bảy head ban đầu khớp baseline. #127/#149/#150/#152/#167 có approval Thiện đúng
head ban đầu; #151 còn review riêng; #153 approval cũ không tính cho ce7885b7. CI/delta mới đọc riêng,
không dùng CI baseline thay headf8ccd529. Request reviewer đang có không gửi lại; không tự approve.

[AI audit và tài liệu chính thức](ai-runtime-audit.md) · [adapter/registry blob/hash](final-f8ccd529/ai-source-audit.json).
Runtime/project/tier/quota/task permit/priceRevision/usage vẫn UNVERIFIED. Tài liệu công khai và budget
SP013 không cấp quyền chạy SP044/050. Các quyết định đã nhận và SP045 Done không quay lại backlog.

Raw JUnit và lint chỉ lưu một bộ trong `final-f8ccd529/`: 92 XML JUnit và 1 XML lint.
[Receipt199](execution.json) tham chiếu cùng bytes với [receiptf8](final-f8ccd529/execution.json),
nhưng giữ nguyên source và kết quả của từng lượt; không cộng các suite chồng lấp. Đã xóa đúng
93 bản trùng ở thư mục gốc sau đối chiếu SHA256. APK199 và APKf8 vẫn có hash/receipt riêng.
Các thư mục evidence lịch sử khác không thay đổi.
