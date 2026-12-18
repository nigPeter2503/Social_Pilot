# SP042 / SP043 → Minh, Đạt — QA mới, field mapping và B0

Source code: `360ef34a8ea2a748d284e74ddee183613c4ba6b2`. Tài liệu bàn giao mới; không đổi code/schema/registry.

## Đầu vào mới đã nhận

Minh báo READ_COMMENTS/REPLY_COMMENT AVAILABLE trên Samsung/manualqa ngày18/12, FB r1/IG r2, đúng target ở [#44](https://github.com/nigPeter2503/Social_Pilot/issues/44#issuecomment-7827611873) / [#45](https://github.com/nigPeter2503/Social_Pilot/issues/45#issuecomment-7827612448). Đây là owner-reported: 4 comments/nền tảng, một reply/nền tảng + readback; không còn blocker chung “chưa có quyền cả hai”. Chưa phải kiểm Inbox/composer/timeout/auto và không cấp thêm lượt gọi. Không sao chép native IDs ở đây.

## Trace dùng được

SelectedComment được revalidate trong InboxRepository.select, mang query/comment/postContext/currentReplyCapability. Manifest liệt kê từng field, symbol, present/missing, owner và fail-closed. InboxViewModel.compose còn verifiedComposerContext=null; approval port trả false. Thiếu sourceVersion/contentVersion/toneVersion authoritative nên **không tự dựng stamp/hash** để mở suggestion/approve. ReplyComposer giữ exact text; SqlReplyStore là adapter candidate, không production transport.

## B0 sẵn để owner xét

[B0 JSON](sp043-b0-proposal-2026-12-18.json) ghim APK candidate/source manifest/hash/signer sẵn có; APK được rehash lại và khớp receipt. Có phase offline0/0, đề xuất read tối đa4GET, reply tối đa2POST+2GET, retry0, rule cancel/UNKNOWN và evidence path. Bản tích hợp/package/grants hiện hành chưa có nên live phases=WAIT, không chạy. QAmanualqa không chuyển quyền sang qa.sp043.

**Trả lời tại #149:** Minh bổ sung source/APK/hash/signer chính xác của manualqa (chưa có trong nguồn), parent/continuity/dispatch authority; Đạt release schema/marker lifecycle. Nghị bổ sung producer stamps và binding khi đủ. Không xin lại tuple/M2 hay quyết định UNKNOWN/TTL đã ghi ở #160.

[Manifest máy đọc được](sp043-recipient-handoff-2026-12-18.json). Bằng chứng runtime dẫn trong manifest thuộc lượt 17/12, không phải kiểm thử mới ngày 18/12.
