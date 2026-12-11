# SP-032 — Kiểm tra template ảnh trên emulator, 23/11/2026

- Thực hiện: Nguyễn Đức Đạt (TV2), khoảng 17:00 +07:00.
- Nhánh `feat/sp-032-channel-images-templates` (xếp trên `feat/sp-031-channel-agent-pipeline` `04ddf3e`), mã nguồn đúng nội dung commit đầu tiên của nhánh.
- Môi trường: JDK 21 (JBR Android Studio), Android SDK 36; emulator `Pixel_9_Pro_XL`, Android 17 (API 37).
- Không có lượt gọi API ảnh nào: registry chỉ có ứng viên ảnh chưa xác minh.

## Test thiết bị

`.\gradlew.bat :app:connectedDebugAndroidTest`: 10 test, 0 lỗi, gồm `TemplateRendererDeviceTest`:

| Test | Kết quả |
|---|---|
| `bothChannelsRenderDistinctTemplatesAtTheirSpecSize`: `BitmapTemplateRenderer` thật, decode lại bằng `BitmapFactory`, kiểm kích thước và màu nền từng kênh | Pass |
| `serviceTemplatePathStoresAPrivateReference`: `ImageService.generate` khi chưa chọn model → template `NO_MODEL_SELECTED`, ảnh 1080 × 1350 lưu dưới ref trong thư mục riêng của app | Pass |

## Ảnh template do thiết bị tạo

Chạy lại riêng test trên bằng `am instrument`, rồi lấy file bằng `adb exec-out run-as … cat`. Đây là ảnh template cục bộ (fixture tiêu đề tiếng Việt), không phải ảnh sinh bởi API.

| Kênh | Kích thước | File |
|---|---|---|
| Facebook | 1080 × 1080 (provisional) | [sp-032-template-facebook-2026-11-23.png](sp-032-template-facebook-2026-11-23.png) |
| Instagram | 1080 × 1350 (provisional) | [sp-032-template-instagram-2026-11-23.png](sp-032-template-instagram-2026-11-23.png) |

Kiểm bằng mắt: dấu tiếng Việt hiển thị đúng, chữ không tràn lề, màu và tỉ lệ khác nhau giữa hai kênh.

Chưa chạy: API ảnh thật (NOT_RUN, chưa có model/size/giá theo ảnh được xác minh và chưa được cấp quyền thử); API 23.

## Đối chiếu lại trên main ngày 01/12/2026

Nguyễn Đức Đạt chạy tại [`5fec758`](https://github.com/nigPeter2503/Social_Pilot/commit/5fec7587b6e5687eab4673004d30a92fd18e224f), sau khi phần ảnh đã vào [#107](https://github.com/nigPeter2503/Social_Pilot/pull/107) và cơ chế ngắt theo revision đã vào [#108](https://github.com/nigPeter2503/Social_Pilot/pull/108). Môi trường Windows 11 build 26200, JDK 21.0.10, Gradle 8.13, AGP 8.13.2, compile SDK 36, emulator API 37 x86_64.

| Phép thử | Kết quả trên revision này |
|---|---|
| `ImageServiceTest` và `BudgetLedgerTest` | 46/46 unit tests. Template không reserve, fixture GENERATED reserve/settle theo ảnh và giữ requestId. Hủy hoặc ngắt kênh sau dispatch vẫn giữ quyết toán hoặc khoản chưa rõ, dọn file thuộc job đó. |
| `TemplateRendererDeviceTest` | 2/2 trên emulator. Canvas render và decode hai ảnh PNG đúng kích thước template và màu từng kênh. Đường fallback qua service lưu ref trong thư mục riêng. |
| `ChannelRepositoryDeviceTest` | 20/20 trên cùng emulator. Ca `imageDeliveryRejectsRoomRevisionEvenWhenCleanupIsDeferred` kiểm bước chốt giao ảnh đọc trạng thái Room và từ chối revision đã ngắt. Sản phẩm của job cũ bị dọn. |

Lệnh trong `android/`.

```powershell
.\gradlew.bat --offline :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest --tests '*ImageServiceTest' --tests '*BudgetLedgerTest'
adb -s emulator-5564 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5564 install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s emulator-5564 shell am instrument -w -e class 'com.socialpilot.app.data.ai.image.TemplateRendererDeviceTest,com.socialpilot.app.data.repository.ChannelRepositoryDeviceTest' com.socialpilot.app.test/androidx.test.runner.AndroidJUnitRunner
```

Ảnh trên thiết bị là `TEMPLATE`, có `templateId` và `fallbackReason`, không có requestId của lượt sinh. Fixture `GENERATED` gắn requestId để đối soát với ledger. JPEG/PNG dùng để thử đăng trong ticket khác không xác nhận chuẩn sinh ảnh. Facebook 1080 × 1080 và Instagram 1080 × 1350 vẫn `PROVISIONAL`, `specVerified=false`. Thiện cần xác nhận chuẩn áp dụng cho editor trước nghiệm thu F2.B3. API ảnh thật, usage và giá thật giữ `NOT_RUN` đến khi có spec/model/giá đã xác minh, key/quota và quyền thử có giới hạn. [Hợp đồng ảnh](../ai-channel-images-contract.md) · [Brief Q1](../TaskBrief/W4-W5/tv2-dat-taskbrief.md#sp-032)

### Kiểm tra lại khi bổ sung nguồn cấu hình và giá

Trên cùng baseline mã `5fec758` và môi trường nêu trên, Đạt chạy lại ca unit theo phạm vi nguồn giá và cấu hình. Đạt **57/57** gồm 25 `ImageServiceTest`, 10 `ImageStoreAndProviderTest`, 21 `BudgetLedgerTest` và 1 ca registry vẫn khóa ứng viên trong `AiGatewayTest`. Emulator đạt **3/3** gồm hai ca render template bằng Canvas và một ca từ chối giao ảnh của revision đã ngắt. Đọc trực tiếp PNG gốc trong repo, Facebook 1080 × 1080 và 71.209 byte, Instagram 1080 × 1350 và 74.153 byte.

```powershell
.\gradlew.bat --offline :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest --tests '*ImageServiceTest' --tests '*ImageStoreAndProviderTest' --tests '*BudgetLedgerTest' --tests '*AiGatewayTest.registryAssetParsesAndEveryCandidateIsBlocked'
adb -s emulator-5564 shell am instrument -w -e class 'com.socialpilot.app.data.ai.image.TemplateRendererDeviceTest,com.socialpilot.app.data.repository.ChannelRepositoryDeviceTest#imageDeliveryRejectsRoomRevisionEvenWhenCleanupIsDeferred' com.socialpilot.app.test/androidx.test.runner.AndroidJUnitRunner
```

Giá công khai của Flare theo token đã được đối chiếu. Phép thử vẫn dùng fixture giá cố định của ledger hiện hành. API thật và đối soát hóa đơn giữ `NOT_RUN`. [Cấu hình và công thức giá](../ai-channel-images-contract.md)

### Template trong gói bàn giao SP-031

Ngày 01/12/2026, trên [candidate #112 tại `0f3f098`](https://github.com/nigPeter2503/Social_Pilot/commit/0f3f09820f329d7aa4e2207aac6eeac7c974ee5a), Đạt chạy `ChannelPackageHandoffDeviceTest` và `TemplateRendererDeviceTest` trên emulator API 37, đạt **5/5**. Dùng một brief chọn hai kênh, provider text fixture, renderer Canvas thật và Room thử. Phép thử lưu từng gói thành phiên bản chưa duyệt bằng DAO hiện có và đối chiếu ref đã lưu với PNG đã giải mã. [Lệnh, mô tả ca thử và phạm vi](https://github.com/nigPeter2503/Social_Pilot/blob/0f3f09820f329d7aa4e2207aac6eeac7c974ee5a/docs/agent-pipeline-text-stages.md#6-kiểm-thử)

| Kênh | Kết quả khi giải mã PNG từ ref bàn giao | Nguồn gốc và phí |
|---|---|---|
| Facebook Page | 1080 × 1080, ref và SHA-256 riêng. Facebook mất approval cũ khi lưu bản mới. Instagram giữ approval đến lượt lưu của chính kênh đó. | `TEMPLATE`, `NO_MODEL_SELECTED`, `specVerified=false`, requestId ảnh rỗng. |
| Instagram Professional | 1080 × 1350, ref và SHA-256 riêng. Bản mới trong Room chưa duyệt. | `TEMPLATE`, `NO_MODEL_SELECTED`, `specVerified=false`, requestId ảnh rỗng. |

Ledger ghi tám lượt text fixture và không có lượt ảnh. Ca callback cũ sau đổi brief, version hoặc revision kết nối tạo 0 phiên bản. Còn chờ Thiện xác nhận preset và nối thao tác nhận gói từ UI editor. Ca chia sẻ một ref giữa hai kênh rồi ngắt kênh qua luồng app, gọi provider ảnh thật và đối soát chi phí thật giữ `NOT_RUN`.

### Kiểm chung tham chiếu ảnh khi ngắt kết nối

Ngày 11/12/2026, kiểm trên nhánh từ `6939a62a`, Windows build 26300, JDK 21.0.10, Gradle 8.13, AGP 8.13.2, compile SDK 36, emulator API 37 x86_64. Room thử dùng các DAO production. Cùng một brief có một phiên bản Instagram và một phiên bản Facebook dùng chung một ref PNG. Trước khi cho lượt tạo template Instagram cũ chốt giao tệp, gọi `ChannelRepository.disconnect` và cố ý trì hoãn cleanup hậu kỳ.

| Điểm đối chiếu | Trước khi ngắt | Sau khi trả callback muộn |
|---|---|---|
| Số phiên bản dùng ref chung | Instagram 1, Facebook 1 | Instagram 1, Facebook 1. Lượt ghi với revision cũ bị EditorDao từ chối, tạo 0 phiên bản mới. |
| Tệp trong thư mục thử | 2 gồm PNG chung và PNG mới của lượt cũ | Còn đúng 1. Kết quả lượt cũ là `STALE` và tệp mới được dọn. |
| Facebook | Phiên bản hiện tại đã duyệt | Đọc lại đúng ref, giải mã PNG 1080 × 1080. Phiên bản đã duyệt vẫn đủ điều kiện vào hàng đợi. |

Chạy tại `android/` với APK app và APK test cùng bản build. Bốn tác vụ Gradle đạt, 782 unit test đạt, lint 0 lỗi và 73 cảnh báo. Instrumentation đạt 6/6 gồm ca ngắt kênh, ba ca template và hai ca bàn giao tới Editor.

```powershell
.\gradlew.bat --offline :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest
adb -s emulator-5564 shell am instrument -w -e class 'com.socialpilot.app.data.repository.ChannelRepositoryDeviceTest#imageDeliveryRejectsRoomRevisionEvenWhenCleanupIsDeferred,com.socialpilot.app.data.ai.image.TemplateRendererDeviceTest,com.socialpilot.app.data.ai.pipeline.ChannelPackageHandoffDeviceTest' com.socialpilot.app.test/androidx.test.runner.AndroidJUnitRunner
```

Phép thử 4c xác nhận guard revision tại repository và DAO trong lúc cleanup hậu kỳ đang chờ. Thao tác ngắt qua UI và cleanup production sau khi tác vụ nền chạy lại còn `NOT_RUN`. Hai preset vẫn chờ Thiện xác nhận. API ảnh thật và đối soát giá thật còn `NOT_RUN`.
