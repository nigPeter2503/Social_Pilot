# SP-041 / PR #87 — Room production v5

Kiểm chứng ngày 30/11/2026, Asia/Saigon. Code production v5 ban đầu `12f52c6b81e51fc45df39a19c2877af17962c6c2`; bản cuối sau đồng bộ main mới là `4d000adc10f944001120958751111bf3743108e1`. Gate Meta live vẫn **NOT_RUN**; giữ #43 và PR mở.

## Baseline và đồng bộ

- Đọc trực tiếp GitHub REST bàn giao [Đạt](https://github.com/nigPeter2503/Social_Pilot/pull/87#issuecomment-7283247653), #113 head `cd4e7ecd70b8870b0dfc520988c0161be56c5bcc`, cùng hợp đồng tại SHA đó. #113 mở lúc bắt đầu, sau đó vào main qua `2d1f420`; quyết định bàn giao mới thay thế câu chờ xác nhận trong nội dung cũ của contract.
- Fetch/ls-remote: main `81b46d03dd60f341b9440984cac7f969d0866096`; PR head `236cc71e2b5425d2d38353cab21b2541b9e00faf`. Main production v4, slot 4→5 chưa dùng; identity v4 `cd5accb017d3c8d517434b12c0483ec5`.
- Worktree `D:/CNTT/mobile/Social_Pilot-PR87-fix`, branch local `fix/sp-041-pr87-retirement`, sạch lúc bắt đầu. Không stash/xóa/sửa checkout khác hoặc file untracked của các checkout đó. Không có AGENTS.md trong repo/các thư mục cha; đã đọc CONTRIBUTING và development.
- Merge main, không rebase. Commit code có hai parent là PR head và main ở trên. Chỉ conflict `android/app/build.gradle`: giữ schema assets và debug serialization BOM của main; giữ source set Snapshot/PublishedPost fixture, runner property và Room androidTest annotation processor của #87. AppContainer auto-merge giữ Brief wiring và các hook SP-024/AI/image/ledger/publish.
- Kiểm remote trước push phát hiện main tiến lên `9991c9df48c1889f2cfd323421a073697a24cf6b` (#113, SP-046/#89, SP-051/#84, SP-053/#109). Dừng trước push rồi fetch/merge main mới tại `4d000ad`. Chỉ conflict tài liệu `room-schema-contract.md`: giữ ownership/FK và ranh giới schema của #113, cập nhật các câu v2/chờ slot/candidate thành v4 baseline và v5 đã triển khai. Không chọn lại version; AppDatabase/main vẫn v4, slot 4→5 không đổi. Các file storage/Worker/grant/cleanup của `12f52c6` và bản cuối giống nhau. Chạy lại build/JVM/lint/androidTest và toàn bộ ma trận thiết bị sau merge; kết quả dưới đây là lượt cuối, không dùng kết quả trước merge để tính PASS.

## Production đã thay đổi

- AppDatabase v5 đăng ký `CommentTables.Post/Comment/QueryState/Membership` và `CommentSyncDao`. `MIGRATION_4_5` tạo `published_posts` trước ba bảng con trong cùng migration transaction. Builder `AppDatabase.open(context)` mở `socialpilot.db`, đăng ký đủ 1→2→3→4→5; overload tên file dùng cùng chain cho kiểm thử cô lập.
- Room processor xuất `5.json`, identity `a4c1c167df2fa391e5167edd84ebcde5`. Diff v1–v4 so main rỗng. Không destructive fallback/backfill/xóa dữ liệu production. Không thêm Snapshot, MetricSample hoặc publish queue.
- FK post→Channel; unique `(channelId,externalPostId)`; comment PK `(platform,channelId,commentId)` và FK localPostId; query FK localPostId; membership PK `(fingerprint,commentId)` và FK query `ON DELETE CASCADE`. Index FK/scope khớp export và Room validation. Scope comment/query với post được writer xác minh trong transaction; FK đơn lẻ không được coi là bảo đảm scope chéo kênh.
- AppContainer luôn cấp PublishedPostRepository và CommentRepository từ CommentRoomStore trên chính AppDatabase. Bỏ nhánh `instanceof`/null chờ schema; store gọi DAO trực tiếp. SocialPilotApplication cung cấp cùng repository cho Worker khi khởi tạo process thật.
- Giữ transaction page/comment/membership/checkpoint/attempt và Channel/revision/status/credential-ref/credential-revision/effective-expiry guard. Ownership và capability READ_COMMENTS được kiểm ở admission của adapter. Luồng nhập bài có sẵn xác minh owner qua GET và dùng root PublishedPost độc lập PublishJob.
- Candidate database vẫn compile, có thêm entity Brief/Editor theo DAO v4, nhưng **không có ca candidate nào được dùng để tính PASS production lần này**.
- Giữ policy PublishedPost hiện hữu: không tự đổi ownership/revision của root đã lưu; payload revision cũ không được âm thầm promote sang grant mới. Upsert xung đột vẫn trả `OWNERSHIP_CONFLICT`.

## Build và JVM

Windows, Temurin JDK 21.0.13+9, Android SDK compile/target 36, Room 2.8.5. Chạy bản cuối với runner mặc định:

```powershell
.\gradlew.bat --no-daemon --console=plain :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest --rerun-tasks
```

**PASS**, BUILD SUCCESSFUL, 84/84 task thực thi. JVM **724 tests / 48 suites, 0 failure/error/skip**. Lint **0 lỗi, 17 cảnh báo** (dependency/target/resource/UI hiện hữu; không nâng dependency ngoài phạm vi). Build androidTest chỉ chứng minh compile; kết quả chạy thiết bị ghi riêng bên dưới.

`CommentSyncTest` 29/29, có đủ:

- `nextPage503WithRetryAfterZeroDoesNotAutoRetryAndHonorsCoordinatorBackoff`.
- `nextPage503WithSlowBodyPreservesRetryAfterAndResumesAfterDeadline`.
- `nextPage503WithRetryAfterPreservesCursorAndHonorsDeadlineAcrossRetry`.

Log: `D:/CNTT/mobile/.reviews/sp041-v5-main999-validation.log`; XML JVM và lint trong `android/app/build/test-results/testDebugUnitTest/` và `android/app/build/reports/lint-results-debug.xml`.

Bản log đã đưa vào PR: [build/JVM/503](evidence/sp-041-v5-build.txt), [API 23](evidence/sp-041-v5-api23.txt), [API 36](evidence/sp-041-v5-api36.txt). Hai log thiết bị chứa đủ 19 instrumentation report/API và xác minh force-stop. Không có token/cursor provider thật.

## Fresh / upgrade production

AVD x86_64: `sp041-23` / `emulator-5590` API **23**, `sp041-36` / `emulator-5592` API **36**, SDK level đọc trực tiếp bằng adb. Tạo file DB mới bằng builder production cho ca fresh; fixture upgrade tạo từ schema export bằng MigrationTestHelper. Không reset/xóa DB để vượt lỗi upgrade.

| Đường | API 23 | API 36 | Kiểm chứng |
|---|---|---|---|
| Fresh v5 | PASS | PASS | Tạo mới bằng builder production; version/FK/unique/cascade/integrity |
| 1→5 | PASS | PASS | Helper validate export, reopen và một DB thứ hai upgrade trực tiếp bằng builder production |
| 2→5 | PASS | PASS | Hai đường như trên; giữ toàn bộ Channel/credential metadata và cleanup refs |
| 3→5 | PASS | PASS | Hai đường như trên; giữ Brief/source/target |
| 4→5 | PASS | PASS | Hai đường như trên; giữ version/approval/pointers và shared image reference |

`CommentMigrationInstrumentedTest` snapshot mọi cột/row của bảng cũ và sqlite_sequence trước/sau. Draft giữ ID 7/11/42, topic trùng, NULL, timestamp, thứ tự 42/11/7; từng xóa ID 50, insert tiếp nhận đúng **51**. Bốn bảng mới rỗng sau upgrade. FK check không orphan, integrity `ok`. Fresh từ chối missing Channel/post/query, duplicate post tuple/comment/membership; xóa query cascade membership và giữ post/comment.

Runner chuẩn AndroidJUnitRunner chạy **35/35 tests mỗi API**: CommentMigration (5), ProductionCommentWiring (1), BriefMigration (4), EditorPersistence (5), ChannelRepository (20). ProductionCommentWiring dùng SocialPilotApplication thật, kiểm tên `socialpilot.db`, v5, repository non-null và Worker nhận dependency trước khi trả `INVALID_WORK` cho input rỗng.

Logs: `D:/CNTT/mobile/.reviews/sp041-v5-main999-device/emulator-5590-production-regression.txt` và `emulator-5592-production-regression.txt`. Lượt 6 test migration/wiring ban đầu cũng PASS nhưng không cộng lại vào tổng cuối.

## Room / Worker / cleanup và restart

Build thêm runner `-PdeviceTestRunner=com.socialpilot.app.core.CommentDeviceRunner`; từng method chạy process instrumentation riêng. Room tests dùng **AppDatabase v5 và builder production trên đĩa**, Keystore thật; provider HTTP bị interceptor trả fixture, không gọi Meta.

| Hành vi | Ca Room production | API 23 / 36 |
|---|---|---|
| Import bài không qua PublishJob, dedup, scope/parent | importedOwnerAndParentStayBoundToChannelAndRevision | PASS / PASS |
| Reconnect trong GET, chặn trang/attempt cũ, giữ kênh khác/draft | reconnectDuringGetCannotCommitOrRetireTheOtherChannel | PASS / PASS |
| CONNECTED r từ chối; DISCONNECTED r cancel/cleanup; cancellation lỗi retry | sameRevisionTombstoneCleanupRetriesCancellationAndIsIdempotent | PASS / PASS |
| Retry cleanup r sau CONNECTED r+1; giữ cache/query/work mới và kênh khác | cleanupAfterNextRevisionPreservesNewQueriesAndOtherChannel | PASS / PASS |
| Callback muộn không cập nhật checkpoint/ghi comment | sameRevisionDisconnectRejectsLateHttpBeforeAndAfterCleanup | PASS / PASS |
| Trigger abort ở checkpoint sau ghi comment/membership; reopen không có partial page | checkpointFailureRollsBackCommentAndMembership | PASS / PASS |
| Reopen DB, encrypted cursor, dedup c1/c2, offline cache COMPLETE | reopenedWorkerUsesEncryptedCursorAndKeepsOfflineRows | PASS / PASS |
| WorkManager thật + Room production: hủy RUNNING/ENQUEUED tại r, giữ work/cache r+1 và B | productionRoomCancellationKeepsOtherAndNewRevisionWork | PASS / PASS |

Giữ invalidation commit → cancel/await → HTTP/coordinator cancel → transaction cleanup. Cancellation failure không xóa registry/checkpoint để retry. Ca WorkManager production giữ HTTP đến sau invalidation/cleanup, giải phóng callback rồi kiểm không hồi sinh dữ liệu.

Ngoài **8 Room tests/API**, chạy **4 Worker tests/API dùng store MO_PHONG**, ghi tách biệt: invalidation/cancel, stop HTTP, retry budget, mất mạng trang hai rồi resume. Đây là hồi quy Worker, không chứng nhận storage production.

Ba kịch bản hai pha/API (**6 test executions/API**): offline enqueue→force-stop→resume/pull; offline enqueue→disconnect→restart→old OBSOLETE/new COMPLETE (hai ca này store MO_PHONG); Room production partial page→enqueue offline→force-stop→resume với encrypted cursor và dedup. Mỗi pha resume kiểm PID khác; harness kiểm không còn app process sau force-stop. API 23 toolbox `pidof` ban đầu trả kết quả không phù hợp, harness đổi sang lọc `ps`; cả sáu pha API 23 được chạy lại PASS. Lượt harness dừng đó không tính PASS hoặc lỗi ứng dụng.

Tổng cuối **53 test executions/API = 106**, không failure/skip: 35 production regression + 8 Room + 4 Worker MO_PHONG + 6 pha. Có 38 lần gọi instrumentation, vì bộ 35 test chạy trong một invocation/API. Không cộng kết quả cũ/candidate hay lần queue lặp do sửa harness.

Log chi tiết theo method/phase tại `D:/CNTT/mobile/.reviews/sp041-v5-main999-device/`. Tổng hợp `sp041-v5-main999-emulator-5590-suite.log` và `sp041-v5-main999-emulator-5592-suite.log`, mỗi log đủ 18 ca/pha sau đồng bộ main cuối. Harness đã được sửa trước lượt cuối; không có lần dừng harness trong lượt cuối. Script local chạy lại: `D:/CNTT/mobile/.reviews/sp041-v5-device.ps1 -Serial emulator-5590` (hoặc 5592), dùng APK test runner fixture. Chạy runner chuẩn riêng cho bộ 35 tests ở trên.

## Meta live — gate riêng, NOT_RUN

Không có thiết bị/app session SocialPilot có grant hiện hành và target được xác nhận trong lượt này; adb ban đầu không có thiết bị, hai AVD khởi động chỉ dùng credential giả. Không đọc/xuất token để làm bằng chứng. Dashboard/fixture không chứng minh quyền token thật.

| Provider / operation | Expected | Actual / blocker |
|---|---|---|
| Facebook Page ownership GET + GET /comments | Grant READ_COMMENTS hiện hành, local post/revision, ≥2 trang + terminal, refresh/dedup, restart readback | NOT_RUN; chưa có Channel/revision/grant/role và Page/post test được xác nhận |
| Instagram Professional ownership GET + GET /comments | Grant hiện hành đúng IG/Page/media, local post/revision, ≥2 trang + terminal, refresh/dedup, restart readback | NOT_RUN; chưa có Channel/revision/grant/role và media test được xác nhận |

Mỗi provider: live GET count 0, target/localPostId/revision/requestAt/readbackAt/checkpoint null. Cần ghi các trường đó ở lần live thật, che token và cursor. [Manifest](sp-041-live-manifest.json). Slot migration và hook SP-024 không còn là blocker. Giữ #43 mở.

## Nháp trả lời Đạt — chưa đăng GitHub

Đã đồng bộ #87 từ `236cc71` với main cuối `9991c9d`, triển khai production Room v5 tại `12f52c6` rồi kiểm lại bản đồng bộ `4d000ad`. Migration tạo PublishedPost trước comments/query/membership; đăng ký đủ entity/DAO và chain trong builder `socialpilot.db`, Room processor xuất 5.json, giữ nguyên exports v1–v4 và dữ liệu cũ. Conflict build.gradle đã giữ assets/BOM main cùng fixture/processor của #87. AppContainer/Application/Worker lấy được repository production; không còn null chờ slot.

Fresh v5 và 1/2/3/4→5 đều PASS trên API 23/36, gồm helper schema validation và upgrade trực tiếp qua builder production, Draft 42/11/7 + NULL + sequence 51, Channel/ref/Brief/version/approval preservation. Mỗi API 35 regression + 8 Room production + 4 Worker MO_PHONG + 6 pha restart đạt, không skip; 724/724 JVM, assemble/lint/androidTest build PASS (lint 0 lỗi/17 cảnh báo). Cleanup giữ CONNECTED r từ chối, DISCONNECTED r được cancel/cleanup và giữ r+1/B, cancellation failure retry được, callback muộn không hồi sinh dữ liệu. Các hồi quy 503 header 0/body chậm/deadline/cursor/dedup đều PASS. Nhờ Đạt review lại phần production/migration; Meta live Facebook/Instagram vẫn NOT_RUN do thiếu grant/target hiện hành, không dùng fixture thay nghiệm thu và không đóng #43.
