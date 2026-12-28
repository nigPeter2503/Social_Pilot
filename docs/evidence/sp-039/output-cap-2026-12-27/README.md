# SP039 — editor dùng output cap của model được chọn

Source `1a8745cc2cd069919c0928dd13f80b6c8a3414af`, base main `d703623d`. Editor từng luôn xin 2048 output token, trong khi các ứng viên hiện tại và registry #179 khai báo cap1024. Khi chọn model cap1024, gateway chặn OUTPUT_CAP_EXCEEDED trước provider nên cả ba hook và sửa vùng đều không có kết quả.

Tôi lấy metadata lựa chọn trên worker và dùng min(2048, selected.cap). Nếu chưa chọn model, gateway vẫn xử lý NO_MODEL_SELECTED. Gateway tiếp tục kiểm task/capability/verification/price/key/budget, không mở model bằng UI. Tôi cũng truyền generation guard xuống submit như màn mô tả ảnh để hủy không phải chờ handle về.

## Bằng chứng

- [Trước sửa](red-api23.txt): hai ca thật trên Activity/Room với model fixture cap1024 đều lỗi, không có kết quả để Apply.
- [Sau sửa](green-api23.txt): AiTextEditDeviceTest16/16 đạt trên API23, 0 skip. Gồm hai ca hook/rewrite mới kiểm request.maxOutputTokens=1024, Apply tạo version chưa duyệt và không đổi version/approval kênh còn lại; 14 hồi quy cũ giữ nguyên.
- Build app/testAPK, 1017 JVM test (0 failure/error/skip), lint đạt.
- QA package `com.socialpilot.app.qa.editorcap`, SharedPreferences/Room/provider/ledger fixture riêng. Không key hoặc API provider thật, không thay registry/schema, không nhận là common RC.

Từ thư mục android:

```powershell
.\gradlew.bat '-PsocialpilotQaSuffix=.qa.editorcap' :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :app:lintDebug --offline --max-workers=2
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r -e class com.socialpilot.app.ui.AiTextEditDeviceTest com.socialpilot.app.qa.editorcap.test/androidx.test.runner.AndroidJUnitRunner
```

Không cần merge #179 trước bản sửa consumer này. Provider/model/budget và nguồn thật vẫn cần bàn giao để nghiệm thu toàn SP039.
