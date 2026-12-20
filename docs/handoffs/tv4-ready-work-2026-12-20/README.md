# SP-044 · Đề xuất bộ ca smoke và nhãn corpus · 20/12/2026

[Phiếu rà nhãn và smoke](ai-review-proposal.json) ghi 10 ca cần phân xử: 6 có đề xuất nhãn, 4 chờ chốt rubric. Bộ smoke đề xuất gồm 4 ca phân loại ở 4 family calibration, 2 reply nháp VI/EN và 2 báo cáo đủ/thưa. Dự toán tham chiếu 0,02496 USD. Trần đã duyệt: 0,01 USD/yêu cầu, 0,30 USD/đợt, 0,50 USD/ngày, 0,75 USD/tổng và tối đa 100 lượt. [Kết quả diễn tập gốc](../../evidence/sp-044/ai-dry-run-2026-12-19/results.json)

| Người | Đầu vào còn chờ |
|---|---|
| Minh | Authority cho đúng kênh/parent, clock tin cậy và IANA zone, ownership/continuity, quyền giữ marker và receipt cleanup khi disconnect. |
| Đạt | Chốt nhãn chuẩn và 4 ca cần rubric, xác nhận tám ID smoke cùng protocol calibration/holdout. Giao model ID, adapter SHA, project/tier, priceRevision, usage/thinking/retry và slot shared claim/quota theo #127. |
| Thiện | Khi consumer QA có binding, kiểm trạng thái mặc định OFF, opt-out và UI phù hợp đợt nghiệm thu. Đầu vào model, gold và quota do Đạt chốt. |

Auto-reply OFF. Lượt này có 0 call bên ngoài, 0 USD phát sinh và 0 reply gửi. Giữ khoản UNCERTAIN khi thiếu usage hoặc outcome chưa rõ; các ca reply thuộc phạm vi bản nháp.
