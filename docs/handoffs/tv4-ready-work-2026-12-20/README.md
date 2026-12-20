# SP-056 · Worksheet bàn giao SP-057/058 · 20/12/2026

[Worksheet](worksheet.json) ghim E091–E099, liệt kê nguồn đóng góp TV4 và trường người nhận cần điền. E091–E094 là diễn tập URL/backend/QA. E095–E097 ghi Inbox/Composer offline, hồi quy Goal và diễn tập AI. [E098–E099](../../evidence/sp-056/tv4-qa-2026-12-20/samsung.json) tách kết quả 2/2 callback với trạng thái Inbox bị chặn trên Samsung. Ma trận giữ 44 bắt buộc, 2 optional và 0 đạt chính thức; RC chưa khóa và video nghiệm thu chưa quay.

| Người | Đầu vào còn chờ |
|---|---|
| Minh | Chốt cùng SHA Android/backend, HTTPS hostname và callback. Giao kết quả SP-052 từng ca gắn bản cài/owner, có link truy lại. |
| Đạt | Giao báo cáo SP-057, ghi contribution TV4 và dẫn đúng E091–E099 ở phần QA. Sau khi có SHA phát hành, xác nhận báo cáo trùng RC. |
| Thiện | Giao bộ SP-058 đúng RC gồm APK/link/hash/signer/version, log cài mới/nâng cấp trên máy đích và máy thứ hai, signoff cùng link video đã mở thử. |

QA có thể dùng cho báo cáo diễn tập ngay. Các trường phát hành/thiết bị/ký/video trong worksheet để trống cho đến khi có biên nhận.

[E100](../../evidence/sp-056/tv4-qa-2026-12-20/emulator.json) bổ sung kết quả đọc thật và đọc lại cache offline cho Facebook và Instagram sau khi cấp lại OAuth. Dùng kết quả này cho phần kiểm thử Inbox trên máy ảo.
