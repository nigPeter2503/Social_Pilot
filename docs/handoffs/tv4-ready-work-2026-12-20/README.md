# SP-050 · Rà wording VI–EN và nguồn hai kỳ · 20/12/2026

[Phiếu wording](wording-review.json) đề xuất KEEP cả 5 cặp: quan sát, thiếu dữ liệu, giả thuyết, thu thập thêm và rà nội dung. Kiểm 15 giá trị resource mặc định/EN/VI, một đối số `%1$s` mỗi chuỗi và đủ tham chiếu tại renderer. Đã đọc ảnh QA hiện có. Hai kỳ thật P1/P2 vẫn thiếu nguồn hoặc coverage. [Manifest hai kỳ](../../evidence/sp-050/handoff-2026-12-17/period-source-manifest.json)

| Người | Đầu vào còn chờ |
|---|---|
| Minh | Giao P1/P2 có scope/account/revision, quyền provider/nguồn, snapshot/collection/attempt IDs, definition version/unit/kind, event/provider bounds, timezone, cohort, coverage và quyền reuse/cleanup. |
| Đạt | Review validator và duplicate-field guard. Xác nhận base/slot, binding producer/provenance và deletion hook. Cấu hình AI, giá và ledger dùng receipt chung #151. |
| Thiện | Nếu cần đồng bộ thuật ngữ với màn khác, phản hồi KEEP/REPLACE từng cặp và gửi VI/EN chính xác, giữ `%1$s`. Sau binding, đối chiếu hiển thị trên app tích hợp. |

Việc rà wording không cần chờ dữ liệu thật. Báo cáo production dùng đúng hai kỳ đã được xác nhận và nguồn có quyền.
