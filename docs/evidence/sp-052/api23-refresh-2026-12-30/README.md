# Refresh regression chạy trên minSdk23

Tôi sửa phần tương thích của test `failedFollowerProbeKeepsAlreadyQueuedPostRefreshInCompletion`, source `2e5b9b4491c14339e6b427756bdd24edc133ead9`, base main `135ebfc4`. Chỉ đổi androidTest, không đổi production, dependency hoặc minSdk.

Ở head191 `8fbff6a3`, test dùng CompletableFuture và thất bại trên API23 trước assertion với NoClassDefFoundError; cùng APK đạt trên API36. [Log lịch sử giữ nguyên trong #217](https://github.com/nigPeter2503/Social_Pilot/blob/a3593b89b9db1faca2565a0045677d453f7d8e9e/docs/evidence/sp-058/qa-2026-12-30/reviews/191/review-refresh-api23.txt).

Hai callback dùng ArrayBlockingQueue dung lượng1, offer không chặn và poll timeout10giây. Giữ kiểm post verification, job bài đã xếp, follower failure RETRYABLE và completion count1. Không nới assertion hoặc bỏ qua ca cũ.

[Wrapper](build.txt): assembleDebug/assembleDebugAndroidTest/testDebugUnitTest/lintDebug đạt; **1154 JVM,0 fail/error/skip**. [API23](device-api23.txt): **29 PASS,0 fail/skip** (PublishedPostMetricBinding18/InitialFollowerRecovery9/AnalyticsRefresh2). Gói `com.socialpilot.app.qa.thienapi23`, dữ liệu/provider fixture, không gọi Meta/AI thật. [APK hash đầu ra](apk-hashes.json), [signer](signer.txt), [APK cài pullback hash MATCH](installed-hash.json).

Đây là sửa test và QA fixture, không thay receipt Inbox/Goal/Report/Reply trên APK đích hay commonRC. Tôi đã kiểm #217 CI4/4xanh; bàn giao mới từ Nghị/Minh và thiết bị thật vẫn chưa có lúc rà ngày30/12 lúc23:33GMT+7. Không đổi receipt cũ hoặc nâng acceptance.
