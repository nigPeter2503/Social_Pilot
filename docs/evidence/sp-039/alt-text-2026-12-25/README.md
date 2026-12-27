# SP-039 — Mô tả ảnh theo phiên bản

Tôi kiểm source `7670cc80` trên emulator API 23, package QA `com.socialpilot.app.sp047qa`. Build app/APK kiểm thử, 936 unit test và lint đạt.

- [35/35 ca tích hợp](integration-api23.txt) gồm 7 ca AltTextDeviceTest, 14 ca sửa AI, 6 ca lịch sử và 8 ca VersionMediaStore.
- [Lưu mô tả khi offline](seed-api23.txt) đạt 1/1. Host force-stop package trước [pha mở lại](verify-api23.txt), đạt 1/1 và đọc đúng mô tả, đủ hai version.
- [Ảnh giao diện sau lưu](image-description-api23.png) dùng PNG màu xanh 2×2 làm fixture.

Luồng kiểm đi qua nút Mô tả ảnh trong editor, nhập và sửa mô tả, lưu thành phiên bản mới chưa duyệt. Sửa caption giữ mô tả, khôi phục giữ mô tả của ảnh cũ và yêu cầu duyệt lại. Xóa mô tả giữ bản trước. Gợi ý đến sau khi current version đổi hoặc bị hủy không ghi dữ liệu. Ảnh bị đổi byte dưới cùng ref thì restore bị từ chối và giữ approval hiện hành. Gợi ý qua provider fixture có ghi usage vào ledger kiểm thử.

Dịch vụ chữ chỉ viết lại mô tả người dùng cung cấp. Người dùng xem gợi ý, chọn dùng rồi tự lưu. Khả năng gửi alt text lên kênh đang ở trạng thái chưa xác nhận và được hiển thị trên màn hình.

## Dựng lại

Nhánh này ghép #131 tại `603988b4` và kho v11 của #169 tại `b335819e`, gồm agent v10 từ #158. Thứ tự release theo các PR phụ thuộc. Dùng checkout của PR giao diện để chạy các lệnh dưới đây với JDK/Android SDK của repo.

Chạy từ thư mục gốc repo, chọn serial emulator từ `adb devices`.

```powershell
$serial = 'emulator-5554'
Push-Location android
.\gradlew.bat -I ../docs/evidence/sp-039/alt-text-2026-12-25/qa.init.gradle :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :app:lintDebug
Pop-Location
adb -s $serial install -r android/app/build/outputs/apk/debug/app-debug.apk
adb -s $serial install -r android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
$class = 'com.socialpilot.app.ui.AltTextDeviceTest'
$runner = 'com.socialpilot.app.sp047qa.test/androidx.test.runner.AndroidJUnitRunner'
$methods = @(
    'descriptionCreatesUnapprovedVersionAndSurvivesTextEditAndRestore',
    'editorOpensDescriptionAndShowsUnconfirmedChannelDelivery',
    'changedCurrentVersionDoesNotAcceptSuggestedDescription',
    'suggestionRequiresAcceptanceAndSaveBeforeChangingRoom',
    'changedImageBytesDoNotRestoreAnOldDescriptionOrRemoveApproval',
    'cancelledSuggestionKeepsTheTypedDraftAndApproval',
    'clearingDescriptionKeepsTheOldVersionAndRequiresApprovalAgain'
)
$selection = ($methods | ForEach-Object { "$class#$_" }) -join ','
$selection += ',com.socialpilot.app.ui.AiTextEditDeviceTest,com.socialpilot.app.ui.EditorHistoryInstrumentedTest,com.socialpilot.app.data.repository.VersionMediaStoreDeviceTest'
adb -s $serial shell am instrument -w -e class $selection $runner
adb -s $serial shell svc wifi disable
adb -s $serial shell svc data disable
adb -s $serial shell am instrument -w -e class "$class#savedDescriptionSurvivesProcessRestart" -e altPhase seed $runner
adb -s $serial shell am force-stop com.socialpilot.app.sp047qa
adb -s $serial shell am instrument -w -e class "$class#savedDescriptionSurvivesProcessRestart" -e altPhase verify $runner
```

Bật lại Wi-Fi/mobile data theo trạng thái trước lượt thử. Các ca gợi ý và sửa AI cần trạng thái mạng bật, provider/key được thay bằng fixture riêng của test. Hai pha restart dùng mạng tắt. Đây là kiểm trên AVD với dữ liệu thử. Provider thật, payload Meta, thiết bị Samsung và nghiệm thu RC tiếp tục theo ticket.
