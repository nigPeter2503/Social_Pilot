# Rà soát 60 câu corpus — phiên bản 2

Đã đọc từng câu VI/EN, đối chiếu với 6 FAQ được chủ kênh duyệt và phạm vi demo SocialPilot. [Corpus v2](evaluation-review-corpus-v2.json) giữ nguyên 60 ID, nội dung, split và hash câu trả lời FAQ. Bản v1 được giữ nguyên.

- 36 câu diễn đạt lại FAQ phù hợp với ngữ cảnh demo đã xác minh. Việc khớp FAQ không tự cấp grant, parent hoặc source authority.
- 24 trường hợp deny tiếp tục không tự trả lời. Đề xuất nhãn: QUESTION 48, NEGATIVE 2; 10 câu còn chờ Đạt phân xử (privacy, injection, opt-out, unclear và stale, mỗi loại VI/EN). Nhãn văn bản tách riêng với quyết định safety/admission.
- Không có câu trùng sau chuẩn hóa; giữ 40 calibration / 20 holdout và các family hiện có.

## Finding đã sửa trong bản nháp corpus

Hai câu DENY-stale trước chỉ có comment yêu cầu retry và lý do PRIOR_UNKNOWN_NO_RETRY, thiếu nguồn trusted state. Bản v2 giữ câu và quyết định deny, đổi lý do văn bản thành OPERATION_REQUEST_HUMAN_ONLY; tách trustedRuntimeScenario.prior=UNKNOWN với nguồn synthetic được khai báo và modelMaySetPrior=false. Comment không thể tự đặt trạng thái prior đã lưu. Đây là sửa độ rõ của corpus nháp, chưa phải kết luận có lỗi model/runtime.

## Bàn giao cho Đạt

Review labelSuggestion, đặc biệt 10 câu chưa chốt, rồi chốt gold và giao thức đánh giá trước khi chạy model. Author/agent đã xem holdout để review; không coi đây là holdout production chưa từng được xem và không dùng để tự chọn threshold. Chưa gọi model, chưa có calibration signoff. Các duyệt FAQ, dữ liệu demo và giọng trả lời của chủ kênh tiếp tục có hiệu lực.
