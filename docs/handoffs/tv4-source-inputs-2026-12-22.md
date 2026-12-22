## Bổ sung hiện hành 22/12/2026

Đã đọc live GitHub và bổ sung mapping producer/consumer, Goal proposal target10/kênh/kỳ/zone và missing P1/P2 vào [manifest đang dùng](tv4-source-inputs-2026-12-22.json). [Inventory/receipt/owner table](../evidence/sp-056/runtime-ports-2026-12-22/README.md). Current authority/baseline/dataset vẫn thiếu; owner consent/read/follower đã nhận, không yêu cầu lại. Phần dưới giữ lịch sử lần chuẩn hóa trước; không dùng snapshot cũ làm nguồn trạng thái hiện hành.

# W4–5: chuẩn hóa đầu vào và việc tiếp của Nghị · 22/12/2026

Đã chuẩn hóa các biên nhận Minh giao vào [gói JSON](tv4-source-inputs-2026-12-22.json) để collector, Goal, report và reply dùng cùng phạm vi. Nguồn nội dung là lần đọc API ngày 21/12 lúc 12:05 GMT+7; đây không phải lần kiểm API mới ngày 22/12. Git transport ngày 22/12 đọc được #149 `890f8cc9` và #153 `17a349ea`. Chưa xác minh review/comment/CI mới vì credential API không khả dụng khi đăng nhập không tương tác.

## Phần đã xử lý ngay

| Phạm vi | Đầu vào đã chuẩn hóa | Bước tiếp và điều kiện |
|---|---|---|
| SP-046 / #127 | Hai channel/account/revision Samsung; ownership/quyền đọc; 6 GET báo cáo; follower 1/kênh, view 30 và reach 0 lifetime. | Nghị dùng cùng scope trong mapping. Chờ Đạt hợp đồng producer/storage/release và Minh căn cứ tái sử dụng, linkage, biên nhận xóa để bind authority. |
| SP-048 / #150 | Đề xuất FOLLOWER_LEVEL ← FOLLOWER_COUNT, GAUGE/LATEST, COUNT; danh sách 8 trường producer còn cần. | Minh chọn channel/kỳ/baseline; Đạt giao provenance/sample contract. Follower quan sát được chưa đủ làm current cho Goal; không tự đặt baseline bằng 0. |
| SP-050 / #152 | Hai kỳ nửa mở theo Asia/Ho_Chi_Minh: P1 [30/11,07/12), P2 [07/12,14/12); consent đã nhận. | P1 thiếu dataset, P2 thiếu weekly coverage. GET 21/12 nằm ngoài cả hai kỳ; không ghép scope lịch sử hay biến lifetime thành số đo tuần. |
| SP-043 / #149 | ROOT đúng bài và metadata OAuth APK đã nhận; trường bắt buộc trong manifest APK reply đã liệt kê. | Nghị nối runtime sau release contracts rồi build có receipt nguồn/artifact. Minh kiểm preflight Samsung trên đúng APK; lượt tiếp chưa gửi Meta. |

Ownership, quyền đọc, follower, consent và metadata OAuth đã nhận: không yêu cầu nhóm giao lại các phần này. Hai ROOT đã đọc chưa thay ROOT riêng cho lượt QA trên APK tích hợp. `observedAt` đầy đủ và các sample ID chưa có trong gói này; không tạo ID hay timestamp thay thế.

## Đầu vào từ Nghị / hàng đợi review

Theo snapshot API 21/12, không có request chính thức gửi `bob35306`. #162 đã APPROVED đúng `75dd4833`; #161 đã COMMENT; #141/#157 đã APPROVED. #156/#158/#159 đã APPROVED nhưng còn Draft/CI lỗi trong snapshot đó; #158 còn CHANGES_REQUESTED của Minh. Chưa khẳng định trạng thái hiện tại của các PR này khi chưa đọc lại API.

- #131: chờ Thiện sửa ranh giới hook với NBSP U+00A0/U+202F, giữ câu sau và ký tự phân cách. Review lại khi head đổi từ `dfb026dd`.
- #114: chờ Thiện đưa decode ảnh khỏi UI thread, kiểm Activity kết thúc khi decode; đưa load/restore qua ViewModel/Repository, giữ CAS/approval/shared image và kiểm restart offline. Review lại khi head đổi từ `46d4235c`.
- Nghị đã giao FAQ/tone/consent/retention, ngân sách AI 0,75 USD/100 lượt, hợp đồng Goal cho SP-049 và đóng góp TV4 cho SP-057/058 theo master plan; không có yêu cầu mới đã được xác minh để trả lời thêm.

PR của Nghị cần Đạt review: #149/#151/#150/#127/#152; #153 cần Minh review. Đây là hàng đợi theo snapshot, chưa phải review request mới.

## Đường tới APK reply

1. Đạt chốt release SHA, schema/slot/thứ tự migration có receipt, key/namespace/shared claim/quota, scope lock chung revoke-dispatch, identity/clock/prune/recovery/settlement và producer/grant contracts.
2. Nghị bind authority/source/content/tone, draft/store/sender, current read/send grants và lifecycle. HTTP transport/Reader và QA E104 đã xong, không tạo thêm fixture để thay bước tích hợp.
3. Build từ source xác định; giao artifact URL, full Android SHA, package/version/variant, APK SHA256, signer SHA256 cùng build receipt nối đúng source với APK. Công cụ Inspect-ReplyApk chỉ xác minh metadata/hash/signature, chưa chứng minh nguồn build.
4. Minh preflight exact APK trên Samsung; Thiện kiểm UI/common APK/install-upgrade/OAuth/Goal progressExact, máy thứ hai/signoff/video theo RC chung.

Phần còn chờ khác: Đạt giao model/tier/priceRevision/gold/8 smoke IDs và SP-057; Minh giao common RC/SP-052; Thiện giao SP-058. Gói này không mở runtime authority, reply thật, AI thật hoặc nghiệm thu. OAuth APK `72c31abe` và fixture E104 không phải APK reply tích hợp.
