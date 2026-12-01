# SP-041 — production Room, reconnect và bàn giao ngày 01/12/2026

Hồ sơ dưới đây ghi thời điểm kiểm Room/reconnect trước live. Kết quả live mới nhất: [Facebook/Instagram PASS](sp-041-live-verification-2026-12-01.md). Fix reconnect đã commit `596f140`; source cuối gồm OAuth/harness tại `30acd12ad50f1fdd897acaa3d6d62af783c213fa`. Các mốc NOT_RUN/local bên dưới là lịch sử, không phải blocker hiện hành.

Owner Tô Lãng Nghị (TV4). Đã triển khai phần thiếu của reconnect trên candidate hiện hành; persistence/migration/binding v5 đã có được tái sử dụng và kiểm lại. Meta live Facebook/Instagram vẫn **NOT_RUN**, 0 request live. Không đóng #43.

## SHA, repo và slot

- Fetch origin/main thành công: **`5fec7587b6e5687eab4673004d30a92fd18e224f`**; ls-remote xác nhận cùng SHA. Main production vẫn v4; exports 1–4 và builder khớp chuỗi 1→2→3→4. #113 (`2d1f420`), #82 (`57422ec`) và #118 (`5fec758`) đã vào main. Không còn blocker chờ Brief/Version.
- PR #87 OPEN, nhánh remote `feat/sp-041-incremental-comment-sync`, head **`61742018c906ba273d1d601fd5e7d1e2430be0fb`**, xác minh REST không cache và ls-remote. Local `fix/sp-041-pr87-retirement` tại `D:/CNTT/mobile/Social_Pilot-PR87-fix` có cùng head; merge-base với main **`9991c9df48c1889f2cfd323421a073697a24cf6b`**. Các checkout SP041/IG/integration tại `e0380e1`/`096a639` cũ hơn, không chọn theo tên.
- Đã đọc CONTRIBUTING, development, taskbrief TV4 W2–3 và W4–5, Room/social contract và handoff PublishedPost/cache. Không có AGENTS.md trong repo hoặc các thư mục cha đã kiểm. Worktree được chọn sạch trước sửa; các checkout khác và hồ sơ untracked của người dùng giữ nguyên.
- Slot **4→5 đã xác nhận**, bằng [review APPROVED của Thiện tại `cd4e7ec`](https://github.com/nigPeter2503/Social_Pilot/pull/113#pullrequestreview-6115074469) và [bàn giao Đạt sau khi kiểm v4 thực tế](https://github.com/nigPeter2503/Social_Pilot/pull/87#issuecomment-7283247653). Việc merge #113 không được dùng thay ACK này.
- Candidate đã có code v5 `12f52c6`, đồng bộ main tại `4d000ad`, và fix 429/body timeout `6174201`. Tái sử dụng nguyên migration/DAO/Worker/cleanup; không cấp version mới hay kéo Snapshot vào slot SP-041. Main mới hơn merge-base chỉ có 9 file UI/preview của #118; không đổi DB, schema exports, AppContainer hoặc build.gradle. Lượt này không merge/rebase, không nhận kết quả là kiểm toàn bộ cây main `5fec758` cộng candidate.

## Triển khai còn thiếu

Root `published_posts` được giữ sau retirement, nhưng `upsert` từ chối đổi scope/revision. Vì vậy ownership GET mới thành công ở r+1 vẫn không thể nhập lại cùng post: unique `(channelId,externalPostId)` gặp root r và trả `OWNERSHIP_CONFLICT`. Ca mới `reconnectReimportsSamePostAndKeepsLocalIdAndOtherChannel` tái hiện trên **Room production API23 trước sửa**, expected COMMITTED nhưng nhận OWNERSHIP_CONFLICT.

Thêm `PublishedPostRepository.revalidateOwnership(Ownership, verifiedAt)`, được gọi bởi `ChannelCommentAccess.importPost` sau ownership GET và kiểm lại authorization hiện hành. Input chỉ mang ownership, không mang metadata mới. Transaction kiểm Channel/status/revision, source và owner; chỉ cùng platform/account type/channel/external account/post với revision tăng mới được gắn lại root. Giữ local ID, metadata/watermark và provenance từng field; cập nhật ownership evidence. Kiểm lại scope trước commit, lỗi làm rollback. `upsert`, batch và lookup giữ quy tắc không tự promote revision. Không đổi schema v5.

Sáu ca JVM mới kiểm stable ID/metadata/kênh B, đổi owner/platform, downgrade/fixture, DISCONNECTED/REAUTH_REQUIRED, invalidation giữa ghi và commit, và rollback khi commit lỗi. Ca Room mới kiểm thêm ownership GET sai bị từ chối trước rebind, cùng comment ID giữa A/B và r/r+1, query cũ bị chặn trước HTTP, cleanup retry r giữ cache mới và readback sau reopen offline.

Lượt đầu chạy ca mới sau sửa có assertion harness đòi OBSOLETE; contract refresh hiện hữu trả FAILED/RETIRED_REVISION. Đã sửa assertion theo contract và chạy lại toàn ma trận, không đổi production để khớp test. Hai lượt thất bại này không cộng vào số PASS cuối.

## Persistence và transaction đã kiểm lại

`AppDatabase` candidate v5 đăng ký Post, Comment, QueryState, Membership và CommentSyncDao. `AppDatabase.open()` mở chính **socialpilot.db**, chain 1→2→3→4→5; AppContainer/Application/Worker dùng cùng Room store. Root unique `(channelId,externalPostId)`, FK Channel; comment/query FK local post, membership FK query cascade. Writer kiểm ownership/scope/revision trong cùng transaction với comment/membership/checkpoint/attempt, không dựa vào guard trước HTTP.

Giữ nguyên exports v1–v4 so main; export v5 identity **`a4c1c167df2fa391e5167edd84ebcde5`** không đổi trong diff mới. Không destructive fallback, không xóa DB để vượt migration. SP-024 nhận DISCONNECTED cùng r, từ chối CONNECTED r, cancellation lỗi retry được; late callback không hồi sinh dữ liệu. Cleanup r giữ r+1 và kênh B. Pagination overlap/dedupe, cursor mã hóa, checkpoint/resume và readback offline dùng lại candidate đã có.

## Build

Temurin **21.0.13+9**, Gradle 8.13, SDK compile/target 36. Chạy `:app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest --offline --no-daemon --console=plain --max-workers=2` với `'-PdeviceTestRunner=com.socialpilot.app.core.CommentDeviceRunner'`: **BUILD SUCCESSFUL**, 84 task, 19 executed/65 up-to-date. Sau chỉnh assertion test, build lại androidTest đạt; build thêm runner chuẩn không có property cũng đạt. Source production/JVM không đổi sau lượt full build.

Lần gọi ban đầu bị sandbox chặn cache Gradle; chạy lại có quyền dùng cache. JAVA_HOME mặc định là JDK25, không tương thích cấu hình test của build này; chọn JDK21 hiện có. Một lần tham số runner chưa quote bị PowerShell tách; đã quote đúng. Các lần lỗi môi trường này không tính PASS.

## JVM

**731 tests / 48 suites, 0 failure/error/skip**, XML mới sau sửa. PublishedPostRepositoryTest **63/63**, gồm 6 ca mới; CommentSyncTest **30/30**, giữ fix 429/body chậm và 503/Retry-After/cursor. Không lấy kết quả 724/725 lịch sử thay lượt mới.

## Lint

**0 lỗi, 17 warning**. Lượt lint cuối sau chỉnh assertion instrumentation cũng đạt (30s, 3 task thực thi), giữ cùng số cảnh báo. Không nâng dependency hoặc sửa UI ngoài phạm vi. `git diff --check` đạt.

## Instrumentation API23/36

AVD test `sp041-23`/`emulator-5590` và `sp041-36`/`emulator-5592`, SDK đọc trực tiếp bằng adb là 23/36. Không wipe dữ liệu AVD, không thao tác session `emulator-5554`.

| Bộ kiểm chứng mới | API23 | API36 |
|---|---:|---:|
| Fresh v5 + upgrade 1/2/3/4→5, production wiring, Brief/Editor/Channel regression; AndroidJUnitRunner chuẩn, Application thật | 35 PASS | 35 PASS |
| Room production, gồm reconnect cùng bài mới, owner/parent, rollback, cleanup, callback cũ, encrypted cursor và WorkManager cancellation | 9 PASS | 9 PASS |
| Worker dùng store MO_PHONG: cancel, HTTP stop, backoff, network loss/resume | 4 PASS | 4 PASS |
| Ba kịch bản queue→force-stop→resume: hai Worker MO_PHONG, một Room production | 6 pha PASS | 6 pha PASS |
| Tổng cuối, không failure/skip | **54** | **54** |

Fresh và mỗi đường upgrade được kiểm schema/FK/unique/integrity; upgrade có cả MigrationTestHelper validate export và một file riêng đi trực tiếp qua builder production. Snapshot mọi cột/row bảng cũ và sqlite_sequence giữ Draft 7/11/42, NULL/topic trùng/timestamp/thứ tự 42/11/7, next ID **51**; giữ Channel/credential refs, Brief/source/target, version/approval/pointers. Application test xác minh tên socialpilot.db, version5, repository non-null và Worker nhận dependency thật.

**108 test executions** tổng hai API; 40 report/invocation, mỗi API 19 report một test và một report 35 test. Mỗi API có 3 force-stop được kiểm không còn PID; resume kiểm process khác. HTTP provider bị interceptor trả fixture, tách hoàn toàn khỏi nghiệm thu Meta live. Không báo full instrumentation toàn repo đã xanh; chỉ các bộ nêu trên được chạy.

## Live

Facebook READ_COMMENTS và Instagram READ_COMMENTS: **NOT_RUN**, 0 app-live GET. Chưa có Channel/revision/grant/role và Page/post hoặc IG/media đủ ≥2 trang được xác nhận. Setup OAuth local trước đây còn WAITING_FOR_LOCAL_APP_SECRET/WAITING_FOR_USER, không chứng minh app đang có grant. Không đọc/xuất token, không dùng Explorer/fixture để điền IDs hay checkpoint thật.

**Người mở chặn:** Minh/SP-022 và owner tài khoản cung cấp app session được cấp READ_COMMENTS, revision/API version, target/role hợp lệ của từng provider. **Nghị làm tiếp:** ownership GET, import root, ≥2 trang và terminal; ghi IDs/page bounds/checkpoint/requestAt/refresh, restart/offline readback đúng local ID và revision. [Manifest vẫn NOT_RUN](sp-041-live-manifest.json). Slot và hook SP-024 không còn là blocker.

## Evidence và bàn giao

- [Build/JVM/lint](evidence/sp-041-continuation-2026-12-01-build.txt), [API23](evidence/sp-041-continuation-2026-12-01-api23.txt), [API36](evidence/sp-041-continuation-2026-12-01-api36.txt), [tái hiện trước sửa](evidence/sp-041-continuation-2026-12-01-red.txt).
- [Kết quả tổng hợp từ XML và report thiết bị](evidence/sp-041-continuation-2026-12-01-results.json). Source diff SHA256 **`888F6F069F19B10A13D82AB804C76B0E3D36283A24DC51FF8F1A7EDED0F9933F`**; log đưa vào repo chỉ chuẩn hóa xuống dòng/trailing whitespace, bản raw giữ trong `.reviews`.
- XML/lint trong android/app/build; log từng method/phase và harness tại `D:/CNTT/mobile/.reviews/sp041-20261201-device/`, `sp041-20261201-device.ps1`, `sp041-20261201-production-device.ps1`. Source diff cụ thể tại `D:/CNTT/mobile/.reviews/sp041-20261201-source.diff`, áp dụng trên head `6174201`.
- [Handoff PublishedPost cho SP-045/SP-025 và cache inbox](handoffs/sp-041-published-post-input.md#reconnect-cùng-bài--01122026). SP-045 tiếp tục cần slot Snapshot/grant metric riêng; local ID không cho phép trộn revision. Inbox tạo query mới sau reconnect, không tái dùng checkpoint r. Gói bàn giao đã chuẩn bị, chưa gửi.

Mọi thay đổi mới đang local chưa commit/push. Không đăng review, gửi tin nhắn, merge hoặc đóng issue. Hai plan local cập nhật đúng dòng SP-041; các số và blocker trước đây giữ làm lịch sử theo SHA.
