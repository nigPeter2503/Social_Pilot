# SP-043 · Transport reply sau bàn giao của Minh

Minh duyệt tối đa một reply thủ công mỗi kênh trên hai bài E100, Facebook trước rồi Instagram. Nội dung được phép là “Phản hồi kiểm thử SocialPilot trên trang demo.” Trước khi gửi, xác minh cả hai kênh trên đúng APK gồm account/channel/revision, comment cấp gốc, ownership và REPLY_COMMENT AVAILABLE. [Phạm vi QA](https://github.com/nigPeter2503/Social_Pilot/pull/149#issuecomment-7889167811) · [Scope hiển thị trên Samsung](https://github.com/nigPeter2503/Social_Pilot/pull/149#issuecomment-7889431819)

Đã thêm MetaManualReplyTransport tham gia boundary CandidateReplyDispatcher.Transport. Facebook dùng POST /v27.0/{commentId}/comments; Instagram dùng POST /v27.0/{commentId}/replies. Payload giữ exactText và token ở Authorization header. Authority phải xác minh đúng context hiện hành trước khi trả Grant. Client chặn redirect, authentication retry, connection retry và retry HTTP503. Thiếu ID hoặc lỗi trả kết quả bất định cho dispatcher giữ UNKNOWN. Chỉ hỗ trợ parent ROOT trong lượt QA hiện tại.

Năm test MockWebServer đều qua: endpoint/payload Unicode FB/IG, revoked/stale authority với 0 request, missing ID và rate-limit, redirect, HTTP503 Retry-After 0 chỉ một request. Lệnh chạy từ android là `gradle --offline :app:testDebugUnitTest --tests '*MetaManualReplyTransportTest'`. Không dùng credential thật trong test.

Các bước còn chờ để nối Inbox

- Đạt giao slot/key binding và nguồn đồng hồ cho shared claim, marker, quota, prune/reconciliation.
- Minh xác nhận quyền và scope/revision/parent trên APK tích hợp sẽ gửi; scope screenshot của bản Samsung hiện tại giữ đúng provenance bản đó.
- Nghị nối authority nguồn/content/tone/version, draft ID/approval và send state vào Inbox/ViewModel, gọi dispatcher dưới cùng scope lock với revoke. Sau đó dựng APK, bàn giao SHA, chạy cả hai preflight trước khi gửi.
- Thiện đối chiếu UI trên bản tích hợp. Khi có replyId thì đọc lại đúng parent/nội dung; khi outcome không rõ giữ UNKNOWN và dừng đối soát.

Minh đã chốt QA lượt 1 từ 72c31abe cho bộ cài/OAuth, còn SHA cho lượt reply giao sau khi hoàn thành binding. [QA lượt 1](https://github.com/nigPeter2503/Social_Pilot/issues/54#issuecomment-7889158213)
