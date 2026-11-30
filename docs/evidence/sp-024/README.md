# Bằng chứng kiểm thử SP-024

[Issue #26](https://github.com/nigPeter2503/Social_Pilot/issues/26) · [PR #108](https://github.com/nigPeter2503/Social_Pilot/pull/108)

Ngày 27/11/2026, chạy trên AVD `sp024_api36` (Android API 36, x86_64, ngôn ngữ VI) với mã và bộ kiểm thử tại `b736181b6c6d635e0d46230f01b6e77124a8b8d0`. Tài khoản Facebook Page và Instagram là dữ liệu giả. Các ca dùng điểm chặn Graph kiểm thử và không gửi bài thật.

| Ca | Kết quả |
|---|---|
| Đóng hộp thoại bằng Hủy | Hai kênh giữ nguyên credential. |
| Xác nhận ngắt Instagram khi Facebook Page còn kết nối | Credential Instagram không còn dùng được. Facebook Page vẫn kết nối. Mở lại màn hình vẫn thấy đúng hai trạng thái. |
| Mở lại Room sau khi ngắt | Kênh B và bản nháp còn nguyên. Kết quả OAuth cũ không khôi phục kênh A. |
| Kết nối lại khi lượt dọn còn dang dở | App chặn kết nối lại khi lượt dọn vẫn lỗi. Sau khi thử lại và dọn thành công, kết nối mới dùng revision cao hơn. |
| Xóa ngay dấu vết | Dấu vết và chi tiết gửi cũ được dọn. Kết nối lại vẫn yêu cầu người dùng kiểm tra bài. |
| Dấu vết chạm mốc 30 ngày | Ngay trước mốc, phiên bản cũ vẫn bị chặn. Tại mốc, cả dọn lúc mở app và dọn lúc bấm đăng đều xóa dấu vết, yêu cầu xác nhận lại và chặn Graph trong lúc chờ. |

**Kết quả chạy:** 31/31 ca trên emulator. Build Android, 283 unit test, lint và build APK kiểm thử đạt. Các điểm tích hợp queue production, sync/auto-reply, editor/ảnh và checkpoint Room được kiểm lại trong SP-052 khi đủ đầu vào.

## Ảnh UI

- [Hộp thoại xác nhận, có tùy chọn xóa ngay dấu vết](confirm-disconnect.png)
- [Sau khi ngắt Instagram, Facebook Page vẫn kết nối](after-disconnect.png)


## Sửa review PR #108 ngày 29/11/2026

Mã Android và fixture được kiểm tại `61250fa6e28fa0b45071d26749bdcf78a1dbc78d`, từ baseline `c3e0687`. Chạy Android Gradle Wrapper offline với `:app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest :app:connectedDebugAndroidTest` trên AVD `sp024_api36`, x86_64. Build APK, lint và 285/285 JVM đạt. Báo cáo XML instrumentation ghi 63 ca, gồm 61 đạt, 2 bỏ qua theo điều kiện test và 0 lỗi. Hai ca bỏ qua là `coldActivityShowsInstagramReconnectInVietnameseAndEnglish` và `reconcilePermissionIsShownInVietnameseAndEnglishWithoutClearingApproval`.

| Blocker | Fixture và kết quả |
| --- | --- |
| B1 | Hai ca TTL trong `ChannelRepositoryDeviceTest` giữ yêu cầu hiện hành khi gửi lại xác nhận lấy ở T−1. Publish tại ranh giới bị chặn và fixture sẽ fail nếu có request Graph. |
| B2 | `recoveryAndRetirementConvergeInEitherOrder` và `recoveryAndCleanupConvergeOnRoom` chạy cả hai thứ tự và đọc state sau recovery. A giữ 120 µUSD, tổng với B là 125 µUSD. |
| B3 | `latePublishResponseCannotUpdateAttemptWhileCleanupIsPending` giữ response bằng latch. Sau commit ngắt, repo trả CANCELLED, attempt gốc giữ nguyên và có đúng một POST ban đầu. Sau retry, attempt gốc biến mất và tombstone loại container ID cùng post ID đến muộn. Ca đối soát permalink qua reconnect trong bộ hiện có vẫn đạt. |
| B4 | `retiredChannelDropsLateContentBeforeCancellationAndKeepsOtherBranch` đưa delta và terminal tới sau khi fixture đổi hiệu lực revision, trước hook hủy. Observer và snapshot không chứa A, nhánh B hoàn tất, A chỉ chuẩn bị Outline và khoản đã gửi được quyết toán một lần. |

API 37 và fixture của reviewer chưa chạy lại. B1 được kiểm ở repository với clock điều khiển, còn ca đổi session qua hộp thoại và ca TTL trôi trong lúc tạo container chưa có kiểm thử riêng. B4 kiểm thứ tự ở gateway và pipeline bằng tín hiệu revision điều khiển, còn ca mở cửa sổ bằng commit Room thật và trì hoãn hàng đợi giao snapshot cần phép thử tích hợp riêng. Nghiệm thu F1.B4 trên bản tích hợp giữ ở SP-052.

### Bổ sung hai ca B1 và kiểm Room cho B4

Chạy lại toàn bộ gate Android trên AVD API 36. Build APK, lint, build APK instrumentation và 285 JVM đạt. Instrumentation có 66 ca, gồm 64 đạt, 2 bỏ qua theo điều kiện test và 0 lỗi.

- `openConfirmationCannotAcknowledgeAfterSessionChanges` mở hộp thoại thật, kết nối lại cùng tài khoản với revision mới, bấm xác nhận cũ rồi đọc marker. Marker còn nguyên cho đến khi xác nhận đúng session mới.
- `expiryDuringContainerCreationBlocksPublishUntilFreshConfirmation` đẩy clock qua mốc TTL trong phản hồi tạo container. Trước xác nhận mới có 0 POST `/media_publish` và attempt chưa gửi đã được dọn. Sau xác nhận hợp lệ có đúng một POST và đọc được permalink.
- `queuedPipelineSnapshotDropsRetiredBranchBeforeCleanupRuns` giữ snapshot A/B trong hàng đợi. Hook xác nhận Room đã commit ngắt A rồi mới giao snapshot. Observer và `Session.snapshot()` loại A và giữ B. Ca này bổ sung cho fixture JVM kiểm delta, terminal và quyết toán của A đã gửi.

Main `c49676e` đã có [mapping SP-033 và đề xuất schema](../../agent-checkpoint-mapping.md), `CheckpointPolicy` và `MemoryCheckpointStore`. Wiring production vẫn dùng `CheckpointStore.NONE`. Ca B4 trên kiểm commit Room của **kết nối kênh**, còn lưu và khôi phục **checkpoint pipeline** qua Room thuộc SP-033. API 37 vẫn chưa chạy.

### Callback ảnh đến sau khi ngắt kênh

Ngày 29/11/2026, ba ca JVM mới cho template, fallback trước reserve và generated đều nhận `READY` trên mã gốc `ef398684`. Các ca giữ kết quả đọc revision sau khi file đã được lưu, ngắt A, chạy hook rồi kết nối lại trước khi cho job tiếp tục. Với bản sửa, cả ba trả `CANCELLED` và xóa file của revision cũ. Kênh B và revision mới của A vẫn nhận file, và ảnh đã sinh được quyết toán đúng một lần.

Ca `imageDeliveryRejectsRoomRevisionEvenWhenCleanupIsDeferred` dùng Room, Keystore và bộ render template trên emulator. Khi Room đã commit ngắt A và hook cleanup báo cần thử lại, điểm chốt giao ảnh trả `STALE`, xóa file vừa lưu và giữ credential của B.

Chạy Gradle Wrapper offline từ `android/` với JDK 21.

```powershell
.\gradlew.bat --offline :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest :app:connectedDebugAndroidTest
```

Build hai APK thành công, 288/288 ca JVM đạt, lint 0 lỗi và 6 cảnh báo. Trên AVD `sp024_api36`, báo cáo XML ghi 65/67 ca đạt, 2 ca điều kiện UI bỏ qua như trên và 0 lỗi. API ảnh thật và thao tác gắn ảnh vào editor production chưa được kiểm trong lượt này. [Hợp đồng ảnh](../../ai-channel-images-contract.md#2-luồng-imageservice)

### Lỗi đọc revision khi xử lý ảnh

Tại `2a26fc3`, hai ca hồi quy mới tái hiện ngoại lệ thoát worker trước callback. Bản sửa `28ed681` trả đúng một callback `FAILED` với mã `REVISION_CHECK_FAILED` khi lookup lỗi trước dispatch hoặc trước khi lưu file. Ca thứ ba kiểm điểm chốt giao ảnh sau khi lưu. Cả ba ca bàn giao 0 ảnh và để lại 0 file. Lỗi trước dispatch không gọi provider hoặc giữ ngân sách. Lỗi sau dispatch giữ request ID, kết quả và số tiền đã quyết toán đúng một lần. [Review #108](https://github.com/nigPeter2503/Social_Pilot/pull/108#discussion_r4732940950)

Kiểm ngày 30/11/2026 trên mã `337577c` sau khi ghép `main` `2c52ee0` (SP-045). Dùng Gradle Wrapper offline với JDK 21. Android `:app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest` đạt, 425 ca JVM và lint 0 lỗi, 6 cảnh báo. Backend `test bootJar` đạt 51 ca. `git diff --check` đạt.

Trên `sp024_api36`, `:app:connectedDebugAndroidTest` chạy 72 ca, 67 đạt, 3 bỏ qua theo điều kiện và 2 lỗi `SampleRepositoryInstrumentedTest`. Lỗi `oldCheckpointCannotHideNewOrphanedJob` và `enqueueFailureKeepsPreviousCheckpointAndAllowsRetry` tái hiện trên APK chỉ có `main` `2c52ee0` khi `MetricWorkDeviceTest` chạy trước trong cùng tiến trình. `SampleRepositoryInstrumentedTest` chạy riêng trên baseline đạt 3/3. Trên `337577c`, chạy qua `adb shell am instrument` với `-e notClass com.socialpilot.app.core.MetricWorkDeviceTest`, rồi chạy lớp này riêng bằng `-e class`, cho 0 lỗi ở cả hai tiến trình. Hai ca UI yêu cầu package QA và ca metric yêu cầu hai pha restart vẫn được bỏ qua trong các lượt này.
