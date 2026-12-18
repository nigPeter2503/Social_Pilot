> Phương án numeric đã chuẩn bị: [observed engagement/window30s và rate theo currentPagefollowers](sp-046-numeric-options-2026-12-12.md), definition riêng/chưaaccept/defaultoff; prototype850JVM/44Node PASS, realproposalE1→1 nhưng realrate chưa có follower cùngwindow. Đề xuất6GET mới/2URL, approved0/used0; vẫn17/23,6slots target khác khóa. Cần policy/DTOdecision và liveharness triểnkhai-review trước arm.

# SP-046: kiểm chứng production và consumer bằng dữ liệu thật đã thu

Lượt này không gọi Meta Graph GET mới: ngân sách giữ **17/23 đã dùng**, sáu lượt khác target vẫn khóa. Không boot hoặc sửa clone live SP045_Live, AVD/app gốc; chỉ chạy trên hai AVD QA riêng và database `sp046-public-share-production-replay.db` trong package `com.socialpilot.app.sp046v8qa`.

## Phần đã tự hoàn tất

- Thêm [asset đã lọc](../android/app/src/androidTest/assets/sp046-real-evidence/public-share-t1t2.json) từ [capture live](evidence/sp-046/public-share-live-2026-12-12/collection-readback.json): đúng2snapshots,6samples,6attempts và local root ID. Bỏ content/permalink, không export Channel credential/session/grant hoặc raw DB.
- [Device test](../android/app/src/androidTest/java/com/socialpilot/app/data/repository/analytics/PublicShareProductionReplayDeviceTest.java) seed database QA v7, chạy migration production7→8, dùng **DefaultAnalyticsProvider → AnalyticsProductionFactory → RoomAnalyticsSource → DefaultAnalyticsRepository → typed DTO**. Không custom registry thay production; nếu provider bị gọi, test ném lỗi ngay.
- Năm query riêng cho reaction/comment/share/engagement/rate. Mỗi query có UUID projection commit thật do Room source cấp, không dùng diagnostic UUID hoặc IDs tự đặt. Force-stop rồi process mới: UUID, batch, input provenance và DTO giữ nguyên; freshness được tính lại tại lúc đọc và kiểm riêng, không lấy cờ freshness làm identity bền vững.
- Raw cards giữ reactions0/comments0/shares1; raw interval deltas đều0. E=null/INCOMPATIBLE_PERIOD; rate=null/INCOMPATIBLE_DEFINITION. Các query giữ source API_THAT của capture, snapshot/collection IDs và timestamps thật; không biến QA replay thành collection/provider evidence mới.
- Kiểm consumer contract: observe không refresh, callback ngoài main thread, đúng query/filter/cohort, cancel trước callback, stale revision không phát dữ liệu, close chặn callback muộn. Trên cảAPI23/36: **SEED, RESUME, GUARDS PASS +15regression/API**; tổng6phase replay và30regression executions. [Results](evidence/sp-046/completion-2026-12-12/results.json).

Lần đầu test mới trênAPI23 dùng `List.stream()` gây NoSuchMethodError. Đã sửa test thành vòng lặp; giữ log lỗi và chạy lại toàn bộ trên haiAPI bằng đúng source cuối. Không phải lỗi production mới. Setup QA cũng xử lý virtual Ethernet riêng: wifi/data/airplane không đủ để khẳng định mất route trên AOSP; final runs xác nhận không default route, proxy deny-all không upstream. Không suy0IO toàn app từ counter của provider stub. Các AVD QA/proxy đã tắt, metadata length/mtime của live/original images giữ nguyên; không claim full image hash.

## Kết luận alignment và denominator

[Policy/temporal audit](contracts/sp046-completion-policy-2026-12-12.json) giữ **semantics hiện hành**, không đổi công thức hoặc tiêu chí nghiệm thu. Trong cùngT1, timestamp của ba metric lệch17,810giây; trongT2 lệch17,977giây. `observedAtBasis=COLLECTION`, không có provider period bounds/common measurement instant. Gán cùng collectionID hoặc một chuỗi reviewedEvidence không làm các timestamp thành bằng nhau. Vì thế không thể biến0/0/1 thành numeric engagement cùng kỳ chỉ bằng sửa nhãn hoặc clock.

Meta đã liệt kê `post_impressions` deprecated cho mọi API version từ15/11/2025 và nêu alternative `post_media_view`; tài liệu Insights cũng đánh dấu impressions deprecated trênv25, còn media-view đếm nội dung được play/display. [Danh sách deprecation](https://developers.facebook.com/documentation/pages-api/platforminsights/page/deprecated-metrics) · [Insights reference](https://developers.facebook.com/docs/graph-api/reference/insights). Đây là nghiên cứu tài liệu ngày12/12/2026, không phải live permission-error response. Alternative không tự chứng minh tương đương với denominator hiện tại; giữ descriptor impression UNVERIFIED, rate null và chặn collection trước provider. Không alias views/reach thành impression, không đề xuất GET metric đã deprecated.

**Minh không còn là đầu vào bắt buộc để hoàn tất raw shares hoặc kiểm chứng Room/DTO hiện tại.** OAuth metadata chỉ cần nếu một phương án provider mới thực sự đòi hỏi nó. App mode/public visibility ngoài app roles chưa xác minh, không dùng QA replay để kết luận causal cho omission trước đây.

## Consumer thật và ranh giới công việc

Đã đọc [DashboardViewModel PR85 tại5ecafec](https://github.com/nigPeter2503/Social_Pilot/blob/5ecafecfed07b863cd7a10815a9d2b74a3c8d5e0/android/app/src/main/java/com/socialpilot/app/ui/DashboardViewModel.java): constructor chỉ nhận SavedStateHandle, follower preview100/MO_PHONG, chưa subscribe AnalyticsRepository. [Audit](evidence/sp-046/completion-2026-12-12/consumer-audit.json). Kiểm chứng ranh giới producer/consumer của SP046 đã được thực hiện; đây không phải màn hình production đã tích hợp hoặc personal ACK của Thiện. PR85/SP047 vàSP048 không bị sửa.

Thiện có thể nối ngay bằng đầu ra sẵn có:

1. Lấy `app.container().analytics.repository()` và `registryProvider()` khi binding READY; discovery registry trên IO, chọn definition đúng `FB_COMMENTS_TOPLEVEL`, scope/revision và local cohort IDs.
2. Tạo DashboardQuery giữ zone `Asia/Ho_Chi_Minh`, bounds và grouping của lựa chọn. Dùng `observeCachedDashboard` cho attach/cache, không gọi refresh tự động. Chỉ gọi `refresh` từ hành động user được kiểm soát ngân sách.
3. Chuyển callback sang main để render DTO; kiểm generation/query trước render. UI dùng readings/calculated/coverage/freshness/errors, không tự cộng hoặc thay null bằng0. Render reason cho E/ER, không trình null rate thành0%.
4. Đổi query/revision và onStop/onCleared: tăng generation, cancel subscription/refresh cũ; reattach chỉ đọc cache. Năm query UUID riêng đã được kiểm sau restart, không cache theo mỗi channelID.

Đây là hướng tích hợp trong hợp đồng đã có, không phải yêu cầu Nghị phải chờ Thiện cung cấp lại giá trị đơn giản. Việc sửa màn hình thuộcSP047; xác nhận đã nhận/tích hợp và human review phải đến từ người thật.

## Đối chiếu ba tiêu chí Issue48

| Tiêu chí | Đã kiểm | Giới hạn còn thật |
|---|---|---|
| Fixture tính tay + dữ liệu thật, múi giờ | Fixture/calculator đã có; raw0/0/1 T1/T2 thật → migration7→8/default binding/DTO/restart haiAPI; queryzone đúng. | Chưa có numeric realE/ER do clocks/definition hiện không tương thích. Không dùng fixture số dương thay real proof. |
| Mẫu số0/thiếu quyền không thành0%; không trộn definition | JVM840, real null reasons, default binding regression và registry chặn denominator chưa xác minh; không provider calls trong QA. | Không có live permission-denial mới; không cần tiêu GET để dựng một lỗi quyền. |
| Typed DTO/query cho Thiện/F3.N4; UI không tính lại | Handoff + consumer contract kiểm trên source production/Room thật, filter/cancel/revision/close và durable queryUUID PASS. | PR85 còn fixture; cần nối màn hìnhSP047 và personalACK nếu nhóm yêu cầu, chưa thể ký thay. |

Follower evidence lịch sửSP045 FB/IG T1/T2 1→1 và replay2account delta0/growth0% vẫn tách riêng. Lượt này không follower GET/replay mới và không dùng follower để chứng minh postE/ER. Full production migration/88+6restart suite và fixture75 trước đây giữ provenance source458; không gán các suite đó cho haiAPI targeted chạy mới.

## Phần không thể tự tạo bằng code hoặc quyền ủy quyền chung

- Nếu cần **numeric E/ER thật** để nghiệm thu, cần dữ liệu có measurement window được chứng minh tương thích, hoặc quyết định hợp đồng đổi sang chỉ số mới có tên/semantics/denominator rõ. Nghị có thể soạn và triển khai sau quyết định; không có URL GET đã xác minh nào vừa chữa clocks cũ vừa cung cấp denominator tương đương, nên lượt này **không lập ngân sách dò và không gọi thêm**.
- ACK cá nhân của Thiện và hai human approvals khác tác giả không thể thay bằng test hay tự nhận danh tính. Kiểm chứng kỹ thuật đã xong; các gate con người vẫn ghi chưa có.
- PR127 cònDraft; không merge/đóngIssue/đánhDone hoặc gửi comment/requestreview. Publication head/CI/reviews/body readback và master/receipt được cập nhật sau mộtcommit.
