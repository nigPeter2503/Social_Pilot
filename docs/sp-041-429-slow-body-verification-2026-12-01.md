# SP-041 / PR #87: giữ Retry-After khi body HTTP 429 timeout

**Bổ sung tầng Worker sau review Minh:** [Hồi quy Retry-After 600 giây](sp-041-worker-retry-verification-2026-12-01.md) tái hiện Worker EXHAUSTED ở giây 210 và sửa cách tính ngân sách bằng lỗi fetch thực sự. Hồ sơ dưới đây vẫn là bằng chứng riêng của bản sửa adapter/coordinator tại `6174201`.

Ngày kiểm chứng: 01/12/2026 (Asia/Saigon). Base local: `30a8974`, worktree
`Social_Pilot-PR87-fix`, nhánh `fix/sp-041-pr87-retirement`.

## Nguyên nhân và sửa đổi

`CommentAdapter.run()` đã lấy status, Retry-After và thời điểm nhận header trước
khi đọc body, nhưng chỉ chịu lỗi đọc body cho HTTP 503. Với HTTP 429, IOException
thoát ra nhánh NETWORK_ERROR, làm mất deadline từ header và coordinator dùng
backoff mặc định 30 giây.

Mở rộng nhánh giữ HTTP evidence cho cả 429 và 503. Nếu đọc body thất bại, mapper
nhận body rỗng cùng status/header/thời điểm nhận ban đầu, trả PROVIDER_ERROR,
RATE_LIMITED/WAIT và retryAfterAt. Các guard connection và cancellation vẫn chạy
trước khi giao kết quả.

## Ca hồi quy

`CommentSyncTest.nextPage429WithSlowBodyPreservesRetryAfterAndResumesSameCursor`
dùng adapter, coordinator, writer và MockWebServer thật; clock/store/ownership là
fixture, không gọi Meta:

- Trang đầu lưu c1 và cursor; trang hai trả 429, Retry-After: 120, body trễ 750 ms
  so với read timeout 250 ms.
- Clock ban đầu 10000; retryAt phải là 130000. Trước sửa: **1 test, 1 failure**,
  `expected:<130000> but was:<40000>`.
- Kiểm RATE_LIMITED/WAIT, checkpoint MORE và c1 còn nguyên, chưa ghi complete.
- Tạo lại coordinator, thử tại 40000 và 129999: vẫn WAIT, không thêm HTTP và không
  đổi checkpoint.
- Tại 130000: tiếp tục đúng cursor trang hai; hợp nhất c1/c2 không trùng và chỉ
  ghi COMPLETE/lastCompleteSyncAt sau khi đọc thành công.

## Kiểm chứng sau sửa

Chạy tại `android/`, Temurin 21.0.13+9, SDK 36, Gradle Wrapper 8.13:

```powershell
.\gradlew.bat --offline --no-daemon --console=plain --max-workers=2 :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Kết quả: **BUILD SUCCESSFUL**; **725/725 JVM test**, 0 failure/error/skip;
`CommentSyncTest` **30/30**, gồm ca hồi quy mới. Build APK đạt, lint **0 lỗi,
17 cảnh báo**; `git diff --check` đạt.

Báo cáo local: [JVM](../android/app/build/reports/tests/testDebugUnitTest/index.html),
[CommentSync XML](../android/app/build/test-results/testDebugUnitTest/TEST-com.socialpilot.app.data.remote.social.CommentSyncTest.xml),
[lint](../android/app/build/reports/lint-results-debug.html).
Không chạy instrumentation hoặc Meta live trong lượt sửa nhánh HTTP này.
