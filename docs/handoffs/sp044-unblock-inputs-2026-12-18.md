<!-- owner-faq-approval-current -->
> **ĐÃ DUYỆT NỘI DUNG:** Nghị duyệt6FAQ cho demoSocialPilot trên FB/IG hiện có đến khi sửa/thu hồi. [Approval](./sp044-owner-faq-2026-12-18/owner-approval.json) · [Exacttext/version/hash](./sp044-owner-faq-2026-12-18/approved-content.json). Không xin lại phê duyệt6câu. AutoOFF; evaluation/currentauthority/marker/schema vẫn riêng.
<!-- /owner-faq-approval-current -->

<!-- owner-faq-current -->
> Cập nhật: Nghị đã xác nhận có quyền duyệt Page và yêu cầu tự soạn nội dung. [Bộ6FAQVI–EN để duyệt](./sp044-owner-faq-2026-12-18/README.md) thay yêu cầu tự cung cấp toàn bộ nội dung từ đầu. Current binding/IG authority và model/evaluation/marker/schema vẫn riêng.
<!-- /owner-faq-current -->

# SP044 — phiếu gỡ chờ theo owner

Tách FAQ nghiệp vụ thật khỏi illustrative fixture; chốt evidence/config và binding trusted clock/marker để có thể triển khai tiếp.

Source base `3310439c0da304d515bbb28a33a22420060cca92`; đây là phiếu đầu vào, không phải evidence runtime mới hoặc approval. [JSON](./sp044-unblock-inputs-2026-12-18.json) điền sẵn phần đã biết, giữ null cho xác nhận owner chưa nhận. Packet recipient hiện tại đã cập nhật mainv8, không thay các receipt lịch sử.

## Đã sẵn sàng

- Shared manual/auto race và open-transaction rollback/recover API23/36 đã có.
- Chưa có nghiệp vụ thật để soạn FAQ thật; phiếu điền sẵn câu ứng viên nhưng giữ ILLUSTRATIVE_NOT_CHANNEL_FAQ.

- [Dùng artifact đã có](https://github.com/nigPeter2503/Social_Pilot/blob/3310439c0da304d515bbb28a33a22420060cca92/docs/handoffs/sp044-recipient-handoff-2026-12-18.json) — `docs/handoffs/sp044-recipient-handoff-2026-12-18.json`, SHA256 UTF8-LF `a0b2a1c9db747dbea715d3f377275e2182ebd3953d7d313980c4812a08f9f172`.
- [Dùng artifact đã có](https://github.com/nigPeter2503/Social_Pilot/blob/3310439c0da304d515bbb28a33a22420060cca92/docs/evidence/sp-044/handoff-2026-12-17/faq-candidates.json) — `docs/evidence/sp-044/handoff-2026-12-17/faq-candidates.json`, SHA256 UTF8-LF `e67873c269daa2a96563dcbf48a0158de5c37a28953268555e2cfa214db359fd`.
- [Dùng artifact đã có](https://github.com/nigPeter2503/Social_Pilot/blob/3310439c0da304d515bbb28a33a22420060cca92/docs/evidence/sp-044/lifecycle-2026-12-18/execution.json) — `docs/evidence/sp-044/lifecycle-2026-12-18/execution.json`, SHA256 UTF8-LF `379c0591a5e4ac25cb5c9616f229378ed0cf40786fc11382dce131286375704c`.

## Cần trả đúng đầu vào

### R044-FAQ — @bob35306

- Nghị điền URL nội dung nghiệp vụ đã được phép dùng, scope/ngôn ngữ/hiệu lực/chủ kênh cho từng FAQ cần dùng; không tái xác nhận fixture là FAQ thật
- Chuyển chủ kênh có tên duyệt/sửa/từ chối từng mục; chỉ có receipt thực mới điền approver/time/version/content hash
- Nếu Nghị không phải chủ kênh: cung cấp đầu mối owner thực và câu hỏi còn thiếu

**Sau khi nhận:** Nghị chuyển FAQ thật thành immutable reviewed version; giữ policyOFF khi thiếu approval

### R044-EVAL — @dat532006

- Model/config/price/budget và dataset rights được phép; split calibration/holdout, goldVersion/hash, runner/output perID
- Kết quả đánh giá thực hoặc ghi NOT_RUN; điều kiện false-positive/forbidden/uncertain và reviewed calibration receipt; không suy ngưỡng từ confidence

**Sau khi nhận:** Nghị chạy evaluator khi đủ quyền; bind reviewed evaluation version trước admission

### MARKER-BINDING — @nigPeter2503

- Phối hợp Đạt trả trusted canonical owner/continuity, pinned IANA zone/trusted clock provider
- Key authority/storage lifecycle và concrete marker retention/delete-on-disconnect binding trong maxTTL30ngày đã chốt
- Receipt mapping proof→non-send/revoke/refund; UNKNOWN qua restart, thiếuID/emptylist/timeout không chứng minh chưa gửi

**Sau khi nhận:** Nghị triển khai binding/expiry và shared claim/quota với reviewed proof; không đổi UNKNOWN thành NEVER_SENT khi expiry

## Đầu vào dùng chung

- `SCHEMA-RELEASE@127`: trả một lần tại PR nguồn, các PR còn lại dẫn cùng receipt; không xin lặp.
- `R043-B0@149`: trả một lần tại PR nguồn, các PR còn lại dẫn cùng receipt; không xin lặp.

## FAQ: cách cung cấp thông tin ngắn gọn

Nghị/chủ kênh điền [phiếu4mục](./sp044-channel-faq-intake-2026-12-18.md); có thể trả bằng văn bản trong chat, không cần tự viết JSON.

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
