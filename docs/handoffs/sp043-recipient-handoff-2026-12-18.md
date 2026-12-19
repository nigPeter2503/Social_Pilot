<!-- owner-policy-received-20261218 -->
> **Đã nhận quyết định chủ kênh:** [Approval](./sp043-owner-tone-2026-12-18/approval.json) · [Policy/version/hash](./sp043-owner-tone-2026-12-18/policy.json) · [Binding ready](./sp043-owner-tone-2026-12-18/binding-ready.json). Owner tone policy/version received; authoritative current Facts/source/content and runtime config remain pending. Không hỏi lại phần owner đã duyệt.
<!-- /owner-policy-received-20261218 -->

<!-- current-unblock-20261218 -->
> Packet hiện tại: [SP043 — phiếu đầu vào](./sp043-unblock-inputs-2026-12-18.md). Mainv8/export đã có tại `1ee8e2c1069f48751aed99be3ca8c063121c17c9`; còn chờ candidate slot/authority đúng scope.
<!-- /current-unblock-20261218 -->

# SP042 / SP043 → Minh, Đạt — QA mới, field mapping và B0

Source code hiện tại: `a8763ff314a41e43d6de469af912c24e991e5273`. Các link receipt/source cũ trong JSON giữ đúng phạm vi lịch sử. Tài liệu bàn giao mới; không đổi code/schema/registry.

## Đầu vào mới đã nhận

Minh báo READ_COMMENTS/REPLY_COMMENT AVAILABLE trên Samsung/manualqa ngày18/12, FB r1/IG r2, đúng target ở [#44](https://github.com/nigPeter2503/Social_Pilot/issues/44#issuecomment-7827611873) / [#45](https://github.com/nigPeter2503/Social_Pilot/issues/45#issuecomment-7827612448). Đây là owner-reported: 4 comments/nền tảng, một reply/nền tảng + readback; không còn blocker chung “chưa có quyền cả hai”. Chưa phải kiểm Inbox/composer/timeout/auto và không cấp thêm lượt gọi. Không sao chép native IDs ở đây.

## Trace dùng được

SelectedComment được revalidate trong InboxRepository.select, mang query/comment/postContext/currentReplyCapability. Manifest liệt kê từng field, symbol, present/missing, owner và fail-closed. InboxViewModel.compose hiện gọi SelectedCommentContext.resolve và DurableReplyComposer, có contextGeneration/active guard. Authority mặc định facts→null và storage port unavailable nên thiếu attestation thật vẫn chặn context/approval. Thiếu sourceVersion/contentVersion/toneVersion authoritative nên **không tự dựng stamp/hash** để mở suggestion/approve. ReplyComposer giữ exact text; SqlReplyStore là adapter candidate, không production transport.

## B0 sẵn để owner xét

[B0 JSON](sp043-b0-proposal-2026-12-18.json) ghim APK candidate/source manifest/hash/signer sẵn có; APK được rehash lại và khớp receipt. Có phase offline0/0, đề xuất read tối đa4GET, reply tối đa2POST+2GET, retry0, rule cancel/UNKNOWN và evidence path. Bản tích hợp/package/grants hiện hành chưa có nên live phases=WAIT, không chạy. QAmanualqa không chuyển quyền sang qa.sp043.

**Trả lời tại #149:** Minh chọn đúng installation/source/APK/hash/signer cho lượt tích hợp, parent/continuity/dispatch authority; manualqa metadata còn thiếu chỉ thuộc receipt lịch sử, không mặc định chọn nó làm bản kiểm mới; Đạt trả candidate slot và marker/key lifecycle theo phiếu cụ thể, mainv8/export đã có. Nghị bổ sung producer stamps và binding khi đủ. Không xin lại tuple/M2 hay quyết định UNKNOWN/TTL đã ghi ở #160.

[Manifest máy đọc được](sp043-recipient-handoff-2026-12-18.json). Bằng chứng runtime dẫn trong manifest thuộc lượt 17/12, không phải kiểm thử mới ngày 18/12.
