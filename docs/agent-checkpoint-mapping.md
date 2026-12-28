# SP-033 — Mapping checkpoint và khôi phục pipeline

> [2026-12-15 offline implementation and test update](evidence/sp-030-034-offline-2026-12-15.md) · The registry remains blocked and the shared database stays on v7.

Issue [#35](https://github.com/nigPeter2503/Social_Pilot/issues/35) · F2.B4/B5 · Owner Nguyễn Đức Đạt (TV2). Phụ thuộc SP-031 ([pipeline văn bản](agent-pipeline-text-stages.md)), SP-029 ([ledger](ai-budget-ledger-contract.md)). Người cần chốt cùng: Thiện (schema/boundary), Minh (sự kiện ngắt kênh).

> **Trạng thái: PARTIAL.** Đã có policy, giữ phiên qua tạo lại Activity và kiểm chứng Room thử qua hai tiến trình, gồm gói sáu bước của nhánh đã hoàn tất. Store Room production, khôi phục UI sau process death và thử tiếp tục phiên từ ứng dụng còn mở trong #35.

## 1. Đã làm trong 2h

| Phần | File | Ghi chú |
|---|---|---|
| Trạng thái gián đoạn | `StageResult.Status.INTERRUPTED`, `ChannelBranch.Status.INTERRUPTED` | Terminal; `resumeStage()` trả bước text đầu tiên chưa xong |
| Policy thuần | `domain/agent/CheckpointPolicy` | `recover`, `check` (guard revision), `mismatch`, `withoutChannel` |
| Seam lưu | `data/ai/pipeline/CheckpointStore`, `MemoryCheckpointStore` | `NONE` cho pipeline không checkpoint; memory store là hành vi tham chiếu, **không** sống qua process death |
| Runtime | `ChannelPipeline(gateway, workers, clock, store)`, `ChannelPipeline.restore(...)` | Ghi checkpoint ở mọi thay đổi cấu trúc, không ghi từng delta stream |

`AppContainer.pipeline` vẫn dùng `CheckpointStore.NONE`: nối memory store vào production không giúp gì khi process chết, nên chỉ nối khi có store Room.

## 2. Ranh giới định danh

| Mức | Khóa | Nguồn |
|---|---|---|
| Session | `sessionId` (UUID do pipeline tạo; giữ nguyên khi restore) | `ChannelPipeline.Session.sessionId` = `AiRequest.sessionId` |
| Brief | `briefId` + `briefFingerprint` | SHA-256 có phiên bản, tính từ topic, goal, audience, tone, language và danh sách nguồn đã chuẩn hóa, gồm kiểu và thứ tự nguồn |
| Kênh | `channelId` + `connectionRevision` | `ChannelTarget`; output luôn gắn với revision kết nối lúc chạy |
| Bước | `stepId`: `outline`, `draft`, `rule-check` (tuần 4: `image-prompt`, `image`, `package`) | `PipelineStage.stepId` = `AiRequest.stepId` |
| Lượt | `attempt` (1, 2, …) + `requestId` (mới cho mỗi lượt, kể cả retry) | `StageResult`; `requestId` là khóa nối sang ledger SP-029 |

Một lượt có phí luôn được nhận diện bằng `requestId`. Checkpoint không bao giờ tự tạo `requestId`; gateway tạo khi `submit`.

## 3. Mapping khi process chết

`CheckpointPolicy.recover(stored, now)` áp lên checkpoint cuối cùng đã được chấp nhận:

| Trong checkpoint | Sau khi khôi phục | Có gọi lại? |
|---|---|---|
| Stage `RUNNING` (đã/chưa có `requestId`) | `INTERRUPTED`; giữ `attempt`, `requestId`, text đã checkpoint; `finishedAtMillis = now`; usage/settlement để trống | Không. Chỉ khi người dùng `retry` |
| Branch `RUNNING` | `INTERRUPTED`, `failedStage` = stage đang chạy, hoặc bước text đầu tiên chưa xong nếu chưa bước nào chạy | Không |
| Stage `COMPLETED`, `FAILED`, `CANCELLED`, `REJECTED`, `NOT_STARTED`, `NOT_IMPLEMENTED` | Giữ nguyên | — |
| Branch `TEXT_READY`, `FAILED`, `CANCELLED` | Giữ nguyên (cùng object) | — |
| `revision` | `stored.revision + 1` | — |

`ChannelPipeline.restore(input, checkpoint, observer)`:

1. `CheckpointStore.claimRecovery` đối chiếu session và revision yêu cầu với snapshot hiện hành rồi lưu bản phục hồi trong cùng thao tác nguyên tử. Hai lượt dùng cùng revision chỉ có một lượt được nhận. Store từ chối checkpoint thiếu, cũ hoặc lệch brief, nền tảng, tập kênh hay revision kết nối. Brief giữ nguyên ID mà đổi fingerprint trả `BRIEF_CHANGED`. Fingerprint thiếu hoặc khác phiên bản cũng từ chối phục hồi.
2. Dựng session từ snapshot đã được store xác nhận, giữ `sessionId` và công bố trạng thái phục hồi. Các bước AI chờ người dùng retry. `CheckpointStore.NONE` chỉ áp mapping lên snapshot caller cung cấp vì không giữ dữ liệu.
3. `Session.retry(channelId)` là hành động của người dùng: chạy lại từ `resumeStage()`, `attempt + 1`, `requestId` mới, reserve mới qua gateway. Các bước đã `COMPLETED` (ví dụ outline) không gửi lại; prompt draft dùng outline trong checkpoint.
4. `cancelBranch` trên branch `INTERRUPTED` trả `false` (không có gì đang chạy).

Khi đang stream, pipeline gửi checkpoint ở đoạn đầu và mỗi khi nội dung của bước dài thêm ít nhất 512 đơn vị UTF-16 kể từ lần checkpoint stream đã được store chấp nhận. Snapshot cấu trúc, gồm terminal, vẫn được lưu. Checkpoint giữ `requestId` kể cả khi delta đến trước lúc gateway trả handle hủy. Khi process chết, chỉ phần đã được lưu thành công có thể phục hồi. Phần text đang viết vẫn mang trạng thái gián đoạn.

## 4. Chi phí của lượt bị gián đoạn

Checkpoint không quyết toán chi phí. Ledger SP-029 tự khôi phục lúc khởi động (`BudgetLedger.recoverInterrupted`): reservation `RESERVED` của process cũ thành `UNCERTAIN`, vẫn giữ trong tổng đã dùng/giữ cho đến khi đối soát. Stage `INTERRUPTED` giữ `requestId` để UI tra đúng dòng ledger; checkpoint không ghi số tiền, không coi chi phí là 0.

## 5. Kiểm revision trước khi ghi

- Store chỉ nhận revision mới hơn của cùng session. Revision bằng hoặc nhỏ hơn trả `STALE`. Snapshot của session đã xóa hoặc mất toàn bộ nhánh trả `INVALIDATED`. Snapshot còn nhánh hợp lệ có thể được ghi sau khi loại nhánh đã ngắt.
- Guard `generation` (SP-031) loại callback trễ của attempt cũ trước khi tạo snapshot.
- Snapshot đầu được lưu trước khi session chạy. Các lượt `save` tiếp theo giữ thứ tự revision bằng session lock. Store Room cần xếp ghi I/O vào writer tuần tự, rồi thực thi `claimRecovery` cùng ranh giới thứ tự và transaction khi khởi động. Khi một lượt `save` ném lỗi, pipeline ghi cảnh báo và tiếp tục giao snapshot trong bộ nhớ. Recovery vẫn chỉ dựa trên dữ liệu đã lưu thành công.

## 6. Ngắt kênh

Theo [Room contract](room-schema-contract.md), checkpoint, partial text và log riêng của kênh được dọn khi ngắt. `CheckpointStore.forgetChannel(channelId, retiredConnectionRevision)` ghi mốc revision đã ngắt cùng lượt dọn. Snapshot đến sau bị lọc nhánh cùng kênh ở revision đã ngắt hoặc cũ hơn. Lượt dọn giữ revision checkpoint để nhánh còn lại lưu được cập nhật kế tiếp. Session rỗng bị xóa và không nhận ghi trễ. Kết nối mới hơn vẫn được lưu. Ledger dùng `BudgetLedger.forgetChannel` riêng. Hook ngắt kênh theo revision của SP-024 đã vào main qua #108. Nối hook đó với store checkpoint production thuộc phần tích hợp.

## 7. Đề xuất schema Room ban đầu

Bảng dưới là đề xuất trước khi triển khai. Schema đã nối vào `AppDatabase` v10 ghi ở [mục 15](#15-nối-store-vào-appdatabase-v10).

Đề xuất lưu checkpoint trong `socialpilot.db` của editor để đối chiếu scope và áp dụng version cùng transaction. `main` tại `b5dc95fe` ở v6. Lượt `4 → 5` đã vào main qua SP-041 và `5 → 6` qua SP-026. Checkpoint chờ lượt schema riêng sau hai lượt bàn giao cho Nghị. [Thứ tự analytics](https://github.com/nigPeter2503/Social_Pilot/pull/119#issuecomment-7489400830)

| Bảng | Cột chính | Khóa |
|---|---|---|
| `ai_pipeline_session` | `session_id`, `brief_id`, `brief_fingerprint`, `revision`, `updated_at` | PK `session_id` |
| `ai_pipeline_branch` | `session_id`, `channel_id`, `platform`, `connection_revision`, `status`, `failed_step`, `rule_check_v1` | PK (`session_id`, `channel_id`), FK session ON DELETE CASCADE |
| `ai_pipeline_stage` | `session_id`, `channel_id`, `step_id`, `status`, `attempt`, `request_id`, `text`, `rejection`, `block`, `error_code`, `budget_stopped`, `started_at`, `finished_at` | PK (`session_id`, `channel_id`, `step_id`), FK branch ON DELETE CASCADE |

- Ghi cả snapshot trong một transaction, kiểm tra brief/kênh còn hợp lệ và guard `revision` bằng `UPDATE … WHERE revision < :new`. Xóa checkpoint khi brief bị xóa hoặc dọn nhánh theo revision lúc kênh bị ngắt.
- `request_id` tra usage và quyết toán trong `ai_ledger.db`. Nếu thiếu bản ghi ledger, giữ trạng thái chi phí chưa xác định.
- `rule_check_v1` dùng định dạng có phiên bản, giữ đủ verdict, modelIssues, localIssues và unknownLinks để dựng lại cùng kết quả.
- Giữ checkpoint `TEXT_READY` đến khi việc áp dụng version được xác nhận bền hoặc có chính sách retention đã chốt. Lượt xóa phải lưu tombstone để chặn ghi muộn.
- Không lưu key, token, prompt đầy đủ hay response gốc.

## 8. Danh sách test recovery

| Ca | Trạng thái | Bằng chứng |
|---|---|---|
| Stage RUNNING → INTERRUPTED, giữ requestId/text/attempt, không có settlement | PASS (unit) | `CheckpointPolicyTest.runningStageBecomesInterruptedAndKeepsItsRequestAndText` |
| Branch đã xong không đổi | PASS (unit) | `CheckpointPolicyTest.finishedBranchesAreUntouched` |
| Branch đã lên lịch nhưng chưa chạy → INTERRUPTED ở OUTLINE | PASS (unit) | `CheckpointPolicyTest.branchScheduledButNotStartedIsInterruptedAtItsFirstTextStage` |
| Guard revision: STALE / OTHER_SESSION | PASS (unit) | `CheckpointPolicyTest.writeGuardAcceptsOnlyNewerRevisionsOfTheSameSession`, `ChannelPipelineTest.storeDropsLateWritesAndForgetsDisconnectedChannels` |
| Mismatch brief/kênh/connection revision | PASS (unit) | `CheckpointPolicyTest.mismatchDetectsBriefTargetAndConnectionChanges`, `ChannelPipelineTest.restoreRefusesACheckpointBoundToAnOldConnection` |
| Brief sửa cùng ID bị từ chối trước khi đổi checkpoint, phát event hay reserve | PASS (unit) | `ChannelPipelineTest.restoreRejectsEditedBriefWithTheSameIdBeforeChangingTheCheckpoint` |
| Đổi ngôn ngữ, loại nguồn, nội dung nguồn, thứ tự hoặc thiếu fingerprint | PASS (unit) | `CheckpointPolicyTest.briefFingerprintIncludesContentLanguageAndTheTypeAndOrderOfSources` |
| Ngắt kênh dọn branch, giữ nhánh còn lại và kết nối mới | PASS (unit) | `ChannelPipelineTest.cancellationCallbackCannotRestoreADisconnectedCheckpoint`, `ChannelPipelineTest.disconnectKeepsTheOtherBranchNextRevisionAndAllowsReconnect` |
| Từ chối checkpoint cũ và chỉ nhận một lượt restore đồng thời từ cùng revision | PASS (unit) | `ChannelPipelineTest.staleCheckpointCannotRestoreCompletedStagesForRetry`, `ChannelPipelineTest.concurrentRecoveryClaimsFromTheSameRevisionHaveOneWinner` |
| Writer từ chối ghi, pipeline vẫn hoàn tất và observer vẫn nhận trạng thái | PASS (unit) | `ChannelPipelineTest.checkpointWriterFailureDoesNotLeaveAnAsyncStageRunning` |
| Checkpoint ở thay đổi cấu trúc, đoạn đầu và sau ngưỡng tích lũy | PASS (unit) | `ChannelPipelineTest.checkpointsFirstPartialAndBatchesLaterChunksWithoutSkippingUiUpdates` |
| Nhận đoạn từ gateway, mở lại DB trước terminal và phục hồi đúng requestId | PASS (emulator, fixture) | `RoomCheckpointDeviceTest.pipelineStreamPersistsPartialBeforeTerminalAndRestoresWithoutAnotherCall` |
| Restore không gửi, không reserve; retry dùng requestId mới, giữ outline | PASS (unit, fake provider qua gateway thật) | `ChannelPipelineTest.restoreAfterProcessDeathSendsNothingAndRetryUsesANewRequest` |
| Store Room thử: ghi/đọc/guard và rollback trong transaction | PASS (emulator) | `RoomCheckpointDeviceTest`, DB file riêng thuộc APK test |
| Đọc lại DB thử và gói sáu bước sau khi dừng tiến trình | PASS (emulator, fixture) | `restorePackageAndUncertainAttemptAcrossProcesses` có lượt seed, `am force-stop` và lượt recover với PID khác. |
| Process death thật (`am force-stop` khi đang stream) rồi mở lại app | PASS (emulator, provider fixture) | [Hồ sơ ngày 25/12](evidence/sp-033-034-room-v10-2026-12-25.md) |
| Tạo lại Activity khi hai nhánh còn chờ xử lý giữ cùng session | PASS (emulator, fixture) | `AgentRunLifecycleDeviceTest` kiểm tra cùng ViewModel, sessionId và số tác vụ đã xếp hàng, rồi hủy và thử lại riêng Facebook. Xoay khi provider thật đang stream còn NOT_RUN. |
| Ledger `UNCERTAIN` khớp stage `INTERRUPTED` cùng requestId sau mở lại DB | PASS (emulator, hai DB thử) | `reopenedCheckpointAndLedgerCorrelateTheSameInterruptedAttempt`. Ca production khi app khởi động lại còn NOT_RUN. |
| Retry độc lập từng kênh sau restore với hai kênh | PASS (emulator, provider fixture) | Nút thử lại trên màn hình, `AppDatabase` và ledger của app. [Hồ sơ ngày 26/12](evidence/sp-033-034-retry-privacy-2026-12-26.md) |
| Ngắt kênh gọi `forgetChannel` của store checkpoint production | NOT_RUN | SP-024 đã có hook và store thử đã qua ca dọn theo revision. Chờ nối store production. |

Không dùng evidence prototype SP-017 thay cho các ca NOT_RUN.

## 9. Ngoài phạm vi 2h (10h còn lại của #35)

Store Room production và migration, khôi phục lúc khởi động và kiểm thử xuyên sáu bước qua UI sau process death vẫn thuộc phần tiếp theo của #35. Runtime hiện tại dùng kiểm tra revision hiện có khi hiển thị và khi thao tác từng nhánh.

## 10. Giữ phiên khi tạo lại Activity

Màn hình chạy AI mở từ brief đã có target. Người dùng nhấn bắt đầu để tải brief và kiểm tra revision của kết nối. ViewModel gọi pipeline một lần cho mỗi lượt mở màn hình, hiển thị snapshot theo revision và chuyển nút hủy/thử lại đến đúng channelId. Hệ thống giải phóng ViewModel khi rời màn hình sẽ hủy các nhánh còn chạy. Sau khi tiến trình bị dừng, phiên mới chờ thao tác bắt đầu.

Ngày 30/11/2026, Đạt chạy trên Windows 11 build 26200, JDK 21.0.10, Gradle 8.13, AGP 8.13.2 và compile SDK 36, trên bản thay đổi SP-033 từ `5fec758`. `assembleDebug`, `testDebugUnitTest` (533 ca), `lintDebug` và `assembleDebugAndroidTest` đạt. `AgentRunLifecycleDeviceTest` đạt 1/1 trên emulator API 37 x86_64. Fixture dùng pipeline thật với hàng đợi kiểm soát và gateway khóa dispatch, vì vậy phép thử không phát sinh gọi provider hoặc chi phí. Room, process death và đóng gói sang editor là các phép thử còn lại.

## 11. Kiểm chứng checkpoint bằng DB thử

`CheckpointTestDatabase` dùng một file Room v1 riêng trong `androidTest`. File chứa session có JSON phiên bản 1, dấu xóa theo session và revision đã ngắt theo channel. Payload lưu scope, fingerprint, revision, trạng thái, bước, attempt, requestId, phần văn bản đã checkpoint và kết quả rà quy tắc. Ledger là nguồn quyết toán qua requestId. Store thử kiểm chính sách và ghi trong một transaction. Lượt claim dùng snapshot mới nhất từ DB, kiểm scope trước khi cập nhật và chỉ một caller thắng khi hai kết nối cùng claim một revision.

Ngày 01/12/2026, Đạt kiểm trên cây SP-033 xuất phát từ `6229ac5`, cùng môi trường Windows/JDK/SDK ở trên và Room 2.8.5. Build, lint và 533 unit test đạt. Instrumentation thực chạy trên emulator API 37 x86_64, đạt 7/7 ca Room và 1/1 ca Activity. Bảy ca Room phủ mở lại file, giữ partial và nhánh đã xong, restore không chọn provider, mismatch brief/revision, claim đồng thời, dọn theo revision và chống callback muộn, rollback SQLite khi đang dọn, codec lỗi và đối chiếu khoản `UNCERTAIN` trong một file ledger thử riêng. Khoản giữ 25 micros của fixture được giữ sau recovery.

```powershell
.\gradlew.bat --offline :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest
adb -s emulator-5564 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5564 install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s emulator-5564 shell am instrument -w -e class 'com.socialpilot.app.data.ai.pipeline.RoomCheckpointDeviceTest,com.socialpilot.app.ui.AgentRunLifecycleDeviceTest' com.socialpilot.app.test/androidx.test.runner.AndroidJUnitRunner
```

Store thử chạy I/O đồng bộ trên worker của phép thử. Khi nối production cần writer tuần tự ngoài session lock, tích hợp hook ngắt kênh, xử lý checkpoint khi app khởi động và mở rộng codec để giữ dữ liệu ảnh/gói từ SP-031. Ca process death thật của app, migration production và nhận gói trong editor giữ `NOT_RUN`.

## 12. Hiển thị tiến độ trực tiếp khi stream

Review trên #120 chỉ ra rằng ViewModel đọc lại snapshot mới nhất cho mỗi callback. Khi chunk và terminal cùng nằm trong hàng đợi main thread, UI có thể bỏ qua snapshot RUNNING. ViewModel nhận đúng dữ liệu của từng revision theo thứ tự, đồng thời kiểm lại các kênh còn hiệu lực trước khi render. Mỗi kênh hiển thị tên bước hiện tại hoặc bước đã lỗi bằng tài nguyên VI/EN.

`AgentRunLifecycleDeviceTest.renderedStreamSurvivesRecreationAndQueuedTerminalDoesNotSkipRunningText` tái hiện trên `cf44962`: ca test thấy đoạn đầu trước khi kết thúc, nhưng thiếu trạng thái RUNNING chứa cả hai đoạn khi worker đã phát terminal. Trên bản sửa, ca test thấy cả hai cập nhật đúng thứ tự, tạo lại Activity giữa stream vẫn giữ sessionId và chỉ có một dispatch fixture. Chạy cùng lớp Room checkpoint trên emulator API 37, Windows 11 build 26200, JDK 21.0.10, Gradle 8.13, AGP 8.13.2 và compile SDK 36. Stream đi qua gateway và ledger thật trên DB thử, với provider điều khiển trong test.

## 13. Phục hồi gói và ledger qua hai tiến trình thử

Ngày 08/12/2026, Đạt kiểm trên cây SP-033 từ [`b5dc95fe`](https://github.com/nigPeter2503/Social_Pilot/commit/b5dc95fee71c52e07222c64a8a8c05cc401e19b1). Windows 11 build 26300, JDK 21.0.10, Gradle 8.13, AGP 8.13.2, compile SDK 36 và Room 2.8.5. Bốn tác vụ Gradle ở mục 11 đạt, gồm 749 unit test và lint 0 lỗi, 73 cảnh báo. Trên emulator SocialPilotUiSmoke API 37 x86_64, 7 ca Room thông thường và 2 ca tái tạo Activity đạt. Hai ca SP-031 bàn giao gói sang DAO cũng đạt riêng.

Lượt `seed` lưu checkpoint sáu bước, ledger giữ 25 micros cho `DRAFT` Facebook đã đánh dấu dispatch, và PNG template Instagram đã hoàn tất. Lượt `recover` đọc hai file Room sau khi `am force-stop` package thử. Runner ghi PID `10091` và `10142` từ hai lượt đạt. Facebook giữ đúng `requestId`, attempt và partial text, chuyển sang `INTERRUPTED`. Ledger có một dòng `UNCERTAIN`, giữ nguyên 25 micros. Snapshot tăng revision, lần ghi từ revision cũ bị từ chối. Instagram vẫn có gói cùng scope với caption và PNG đọc được ở 1080×1350. Executor thử chỉ xếp một tác vụ báo snapshot cho observer. Tác vụ AI và lựa chọn provider đều bằng 0. Executor ứng dụng gốc ở `AppContainer.io` có bốn luồng.

Sau khi cài hai APK như mục 11, chạy trên emulator thử. Hai lượt dùng chung UUID, chỉ chạy `recover` sau khi `seed` báo `OK (1 test)`. Lấy PID từ dòng `sp033Pid=` của lượt `seed`.

```powershell
$case = 'com.socialpilot.app.data.ai.pipeline.RoomCheckpointDeviceTest#restorePackageAndUncertainAttemptAcrossProcesses'
$runner = 'com.socialpilot.app.test/androidx.test.runner.AndroidJUnitRunner'
$fixture = [Guid]::NewGuid().ToString()
adb -s emulator-5564 shell am instrument -w -e class $case -e sp033Phase seed -e sp033Fixture $fixture $runner
$seedPid = Read-Host 'PID sp033Pid tu luot seed'
adb -s emulator-5564 shell am force-stop com.socialpilot.app
adb -s emulator-5564 shell am instrument -w -e class $case -e sp033Phase recover -e sp033Fixture $fixture -e sp033SeedPid $seedPid $runner
```

Ca trên tạo snapshot thử với Facebook còn `RUNNING` và Instagram đã hoàn tất trước khi tiến trình dừng. Chạy restore trực tiếp qua service và adapter thử. Các mục `NOT_RUN` ở production gồm migration, load/claim khi khởi động UI, kill giữa stream thật và retry hai kênh qua UI sau restore. Các mục này cần nối store production, giữ lượt schema analytics đã giao và kiểm lại trên revision tích hợp.

## 14. Lưu đoạn văn bản đang stream

Ngày 11/12/2026, trên nhánh phát triển từ `6939a62a`, unit test nhận đủ bốn cập nhật đúng thứ tự, hai checkpoint khi đang stream và toàn bộ văn bản ở terminal. Trên emulator API 37 x86_64, ca mới gửi hai delta từ provider fixture qua gateway thật. UI snapshot có cả hai đoạn. Room thử đọc lại đoạn đầu cùng `requestId` sau khi đóng và mở file trước terminal. Restore trả `INTERRUPTED`, giữ khoản `UNCERTAIN` và không chọn hoặc gọi provider mới. Ca seed/force-stop/recover ở mục 13 cũng chạy lại đạt ở hai PID.

Lượt này dùng Windows build 26300, JDK 21.0.10, Gradle 8.13, AGP 8.13.2 và SDK 36. Bốn tác vụ ở mục 11 đạt, gồm 782 unit test và lint 0 lỗi, 73 cảnh báo. Build production hiện dùng Room v7 sau #119. Lượt Room 7 → 8 còn ở #127 của Nghị. Writer production, slot migration checkpoint và khôi phục qua UI vẫn chờ tích hợp.

## 15. Nối store vào AppDatabase v10

Ngày 25/12/2026, SP-033 và SP-034 nối `RoomAgentStore` vào `AppDatabase` tại [`40b8b2d3`](https://github.com/nigPeter2503/Social_Pilot/commit/40b8b2d37f58f8a9a9c9e104b929dcb8a6ec6d8b). Lượt 9 → 10 đi sau lượt 8 → 9 của SP-026 ở #166. Bảng, cách xóa và mốc ngắt kênh ghi trong [Room contract](room-schema-contract.md#sp-033-và-sp-034--lượt-910-cho-phiên-agent). Kết quả chạy, gồm ca dừng tiến trình giữa stream, nằm trong [hồ sơ kiểm chứng](evidence/sp-033-034-room-v10-2026-12-25.md).

Kênh cần kết nối lại vẫn giữ phiên đã lưu, nhưng màn hình chỉ mở lại phiên khi kênh có credential đọc được. Retry từng kênh qua UI sau khi khôi phục đã đạt với provider fixture, xem [hồ sơ ngày 26/12](evidence/sp-033-034-retry-privacy-2026-12-26.md). Stream từ provider thật giữ `NOT_RUN`.
