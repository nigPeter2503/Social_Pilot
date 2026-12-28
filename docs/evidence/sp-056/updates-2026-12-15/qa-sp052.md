# SP056 — bộ QA SP052 đã có, RC vẫn chờ

IMPLEMENTED: cập nhật hồ sơ QA; không phải nghiệm thu runtime mới. Source Android/backend `5937fa642b7597f98fb462dd4e1828729f395e7a`. Minh (`nigPeter2503`) đăng 2026-12-15T11:24:07Z, sửa 2026-12-15T11:31:31Z; Nghị đọc API 2026-12-15T12:10:46.235Z. [Toàn văn và metadata](qa-sp052.json) lưu lời owner, môi trường, giới hạn và E01–E10. [Nguồn owner](https://github.com/nigPeter2503/Social_Pilot/issues/54#issuecomment-7733210186).

CI run49495502859 và artifact16858210554 được kiểm bằng GitHub API: source khớp, android/backend success, artifact socialpilot-debug-apk chưa hết hạn tại thời điểm đọc. Không tải APK. Hash **file APK sau giải nén** `aa091912ee61084a38028d44baf81b9340a5f181869476867cda3c2b0d5820e2`, signer debug `a6e00a1b38f5502cf10a9217f7dba638f6b2cb5467c7e8b9e68d59577dab0320` đều **owner-reported**, không phải Nghị tự kiểm. [CI](https://github.com/nigPeter2503/Social_Pilot/actions/runs/49495502859) · [APK](https://github.com/nigPeter2503/Social_Pilot/actions/runs/49495502859/artifacts/16858210554).

Minh báo backend53/53, JVM807/807, lint0 lỗi/73 cảnh báo. Các raw fail/error/skip không được cung cấp trong comment: giữ null, không suy ra. API23 và36 mỗi75 fixture cases; checkpoint seed/recover hai tiến trình riêng tách với lượt suite thiếu tham số bị bỏ qua. Không cộng suite/checkpoint hoặc nhóm chồng lấp thành tổng mới. APK CI cài/mở/hash đọc lại là owner-reported; instrumentation dùng APK QA build cục bộ cùng source và chữ ký cục bộ, giữ riêng CI APK.

| Ca | Đã có theo Minh (fixture/QA) | Chưa chạy / phụ thuộc | Liên hệ yêu cầu, chỉ documentary |
|---|---|---|---|
| E01 | Loopback HTTPS health UP; simulated FB/IG callback, 303 ACCESS_DENIED, replay 400 INVALID_STATE, no-store. | Real OAuth, external endpoint and Meta callbacks NOT_RUN; SP053 Minh/Thiện. | F1.B1, F1.B2, F1.B3 |
| E02 | Handoff/queue fixture group: 9 cases per API. | Real publish/permalink NOT_RUN; SP025 and authorized test account. | F2.B2, F4.B1, F5.B1, F5.B5 |
| E03 | Queue fixture in E02; no separate count. | Durable IG queue and real duplicate-count NOT_RUN; SP026/PR127. | F5.B2, F5.B3, F5.B4 |
| E04 | CommentRoom fixture disconnect cleanup/rerun. | Disconnect while all integrated workers run NOT_RUN. | F1.B4 |
| E05 | Ledger/checkpoint group: 13 per API; separate two-phase seed/recover across two processes per API. | No real AI. Suite run without checkpoint parameters was skipped and is NOT process-death evidence. | F2.B4, F8.B4, F8.N1 |
| E06 | CommentRoom group: 10 per API; Inbox/cache and snapshot Room also occur in the owner groups below. | D1 live/B0, reply and real analytics require separate evidence. Main excludes open PR127/149/150/151/152/153; no branch-only runtime inferred. | F6.B1, F6.B2, F6.B4, F7.B1, F7.B2, F7.B3 |
| E07 | Inbox cache/discovery/UI and locale group: 12 per API. | Whole integrated offline/VI–EN acceptance still needs common RC and owner signoff. | F9.B1, F9.B2 |
| E08 | Room brief/comment/snapshot group: 31 per API in current schema. | 7→8 NOT_RUN/pending PR127; queue 8→9 pending SP026. Proposed later schema schedule is not approval. | Cross-cutting; no invented allocation |
| E09 | Callback denial/replay results are shared with E01, not additional cases. | Real-account grant lifecycle/permission errors NOT_RUN. | F1.B2, F1.B3 |
| E10 | CI APK clean-installed/opened/hash pulled back on API23 and API36, reported by Minh. | New endpoint APK/checksum, upgrade and receiver replay SP058 pending. Nghị did not download/install/verify signer. | Cross-cutting; no invented allocation |

Các liên hệ trên không phân bổ75 ca hoặc nâng dòng yêu cầu thành ĐẠT. Giữ44 cam kết+2Optional, 19MỘT_PHẦN/20CHƯA_KẾT_LUẬN/5BỊ_CHẶN, ĐẠT0, locked=false, rc=null. E038–E041 và toàn bộ nguồn lịch sử vẫn gắn SHA/result riêng; main5937fa6 không thay thế chúng.

WAIT: Minh/Thiện giao RC Android/backend, HTTPS ngoài máy/callback Meta, APK đúng endpoint và hash/signer mới, kết quả liên thông cùng bản; từng owner signoff; Đạt đồng bộ SP057; Thiện SP058/manifest; video chưa quay/chưa mở thử với người nhận. Bộ QA này dùng base URL https://127.0.0.1/, không phải bộ cài OAuth/live cuối.
