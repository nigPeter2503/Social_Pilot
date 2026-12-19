# 02 · Inbox offline

AVD `Tv4QA36` (`emulator-5584`), API36, airplane mode bật, Wi‑Fi tắt. Hai bản đều là 0.1.0/1. [Receipt JSON](inbox-receipt.json) ghi SHA-256 của APK/test APK và signer.

| Nguồn / fixture | Mong đợi | Kết quả |
|---|---|---|
| main `1ee8e2c`, `com.socialpilot.app` | Từ Main mở được Inbox. Lọc toàn bộ theo trạng thái ALL/HANDLED/UNHANDLED lần lượt 4/2/2, và IG + bài theo ba trạng thái lần lượt 2/1/1 | Đạt kiểm tra ID chính xác, ma trận UI VI/EN và loại scope cũ |
| main `1ee8e2c`, Room và UI sau force-stop gói trên AVD | PID mới, giữ kênh/bài/UNHANDLED, đọc lại 4 row. Timestamp fixture complete=123 ms, attempt=200 ms | Đạt cả seed và resume, PID 2544 → 2610 |
| #149 `e0ced4f`, `com.socialpilot.app.qa.tv4sp043` | FB r1 + bài + HANDLED có 1 row. Chuyển IG r2 + bài + UNHANDLED có 1 row, gồm đúng comment trùng ID giữa hai kênh. IG r1 đã nghỉ bị loại | Đạt. Composer nhận IG r2, account `qa-account-ig`, post `qa-post-ig-2`, root `same-comment`, không có parent ID, không có authority để gợi ý hoặc duyệt |

Main có 12 lượt thực thi (8 cơ bản, 2 seed, 2 resume). #149 có 2 ca với một probe bổ sung đi từ Main qua Inbox thật rồi bấm row để mở composer. Probe dùng Room của app cùng repository mô phỏng và đếm 0 lần gọi provider. Lượt chạy có 0 thao tác refresh và 0 send. Test Room trên main dùng provider canh gác sẽ fail nếu bị gọi và ca reattach kiểm không gắn refresh. Tuyến điều hướng main không có bộ đếm dispatch toàn app. [Log main](main-api36.txt) · [Log #149](composer-api36.txt)

## Chạy lại probe #149

Từ thư mục `android` của checkout #149, build với suffix riêng và cài cả hai APK vào AVD QA API36 mới. Gán `$qaSerial` cho serial của AVD QA đã ở chế độ offline. Probe chỉ dùng package `com.socialpilot.app.qa.tv4sp043`. Log ghi HEAD gốc vì lượt kiểm chạy từ checkout detached cùng probe trong commit chứa hồ sơ này.

```powershell
.\gradlew.bat --offline "-PsocialpilotQaSuffix=.qa.tv4sp043" :app:assembleDebug :app:assembleDebugAndroidTest
adb -s $qaSerial install -r -t app/build/outputs/apk/debug/app-debug.apk
adb -s $qaSerial install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s $qaSerial shell am instrument -w -r -e class "com.socialpilot.app.ui.inbox.InboxScopeComposerFixtureTest,com.socialpilot.app.feature.ComposerUiDeviceTest" com.socialpilot.app.qa.tv4sp043.test/androidx.test.runner.AndroidJUnitRunner
```

## B0 với cache thật · BLOCKED

Không thấy Samsung có `com.socialpilot.app.manualqa` trong phiên ADB. Minh từng báo FB Page …9474 r1 và IG account …7663 r2 mỗi kênh đọc 4 bình luận, cùng quyền reply trên hai đích đã thử. Đây là dữ liệu lịch sử của bản Samsung. [D1](https://github.com/nigPeter2503/Social_Pilot/issues/44#issuecomment-7827611873) · [D2](https://github.com/nigPeter2503/Social_Pilot/issues/45#issuecomment-7827612448)

Minh cần xác nhận đúng thiết bị và bản cài đang giữ cache, version/build cùng APK/hash/signer nếu còn hiện vật, target và revision hiện hành, số row theo từng scope và mốc last sync/attempt. Sau khi được phép quan sát, kiểm bằng UI/công cụ QA chỉ đọc ở chế độ offline, đối chiếu các số liệu theo scope. Bước GET live cần phạm vi B0 và quyền riêng đã xác nhận. [Preflight trước đó](https://github.com/nigPeter2503/Social_Pilot/blob/7792bff0f3e89b45b8eda13a37f0cd5e43a359f0/docs/evidence/sp-056/lifecycle-2026-12-18/b0-preflight.json)
