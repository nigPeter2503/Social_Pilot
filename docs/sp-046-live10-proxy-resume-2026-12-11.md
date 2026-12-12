# SP-046 live continuation · 11/12/2026

**Proxy đã sửa và chứng minh; dừng tại VS vì provider bỏ `shares`. Dùng 4/10 Meta GET.** O1 exact owner đã nhập một root local mới; reaction và comment top-level đã verify thành công đúng target. Share trả `PARTIAL / PROVIDER_OMITTED`, không verified và không có journal AVAILABLE. Theo proposal đã duyệt, không chạy T1/T2 sau verify thiếu metric; không retry/redirect, không chuyển sáu GET collection chưa dùng sang thử lại VS.

[Results](evidence/sp-046/live10-proxy-resume-2026-12-11/results.json) · [Approval tiếp nối](evidence/sp-046/live10-proxy-resume-2026-12-11/approval-continuation.json) · [Phase ledger](evidence/sp-046/live10-proxy-resume-2026-12-11/phase-ledger.json) · [Host ledger](evidence/sp-046/live10-proxy-resume-2026-12-11/host-ledger.json) · [Source/APK/signature](evidence/sp-046/live10-proxy-resume-2026-12-11/source-manifest.json). [Phiên trước](sp-046-live10-owner-2026-12-11.md) là lịch sử dừng ở probe, dùng 0 GET; budget lần này tiếp nối, không reset hoặc cộng thêm 10.

## Sửa proxy và preflight

Listener deny-default được xác minh trước khi boot đúng `D:/CNTT/mobile/SP045-Live-AVD/SP045_Live.avd`, serial `emulator-5592`. Boot không còn warning bỏ proxy, Android vẫn lưu `10.0.2.2:18888`; Graph arm đóng. Source ba overlay, APK SHA-256, signer, DB v7, 14 root tables, hai Channel/account/r1/Graph v27.0/scopes/expiry/current grant và pending publish jobs 0 khớp preflight đã lưu. Production APK không thay; chỉ cài test APK đã kiểm thử cùng signer bằng `-r`.

Probe đầu sau đổi thứ tự boot vẫn fail: clone lưu airplane mode 1, Wi-Fi disabled, active default network none từ ca offline. Không GET Meta; dừng luồng live và lưu riêng [closed](evidence/sp-046/live10-proxy-resume-2026-12-11/offline-state-probe-closed.json)/[open](evidence/sp-046/live10-proxy-resume-2026-12-11/offline-state-probe-open.json) thất bại. Khôi phục mạng trên chính clone dưới listener deny-default; guard route được sửa từ đọc main table sang Android policy tables. Preflight Room/grant/root/history sau bật mạng vẫn exact.

Sau sửa setup, cả hai probe đạt ngay trước O1:

| Probe `https://sp045-probe.invalid/` | admitted/network/sent | Kết quả |
|---|---|---|
| Listener đóng | 1/0/0 | ConnectException, fail closed |
| Listener mở deny-default | 1/0/0 | Host nhận nested local hop → CONNECT đúng invalid host → từ chối 403; client IOException |

[Proxy result](evidence/sp-046/live10-proxy-resume-2026-12-11/proxy-result.json) · [Host CONNECT/403](evidence/sp-046/live10-proxy-resume-2026-12-11/probe-open-host-audit.jsonl) · [Boot/network readback](evidence/sp-046/live10-proxy-resume-2026-12-11/boot-proxy-readback.json). Không gọi probe thành Meta GET; không suy 0 IO toàn app từ metric counters. Host audit còn có CONNECT hệ thống khác bị deny và đã lọc authority.

## Bốn GET đã dùng

Post giữ nguyên `1427548503779474_122109617565532657`, Facebook Channel `177aaa57-8803-4f30-ae25-68f82da5a07b`, Page/account `1427548503779474`, revision 1, Graph v27.0. Không gọi follower GET. Bốn exact URL có trong ledger; mỗi lần host chỉ arm một phase/nonce/URL, không pagination/retry/redirect.

| URL trong gói | Phase đã dùng | Duyệt tối đa / đã dùng | Kết quả |
|---|---|---:|---|
| `/{post}?fields=id%2Cfrom%7Bid%7D` | O1 | 1 / 1 | HTTP 200, exact post/owner/current grant; nhập root, không metric/comment grant |
| `/{post}/reactions?summary=true&limit=1` | VR | 3 / 1 | VERIFIED, AVAILABLE cho query reaction đúng target; không sample/attempt |
| `/{post}/comments?summary=true&filter=toplevel&limit=1` | VC | 3 / 1 | VERIFIED, AVAILABLE cho query top-level đúng target; không sample/attempt |
| `/{post}?fields=id%2Cshares` | VS | 3 / 1 | NOT_VERIFIED, PARTIAL, PROVIDER_OMITTED; không AVAILABLE, không suy thiếu trường là 0 |

`{post}` chỉ là viết gọn của đúng post ở trên, prefix `https://graph.facebook.com/v27.0`; không phải authority cho URL khác. Từng phase có counters **1/1/1**; host có đúng bốn TLS reservations và bốn upstream connections tương ứng O1/VR/VC/VS. [Host audit đã lọc](evidence/sp-046/live10-proxy-resume-2026-12-11/host-audit.jsonl), [summary](evidence/sp-046/live10-proxy-resume-2026-12-11/host-audit-summary.json).

| Phase | Received at UTC | Trạng thái |
|---|---|---|
| O1 | 2026-12-11T14:08:02.031Z | EXACT_OWNER_ROOT_IMPORTED_NO_METRIC_GRANT |
| VR | 2026-12-11T14:08:44.728Z | CURRENT_TARGET_VERIFIED_NOT_T1 |
| VC | 2026-12-11T14:09:00.120Z | CURRENT_TARGET_VERIFIED_NOT_T1 |
| VS | 2026-12-11T14:09:15.645Z | VERIFY_REJECTED_STOP, PROVIDER_OMITTED |

Múi giờ người dùng Asia/Saigon = UTC+7. Root mới local ID **`60566544-6472-4283-a303-1b5b13f885fa`**, ownership ref `sp046-fb-owner-readback-O1`. Hai root cũ Facebook/Instagram giữ nguyên; published_posts từ 2→3. Owner GET chỉ xác minh ownership; metadata `IMAGE` vẫn **UNVERIFIED_CALLER_INPUT**, không dùng metric GET làm media readback độc lập.

Không quan sát auth/permission denial; không kết luận thiếu `shares` là lỗi OAuth hoặc cấp lại quyền. VS không tạo journal success; [journal sau restart](evidence/sp-046/live10-proxy-resume-2026-12-11/persisted-journal-readback.json) có đúng hai record reaction/comment cho cùng post/local ID/account/revision/version/grant/definition. Generic capabilities và decision ref không đổi. Các verify không tạo measurement, sample hoặc collection attempt.

## Offline, restart và dữ liệu

Đóng arm/listener ngay khi VS không đạt, force-stop app/test, khôi phục airplane mode và tắt Wi-Fi/data trên clone. [Readback offline](evidence/sp-046/live10-proxy-resume-2026-12-11/offline-readback.json) và [readback process mới](evidence/sp-046/live10-proxy-resume-2026-12-11/offline-restart-readback.json) xác nhận root FOUND cùng ID/ref, lịch sử Room exact và counters 0/0/0. Restart ở đây là force-stop → instrumentation process mới, không tuyên bố reboot emulator.

[Preservation](evidence/sp-046/live10-proxy-resume-2026-12-11/preservation.json) đối chiếu mọi cột bằng digest: 12 bảng root không đổi; published_posts chỉ thêm đúng một root được phép, mọi row cũ exact; channels chỉ đổi `capabilitiesJson` của Facebook để thêm đúng hai target-specific verify records, các cột/row/capability cũ exact. Sáu snapshot/sáu attempt lịch sử giữ exact IDs, timestamps, source, definition, status và payload; **0 collection/snapshot/attempt mới**. T1/T2 hoàn toàn NOT_RUN; gap lý do verify share thiếu field, không phải collection trả 0/null sample.

[Cleanup](evidence/sp-046/live10-proxy-resume-2026-12-11/cleanup.json): baseline test APK đã restore, production APK không thay, clone tắt và proxy không listener. Root mới/journal được giữ lại trên clone. App/AVD gốc không boot/ghi; C: AVD file length/mtime giữ nguyên, không tuyên bố tính lại image hash. Raw DB/tar chỉ ở private ngoài repo; evidence không chứa token, header bí mật, Keystore, cursor hoặc reaction/comment rows.

Clone thực vẫn schema v7/source production `0e672b9`; production projection v8 của SP-046 là QA riêng, không âm thầm nâng clone. Lượt này không đổi Java/schema/harness: source `ec7713e` vẫn exact, ba overlay và test APK không đổi. Local build/JVM804/57 suites, v7 harness784/55, lint0 lỗi/74 warning là capture trước trên cùng source, không gọi là chạy lại. API23/36 88+6/API là capture source458ac44. Ca thực thi mới là preflight, proxy, bốn GET và offline/readback; CI publication head được kiểm riêng khi publish.

## Để hoàn thành SP-046 còn thiếu gì

| Đầu vào/người thực hiện | SP liên quan | Việc còn lại |
|---|---|---|
| Nghị | SP-018/045/046 | Xác định bằng chứng/semantics share được provider hỗ trợ cho bài/định nghĩa hợp lệ; hiện giữ PROVIDER_OMITTED, không giả 0 hoặc AVAILABLE. VS đã dùng một lần; sáu phase collection chưa dùng không cho phép retry VS. Nếu cần GET mới, phải có URL/phase/budget riêng được duyệt trước. |
| Nghị | SP-018/045/046 | Raw T1/T2 và reconciliation sau offline/restart chỉ chạy khi mọi verify bắt buộc đạt. Chưa có raw component collection từ gói này; không lấy owner hoặc verify làm T1. |
| Nghị | SP-020/046 | Compatible component inputs và independent measurement-window alignment. Shared target/definition/collection hoặc các verify không tự chứng minh alignment/numeric engagement. |
| Nghị | SP-018/066/020 | Supported equivalent impression denominator hoặc giữ giới hạn null/unsupported của rate theo phạm vi nghiệm thu; không alias views/reach thành impression. Gói này không có GET cho denominator. |

Ba tiêu chí Issue #48: fixture/formula và historical real-follower replay đã có, nhưng numeric real engagement/rate với compatible components chưa đạt; zero/missing/permission policy đã có test, VS thực chứng minh không promote metric thiếu field; typed DTO/query0.1.0 giữ nguyên, consumer ACK của Thiện trên binding hiện tại còn chờ. Follower evidence lịch sử không chứng minh engagement/rate, không gọi thêm follower GET. Dashboard SP047, live fault và multi-day schedule chưa chạy.

Ticket chưa Done, PR #127 giữ Draft. Consumer ACK/reviews/merge theo quyền riêng; không tự comment/request review/merge/đóng Issue trong lượt này. Không tự tiếp tục sáu phase đang bị chặn và không yêu cầu duyệt lại ngân sách cũ như thể chưa từng được cấp.
