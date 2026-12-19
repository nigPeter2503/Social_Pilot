# SP048 — phiếu gỡ chờ theo owner

Chọn metric có bằng chứng đủ cho goal trước; không dùng cumulative/observed total như DELTA tuần.

Source base `29735d7961d08185a495308933fc8158a08e76f6`; đây là phiếu đầu vào, không phải evidence runtime mới hoặc approval. [JSON](./sp048-unblock-inputs-2026-12-18.json) điền sẵn phần đã biết, giữ null cho xác nhận owner chưa nhận. Packet recipient hiện tại đã cập nhật mainv8, không thay các receipt lịch sử.

## Đã sẵn sàng

- Goal persistence/calculator/oracle và open-transaction SIGKILL API23/36 đã có.
- Chốt fail-closed khi thiếu interval/cohort; không thêm phép suy DELTA mới.

- [Dùng artifact đã có](https://github.com/nigPeter2503/Social_Pilot/blob/29735d7961d08185a495308933fc8158a08e76f6/docs/handoffs/sp048-recipient-handoff-2026-12-18.json) — `docs/handoffs/sp048-recipient-handoff-2026-12-18.json`, SHA256 UTF8-LF `4120d769f7d919399a80bb5206d522a2c413cab026ad3bfb5c0b7ab592fa9db7`.
- [Dùng artifact đã có](https://github.com/nigPeter2503/Social_Pilot/blob/29735d7961d08185a495308933fc8158a08e76f6/docs/evidence/sp-048/lifecycle-2026-12-18/execution.json) — `docs/evidence/sp-048/lifecycle-2026-12-18/execution.json`, SHA256 UTF8-LF `715c7f115301d18110c43a39861292265f4446ff15c2f9f56f733362e8f42b05`.

## Cần trả đúng đầu vào

### R048-METRIC — @nigPeter2503

- Trong nguồn owner cho phép, chỉ ra metric/scope/revision dùng trước cùng snapshot/leaf/attempt/version/unit/quality/provenance
- Nếu dùng DELTA: actual interval/cohort và reset/freshness proof; thiếu thì ghi unavailable, không buộc cung cấp DELTA để dùng metric khác

**Sau khi nhận:** Nghị nối Sp046GoalSourceMapper/PersistedGoalReader.Producer.read từ attested source; source chưa đủ remains unavailable

### R048-UI — @PhuocThien06

- Chọn consumer/symbol trên SP049 và source head để nối saveRevision/prepare/calculate/deliver hiện có sau release
- Trả kết quả/blocked reason theo ca: tạo→mở lại, sửa→revision mới, CAS conflict, stale scope, A/B/r+1,0/null/>100%; dùng exact envelope/sample đã giao

**Sau khi nhận:** Nghị phối hợp nối producer; Thiện nối form/consumer và chạy ca đủ đầu vào

## Đầu vào dùng chung

- `SOURCE-OBSERVED@127`: trả một lần tại PR nguồn, các PR còn lại dẫn cùng receipt; không xin lặp.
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
