<!-- tv4-review156-verified-20261222 -->
Mình đã review tài liệu SP-057 trên đúng `780e36a417d344fce8b7ef150313933930fa6541`, so với main `d5717ad48fded88e82b7c1f9c938e9338c157f4d` (14 file docs/evidence). Gửi COMMENT, **chưa approve**, giữ các finding của Minh tại review6453123978 và toàn bộ gate RC/production còn mở.

Kiểm mới, chỉ đọc tài liệu/blob offline:
- Tính lại SHA-256: 65/65 file trong index tại17a349ea đúng từng sourceSha;5/5 capturedFile E061–E065 khớp;2/2 log E102 khớp receipt.
- E102 đúng source35918e3dd61dc65350c177da1546e7995377a477:959 JVM/13API37/lint0errors-114warnings;liveReplies/liveReadbacks/aiCalls=0,acceptance=false. Đây là đối chiếu log/receipt, không chạy lại959/13.
- Đếm ma trận tại d6273a8b0b656620b0171c63044a059cd663515c (working-v2),17a349ea533aa301da245deed172ea9f0c6cd5c4 (working-v9) và evidence head9e5a6d37917a3c10f986711af4a782bf4050f6d5: cả ba cùng44 required riêng biệt=33B+11N,19PARTIAL/20UNDETERMINED/5BLOCKED/0ACCEPTED;2optional đềuUNDETERMINED,rc=null/locked=false. Vậy22undetermined/46 không phải số của riêng44required; khác snapshot không làm thay đổi counts ở ba bản đã kiểm.
-42relative links trong báo cáo/phụ lục/offline packet đều tồn tại;git diff --check PASS. CI push50781709542/PR50781719557 SUCCESS đúng head. Không chạy Android/backend/device/provider, không xác nhận lại toàn bộ screenshot/20brief execution hoặc live/RC.

Giữ yêu cầu sửa của Minh:
1. Body và link còn ghim e5aec79f, không đưa người đọc tới bổ sung TV4 ở780e36a4. Đạt cập nhật body/link về revision review hiện hành.
2. Trình bày một snapshot nguồn và mẫu số ngay cạnh mỗi bảng tổng kết, tách44required/2optional. Các số hiện có đúng trong phạm vi từng bảng, nhưng cần thống nhất để người đọc không so20/44 với22/46 như cùng mẫu số. Không tự resolve review của Minh.

**Đầu vào TV4 đủ điều kiện đã làm và bàn giao ngay — đoạn dùng cho báo cáo:**

| Phạm vi SP-056, snapshot working-2026-12-17-v9 tại9e5a6d37917a3c10f986711af4a782bf4050f6d5 | Required44 (33B+11N) | Optional2 |
|---|---:|---:|
| Accepted |0|0|
| Partial |19|0|
| Blocked |5|0|
| Undetermined |20|2|

“TV4 đã bàn giao candidate reply chung [#167](https://github.com/nigPeter2503/Social_Pilot/pull/167), source cbf4ae503632e537eed3db5efd5bfc575bff2d5a;985JVM/90suites,0fail/error/skip,lint0/114 và39API37 executions thuộc source M2 này. Không gán985/39 cho head#149/#151 hoặc RC;seed kết thúc trướcforce-stop không chứng minh killgiữaHTTP. Raw evidence ghim5d831c665da801490a9e402dbd98553642c1a7d6, hồ sơ công bố9e5a6d37917a3c10f986711af4a782bf4050f6d5;AutoOFF,0Meta/AI/spend mới. Shared production wiring/migration/key/clock/authority/grants/fullTTLpurge-reconciliation chưa hoàn tất. Actualhours chưa có nguồn;ma trận/video chưa khóa,không phải signoffRC.”

[Hồ sơ TV4 đã công bố](https://github.com/nigPeter2503/Social_Pilot/blob/9e5a6d37917a3c10f986711af4a782bf4050f6d5/docs/handoffs/tv4-publication-2026-12-22/REPORT.md) · [4review và receipt bàn giao](https://github.com/nigPeter2503/Social_Pilot/issues/59#issuecomment-7946338810). Đạt có thể tích hợp bảng/đoạn trên ngay;không cần xin lạiTV4 cũ/QA lượt1. Ma trận khóa/video vàAPKreplyproduction chưa đủ đầu vào:MinhRC/SP052/authority,Đạtrelease/runtime,ThiệnAPK/hash/signer/máythứhai/signoff;Nghị làm tiếp khi đúnggate. Không tạofixture thayproductionAPK hoặc tự sinhGoalbaseline/P1/P2.
