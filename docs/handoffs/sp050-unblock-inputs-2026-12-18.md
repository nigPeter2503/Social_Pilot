<!-- owner-policy-received-20261218 -->
> **Đã nhận quyết định chủ kênh:** [Approval](./sp050-owner-data-consent-2026-12-18/approval.json) · [Policy/version/hash](./sp050-owner-data-consent-2026-12-18/policy.json) · [Binding ready](./sp050-owner-data-consent-2026-12-18/binding-ready.json). Owner report/AI consent and deletion policy received; actual source/coverage/provider grant/release remain pending. Không hỏi lại phần owner đã duyệt.
<!-- /owner-policy-received-20261218 -->

# SP050 — phiếu gỡ chờ theo owner

Chốt phần còn thiếu của hai kỳ thật và wording; đủ nguồn/quyền/slot mới nối report production.

Source base `0eba2a4137ef044d24ecb8bcf8601d84f91d1dd5`; đây là phiếu đầu vào, không phải evidence runtime mới hoặc approval. [JSON](./sp050-unblock-inputs-2026-12-18.json) điền sẵn phần đã biết, giữ null cho xác nhận owner chưa nhận. Packet recipient hiện tại đã cập nhật mainv8, không thay các receipt lịch sử.

## Đã sẵn sàng

- Nghị giữ màn report; flow/history/citations và ordinary-app SIGKILL API23/36 đã có proof.
- P1/P2 bounds và từng artifact present/missing đã điền; không cần owner lập lại manifest.
- E090 ở153 chứng minh clean-install/smoke binaryCI; chưa phải report generation thật.

- [Dùng artifact đã có](https://github.com/nigPeter2503/Social_Pilot/blob/0eba2a4137ef044d24ecb8bcf8601d84f91d1dd5/docs/handoffs/sp050-recipient-handoff-2026-12-18.json) — `docs/handoffs/sp050-recipient-handoff-2026-12-18.json`, SHA256 UTF8-LF `acbe3507c257813ffbf5893498290d7a7b56033f547bfd528574266c4f4a5a7b`.
- [Dùng artifact đã có](https://github.com/nigPeter2503/Social_Pilot/blob/0eba2a4137ef044d24ecb8bcf8601d84f91d1dd5/docs/evidence/sp-050/handoff-2026-12-17/period-source-manifest.json) — `docs/evidence/sp-050/handoff-2026-12-17/period-source-manifest.json`, SHA256 UTF8-LF `325fc816be952cd5c44e286caf08ec8b9eebdab0aa7fbe07f46ce231d8b59fa4`.
- [Dùng artifact đã có](https://github.com/nigPeter2503/Social_Pilot/blob/0eba2a4137ef044d24ecb8bcf8601d84f91d1dd5/docs/evidence/sp-050/lifecycle-2026-12-18/execution.json) — `docs/evidence/sp-050/lifecycle-2026-12-18/execution.json`, SHA256 UTF8-LF `b2aded21d81ce577bf2a417443df6fb2983161d87a85581bd7e60fc7689424ce`.

## Cần trả đúng đầu vào

### R050-P1 — @nigPeter2503

- artifact URL + file SHA256, hoặc xác nhận MISSING/BLOCKED và người có thể cung cấp
- typed scope platform/accountType/nativeAccount/channel/revision, source grant/ownership attestation
- definitionId/version/unit/kind; leaf/snapshot/collection/sourceAttempt IDs
- eventAt/collectedAt/provider bounds/cohort/coverage/freshness; mô tả phần tuần thực sự bao phủ
- report reuse allowed fields; AI reuse allowed fields; retention/delete-on-disconnect rule + receipt

**Sau khi nhận:** Nghị map nguồn hiện có → WeeklySourceManifest, kiểm included/excluded/citations Sau release slot và quyền tương ứng: bind PersistedWeeklyReportAccess.Producer, chạy generation/history; AI chỉ khi có riêng quyền/budget

### R050-P2 — @nigPeter2503

- artifact URL + file SHA256, hoặc xác nhận MISSING/BLOCKED và người có thể cung cấp
- typed scope platform/accountType/nativeAccount/channel/revision, source grant/ownership attestation
- definitionId/version/unit/kind; leaf/snapshot/collection/sourceAttempt IDs
- eventAt/collectedAt/provider bounds/cohort/coverage/freshness; mô tả phần tuần thực sự bao phủ
- report reuse allowed fields; AI reuse allowed fields; retention/delete-on-disconnect rule + receipt

**Sau khi nhận:** Nghị map nguồn hiện có → WeeklySourceManifest, kiểm included/excluded/citations Sau release slot và quyền tương ứng: bind PersistedWeeklyReportAccess.Producer, chạy generation/history; AI chỉ khi có riêng quyền/budget

### R050-WORDING — @PhuocThien06

- Mỗi resource trong5dòng: KEEP hoặc REPLACE; nếu REPLACE trả exact VI/EN
- Giữ placeholder %1$s; nếu không phản hồi thì wording hiện tại chưa được coi owner-approved

**Sau khi nhận:** Nghị áp dụng đúng diff wording và kiểm lại hiển thị VI/EN

## Đầu vào dùng chung

- `SCHEMA-RELEASE@127`: trả một lần tại PR nguồn, các PR còn lại dẫn cùng receipt; không xin lặp.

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
