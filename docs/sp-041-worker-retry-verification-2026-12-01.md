# SP-041 / PR #87 — Worker chờ Retry-After dài

Ngày 01/12/2026, Asia/Saigon. Sửa nhận xét P2 của Minh trên `6174201`, tiếp tục từ head đã push `ee47146dd7741113a30f05497c92572a71ece560`. Main fetch thực tế vẫn `5fec7587b6e5687eab4673004d30a92fd18e224f`, merge-base `9991c9df48c1889f2cfd323421a073697a24cf6b`. Worktree `Social_Pilot-PR87-fix` sạch trước sửa; giữ các checkout khác.

## Tái hiện và nguyên nhân

Ca mới `CommentWorkDeviceTest.longRetryAfterSurvivesBackoffWakeupsAndAutomaticallyResumesCursor` chạy Worker thật qua WorkManager 2.10.1, `USE_TIME_BASED_SCHEDULING`, Clock/RunnableScheduler điều khiển và HTTP interceptor có nhãn fixture. Không sleep mười phút, không gọi Meta.

Clock bắt đầu 10000 ms. Trang đầu thành công và lưu cursor, trang hai trả 429/Retry-After 600 giây, deadline 610000 ms. Trên production code trước sửa, ca thất bại tại clock 220000 ms (210 giây kể từ đầu): WorkInfo FAILED, output EXHAUSTED, RATE_LIMITED, retryAt 610000, runAttemptCount 4. Chỉ hai GET đã xảy ra: trang đầu và 429 trang hai. Đây là tái hiện trên emulator API23, không còn là kết luận chỉ từ mã.

Coordinator đã giữ đúng deadline/cursor; Worker dùng `getRunAttemptCount()` làm giới hạn bốn lượt nên tính cả các lượt chỉ quan sát WAIT. Ca harness đầu tiên thiếu việc khai báo lại network constraint sau mỗi lần chạy của TestScheduler; đã sửa theo contract thư viện trước khi ghi kết quả RED nói trên.

## Sửa đổi và giới hạn

- Worker không dùng số lần WorkManager đánh thức làm ngân sách lỗi. WAIT/OFFLINE trả retry để WorkManager hẹn lại, không giữ thread ngủ chờ Meta.
- Coordinator giới hạn background `resume` bằng `CommentAttempt.transientFailures` đã lưu cùng query/checkpoint: tối đa bốn lỗi tải liên tiếp trước khi trả FAILED/EXHAUSTED. WAIT trước deadline và OFFLINE không tăng bộ đếm. Không thay schema, Work Data hay nguồn quyền/revision.
- Một trang commit thành công xóa bộ đếm lỗi liên tiếp theo writer hiện có. Foreground refresh vẫn có thể thử phục hồi sau hạn; Worker mới dùng cùng checkpoint tiếp tục chịu ngân sách lỗi đã lưu cho đến khi có tiến triển.
- WorkManager vẫn dùng exponential backoff 30 giây. Deadline là thời điểm sớm nhất được phép HTTP, không phải cam kết chạy đúng giây 600. Trong ca deterministic, các lượt chờ ở giây 30/90/210/450 không phát HTTP; lần hẹn tiếp theo ở giây 930 tự tiếp tục đúng cursor và COMPLETE, không enqueue/refresh thủ công. [Android: retry và backoff](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work#retry_backoff).

## Ca kiểm chứng

- Ca WorkManager ở trên kiểm nextScheduleTime thực, deadline 600 giây, checkpoint MORE/trang đầu, không HTTP trước hạn, cùng work ID tiếp tục cursor mã hóa ở lượt hẹn sau hạn, dedupe hai ID và chỉ ghi lastCompleteSyncAt khi terminal thành công.
- `CommentWorkDeviceTest.retryBudgetCountsActualFailuresAcrossWorkerRecreation`: dựng lại Worker với runAttemptCount lớn hơn bốn, chờ trước hạn không tăng GET; bốn lỗi HTTP thực sự rồi EXHAUSTED, không request thứ năm.
- `CommentSyncTest.workerBudgetCountsFailedFetchesAndManualRefreshCanRecover`: adapter/MockWebServer thật, coordinator dựng lại, nhiều lượt chờ, bốn 429 thực sự, kiểm foreground refresh vẫn phục hồi được.

**PASS mới:** Android **732/732 JVM** trong 48 suite, 0 fail/error/skip; assembleDebug/assembleDebugAndroidTest đạt, lint **0 lỗi/17 cảnh báo**. Trên mỗi API23 và API36: **5 Worker + 9 production Room = 14 test PASS**, tổng **28**; không tính lần RED vào PASS. Ca restart nhiều process riêng không chạy lại trong lượt này; Room reopen/Worker recovery trong 9 test có chạy.

Kết quả và hash source/APK được ghi trong [evidence](evidence/sp-041-worker-retry-2026-12-01-results.json), kèm [log API23](evidence/sp-041-worker-retry-2026-12-01-api23.txt), [API36](evidence/sp-041-worker-retry-2026-12-01-api36.txt), [build](evidence/sp-041-worker-retry-2026-12-01-build.txt) và [RED](evidence/sp-041-worker-retry-2026-12-01-red.txt). Không đổi backend/schema/migration; không chạy lại live Meta. Hai lượt live trước đó thuộc source/hashes trong [hồ sơ live](sp-041-live-verification-2026-12-01.md), không gán kết quả đó cho APK mới. Grant/cache Pixel của người dùng giữ nguyên; hồi quy này chạy trên AVD fixture API23/36.

```powershell
.\gradlew.bat --offline --no-daemon --console=plain --max-workers=2 '-PdeviceTestRunner=com.socialpilot.app.core.CommentDeviceRunner' :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest
```

Thiết bị chạy từng method Worker trong process instrumentation riêng qua `com.socialpilot.app.test/com.socialpilot.app.core.CommentDeviceRunner`. Đây là kiểm Worker/Room chọn lọc; không báo toàn bộ instrumentation của repo hoặc nghiệm thu provider mới.
