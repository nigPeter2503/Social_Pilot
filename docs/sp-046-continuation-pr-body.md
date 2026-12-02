Task: **SP-046** · Tô Lãng Nghị (TV4)
Ticket: #48 · Related merged PRs: #89 (`8ca0a07`), #87 (`8af857a`).
Yêu cầu: F7.B1/B2/B3/N1. Đây là **Draft PR tiếp nối**, chưa nghiệm thu toàn ticket.

Source đã kiểm/commit: **`f02fdc2948a9e83299374d29f8a6f673ae06244e`**; các commit tài liệu sau đó không đổi cây Android đã kiểm.

## Thay đổi

Dashboard đã có repository/contract trên main nhưng còn thiếu nguồn projection bền vững và production composition. PR này bổ sung Room projection candidate cùng factory có gate để chuẩn bị tích hợp với SP-045.

- `RoomAnalyticsSource` + entity/DAO lưu toàn bộ frozen query/namespace/scopes, UUID commit riêng, payload đầy đủ và input references trong cùng transaction. Read/deserialization giữ nguyên ID; replay commit cũ không đẩy nó lên làm latest. Execution/collection ID của từng subject không thay dashboard commit ID.
- `prepareCached` đăng ký query mới từ lịch sử local trên IO, không gọi collector. Reattach giữ commit/errors. `SnapshotProjectionInputs` map lịch sử/last-good và attempt/errors từ port SP-045, pin registry/window/revision và follower theo ChannelScope; dùng PublishedPost production/local ID đã merge. Không ánh xạ views/likes thành impression/reaction, không dùng reach làm impression/ER.
- Publication dùng cùng monitor với ChannelRepository reconnect/invalidation; callback consumer không giữ Room transaction. Repository refresh vẫn kiểm exact commit identity/readback theo fix đã merge.
- `AppContainer.analytics` nối factory có điều kiện, mặc định **DEPENDENCIES_UNAVAILABLE**, không RAM fallback. Collector boundary nhận SP-045; PR không triển khai collector HTTP thứ hai.
- Cập nhật handoff SP-041/045/046, manifest reconciliation và evidence. DTO/query consumer **0.1.0** giữ nguyên; source port thêm bước đăng ký cache.

## Kiểm chứng đã chạy

Baseline kiểm: `8f1438f8a1a861d5bfd79a92b260ddc2e581ede5`. Trước push đã fetch/fast-forward main `1bbf86b1e61c4060ada05f47f54021a12f2053f7`; commit mới chỉ thêm tài liệu SP-057. Toàn bộ hash source Android đã kiểm vẫn khớp manifest.

- JDK Temurin **21.0.13+9**, Gradle **8.13 offline**, compile/target36, min23.
- `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `assembleDebugAndroidTest`: **PASS**. **735/735 JVM / 49 suite**, 0 fail/error/skip; lint **0 lỗi/9 warning**. Analytics validator **75/75**.
- API23 (`emulator-5590`) và API36 (`emulator-5592`), **mỗi API 16/16 Room + 2/2 invocation offline/process-death PASS**. Kiểm same-metadata/different-commit, replay, multi-scope, rollback, storage failure, publication/invalidation, zero/empty/PARTIAL, repository→consumer và projection index query plan. Force-stop/read ở PID mới giữ nguyên commit/snapshot/collection IDs và số 0; offline được xác nhận `Active default network: none`, sau đó khôi phục mạng. Không thay install live API37.
- Lỗi null timestamp đăng ký cache được tái hiện trên cả hai API và sửa đỏ→xanh. Các lỗi JDK25/harness/API24 helper có log riêng; không tăng minSdk hoặc suppress lint.
- `git diff --check` và source hashes: PASS. CI remote sẽ chạy trên head đã push; kết quả local không thay CI.

**Phạm vi bằng chứng:** provider và SnapshotDao history trong mapper test là **MO_PHONG**. Projection/PublishedPost dùng Room thật trên candidate có toàn root v5. Migration test chỉ proposal **v5 roots + projection**, không có Snapshot Room tables. Chưa kiểm combined Snapshot/projection production migration, full UI instrumentation hoặc dữ liệu Meta thật.

## Gate production và bàn giao

AppDatabase production vẫn **v5**, schemas v1–v5 không đổi. Candidate SP-045 đã đối chiếu `bfa61be799ef96a1c4543c50c407d470c8405c94` có Room adapter nhưng **chưa vào main**; không đưa code đó vào dependency âm thầm.

- **Đạt/Thiện:** cấp slot **Snapshot/projection chung**, pin source/target/base/thứ tự; proposal candidate v6 không tự cấp slot, không dùng lại slot SP-041 4→5.
- **Nghị/SP-045:** bàn giao DAO trên cùng AppDatabase, exact-query coordinator bridge và hook background/metadata materialization/invalidation/scoped cleanup; sau slot kiểm fresh/all supported upgrades, rollback/restart/readback và Snapshot query plan.
- **Minh:** xác minh app grant follower/post metrics theo Channel/revision/query/media/version. READ_COMMENTS không thay metric grant. POST dùng ownership import/revalidate hiện hành; local root r+1 không cho phép snapshot r. UUID mapping live 01/12 chỉ có nghĩa trong install đã kiểm.
- **Nghị → Thiện/SP-047:** sau persistence/grant, thu T1 rồi T2 thật tương thích, pin IDs/definition/window/source, tính expected độc lập và so actual/coverage/exclusions; ACK đúng source/binding revision.

**Live reconciliation: NOT_RUN**, 0 Meta request lượt này; không có cặp app production T1/T2. Merge/ACK repository #89 không là nghiệm thu toàn SP-046. Không tự merge hoặc đóng issue từ PR này.

Hồ sơ: [integration và acceptance](https://github.com/nigPeter2503/Social_Pilot/blob/f02fdc2948a9e83299374d29f8a6f673ae06244e/docs/sp-046-production-integration-2026-12-01.md) · [results](https://github.com/nigPeter2503/Social_Pilot/blob/f02fdc2948a9e83299374d29f8a6f673ae06244e/docs/sp-046-production-results-2026-12-01.json) · [source hashes](https://github.com/nigPeter2503/Social_Pilot/blob/f02fdc2948a9e83299374d29f8a6f673ae06244e/docs/sp-046-production-file-manifest.json) · [consumer handoff](https://github.com/nigPeter2503/Social_Pilot/blob/f02fdc2948a9e83299374d29f8a6f673ae06244e/docs/handoffs/sp-046-dashboard-contract.md) · [live manifest](https://github.com/nigPeter2503/Social_Pilot/blob/f02fdc2948a9e83299374d29f8a6f673ae06244e/docs/sp-046-reconciliation-manifest.json).

Reviewers dự kiến theo CONTRIBUTING: Nguyễn Đức Đạt và Đỗ Phước Thiện; chưa gửi review request trong lượt push này.
