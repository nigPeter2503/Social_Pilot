> Hòa giải hồ sơ khi ghép main ngày 26/12/2026 cho PR #153.
> Source nhánh trước ghép: `642011f31c8bb25ac6c7473546838fa549e29fd0`; main: `ab27307c2b65b3cedf175da9365cfa282b36b4b0` (AppDatabase v10).
> Hai phần dưới giữ nội dung bàn giao ngày 20/12, không phải bảng trạng thái hiện hành.
> Các ghi chú còn chờ review/slot hoặc main v7/v8 bên dưới thuộc thời điểm đó.
> Slot đã chốt: alt text10→11 (#169), reply11→12, Goal12→13, Weekly13→14;
> mỗi lượt chỉ đăng ký sau predecessor vào main. Production authority/nguồn/RC vẫn cần bằng chứng riêng.

# SP-056 · Worksheet bàn giao SP-057/058 · 20/12/2026

[Worksheet](worksheet.json) ghim E091–E099, liệt kê nguồn đóng góp TV4 và trường người nhận cần điền. E091–E094 là diễn tập URL/backend/QA. E095–E097 ghi Inbox/Composer offline, hồi quy Goal và diễn tập AI. [E098–E099](../../evidence/sp-056/tv4-qa-2026-12-20/samsung.json) tách kết quả 2/2 callback với trạng thái Inbox bị chặn trên Samsung. Ma trận giữ 44 bắt buộc, 2 optional và 0 đạt chính thức; RC chưa khóa và video nghiệm thu chưa quay.

| Người | Đầu vào còn chờ |
|---|---|
| Minh | Chốt cùng SHA Android/backend, HTTPS hostname và callback. Giao kết quả SP-052 từng ca gắn bản cài/owner, có link truy lại. |
| Đạt | Giao báo cáo SP-057, ghi contribution TV4 và dẫn đúng E091–E099 ở phần QA. Sau khi có SHA phát hành, xác nhận báo cáo trùng RC. |
| Thiện | Giao bộ SP-058 đúng RC gồm APK/link/hash/signer/version, log cài mới/nâng cấp trên máy đích và máy thứ hai, signoff cùng link video đã mở thử. |

QA có thể dùng cho báo cáo diễn tập ngay. Các trường phát hành/thiết bị/ký/video trong worksheet để trống cho đến khi có biên nhận.

[E100](../../evidence/sp-056/tv4-qa-2026-12-20/emulator.json) bổ sung kết quả đọc thật và đọc lại cache offline cho Facebook và Instagram sau khi cấp lại OAuth. Dùng kết quả này cho phần kiểm thử Inbox trên máy ảo.

---

# SP-046 · Nguồn follower và base schema · 20/12/2026

Base đã đối chiếu là main `1ee8e2c` và export Room v8. Diff v7→v8 thêm `analytics_projection_commits` và `analytics_projection_executions`. #127 và #152 có cùng export v8. Head #149, #150 và #151 vẫn mang export v7. [Inventory các bảng candidate và checksum export](schema-inventory.json)

Hai cặp follower FB/IG từ capture SP-045 có định nghĩa GAUGE/LATEST, đơn vị COUNT, mốc COLLECTION và hai quan sát cách nhau khoảng 97 giây. Có thể dùng làm tham chiếu đối chiếu mapping `FOLLOWER_LEVEL` khi scope hiện tại được xác nhận. Hai điểm này chưa đủ coverage cho DELTA tuần. [Replay nguồn đã lọc](../../evidence/sp-046/review-2026-12-11/real-input-mapping.json)

| Người | Đầu vào còn chờ |
|---|---|
| Minh | Receipt `SOURCE-OBSERVED` gồm scope/account/revision, ownership, grantDigest, quyền đọc/tái sử dụng, definition version và chất lượng; ghim snapshot/collection/attempt và coverage nếu xác nhận số theo kỳ. |
| Đạt | Xác nhận base phát hành và thứ tự/slot cho observed 0.2, reply/quota, Goal và report. Giữ slot IG queue 8→9. Main v8 và export đã có. Review adapter/readback trên head hiện tại. |
| Thiện | ACK DTO đã có. Sau khi producer/binding được nối, giao readback SP-047/SP-049 trên app tích hợp, có SHA, scope/revision, bounds, giá trị hoặc lý do thiếu dữ liệu, và provenance. |

Các bảng candidate trong inventory phục vụ review schema. Collector production 0.2 chờ nguồn và schema phát hành.
