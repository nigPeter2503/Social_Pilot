# E090 — smoke chính APK CI #152

[Receipt](execution.json) bổ sung cho [E089](../ci-installer-2026-12-18/README.md). Cùng APK tải từ CI, source `0eba2a4137ef044d24ecb8bcf8601d84f91d1dd5`, artifact17219647958, SHA256 `32d54db67ee2108208ed59991c3a4ba2a7b0fb946ad496be2768426205cf8b48`; không rebuild/repackage. Hai AVD mới hoàn toàn CiInstaller23/36, mỗi lần chạy clean install; hash APK kéo từ đường dẫn cài khớp bytes đã tải.

API23 và36 đều PASS: welcome → workspace; Settings → Weekly report qua nút UI, Comment inbox qua nút UI; dừng tiến trình rồi mở lại với PID mới; crash buffer không có lỗi của app. Mạng bị tắt trước cài/mở. Report/Inbox ở trạng thái không có channel/authority; không bơm dữ liệu hoặc gọi dịch vụ ngoài. Ảnh/hierarchy/log/hash từng bước kèm theo.

Trạng thái NOT_RUN runtime trong E089 là snapshot lịch sử, được delta này bổ sung cho smoke mô tả ở trên. Không gán kết quả UI restore/composer synthetic E082/E083 cho binaryCI này. Chưa kiểm upgrade, máy vật lý/máy người nhận, report generation hay full composer/send/liveE2E. Canonical65/46rows/0accepted và rc=null/locked=false giữ nguyên.

Runner đính kèm giả định đặt tại `<runner>/recheck`, APK ở `<runner>/artifacts/pr152-ci/app-debug.apk`, installed.cjs ở thư mục cha, ADB đường dẫn Windows trong đầu file. Đổi paths và dùng AVD sạch có tên/serial tương ứng trước tái chạy; script từ chối nếu package đã có.
