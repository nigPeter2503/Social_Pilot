# SP-038 — gợi ý từ bài hiệu quả đã lưu

Thiện triển khai source `2158b73` ngày 12/12/2026, nhận consumer #147 `2013aea` và repository #127 `4ba39fe`. Giữ RSS/Atom và các bản sửa URL/share-session đã có; thêm nút chọn bài hiệu quả từ TopicSuggestionsActivity.

Picker đọc topPosts của DTO API_THAT đã lưu; không tự xếp hạng hay refresh. Khi chọn, worker đối chiếu postId thuộc frozen cohort/scope, đọc PublishedPostRepository đúng channel/revision và permalink canonical đã lưu. Chỉ trả tiêu đề + nguồn về form khi query/top item còn hiện hành. Thiếu link/mất quyền/đổi scope không trả nguồn; đổi query hoặc rời màn vô hiệu hóa callback. Không tự lưu brief, gọi AI, đăng hoặc gọi Meta.

Build app/APK test, 868 JVM, lint đạt. API36 package QA riêng: [14 tests](combined-ui.txt) gồm 12 chạy đạt, 2 ca live/phase-only bỏ qua. Sau khi kiểm thêm thao tác chọn đúng canonical REACTION_COUNT (post metric), [hai ca picker](canonical-post-picker.txt) chạy lại 2/2 đạt: Main → nguồn gợi ý → dashboard → chọn bài → topic/permalink trở về form nhưng không tạo brief; thiếu permalink giữ picker và báo lý do, không tạo brief.

Metadata bài và ranking DTO trong hai ca này là fixture tổng hợp MO_PHONG trên QA. Ranking fixture được đặt vào presentation LiveData sau khi query/cohort thật đã sẵn sàng; lookup URL/scope dùng repository Room thật. Không gọi đây là nghiệm thu ranking/API live. Backend producer có bộ kiểm riêng ở #127; chưa chạy UI này với T1/T2 live hoặc thiết bị vật lý.

PR vẫn về main; không merge trước phụ thuộc #86/#127/#147. Schema/repository kế thừa thuộc Nghị, không tính là mã gợi ý tôi viết. Mỗi phụ thuộc cần review/merge riêng theo quy trình; issue #40 chưa đóng chỉ từ fixture.
