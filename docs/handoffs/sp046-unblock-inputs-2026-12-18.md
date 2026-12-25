# SP046 — phiếu gỡ chờ theo owner

Bỏ chờ mainv8/export đã có; xin đúng current source authority và quyết định release candidate.

Source base `1865e71913220e36aa01d2e35b732a37a2f09404`; đây là phiếu đầu vào, không phải evidence runtime mới hoặc approval. [JSON](./sp046-unblock-inputs-2026-12-18.json) điền sẵn phần đã biết, giữ null cho xác nhận owner chưa nhận. Packet recipient hiện tại đã cập nhật mainv8, không thay các receipt lịch sử.

## Đã sẵn sàng

- Đã xác minh mainv8/export qua115; chuẩn bị queue8→9 không cần chờ merge127 để có base8.
- Nghị giữ adapter/mapper/collector integration; M2/rawFK/order/cleanup đã có, không xin thiết kế lại.

- [Dùng artifact đã có](https://github.com/nigPeter2503/Social_Pilot/blob/1865e71913220e36aa01d2e35b732a37a2f09404/docs/handoffs/sp046-recipient-handoff-2026-12-18.json) — `docs/handoffs/sp046-recipient-handoff-2026-12-18.json`, SHA256 UTF8-LF `7e6deec66f19f4474c08ac7f056c586b115766b6e413e3c15709f3566f946432`.
- [Dùng artifact đã có](https://github.com/nigPeter2503/Social_Pilot/blob/1865e71913220e36aa01d2e35b732a37a2f09404/docs/handoffs/main-v8-ready-2026-12-18.md) — `docs/handoffs/main-v8-ready-2026-12-18.md`, SHA256 UTF8-LF `e886251ce2c43b53d3c5f95dcc40b69fc2b8cda8f32c7189d8d6f03fd77db370`.
- [Dùng artifact đã có](https://github.com/nigPeter2503/Social_Pilot/blob/1865e71913220e36aa01d2e35b732a37a2f09404/docs/evidence/sp-046/lifecycle-2026-12-18/execution.json) — `docs/evidence/sp-046/lifecycle-2026-12-18/execution.json`, SHA256 UTF8-LF `2909ae91097e599eb2b931b2925f8d75bc05d5f011355cf53ea16438433a93d4`.

## Cần trả đúng đầu vào

### SOURCE-OBSERVED — @nigPeter2503

- Current grantDigest/ownership/revision/source reuse/retention/delete receipt gắn đúng snapshot/scope
- Artifact nguồn hiện có được phép dùng và symbol/receipt để Authority.current kiểm lại; chưa có ghi MISSING/BLOCKED

**Sau khi nhận:** Nghị bind SqlObservedStore.Authority + collector/ObservedInputReferenceMapper, giữ raw attempt/sample trong cùng transaction Thiện dùng current source/provenance cho dashboard/goal; không suy tuần đủ từ point observations

### SCHEMA-RELEASE — @dat532006

- Phối hợp Minh trả bảng feature→owner→order/slot được phép cho observed0.2, composer/reply/quota, goal, report
- Với slot thực sự được cấp: released baseSHA/export path/version/hash, migration owner và entry point; chưa cấp ghi WAIT + phụ thuộc
- Giữ migration queue8→9 thuộc Minh; không yêu cầu lại mainv8/export đã biết hoặc M2

**Sau khi nhận:** Nghị có thể đăng ký từng candidate vào production đúng base được release; chưa release thì candidate only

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
