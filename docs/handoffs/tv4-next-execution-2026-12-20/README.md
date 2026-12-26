# Kết quả thực hiện W4–5 sau E100

| Ưu tiên | Kết quả | Phạm vi còn mở |
|---|---|---|
| 1 · Inbox/Composer | Ca UI qua trên API37 ở package fixture riêng. Lọc FB handled và IG unhandled, loại IG revision cũ, chọn đúng scope/post/comment cha và chặn gợi ý/duyệt khi thiếu authority. Đã sửa harness chờ Activity RESUMED và kích hoạt nút qua ActivityScenario. | ADB nối Pixel_9; cache E100 ở AVD TV4_Inbox_QA khác. UI trên chính cache E100 chưa chạy. |
| 2 · Reply ứng viên | Thêm CandidateReplyDispatcher dùng SqlReplyStore đã có, reserve → DISPATCHING → đọc payload duyệt → transport → SUCCESS/UNKNOWN. Store bắt buộc CAS chống bấm kép. 5 ca SQLite qua gồm exact bytes và UNKNOWN qua reopen; transport dùng fake. | AppContainer/Inbox chưa gắn dispatcher. Lifecycle owner cần cùng scope lock cho revoke/dispatch. Transport Meta, capability hiện hành và release slot còn chờ. |
| 3 · Marker/quota | 3 ca SQLite và 4 ca JVM qua. Xóa draft/payload khi disconnect; UNKNOWN giữ quota và khóa chung sau reconnect. Clock giả kiểm các mốc 0/29/30/31 ngày, retry vẫn bị chặn khi marker còn. | Chưa có prune TTL production. Thiết kế xóa marker hết hạn và đối soát trước lần gửi sau cần Minh/Đạt chốt. Kết quả mốc 31 ngày kiểm hành vi chặn của candidate còn marker. |
| 4 · Goal | 24 kiểm JVM qua trên head f9b60522: create/edit, CAS, callback, scope, exact progress 0/UNKNOWN/−25%/125%. | Store/write port của probe giả lập. Thiện cần nối form và render progressExact trên app tích hợp. |
| 5 · Schema/nguồn | Đối chiếu #127 f111db19, #149 f987d131, #150 f9b60522, #151 050f9bc9 và #152 276f78ed. Cả năm có cùng export v8. Giữ hai capture follower lịch sử và trường dữ liệu report còn thiếu. | Minh xác nhận metric/nguồn và coverage; Đạt chốt slot/base phát hành. |

Các lần chạy dùng emulator API37 và dữ liệu fixture, 0 lượt gửi Meta, 0 lượt gọi AI. E100 vẫn giữ phạm vi đọc thật/cached đã công bố ở #153.
