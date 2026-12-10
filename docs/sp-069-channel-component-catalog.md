# SP-069 · Danh mục component của màn Kênh của tôi

Đối chiếu trên main `b5dc95f`, ngày 10/12/2026. Minh phụ trách danh mục, Thiện và Nghị review. Phạm vi đã xác nhận là ghi nhận component hiện hành trên màn SP-023. Việc chọn bộ màu, đổi giao diện và chọn màn thứ hai chờ quyết định SP-068. [Issue SP-069](https://github.com/nigPeter2503/Social_Pilot/issues/111) · [Quyết định thiết kế SP-068](https://github.com/nigPeter2503/Social_Pilot/issues/110)

## Component đang dùng

| Thành phần | Resource và nơi dùng | Hành vi và trạng thái |
|---|---|---|
| Tiêu đề màn | `channels_title` dùng `Widget.Channels.ScreenTitle` trong layout chính. Các màn dùng `prototype_header.xml` có thêm nút Back. | Tiêu đề 24sp. Khi dùng lại header cần đối chiếu điều hướng và nhãn trợ năng của nút Back. |
| Tóm tắt | `channels_summary_panel`, nền `channel_ui_summary_surface`, tổng số dùng `Widget.Channels.SummaryTitle` 32sp. | Hiện khi có ít nhất một kênh. Tổng kết nối tính trên toàn bộ danh sách. |
| Thẻ tài khoản | `item_channel.xml`, MaterialCardView, góc 8dp, viền 1dp, elevation 1dp. Tên tài khoản dùng `Widget.Channels.SectionTitle` 20sp. | Mỗi thẻ giữ tên, mã, nhãn kết nối và chi tiết quyền của cùng một kênh. |
| Nút chính | `Widget.Channels.Button` cho hai nút kết nối và hành động trên thẻ. | Cao tối thiểu 48dp, góc 6dp. Nền thường dùng `channel_ui_accent`, disabled dùng `sp_inset_surface`, hover dùng `sp_brand_pressed`. Nhấn hiển thị ripple. Focus khi enabled có viền 2dp. |
| Nút phụ | `Widget.Channels.Button.Outline` cho retry và `Widget.Channels.Button.Ghost` cho mở/thu chi tiết quyền. | Outline có viền 1dp. Hai kiểu dùng nền trong suốt khi nghỉ, hover đổi nền. Ghost đổi nhãn theo trạng thái mở/thu. |
| Hành động nguy hiểm | Layout Kênh của tôi cung cấp đường dẫn tới màn quản lý kết nối. Bộ style `Widget.Channels.Button` có hai biến thể Outline và Ghost. | Trước khi đưa nút ngắt trực tiếp lên màn này, cần chốt vị trí, xác nhận và style hủy liên kết tại SP-068. |
| Lọc | ChipGroup `channels_filters` và `Widget.Channels.Filter` cho tất cả, Facebook, Instagram. | `state_checked` đổi nền, màu chữ và màu viền qua ba selector; hover đổi nền khi chưa checked. Chip cao tối thiểu 32dp và bật vùng chạm tối thiểu của Material. |
| Nhãn kết nối | `channel_status` dùng `Widget.Channels.Caption` 13sp và `channel_ui_status_surface`. | CONNECTED dùng chữ/nền success, REAUTH_REQUIRED dùng warning, DISCONNECTED dùng text/raised. Mỗi trạng thái có chuỗi VI/EN. |
| Quyền theo thao tác | `item_channel_capability.xml` trong `channel_capabilities`. | Khi mở rộng thẻ, hiển thị trạng thái quyền, lý do và thời điểm xác minh khi có dữ liệu. |

[Layout màn](../android/app/src/main/res/layout/activity_my_channels.xml) · [Thẻ](../android/app/src/main/res/layout/item_channel.xml) · [Dòng quyền](../android/app/src/main/res/layout/item_channel_capability.xml) · [Header có nút Back](../android/app/src/main/res/layout/prototype_header.xml) · [Mã render](../android/app/src/main/java/com/socialpilot/app/ui/channels/MyChannelsActivity.java)

## Màu, khoảng cách và kiểu chữ

| Vai trò | Token gốc | Sáng | Tối |
|---|---|---|---|
| Nền màn | `sp_paper` | `#F8F6F1` | `#1E1728` |
| Nền thẻ | `sp_surface` | `#FFFDFA` | `#292032` |
| Chữ chính | `sp_ink` | `#231B32` | `#F5EEFC` |
| Nền nút chính | `sp_brand` | `#51288F` | `#D7BAFF` |
| Chữ trên nút chính | `sp_on_brand` | `#FFFFFF` | `#27143F` |

Các alias `channel_ui_*` trỏ tới token của app. Body là sans-serif 15sp, caption 13sp, label dùng sans-serif-medium. Ba khoảng cách `channel_ui_space_tight`, `small` và `group` lần lượt là 4dp, 12dp và 20dp. Giá trị ripple `channel_ui_pressed` khai báo trực tiếp ở theme kênh. [Style của màn](../android/app/src/main/res/values/channels_theme.xml) · [Màu sáng](../android/app/src/main/res/values/prototype_ui.xml) · [Màu tối](../android/app/src/main/res/values-night/prototype_ui.xml) · [Selector nút](../android/app/src/main/res/color/channel_ui_action_fill.xml) · [Viền focus](../android/app/src/main/res/drawable/channel_ui_focus.xml)

## Ví dụ áp dụng

Trong layout dùng namespace Android thông thường, nút thử lại lấy kích thước chạm, ripple và viền focus từ style. Giữ ID hiện có để ViewBinding và trình xử lý trạng thái tiếp tục dùng chung một view.

```xml
<com.google.android.material.button.MaterialButton
    android:id="@+id/channels_retry"
    style="@style/Widget.Channels.Button.Outline"
    android:layout_width="wrap_content"
    android:layout_height="wrap_content"
    android:text="@string/channels_retry" />
```

Khi kiểm giao diện, chuyển từ tải sang rỗng, từ lỗi sang retry, rồi thử offline có cache và thiếu cache. Với danh sách có hai nền tảng, chọn từng bộ lọc, mở/thu quyền, kiểm văn bản VI/EN ở cỡ chữ lớn trong cả hai theme. Lưu kết quả thiết bị cùng revision khi nhóm bắt đầu bước áp dụng.
