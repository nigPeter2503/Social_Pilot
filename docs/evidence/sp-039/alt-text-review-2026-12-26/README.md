# SP039 — xử lý hai review P2 của Minh

Source sửa: `30dd642761ad91966cc7a715e8431febf198ce03`, dựa trên #170 `a4eefb5f`. Tôi kiểm tra lại bàn giao SP058 ngày 26/12; #54/#55/#60 vẫn chưa có common SHA mới ngoài QA72c31abe. Các kết quả dưới đây thuộc module candidate, không phải QA common RC.

## Thay đổi

- `AiGateway.submit(Call, Callback, Supplier<Boolean>)` mở cổng guard đã được gateway dùng nội bộ. Guard phải thread-safe, không chặn và không truy cập Room/mạng. Các call site cũ vẫn dùng guard luôn true.
- AltTextViewModel truyền generation hiện hành. Sau kiểm Room, trước worker dispatch và ở `listener.mayDispatch()` của adapter, yêu cầu đã hủy bị từ chối dù submit chưa trả handle. Khi chưa dispatch, reservation được release; không tuyên bố hủy sau dispatch là không mất phí.
- Giới hạn bản mô tả mới là 2048 UTF-16 units, cùng giá trị cho ô nhập, ViewModel, gợi ý được chấp nhận và saved state. Đây là giới hạn ứng dụng, không phải capability Meta. Gợi ý quá dài bị từ chối, giữ chữ đang gõ/version/approval. Bản saved-state cũ vượt giới hạn không được nhận lại.
- Hiển thị giới hạn qua resources VI/EN. EditText không tự lưu văn bản trong view state; ViewModel kiểm scope/version/revision/hash như trước.

## Kết quả

- Build app, 955 JVM test (0 failure/error/skip), lint đạt. Hai test gateway mới kiểm hủy khi queued và adapter kiểm guard ở ranh giới dispatch cuối. Sau sửa setup của Android test, APK test và lint đã được dựng/chạy lại.
- [API23 full](integration-api23.txt): runner `OK (44 tests)`, 43 ca thực thi đạt và 1 ca yêu cầu phase được bỏ qua (`AssumptionViolatedException`, status -4). Gồm AltTextDeviceTest, AiTextEditDeviceTest, EditorHistoryInstrumentedTest, VersionMediaStoreDeviceTest.
- Bốn ca thiết bị mới: Cancel trong provider.prepare trước khi submit trả handle; rời Activity trong lúc chọn model trước khi submit trả handle; dán 100.000 ký tự nhưng ô nhập chỉ nhận 2048, ViewModel từ chối bản vượt giới hạn và Bundle dưới 16 KiB; gợi ý AI quá dài không được dùng/lưu.
- Hai ca cancel dùng executor inline để provider có thể chạy trước khi submit trả handle. Kết quả 0 dispatch, reservation RELEASED, chi giữ 0, không tạo version và không đổi approval; bản đang gõ còn nguyên.
- Ca lưu Room qua restart chạy riêng: [seed 1/1](seed-api23.txt), host force-stop rồi tắt Wi-Fi/data, [verify 1/1](verify-api23.txt). Đây là bản đã lưu; không nhận là bản chưa lưu qua force-stop.
- Các lượt harness đầu gặp lỗi reflection field final và chờ ActivityScenario idle khi giữ animation. Đã sửa setup và dùng finish thực trên main thread, chờ trạng thái onStop hủy rồi mới thả preparation. Log trong thư mục này là lượt cuối đã đạt, không cộng lượt lỗi vào tổng.
- [Ảnh giao diện](image-description-api23.png) dùng ảnh/chữ fixture. Provider/token đều fixture; không gọi Meta/provider thật, không chi tiền mới.

## Chạy lại

Từ thư mục android, dùng JDK21/SDK36 và init QA cũ:

```powershell
.\gradlew.bat -I ../docs/evidence/sp-039/alt-text-2026-12-25/qa.init.gradle :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :app:lintDebug --offline --max-workers=2
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r -e class 'com.socialpilot.app.ui.AltTextDeviceTest,com.socialpilot.app.ui.AiTextEditDeviceTest,com.socialpilot.app.ui.EditorHistoryInstrumentedTest,com.socialpilot.app.data.repository.VersionMediaStoreDeviceTest' com.socialpilot.app.sp047qa.test/androidx.test.runner.AndroidJUnitRunner
```

Ca restart và giới hạn chung theo [packet trước](../alt-text-2026-12-26/README.md). Wi-Fi/data chỉ bật cho ca gợi ý fixture rồi trả về trạng thái tắt trên AVD QA riêng. Cần Minh/Đạt review lại head mới; không tự gỡ review yêu cầu sửa hoặc khóa RC.
