> Hòa giải hồ sơ khi ghép main ngày 26/12/2026 cho PR #152.
> Source nhánh trước ghép: `276f78ed79834a0c1961db2a2c1f0b2674aa1577`; main: `ab27307c2b65b3cedf175da9365cfa282b36b4b0` (AppDatabase v10).
> Hai phần dưới giữ nội dung bàn giao ngày 20/12, không phải bảng trạng thái hiện hành.
> Các ghi chú còn chờ review/slot hoặc main v7/v8 bên dưới thuộc thời điểm đó.
> Slot đã chốt: alt text10→11 (#169), reply11→12, Goal12→13, Weekly13→14;
> mỗi lượt chỉ đăng ký sau predecessor vào main. Production authority/nguồn/RC vẫn cần bằng chứng riêng.

# SP-050 · Rà wording VI–EN và nguồn hai kỳ · 20/12/2026

[Phiếu wording](wording-review.json) đề xuất KEEP cả 5 cặp: quan sát, thiếu dữ liệu, giả thuyết, thu thập thêm và rà nội dung. Kiểm 15 giá trị resource mặc định/EN/VI, một đối số `%1$s` mỗi chuỗi và đủ tham chiếu tại renderer. Đã đọc ảnh QA hiện có. Hai kỳ thật P1/P2 vẫn thiếu nguồn hoặc coverage. [Manifest hai kỳ](../../evidence/sp-050/handoff-2026-12-17/period-source-manifest.json)

| Người | Đầu vào còn chờ |
|---|---|
| Minh | Giao P1/P2 có scope/account/revision, quyền provider/nguồn, snapshot/collection/attempt IDs, definition version/unit/kind, event/provider bounds, timezone, cohort, coverage và quyền reuse/cleanup. |
| Đạt | Review validator và duplicate-field guard. Xác nhận base/slot, binding producer/provenance và deletion hook. Cấu hình AI, giá và ledger dùng receipt chung #151. |
| Thiện | Nếu cần đồng bộ thuật ngữ với màn khác, phản hồi KEEP/REPLACE từng cặp và gửi VI/EN chính xác, giữ `%1$s`. Sau binding, đối chiếu hiển thị trên app tích hợp. |

Việc rà wording không cần chờ dữ liệu thật. Báo cáo production dùng đúng hai kỳ đã được xác nhận và nguồn có quyền.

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
