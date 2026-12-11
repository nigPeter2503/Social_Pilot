> Bản ghi source 7e49f1c trước engagement/rate registry. Xem [công thức và kiểm chứng mới](sp-046-engagement-offline-2026-12-11.md).

# SP-046 — default Provider, registry và binding production · 11/12/2026

Source `7e49f1cdbac236970c045b42117cc912c29b54f8`, tiếp nối production v8 source `731c9a1756733b0419fc88085a531f4a47716b3f` trên main v7 `6939a62afb22adf01c04f87620819b6afd7c9537`. [Results](evidence/sp-046/default-binding-2026-12-11/results.json) · [Source/APK hashes](evidence/sp-046/default-binding-2026-12-11/source-manifest.json). Không có Meta GET mới; không boot hoặc ghi app gốc/SP045_Live.

## Hành vi đã hoàn thiện

- AppContainer thông thường dùng `DefaultAnalyticsProvider` khi không có Provider tùy chỉnh. Binding `READY` có repository, source và registry discovery, dùng đúng shared AppDatabase v8, RoomSnapshotDao/API_THAT và MetricCollectionCoordinator hiện có. READY xác nhận composition, không phải quyền truy cập metric.
- Registry tạo trên IO trong transaction của cùng DB, theo Channel/platform/account/revision/Graph version hiện hành. Kênh được kết nối sau startup có definition mà không cần tạo lại Provider. Consumer có `forScopes()` để chọn canonical definition ID trước khi tạo query; registry của query và frozen collector thống nhất nguồn canonical `SnapshotReading.expectedDefinitions()`.
- Default policy hỗ trợ FB Page và IG Professional, các raw key FOLLOWER/REACTION/COMMENT/SHARE/IMPRESSION/REACH đã có mapping. Giữ measurement kind của connector, kể cả UNVERIFIED. Không đổi likes thành reactions hoặc reach/views thành impressions. Definition cũ được đọc cache khi ID/payload còn hợp lệ; refresh definition không có policy hiện hành bị chặn trước provider.
- Frozen jobs giữ scope/version/collection và external ID của PublishedPost đúng chủ sở hữu; chia cohort lớn theo MAX_TARGETS=8, follower chỉ một lần mỗi scope. Missing/foreign roots không thành target. Chỉ refresh rõ ràng mới gọi collector; observe/cache/discovery không cấp grant hoặc tự collect.
- `UNVERIFIED_ALIGNMENT` luôn trả null. Timestamp giống nhau, metadata readback, lifetime label và metric response thành công không tạo alignment proof. Không tạo derived definition hoặc tự chọn component/window. Provider tùy chỉnh vẫn là đường mở rộng cho registry/alignment được review.
- Đăng ký observer Room trên IO: Room 2.8.5 `addObserver()` có thể mở connection khi sync trigger. Đọc đầu tiên bảo đảm observer đã đăng ký kể cả pool đảo thứ tự task; close trước/sau đăng ký không để sót observer. Metadata observer của AppContainer cũng đăng ký trên IO.
- Giữ constructor Binding 2/3 tham số, Dependencies 7 tham số và Provider lambda cũ; typed DTO/query 0.1.0 và schema/migration 7→8 không đổi trong lượt này.

## Kiểm chứng trên source này

| Kiểm tra | Kết quả |
| --- | --- |
| Offline app/test APK + JVM + lint | PASS, JVM **788/55 suites**, không failure/error; lint **0 lỗi/74 warning**. `build-sealed.txt` là lượt source cuối, có chạy JVM. |
| QA API23 và API36 | Mỗi **84/84 ca +6/6 pha process restart PASS**; package `com.socialpilot.app.sp046v8qa`, AVD QA riêng, proxy không mở gate. |
| 9 ca binding mới | Normal Application READY, startup không mở Room trên main, discovery sau kết nối, cache không collect, explicit refresh synthetic, credential không đọc được chặn HTTP, revision/version/unknown definition, cohort chia nhóm, conflict/alignment null, callback disconnect/cancel. |
| 3 ca JVM observer | Đăng ký qua IO, close không rò observer, read chạy trước constructor task vẫn đăng ký đúng một lần. |
| Filtered real-evidence replay | Bốn follower capture cũ FB/IG vào schema7→8, **default Provider**→factory→repository→typed DTO→reopen; giữ IDs/timestamps/source/definition/status/projection UUID, alignment null và assert không collect. |
| Hồi quy production v8 | Fresh/từng1–7→8/rollback, durable UUID/replay/cohort/cleanup, Snapshot worker và Channel/locale/offline vẫn nằm trong suite. |

Ca đỏ ban đầu trên source đang phát triển: main-thread binding mở Room khi đăng ký observer. Đã sửa trên source cuối và retest; không gọi lượt build/test trước sửa là PASS của source này. Các build lỗi compile/lint trước đó chỉ ở workspace tạm, không trộn với capture cũ. Dữ liệu synthetic mang namespace API_THAT chỉ để kiểm boundary production; không phải lần gọi provider thật mới.

## Consumer binding

Lấy binding từ `SocialPilotApplication.container().analytics`. Trên executor IO, gọi `binding.registryProvider().forScopes(scopes)`, chọn definition ID chuẩn rồi tạo DashboardQuery. Follower ID cho từng ChannelScope có trong `registry.followers()`; raw post definitions có trong `registry.definitions()`. Không gộp definition khác platform/version vào cùng phép so sánh.

Gọi `binding.repository().observeCachedDashboard(query, observer)` và giữ Cancelable. Chỉ hành động refresh rõ ràng gọi `refresh()`. Callback là worker callback: khi đưa lên UI queue phải kiểm lại generation/scope hiện tại, hủy khi lifecycle kết thúc; UI dùng typed DTO, không tính lại. Contract query/DTO giữ revision 0.1.0. Dashboard/ViewModel SP047 không được triển khai hay tuyên bố end-to-end ở đây.

## Ba tiêu chí Issue #48 và phần còn lại

1. Fixture tính tay/timezone và real follower đã có; lượt này replay lại qua default binding production8. Chưa có thêm tuần dữ liệu thật hoặc lịch bỏ lỡ nhiều ngày.
2. Giữ null/gap, không tạo 0% từ thiếu quyền/mẫu số 0, không so metric khác định nghĩa. Default registry không thể tạo engagement/rate đã xác minh khi chưa có reviewed component/alignment/period evidence; unknown derived refresh bị chặn. Không tạo bằng chứng đó bằng suy luận hoặc GET mới.
3. Typed DTO/query và registry discovery đã bàn giao bằng code; queued callback và default binding được kiểm. **Consumer/Thiện ACK trên source mới vẫn cần người dùng hợp đồng xác nhận**, gồm registry, chính sách alignment null, definition selection và lifecycle UI.

Phần cần trước nghiệm thu: consumer ACK, hai human approvals trên head cuối, CI xanh, xử lý review rồi normal merge/acceptance/tracker theo ủy quyền. Nếu reviewer yêu cầu derived metric/ER có giá trị thật, cần definition/component và alignment proof độc lập được chốt; thiếu proof thì tiếp tục null/gap. Live permission/data failure, multi-day schedule và dashboard SP047 chưa chạy. Không tự thêm endpoint/budget Meta, comment/request review, merge, đóng Issue hoặc Done.

[Draft review request, chưa gửi](sp-046-review-request-draft.md). [Production v8 trước binding mặc định](sp-046-production-v8-2026-12-11.md).
