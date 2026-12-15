# SP-047/SP-049 — consumer Room và dashboard lưu cục bộ

Thiện triển khai ngày 12/12/2026, source UI `9dda78f`, dựa trên main `45cb2f9` và SP-046 candidate `4ba39fe`. Không thay contract 0.1.0, schema của Nghị hoặc bật hai definition proposal numeric.

Màn mới dùng AppContainer.analytics.repository cùng registryProvider mặc định. Chọn kênh/revision và metric canonical, query 28 ngày theo Asia/Ho_Chi_Minh, cohort PublishedPost nội bộ của đúng kênh. Có card follower, đồ thị/gap, số liệu bài, tuần, top bài, nhóm topic/format/hour và đọc GoalView. UI hiển thị Number/null, lý do, freshness, provenance time và coverage từ DTO; không tính lại công thức. Main mở dashboard repository thay vì tự mở fixture 100 follower. DashboardActivity mẫu vẫn là lớp riêng, không fallback khi binding/cache thiếu.

observeCachedDashboard là đường duy nhất: không gọi refresh, collector hoặc provider. Đổi query hủy observer và kiểm generation tại main delivery; onStop hủy và onStart đọc cache lại. VM giữ metric/group khi xoay. Nút đọc lại chỉ khám phá registry và đọc Room.

Kiểm chứng: assembleDebug/APK test, 850 JVM và lint đạt trên QA package riêng com.socialpilot.app.sp047qa, API36. [Suite](api36.txt) báo OK (16 tests): 2 UI + 13 default-binding chạy đạt, 1 ca pha restart bỏ qua ở lượt suite vì cần chỉ định riêng. UI lưu sample follower tổng hợp 0 trong Room, đọc qua production binding, đổi nhóm/xoay/đọc lại vẫn 0, collection-attempt count không tăng. Ca renderer MO_PHONG kiểm null và 150.0 không clamp; không coi đây là API thật. [Ảnh số 0](cached-zero.png).

Đã tắt cả Wi-Fi/mobile data của AVD, chạy [seed](offline-seed.txt) 1/1, force-stop QA process, chạy [verify](offline-process-restart.txt) 1/1. Giá trị 0 đọc lại từ Room qua default binding, attempt count không tăng. Mạng trả về đúng trạng thái trước thử. Credential trong QA là chuỗi fixture mã hóa, không token Meta thật. Chỉ dọn channel/snapshot fixture của QA.

Chưa chạy UI với capture T1/T2 thật của Nghị, thiết bị vật lý hoặc mọi tổ hợp quyền live. Không có HTTP Meta mới; không cấp quyền 6 GET proposal. Phần refresh online/định nghĩa numeric mới chờ quyết định và nghiệm thu riêng; giao diện tạo/sửa mục tiêu còn cần SP-048 write contract. Đây là phần triển khai có thể review trước khi #127 merge, không đóng cả SP-047/SP-049 từ fixture.

Bổ sung: nhận baseline VI #143 (8293420), đồng bộ đầy đủ chuỗi VI, chuyển localization khỏi ViewModel/Application sang Activity. Test đổi sang VI sau khi options đã nạp và xoay lại giữ nhãn Cảm xúc. [API23](locale-api23.txt) và [API36](locale-api36.txt) đều báo OK (4 tests): 3 chạy đạt, 1 pha restart bỏ qua. Fixture test bỏ Stream API24 để thực thi thật trên API23; production không dùng Stream cho đường UI này. Build/850 unit/lint đạt trước lượt ma trận này; chỉ thay test sau đó để hỗ trợ API23.

Ngày 13/12/2026 — source 38e6a74 sửa lookup mất scope: choice(definitionId) và unit chỉ tìm trong scopes của selection hiện hành. Hai Facebook Page dùng chung definition không còn lấy nhãn của entry đầu catalog. Ca sharedDefinitionKeepsSelectedPageLabelAndPostValue dùng Page A=17, Page B=83, đổi qua lại và kiểm selector/model/nhãn post metric cùng kênh. Đã chạy đạt trên API36 trong consumer SP038 và API23 trong bản tích hợp afdb6e6. Dữ liệu là fixture, không gọi refresh/provider. DTO0.2.0 và goal write/observe chưa được bật chỉ từ việc sửa nhãn.
