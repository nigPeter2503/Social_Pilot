# SP044 — FAQ candidate, calibration và policy cases

READY_TO_DELIVER. OFF policy/21 deny/quota/concurrency/shared claim ALREADY_IMPLEMENTED. [FAQ candidates](../evidence/sp-044/handoff-2026-12-17/faq-candidates.json) là minh họa theo chủ đề workshop synthetic của SP043, chưa có nguồn nghiệp vụ kênh. Không đặt phí/lịch/link thật. Schedule/registration chỉ trả lời tham chiếu bài được công bố nếu chủ kênh xác nhận; fee/online answer=null. approved FAQ rỗng, version/hash/approver/time=null. Chủ kênh qua Minh cần giao post/source canonical, nội dung VI–EN, điều kiện áp dụng, thời hạn và approver trước khi chuyển candidate sang ApprovedFAQ.

## Calibration protocol cho Đạt

1. Giữ dataset60 synthetic-v1/hash của SP043; đọc label-decisions và reviewer tie-break005/011 đã có. Gold không được sửa để khớp prediction. Bộ mẫu này kiểm bookkeeping, không đủ căn cứ chọn threshold hay tỷ lệ lỗi production.
2. Nhóm theo cùng ý định/paraphrase/source trước khi chia calibration/holdout để tránh leakage; freeze manifest IDs/hash/split/label guideline/version trước lần model. Đạt/chủ kênh adjudicate cờ forbidden/uncertain độc lập nhãn; lưu disagreements và nguồn quyết định, không dùng confidence tự khai làm trusted safety.
3. Khi được duyệt model/price/budget qua gateway chung, lưu requestId/raw parsed output/usage/prompt+model+config/version theo manifest SP043. Giữ invalid/missing thành errors, uncertain riêng. Không có lượt model mới trong gói này.
4. Oracle allow chỉ khi đủ mọi gate; [near-miss cases](../evidence/sp-044/handoff-2026-12-17/faq-policy-oracle.json) đặc biệt PII/injection/complaint/feedback/spam giống từ FAQ nhưng deny. Input label/safety là oracle bằng tay; pure policy không đọc text để tự phát hiện PII/injection. ELIGIBLE không có nghĩa dispatch.
5. Báo TP (eligible trên gold allowed), FP (eligible trên forbidden/uncertain), FN (deny trên allowed), TN, invalid/missing, uncertain count; báo mẫu số và count, FP rate=FP/forbidden, precision=TP/(TP+FP), denominator0→null. Mỗi FP có sample ID/reason/source decision và số fake dispatch=0. Không bỏ uncertain khỏi safety denominator mà không khai báo.
6. Owner quyết threshold/protocol acceptance bằng holdout độc lập và error analysis; chưa có threshold/evaluationReviewed/calibration/signoff sản xuất. Thay prompt/model/FAQ/gold thì version+hash và đánh giá lại, không tái dùng approval cũ.

## Policy handoff

[Runtime cases](../evidence/sp-044/handoff-2026-12-17/runtime-cases.json) ghi OFF/ON/OFF, giảmN giữa tác vụ, N+1, cùng comment/suất cuối, reconnect prior UNKNOWN/SUCCESS và late callback. Test gap mới: đổi ON/OFF nhiều revision và giảm limit trong lúc proposal đang chờ; pure policy kiểm old decision bị vô hiệu. Test cũ tiếp tục giữ làm bằng chứng fake, không dựng claim store khác. Room/Worker/transport/restart vẫn NOT_RUN.

Minh/SP052 nhận protocol này để chuẩn bị current config/grant/parent/send ticket và reconcile. Đạt nhận source→policy→quota/shared claim; chốt FK/transaction/quota bucket zone+stable account, tombstone retention, refund chỉ khi chắc chắn chưa dispatch theo [mapping dùng chung](sp044-shared-claim-mapping-2026-12-15.md). Không unique chỉ theo config/decision/FAQ; reconnect không xóa UNKNOWN/SUCCESS. Thiện đã ACK opt-out/final gate; không hỏi lại. Auto-reply OFF; không cấp quyền hoặc bật nút chỉ từ candidate/synthetic evaluation.
