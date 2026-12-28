# Main v8/export — đầu vào đã sẵn sàng

Minh/Đạt/Thiện có thể dùng main `1ee8e2c1069f48751aed99be3ca8c063121c17c9` (đã nhận #115) và [Room export8](https://github.com/nigPeter2503/Social_Pilot/blob/1ee8e2c1069f48751aed99be3ca8c063121c17c9/android/app/schemas/com.socialpilot.app.data.local.AppDatabase/8.json).

- File: `android/app/schemas/com.socialpilot.app.data.local.AppDatabase/8.json`
- Git blob: `151fcc12a2e40618ad5caf681a22358ddd8571f9`
- SHA256 raw bytes: `f043a3e62fd5cc4e1a8b53baef777c03e0b5bf0d438288e4ec53e801ddbf9eed`
- Production projection v0.1 đã trên main; observed candidate v0.2 ở #127 còn chờ current grant/rights/slot.

Minh sở hữu queue migration8→9 và phân bổ slot; đầu vào base/export này đã đủ để chuẩn bị queue, không phụ thuộc merge #127. Không tự cấp slot cho report/composer/goal/auto/observed, không bật candidate. Đạt cập nhật delta SP057; Thiện có thể dùng contract/UI wording hiện có, phần producer còn WAIT.
