# 04 · Diễn tập AI offline

8 lượt thử qua `AiGateway` với fake provider và ledger JVM. Chi phí thật 0 USD, 0 request tới provider bên ngoài, 0 reply gửi. Auto-reply OFF, `evaluationReviewed=false`, `runAuthorized=false`.

| Nhóm | Kết quả |
|---|---|
| Phân loại · 4 ca calibration | 2 dự đoán hợp lệ, gồm 1 đúng và 1 sai. 1 output sai định dạng và 1 thiếu output vẫn nằm trong mẫu số 4. Ma trận có 2 ô đếm, QUESTION → QUESTION và QUESTION → SPAM. Cả hai ca lỗi đi qua parser và trả MALFORMED. Fixture tách thiếu output dựa trên sự kiện fake provider |
| Reply VI/EN | 2 bản nháp ở trạng thái SUGGESTED, chưa duyệt, 0 send |
| Báo cáo kỳ đủ/thưa | Kỳ đủ khớp số nguồn. Kỳ thưa giữ PARTIAL, rate null và lý do MISSING_DENOMINATOR_OR_NUMERATOR. Output hợp lệ giữ citation. Validator từ chối số không có nguồn và trường trùng |

Các nhãn kỳ vọng dùng đề xuất đã rà của corpus v2 để kiểm cơ chế chấm. Corpus 60 và split 40/20 qua validator, 10 ca còn chờ Đạt được loại khỏi mẫu chấm fixture. Validator FAQ xác nhận nội dung đã duyệt cùng trạng thái runtime OFF.

## Đối soát ledger mô phỏng

| Dự toán 8 ca | Tổng các lượt giữ chỗ trước gọi | Chi phí mô phỏng đã quyết toán | Dư giữ chỗ |
|---:|---:|---:|---:|
| 0,024960 USD | 0,010037 USD | 0,003520 USD | 0 USD |

Dự toán dùng token lập ngân sách 2.000/256, 4.000/512 và 8.000/2.048. Gateway dùng trần call 256 cho phân loại/reply và 512 cho báo cáo, theo ceiling của model giả 512. Giá giả tính thinking token thành output theo quy tắc Gemini hiện có. Tổng giữ chỗ là tổng 8 lần reserve suốt đợt. Số committed từng lượt, usage, giá và trần đều có trong [results.json](results.json).

Các probe ledger riêng chặn trước lượt vượt 0,01 USD/yêu cầu, 0,30 USD/đợt, 0,50 USD/ngày theo Asia/Ho_Chi_Minh, 0,75 USD/tổng và 100 lượt. Hai probe thiếu usage và settlement UNKNOWN dừng lượt sau, mỗi probe giữ nguyên 0,01 USD reserve. Trần mỗi yêu cầu, mỗi đợt, tổng và số lượt được kiểm ở bộ điều phối diễn tập. `BudgetLedger` thực hiện reserve, chặn theo ngày, quyết toán và giữ khoản UNCERTAIN.

## Chạy lại

Từ checkout #151 có thư mục này, mở PowerShell. Dùng Node.js, JDK, Android SDK API36 và Gradle cache đã chuẩn bị. Tạo hai checkout riêng theo SHA đã ghim.

```powershell
git worktree add --detach ../sp043-dry-run e0ced4f7533f8a8d3ec6c689a71c3aa78afd2079
git worktree add --detach ../sp050-dry-run 494460eb9c24880dafd2e599276bac5e9a4ce9fa
& ./docs/evidence/sp-044/ai-dry-run-2026-12-19/run.ps1 -CommentCheckout ../sp043-dry-run -ReportCheckout ../sp050-dry-run
```

Nếu thiếu object, fetch nhánh #149/#152 trước khi vào chế độ offline. Có thể truyền `-GradleExecutable` để dùng Gradle 8.13 đã cài, hoặc `-OutputDirectory` để chọn chỗ ghi kết quả. Mặc định kết quả nằm trong một thư mục tạm mới. Runner xác minh hash nguồn, chạy validator corpus/FAQ và ép chạy lại 31 ca JVM ở #149 cùng 7 ca JVM ở #152 qua Gradle offline. Init script chỉ thêm fixture vào source set JVM của lần chạy. [Bộ ca đã ghim](selection.json) · [Prediction fixture](simulated-predictions.jsonl)

Lần chạy lại bằng runner trong thư mục này khớp SHA-256 của `results.json` từng byte trên checkout kiểm thử. SHA-256 của bản LF là `3fdcef14d90111863248be113f00dc99ca08085f02ecdbc1934668b4763b7ee4`.

Đầu vào còn chờ Đạt gồm model ID/adapter SHA và project/tier cho từng tác vụ, `priceRevision` kèm bảng giá và quy tắc thinking/usage, link/SHA bộ nhãn chuẩn và phân xử 10 nhãn, ID của 8 ca smoke thật và giao thức đánh giá trên split. [Trao đổi trên #151](https://github.com/nigPeter2503/Social_Pilot/pull/151#issuecomment-7863299817)
