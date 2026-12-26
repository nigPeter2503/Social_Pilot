<!-- owner-policy-received-20261218 -->
> **Đã nhận quyết định chủ kênh:** [Approval](./sp043-owner-tone-2026-12-18/approval.json) · [Policy/version/hash](./sp043-owner-tone-2026-12-18/policy.json) · [Binding ready](./sp043-owner-tone-2026-12-18/binding-ready.json). Owner tone policy/version received; authoritative current Facts/source/content and runtime config remain pending. Không hỏi lại phần owner đã duyệt.
<!-- /owner-policy-received-20261218 -->

# SP043 — phiếu gỡ chờ theo owner

Gắn producer facts hiện có với receipt authority/stamps thật; không dựng version từ timestamp/hash cache.

Source base `a8763ff314a41e43d6de469af912c24e991e5273`; đây là phiếu đầu vào, không phải evidence runtime mới hoặc approval. [JSON](./sp043-unblock-inputs-2026-12-18.json) điền sẵn phần đã biết, giữ null cho xác nhận owner chưa nhận. Packet recipient hiện tại đã cập nhật mainv8, không thay các receipt lịch sử.

## Đã sẵn sàng

- Nghị đã xác minh resolver/durable composer được nối; sửa packet cũ nói context luôn null.
- Đã phân biệt observation/local facts với authority; không còn xin READ/REPLY chung cho cả hai nền tảng.
- Field trace và B0 proposal giữ nguyên artifact gốc; không tạo tuple hay schema mới.

- [Dùng artifact đã có](https://github.com/nigPeter2503/Social_Pilot/blob/a8763ff314a41e43d6de469af912c24e991e5273/docs/handoffs/sp043-recipient-handoff-2026-12-18.json) — `docs/handoffs/sp043-recipient-handoff-2026-12-18.json`, SHA256 UTF8-LF `459396d71b441729665d50e6d63515b9b493974241d4f3da732a706fb24d192d`.
- [Dùng artifact đã có](https://github.com/nigPeter2503/Social_Pilot/blob/a8763ff314a41e43d6de469af912c24e991e5273/android/app/src/main/java/com/socialpilot/app/ui/inbox/InboxViewModel.java) — `android/app/src/main/java/com/socialpilot/app/ui/inbox/InboxViewModel.java`, SHA256 UTF8-LF `d085a0653171334702ac021b78dca3f715a487da7dd661602ebc854ad0335a68`.
- [Dùng artifact đã có](https://github.com/nigPeter2503/Social_Pilot/blob/a8763ff314a41e43d6de469af912c24e991e5273/android/app/src/main/java/com/socialpilot/app/data/repository/commentai/SelectedCommentContext.java) — `android/app/src/main/java/com/socialpilot/app/data/repository/commentai/SelectedCommentContext.java`, SHA256 UTF8-LF `71bb6ae316f069e846c3d063cdf55f6921edbed1edd991cbafd6de09caadb2ca`.
- [Dùng artifact đã có](https://github.com/nigPeter2503/Social_Pilot/blob/a8763ff314a41e43d6de469af912c24e991e5273/android/app/src/main/java/com/socialpilot/app/core/AppContainer.java) — `android/app/src/main/java/com/socialpilot/app/core/AppContainer.java`, SHA256 UTF8-LF `ebc0e2cab906cac979f0fe1f1c91b82b9b5bdaf7646aa400e879f073e728c7f1`.
- [Dùng artifact đã có](https://github.com/nigPeter2503/Social_Pilot/blob/a8763ff314a41e43d6de469af912c24e991e5273/docs/evidence/sp-043/lifecycle-2026-12-18/execution.json) — `docs/evidence/sp-043/lifecycle-2026-12-18/execution.json`, SHA256 UTF8-LF `6dd7f5e31134c8a9469e60745d254470aeb253d1a6400397411c23bf788313b0`.

## Cần trả đúng đầu vào

### R043-B0 — @nigPeter2503

- Chọn installation thực để kiểm: source SHA/artifactURL/APK SHA256/signer/package; có thể tham chiếu installerCI đã bàn giao nếu đó là bản owner chọn, không tự gán OAuth manualqa sang nó
- Current scope/kênh/revision và target post/comment/parent proof/ownership/continuity; ưu tiên tham chiếu receipt đã có thay chép native IDs
- Duyệt hoặc sửa danh sách GET/count/expected/evidence của B0 đã có; pha read và reply quyết định riêng
- Receipt/symbol trả current source/content attestation cho đúng Facts; bằng chứng non-send đủ tin cậy nếu muốn mở lại UNKNOWN

**Sau khi nhận:** Nghị bind authoritative stamps/current context, chạy selection→draft→approval trên bản được duyệt Read/reply chỉ sau khi owner chốt riêng pha và user cho phép; UNKNOWN tiếp tục chặn retry

### R043-CONFIG — @dat532006

- Reviewed tone/config source symbol + version/language mapping, scope và invalidate-on-change rule; Nghị làm adapter gắn Facts
- Nếu đề nghị chạy AI thật: chọn model/config/price/budget và receipt cho phép evaluation/dataset; không tự cấp VERIFIED/consent

**Sau khi nhận:** Nghị hoàn thiện producer/config bridge, chạy regression với authoritative receipt khi đủ Actual AI/evaluation chỉ sau permission/budget/model prerequisites

## Đầu vào dùng chung

- `SCHEMA-RELEASE@127`: trả một lần tại PR nguồn, các PR còn lại dẫn cùng receipt; không xin lặp.
- `MARKER-BINDING@151`: trả một lần tại PR nguồn, các PR còn lại dẫn cùng receipt; không xin lặp.

## Mẫu phản hồi

Trả lời comment tại PR bằng ID, không cần gửi lại toàn packet. Mỗi mục có thể PROVIDED/MISSING/BLOCKED riêng; không dùng ACK chung thay artifact/decision. FAQ và wording có thể trả quyết định từng item/resource. Khi gửi artifact có dữ liệu nhạy cảm, dẫn nơi chia sẻ phù hợp, không đăng token/private payload lên GitHub.

```text
ID: <request ID>
State: PROVIDED | MISSING | BLOCKED | NOT_APPLICABLE
Value / artifact URL + SHA256: ...
Scope / version / thời hạn: ...
Attested by + thời điểm: ...
Nếu MISSING/BLOCKED: thiếu gì, ai đang có, điều kiện trả được: ...
```

Đầu vào của Nghị đã chuẩn bị trong JSON: audit/scope/bounds/wording/FAQcandidate/RC fields và link QA. Nghị tiếp tục adapter/mapper/UI sau receipt cụ thể; chưa có authority không tự tạo version/grant/coverage/FAQapproved. Review/merge và quyền live vẫn theo quy trình riêng. Không xin lại M2/mainv8/READ-REPLY18/12/maxTTL30ngày.
