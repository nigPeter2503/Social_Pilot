# SP046 — query payload và storage oracle

Production0.1/query/DTO/shared Room/migration7→8 ALREADY_IMPLEMENTED tại00ac446b07c47f0d39376b646c0610600a8c3a2e. Readback0.2 đã được Thiện xác nhận17/12; không xin ACK lại. Các file mới không đổi registry/DDL/builder/migration.

[Query→input→expected](../evidence/sp-046/handoff-2026-12-17/query-inputs-oracle.json) + [DTO xuất từ projector thật](../evidence/sp-046/handoff-2026-12-17/query-responses.json). Thiện nạp theo id: card follower/permission; chart-gap8điểm/gap không snapshot; post readings+calculated; weekly20; top tie a,z; grouped TOPIC weighted6% từ30/500, FORMAT UNKNOWN/image, hour0 local so17UTC. Null ZERO_DENOMINATOR khác0%;150% không clamp; missing cohort subtotal20 PARTIAL_COVERAGE. Input sample builder AnalyticsFixture sẵn có; response giữ query,batch,definition/units/bounds/coverage/source refs. Test ConsumerQuerySamplesTest chạy input JSON qua AnalyticsProjector, kiểm oracle tay rồi so serialized DTO. Không có collection API mới.

Tái sử dụng [analytics-examples](../contracts/analytics-examples.json) và validator75checks cho rỗng/permission/gap/zero/null/cohort/biên múi giờ; sample không thay semantic production0.1. Query namespace MO_PHONG rõ ràng, không đưa vào production DB.

[O01–O09 máy đọc được](../evidence/sp-046/handoff-2026-12-17/observed-storage-oracle.json) giữ oracle của [packet storage đã có](sp046-observed-storage-readback-2026-12-15.md). [Preview DTO](../evidence/sp-046/handoff-2026-12-17/observed-preview-responses.json) chỉ do Sp046ObservedConsumerDraft hiện hữu tạo; test không xây storage giả. O04–07 kiểm công thức/contract (window30000/30001, missing0, PARTIAL); O01/02/03/08/09 và promotion/last-good của04/05 vẫn durable runtime NOT_RUN.

O05: latest u2 engagement10(time6000), rate=null ZERO_DENOMINATOR(time7000), aggregate PARTIAL. Last-good engagement=u2; rate150% vẫn u1/time3000. Không ghép E10 và rate150 thành snapshot AVAILABLE. Last-good từng metric riêng; refs/time/attempt không bị refresh bởi metric khác.

[Nguồn replay đã commit, hash/source SHA/thời gian gốc](../evidence/sp-046/handoff-2026-12-17/permitted-replay-manifest.json). Chỉ link/replay evidence đã lọc trong phạm vi kiểm chứng hiện hữu; quyền tái dùng vào report/AI và retention vẫn null chờ Minh. I01/I05 follower points; I02/I03 cùng counter readings, replay không là kỳ mới; I04 fake summary bị loại. Không tạo lại hai tuần từ point observations hoặc gọi API mới.

Đạt cần chốt các field/decision còn mở trên payload O: sourceAttemptId FK vào raw failed/success attempt; PK metric(attemptId,definitionId,version), input ordinal; admission order/CAS generation; retention current+per-metric-last-good raw refs; prune RESTRICT hoặc coordinated deletion, recovery state pending/interrupted, rollback before ordinal2. Slot observed sau v9 chỉ dự kiến. Minh giữ current grant/ownership/rights và tombstone/source cleanup. Thiện nhận sample nạp được ngay, Room0.2/runtime/readback/restart chờ quyết định và implementation, không nhận PASS từ preview.

Reason theo cấp: post zero-denominator → ZERO_DENOMINATOR; group không còn post hợp lệ → MISSING_COMPONENT, excludedReasons giữ nguyên ZERO_DENOMINATOR. Không đổi semantic production để ép sample. Lượt oracle đầu phát hiện kỳ vọng group dùng nhầm post reason; đã tách và giữ kiểm chứng cả hai.
