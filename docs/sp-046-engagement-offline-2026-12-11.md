# SP-046 — engagement/rate offline · 11/12/2026

Source `458ac4477fe74f64993f90589f0427e6452bbc71`, tiếp nối head `b1917cd4bbd19be91f29de0b391153ea56f8d5a6`, trên main v7 `6939a62afb22adf01c04f87620819b6afd7c9537`. [Results](evidence/sp-046/engagement-offline-2026-12-11/results.json) · [Source/APK hashes](evidence/sp-046/engagement-offline-2026-12-11/source-manifest.json) · [Definition examples v27/v28](evidence/sp-046/engagement-offline-2026-12-11/formula-examples.json). Ví dụ version chỉ kiểm identity của local mapping, không xác minh availability của Graph API version.

**0 Meta GET mới.** Dữ liệu gốc và SP045_Live không được boot/ghi. Kiểm thử dùng package QA riêng, provider giả hoặc replay capture đã lọc; không gọi follower hay metric endpoint mới.

## Phần đã làm

- `EngagementDefinitions` đăng ký bốn công thức Facebook dạng đề xuất: engagement và rate, mỗi loại có biến thể comment top-level và stream. Không chọn ngầm filter. Component có thứ tự reaction/comment/share, rate thêm impression ở vị trí thứ tư; không dùng likes cho reaction, reach/views cho impression.
- ID có revision công thức và SHA-256 của danh sách có thứ tự gồm policy, component IDs, kind/unit và yêu cầu alignment. Chỉ hash dữ liệu scalar/list ổn định, không phụ thuộc thứ tự reflection của fields hoặc ID Channel/cohort/collection. Raw definition IDs giữ nghĩa/filter/version bất biến; payload conflict vẫn fail closed.
- Registry discovery trả typed definitions qua `registry.derived()`, metadata descriptor được pin cùng frozen request. `SnapshotProjectionInputs` đòi descriptor khớp typed definition và đúng ordered raw keys/unit/subject; không nhận sample provider mang local-formula definition. DTO/query 0.1.0, schema8 và migration7→8 không đổi.
- Default planner mở rộng engagement thành đúng raw operations của owned cohort. Các component của một bài không bị chia qua nhiều collection khi chạm MAX_TARGETS=8; follower một lần mỗi scope. Ví dụ9 bài/27 target thành5 jobs, không trùng hoặc mất target. Không suy ra alignment từ collection ID.
- Query rate vẫn đọc cache và trả null/reason. Nếu component hiện hành còn UNVERIFIED, planner từ chối trước khi persist execution hoặc gọi bất kỳ provider nào, kể cả follower. Definition lịch sử có component list không trở thành collection policy hiện hành.

## Chính sách số liệu thật

| Trường hợp | Hành vi |
| --- | --- |
| FB engagement | Có công thức và query/collector binding; chỉ tính số khi đủ raw components và compatibility/alignment đã được chứng minh. Default alignment hiện vẫn null. |
| FB rate | Impression của connector hiện là UNVERIFIED, nên formula kind cũng UNVERIFIED. Không tự xác minh mẫu số bằng việc đăng ký công thức; cache trả null/INCOMPATIBLE_DEFINITION, refresh bị chặn trước collection. |
| IG | Chưa có reaction mapping tương ứng trong contract hiện hành, nên không tạo công thức reaction-based giả bằng likes. IG raw definitions/follower/reach giữ nguyên. |
| Thiếu alignment hoặc các mốc đo không tương thích | Null/gap, không đổi timestamp hoặc nới điều kiện calculator để có số. Collection giống nhau chỉ là một điều kiện cần. |
| Thiếu baseline/component hoặc mẫu số0 | Giữ missing reason/MISSING_BASELINE hoặc ZERO_DENOMINATOR; không tạo0%. |

Đây là định nghĩa công thức để reviewer/consumer chốt, không phải provider capability, human ACK hay bằng chứng alignment. Tài liệu/capture hiện có chưa đủ raw FB reaction/comment/share/impression và independent alignment để nghiệm thu E/ER có giá trị thật. GET mới cũng không tự thay thế proof về measurement window.

## Kiểm chứng source này

- Build app/test APK, **JVM798/56 suites**, lint **0 lỗi/74 warning** PASS. Lượt lint đầu phát hiện stream yêu cầu API24; đã thay vòng lặp, kiểm lại trên source cuối. Các lượt build trước khi seal source không tính là evidence cuối.
- **10 JVM cases mới:** IDs/filter/version, denominator UNVERIFIED, descriptor validation; fixture MO_PHONG tính tay engagement13→25 cho delta12, rate12/200×100=6%, mẫu số0, thiếu share baseline, timestamp giống nhau nhưng thiếu alignment.
- API23 và36 mỗi **88/88 suite +6/6 process-restart phases PASS**. Bốn ca thiết bị mới: durable grouped cohort; rate cache-gap và0 provider callback/0 execution khi bị chặn; exact raw provenance/alignment-null/projection UUID qua DB close/reopen; hai refresh synthetic với đúng8 callbacks (2×[follower+3raw]), không phải8 GET thật, không cấp grant, kết quả E vẫn null khi thiếu alignment.
- Lượt full suite API36 đầu bị SystemUI ANR modal giữ focus, Espresso RootViewWithoutFocus; filtered focus log ghi owner `com.android.systemui`, không phải lockscreen. Đã giữ [log lỗi](evidence/sp-046/engagement-offline-2026-12-11/api36-suite-systemui-anr.txt) và [focus](evidence/sp-046/engagement-offline-2026-12-11/api36-systemui-anr-focus.txt), reboot riêng QA36 rồi chạy lại88ca+6phases PASS trên cùng source/APK, không đổi assertion. Không tính lượt lỗi là PASS.
- Các ca default binding, production fresh/từng1–7→8/rollback, cleanup/worker/Channel/offline và bốn follower capture cũ qua default Provider/factory/repository/DTO/reopen tiếp tục trong suite. Follower replay không là đối chiếu E/ER thật. Dashboard SP047 và live fault/multi-day schedule chưa chạy.

Consumer chọn definition từ `binding.registryProvider().forScopes(scopes).derived()` trên IO, đọc key/kind và exact component IDs để chọn filter. Dùng `observeCachedDashboard`/typed DTO, render null/reason và không tính lại trong UI. Refresh là hành động rõ ràng; không tự refresh công thức có kind UNVERIFIED. Provider tùy chỉnh đã có seam để cung cấp reviewed registry/alignment; binary mặc định giữ conservative policy.

## Còn cần review/nghiệm thu

Consumer/Thiện ACK definition selection (top-level hay stream), công thức, null policy và lifecycle callback trên source mới; hai human approvals và CI xanh trên publication head. Giá trị thật E/ER còn phụ thuộc đủ component data, definition/period/timebase tương thích và independent reviewed alignment; impression/reaction mapping còn thiếu phải được bên provider xác minh riêng. Không dùng fixture thay nghiệm thu API, không tự gọi thêm GET. Chưa merge, đóng Issue hoặc Done.

[Draft review request, chưa gửi](sp-046-review-request-draft.md) · [Binding mặc định trước công thức](sp-046-default-binding-2026-12-11.md).
