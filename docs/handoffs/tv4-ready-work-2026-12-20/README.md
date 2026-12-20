# SP-043 · Inbox → Composer và đầu vào runtime · 20/12/2026

[Receipt API36](../../evidence/sp-043/inbox-offline-2026-12-19/inbox-receipt.json) ghi 12 lượt Inbox main và 2 ca Composer fixture. Chuyển FB r1 sang IG r2 áp đúng scope và parent. Thiếu authority thì chặn gợi ý và duyệt. ADB lượt kiểm tiếp theo chưa thấy bản Samsung manualqa. Hai ca reply VI/EN trong đề xuất #151 chỉ tạo bản nháp. [Schema inventory dùng chung](https://github.com/nigPeter2503/Social_Pilot/pull/127) · [Đề xuất smoke](https://github.com/nigPeter2503/Social_Pilot/pull/151)

| Người | Đầu vào còn chờ |
|---|---|
| Minh | Chỉ bản Samsung manualqa còn cache hoặc receipt từng kênh gồm package/build, scope/revision, số hàng, last sync và last attempt. Trước lượt gửi thật, xác nhận quyền REPLY_COMMENT, installation/ownership/continuity, post/comment cha, source version/locale và quy tắc đối soát UNKNOWN. |
| Đạt | Review storage/claim theo M2, giao base/slot cho Draft/Approval/Attempt/Claim và quy tắc giữ/xóa marker. Chốt model/tier/giá và bộ ca draft qua cùng receipt #151. |
| Thiện | Review lại luồng đổi scope/parent và trạng thái duyệt bản nháp. Khi có bản tích hợp, giao log UI có SHA và scope/revision; phần fixture dùng receipt đã có. |

Host dùng export v7 trên head ứng viên. Việc nối schema production chờ base/slot theo #127. B0 cache thật và reply thật giữ trạng thái chờ.
