Nhờ Đạt và Thiện review candidate SP-046/#127 theo publication head mới trong PR; chưa gửi comment hoặc request review.

Android source vẫn `71845d6`; hai P2 durable-plan/cohort đã fix. Bổ sung mapping có source hashes và offline calculator replay bằng bộ follower SP-045 ngày11/12: hai account1→1, delta0/growth0%, exact provenance và timezone VN PASS. Xem `docs/sp-046-review-2026-12-11.md` và receipt để phân biệt checks mới/lịch sử.

Thiện: đối chiếu DTO/query0.1.0, F3.N4 consumer, null/gap/coverage/freshness/PARTIAL, main-thread/generation/cancel và VI/EN checklist; UI không tính lại metric. Đạt: review transaction/UUID/retention và kế hoạch shared builder/DAO/migration7→8 giữ roots/Snapshot/PublishedPost/publish queue. Không lấy ACK/CI cũ làm approval head mới.

PR giữ Draft. Main vẫn `b5dc95f`/v6; production v8 binding/fresh và1–7→8/integrated consumer/UI/offline/restart/real reconciliation **NOT_RUN_WAIT_MAIN_V7_SHA**. Cần main v7 exact SHA cùng ủy quyền production riêng, consumer ACK mới và2human approvals; chưa Done.
