# SP056 — phiếu gỡ chờ theo owner

Một phiếu common RC theo người phụ trách; tận dụng E090 thay vì yêu cầu lại smoke đã chạy.

Source base `58d0e139613faefe255ec9f8de793e23813fa556`; đây là phiếu đầu vào, không phải evidence runtime mới hoặc approval. [JSON](./sp056-unblock-inputs-2026-12-18.json) điền sẵn phần đã biết, giữ null cho xác nhận owner chưa nhận. Packet recipient hiện tại đã cập nhật mainv8, không thay các receipt lịch sử.

## Đã sẵn sàng

- Nghị đã chuẩn bị matrix65/46rows, storyboard44steps,8product manifest, E082–E090 và B0 metadata.
- Không còn thiếu smoke chính APKCI23/36; upgrade/recipient/commonRC/liveE2E vẫn WAIT.

- [Dùng artifact đã có](https://github.com/nigPeter2503/Social_Pilot/blob/58d0e139613faefe255ec9f8de793e23813fa556/docs/handoffs/sp056-recipient-handoff-2026-12-18.json) — `docs/handoffs/sp056-recipient-handoff-2026-12-18.json`, SHA256 UTF8-LF `15dde7ec898f864171a7457d8709946535d4e9cb9c0c0c593f447f65d02f4221`.
- [Dùng artifact đã có](https://github.com/nigPeter2503/Social_Pilot/blob/58d0e139613faefe255ec9f8de793e23813fa556/docs/evidence/sp-056/ci-runtime-2026-12-18/execution.json) — `docs/evidence/sp-056/ci-runtime-2026-12-18/execution.json`, SHA256 UTF8-LF `549a3626d8526928d7190018ad3b8e2244b9f6d16177bf39e2cf1e0ae410d3bb`.
- [Dùng artifact đã có](https://github.com/nigPeter2503/Social_Pilot/blob/58d0e139613faefe255ec9f8de793e23813fa556/docs/evidence/sp-056/lifecycle-2026-12-18/b0-preflight.json) — `docs/evidence/sp-056/lifecycle-2026-12-18/b0-preflight.json`, SHA256 UTF8-LF `3159f566aac51977fb03dbfc723ec78c5dee722ac93762e1587e36d596bd0e9e`.

## Cần trả đúng đầu vào

### RC-SOURCE — @nigPeter2503

- Chọn common Android/backend SHA + rcId và kết quả liên thôngSP052 gắn cùng bản
- Endpoint HTTPS ngoài máy + callback Meta và bản cài được build theo endpoint đó; điều kiện/pha được phép kiểm

**Sau khi nhận:** Thiện đóng gói bộ cài đúng RC; Nghị chạy các ca đủ quyền rồi map evidence theo F-code

### RC-PACKAGE — @PhuocThien06

- Sau khi Minh chọn RC: APK URL/hash/signer/package + máy/model/API; clean install/upgrade và tái lập máythứhai với kết quả hoặc BLOCKED
- Owner signoff phần Thiện trên cùng RC, video/slide/8product manifest đang có artifact nào trả link artifact đó

**Sau khi nhận:** Nghị đồng bộ evidence theo RC và quay/mở thử theo storyboard44steps hiện có

### RC-REPORT — @dat532006

- Delta SP057/source/evidence theo đúng RC; signoff phần Đạt và link báo cáo đóng góp
- Model/dataset/usage evidence thật có quyền:20brief10VI10EN,60comments; phần NOT_RUN giữ rõ, không tính fixture như live

**Sau khi nhận:** Nghị đồng bộ matrix/video/manifest8products, không tăng accepted trước owner signoff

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
