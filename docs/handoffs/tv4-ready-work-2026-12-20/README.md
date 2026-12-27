> Hòa giải hồ sơ khi ghép main ngày 26/12/2026 cho PR #149.
> Source nhánh trước ghép: `890f8cc92042c255b4d1f76cbf222d8f9a51c53f`; main: `ab27307c2b65b3cedf175da9365cfa282b36b4b0` (AppDatabase v10).
>
> Hòa giải hồ sơ khi ghép main ngày 26/12/2026 cho PR #151.
> Source nhánh trước ghép: `a75db5f2bce25cf5343d7d69518bc99cef0564a7`; main: `ab27307c2b65b3cedf175da9365cfa282b36b4b0` (AppDatabase v10).
> Các phần dưới giữ nội dung bàn giao ngày 20/12, không phải bảng trạng thái hiện hành.
> Các ghi chú còn chờ review/slot hoặc main v7/v8 bên dưới thuộc thời điểm đó.
> Slot đã chốt: alt text10→11 (#169), reply11→12, Goal12→13, Weekly13→14;
> mỗi lượt chỉ đăng ký sau predecessor vào main. Production authority/nguồn/RC vẫn cần bằng chứng riêng.

# SP-043 · Inbox → Composer và đầu vào runtime · 20/12/2026

[Receipt API36](../../evidence/sp-043/inbox-offline-2026-12-19/inbox-receipt.json) ghi 12 lượt Inbox main và 2 ca Composer fixture. Chuyển FB r1 sang IG r2 áp đúng scope và parent. Thiếu authority thì chặn gợi ý và duyệt. ADB lượt kiểm tiếp theo chưa thấy bản Samsung manualqa. Hai ca reply VI/EN trong đề xuất #151 chỉ tạo bản nháp. [Schema inventory dùng chung](https://github.com/nigPeter2503/Social_Pilot/pull/127) · [Đề xuất smoke](https://github.com/nigPeter2503/Social_Pilot/pull/151)

| Người | Đầu vào còn chờ |
|---|---|
| Minh | Chỉ bản Samsung manualqa còn cache hoặc receipt từng kênh gồm package/build, scope/revision, số hàng, last sync và last attempt. Trước lượt gửi thật, xác nhận quyền REPLY_COMMENT, installation/ownership/continuity, post/comment cha, source version/locale và quy tắc đối soát UNKNOWN. |
| Đạt | Review storage/claim theo M2, giao base/slot cho Draft/Approval/Attempt/Claim và quy tắc giữ/xóa marker. Chốt model/tier/giá và bộ ca draft qua cùng receipt #151. |
| Thiện | Review lại luồng đổi scope/parent và trạng thái duyệt bản nháp. Khi có bản tích hợp, giao log UI có SHA và scope/revision; phần fixture dùng receipt đã có. |

Host dùng export v7 trên head ứng viên. Việc nối schema production chờ base/slot theo #127. B0 cache thật và reply thật giữ trạng thái chờ.

# SP-044 · Đề xuất bộ ca smoke và nhãn corpus · 20/12/2026

[Phiếu rà nhãn và smoke](ai-review-proposal.json) ghi 10 ca cần phân xử: 6 có đề xuất nhãn, 4 chờ chốt rubric. Bộ smoke đề xuất gồm 4 ca phân loại ở 4 family calibration, 2 reply nháp VI/EN và 2 báo cáo đủ/thưa. Dự toán tham chiếu 0,02496 USD. Trần đã duyệt: 0,01 USD/yêu cầu, 0,30 USD/đợt, 0,50 USD/ngày, 0,75 USD/tổng và tối đa 100 lượt. [Kết quả diễn tập gốc](../../evidence/sp-044/ai-dry-run-2026-12-19/results.json)

| Người | Đầu vào còn chờ |
|---|---|
| Minh | Authority cho đúng kênh/parent, clock tin cậy và IANA zone, ownership/continuity, quyền giữ marker và receipt cleanup khi disconnect. |
| Đạt | Chốt nhãn chuẩn và 4 ca cần rubric, xác nhận tám ID smoke cùng protocol calibration/holdout. Giao model ID, adapter SHA, project/tier, priceRevision, usage/thinking/retry và slot shared claim/quota theo #127. |
| Thiện | Khi consumer QA có binding, kiểm trạng thái mặc định OFF, opt-out và UI phù hợp đợt nghiệm thu. Đầu vào model, gold và quota do Đạt chốt. |

Auto-reply OFF. Lượt này có 0 call bên ngoài, 0 USD phát sinh và 0 reply gửi. Giữ khoản UNCERTAIN khi thiếu usage hoặc outcome chưa rõ; các ca reply thuộc phạm vi bản nháp.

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
