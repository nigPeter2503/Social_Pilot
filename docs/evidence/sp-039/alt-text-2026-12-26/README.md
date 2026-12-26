# SP-039 — bản đang gõ và thời gian giữ transaction

Tôi xử lý hai góp ý của Đạt ở #170 tại source `9a87bab4`. Sau đó ghép `main` `5937170f` (đã nhận #169); cây code không đổi so với source đã kiểm.

- `AltTextRepository.load` lấy snapshot DB trong transaction, hash/giải mã file ngoài transaction rồi kiểm lại current version, brief revision và connection revision. Lỗi/stale giải phóng bitmap. Save tiếp tục kiểm byte ảnh và CAS trước khi ghi.
- Bản mô tả đang gõ dùng `SavedStateHandle`, gắn với brief/kênh/version/revision/hash ảnh. Cùng scope thì khôi phục chữ, kể cả bản xóa rỗng; scope/version đổi thì bỏ bản cũ. Không khôi phục submission/gợi ý chưa chấp nhận, không tự ghi version hoặc gọi AI.
- Tắt cơ chế lưu riêng của EditText để nội dung được phục hồi qua ViewModel đã kiểm scope.

## Kiểm tra ngày 26/12/2026

- Assemble app/APK test, 953 JVM test (0 lỗi/0 bỏ qua), lint đạt. Dùng QA init của [hồ sơ trước](../alt-text-2026-12-25/qa.init.gradle), package riêng `com.socialpilot.app.sp047qa`.
- API23: AltTextDeviceTest + AiTextEditDeviceTest + EditorHistoryInstrumentedTest + VersionMediaStoreDeviceTest. Runner báo `OK (40 tests)`: 39 ca thực thi đạt, 1 ca yêu cầu altPhase bỏ qua. [Log](integration-api23.txt).
- Bốn ca mới: recreate Activity giữ chữ chưa lưu; Bundle saved state qua Parcel rồi tạo handle/ViewModel mới giữ chữ; version đổi không nhận bản cũ; bản đang xóa mô tả khôi phục đúng chuỗi rỗng. Bundle round-trip kiểm hợp đồng phục hồi state, chưa phải thử Android tự giết tiến trình ở nền.
- Ca lưu mô tả vào Room chạy riêng `savedDescriptionSurvivesProcessRestart`: [seed 1/1](seed-api23.txt), host `am force-stop`, tắt Wi-Fi/data, [verify 1/1](verify-api23.txt). Đây là bằng chứng bản đã lưu tồn tại qua force-stop, không tuyên bố bản chưa lưu tồn tại qua force-stop.
- Lần gọi ban đầu dùng nhầm tên lớp history nên runner có lỗi nạp lớp. Đã sửa lệnh sang `EditorHistoryInstrumentedTest` và chạy lại cả bốn suite; log liên kết là lượt đã sửa lệnh.

Chạy lại từ thư mục android sau khi build bằng QA init:

```powershell
adb shell am instrument -w -r -e class 'com.socialpilot.app.ui.AltTextDeviceTest,com.socialpilot.app.ui.AiTextEditDeviceTest,com.socialpilot.app.ui.EditorHistoryInstrumentedTest,com.socialpilot.app.data.repository.VersionMediaStoreDeviceTest' com.socialpilot.app.sp047qa.test/androidx.test.runner.AndroidJUnitRunner
adb shell am instrument -w -r -e class 'com.socialpilot.app.ui.AltTextDeviceTest#savedDescriptionSurvivesProcessRestart' -e altPhase seed com.socialpilot.app.sp047qa.test/androidx.test.runner.AndroidJUnitRunner
adb shell am force-stop com.socialpilot.app.sp047qa
adb shell svc wifi disable
adb shell svc data disable
adb shell am instrument -w -r -e class 'com.socialpilot.app.ui.AltTextDeviceTest#savedDescriptionSurvivesProcessRestart' -e altPhase verify com.socialpilot.app.sp047qa.test/androidx.test.runner.AndroidJUnitRunner
```

Ảnh giao diện và giới hạn chung giữ theo [hồ sơ 25/12](../alt-text-2026-12-25/README.md). Provider/token fixture; chưa gọi model thật, chưa xác nhận Meta nhận alt text, chưa nghiệm thu RC toàn app. Cần hai reviewer xác nhận lại head mới trước khi merge #170.
