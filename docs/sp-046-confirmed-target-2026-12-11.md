> Đính chính đầu vào sau D1: user xác nhận chỉ gửi Messenger, chưa từng nhìn thấy số share; khi kiểm canonical post link thì “không thấy hiện”. **Không có UI count dương đã quan sát để kết luận API mất dữ liệu.** [Điều tra và giới hạn kết luận](sp-046-shares-input-investigation-2026-12-12.md). API count vẫn UNKNOWN;8/22GET,14slots khóa, không GET mới.

> Hiện hành sau D1 ngày12/12: **đã dùng1/1GET, tổng8/22;14slots vẫn khóa**. HTTP200 exact post/owner, attachment photo122117042601532657, shares ABSENT→PROVIDER_OMITTED; đã dừng, offline/restart bảo toàn và restore/tắt clone. [Report/budget/readback hiện hành](sp-046-shares-object-d1-2026-12-12.md). Các đề xuất/trạng thái phía dưới là capture trước D1, không phải quyền retry hoặc mở phase sau.

> Hiện hành: đã chuẩn bị [SHARES_OBJECT_D1 trực tiếp trên clone](sp-046-shares-route-2026-12-12.md), không cần app secret/backend hoặc chờ Minh cho bước này. Một URL mới, tối đa1GET **chưa duyệt/chưa dùng**;7/21 và14slots khóa giữ nguyên. Harness mới chỉ build/unit, chưa cài/chạy live; metadata OAuth vẫn là proposal riêng tùy chọn.

> Cập nhật 12/12/2026: đã nhận [đối chiếu của Minh](https://github.com/nigPeter2503/Social_Pilot/issues/48#issuecomment-7638957161). Cùng grant revision1 khớp từ SP045/NEW_VS; metadata tháng 11 chưa nối được với credential hiện hành. [Báo cáo và đề xuất riêng1GET debug_token](sp-046-oauth-follow-up-2026-12-12.md): approved0/used0, runtime bảo mật/binding chưa sẵn sàng. Không Graph GET mới;7/21 và14slots khóa giữ nguyên.

# SP-046: ngân sách đã duyệt, NEW_VS dừng vì provider thiếu shares

**Phần thực thi hợp lệ trong lượt này đã hoàn tất; chưa đủ bằng chứng để báo SP-046 hoàn thành nghiệp vụ.** User duyệt toàn bộ ngân sách hiện hành trong chat, được bind vào proposal9GET/3URL/9phase của target đã xác nhận. NEW_VS chạy đầu tiên, **HTTP200 / exact ID / no error / shares ABSENT**, adapter `PARTIAL / PROVIDER_OMITTED`, `verified=false`. Đã dùng **1/9 GET mới**, tổng SP-046 **7/21**; **8 phase mới và6 slots cũ bị khóa**. Không retry, redirect, paging, đổi endpoint/target/grant hoặc chạy phase sau để vượt gate.

[Approval hiện hành](evidence/sp-046/confirmed-target-2026-12-11/approval.json) · [Results](evidence/sp-046/confirmed-target-2026-12-11/results.json) · [Cumulative host ledger7GET](evidence/sp-046/confirmed-target-2026-12-11/cumulative-host-ledger.json) · [Ledger21slots](evidence/sp-046/confirmed-target-2026-12-11/phase-ledger.json). Proposal9GET với approved0 trong capture trước vẫn là lịch sử; receipt mới là authority thực thi, không reset bất kỳ request cũ nào.

## Kết quả thực thi

| Mục | Kết quả |
|---|---|
| Target / root hiện có | `1427548503779474_122117042619532657` / `abbd6400-7e2c-414a-9158-568b230f9f76`, ownership ref `fb-post-from`. User xác nhận đúng bài; owner read L1 cùng grant đã có. Không import hoặc owner GET mới. |
| Exact URL đã dùng | `https://graph.facebook.com/v27.0/1427548503779474_122117042619532657?fields=id%2Cshares` |
| Phase | NEW_VS, đúng1GET; counters admitted/network/sent **1/1/1**, host **1 Graph TLS reservation /1 upstream**. |
| Response | HTTP200, OBJECT, post ID MATCH, no provider error, `shares` ABSENT; không count, không AVAILABLE, không share journal mới. |
| Receipt sau restart | NEW_VS `used=true / passed=false`; failedVS/VS2/L1 giữ nguyên. Không coi instrumentation `OK(1test)` là metric verification pass. |
| Root / grant / sample / attempt mới | 0 /0 /0 /0. Không có T1/T2 hoặc null sample mới; collection chưa bắt đầu. |
| Chưa chạy | NEW_VR, NEW_VC, NEW_T1R/C/S, NEW_T2R/C/S. Không chuyển slots sang follower/Insights/sharedposts. |
| Media / identity | IMAGE vẫn `UNVERIFIED_CALLER_INPUT`; provider pfbid mapping chưa có, user target confirmation được ghi riêng. GET metric không xác minh media. |

Timestamp exact nằm trong [response report](evidence/sp-046/confirmed-target-2026-12-11/NEW_VS.json) và [host audit](evidence/sp-046/confirmed-target-2026-12-11/host-audit.jsonl): Android `receivedAt` và UTC clock host được giữ riêng, không sửa clock để tạo alignment. API không trả lỗi quyền trong response này; nguyên nhân thiếu trường vẫn chưa chứng minh, không suy count0/unsupported cố định/cần reconnect.

## Bảo toàn clone và kiểm chứng

- Source/APK/signature khớp manifest; đúng clone liên tục SP045_Live trên D:, package manualqa. DBv7, Channel/account/revision1/v27.0, grant digest/scopes/expiry còn hạn, pending publish0, 14root tables và Room history khớp baseline L1.
- Listener deny-default trước boot; Android proxy10.0.2.2:18888, policy route/active network đúng. Ngay trước live: closed probe ConnectException1/0/0; open probe host CONNECT `sp045-probe.invalid` và403, client1/0/0. Host chỉ kiểm CONNECT/SNI; exact method/URL do client budget +phase arm khóa. Không suy0IO toàn app từ metric counters.
- Offline force-stop→process mới readback **mọi cột14bảng gốc, hai journal VR/VC và6snapshot/6attempt cũ exact**. Eight new phases unused; old six collection phases unused. Production APK không đổi, baseline test APK restored đúng hash, clone offline/tắt và gate đóng. AVD gốc không boot, image length/mtime không đổi; không tuyên bố full image hash.
- Source test-only **`33beea61d74c4eb4b88d95c994da302466ae671c`**: build app/test APK, JVM **828/61suites**, pinned harnessv7 **806/59**, lint mỗi bên **0error/74warning**, Node **26/26**, proxy loopback **6/6 PASS**. Source mới thực chạy preflight/probes/NEW_VS/offline readback. Production source458ac44/formula/DTO/schema không đổi; API23/36 **88+6/API** là lịch sử trên458ac44, không rerun.
- Chạy mới **75 fixture checks MO_PHONG** và calculator replay dữ liệu follower thật của **2account**: delta0/growth0%, exact provenance và tuần Asia/Ho_Chi_Minh PASS. Đây là offline calculator replay; production Room/mapper/consumer v8 replay đã có evidence lịch sử riêng, không được gọi là thực thi mới trên source33beea6.

[Source/hash/signature](evidence/sp-046/confirmed-target-2026-12-11/source-manifest.json) · [Preservation](evidence/sp-046/confirmed-target-2026-12-11/preservation.json) · [Cleanup](evidence/sp-046/confirmed-target-2026-12-11/cleanup.json) · [Fixtures](evidence/sp-046/confirmed-target-2026-12-11/analytics-fixtures.txt) · [Follower mapping](evidence/sp-046/confirmed-target-2026-12-11/follower-real-input-mapping.json).

## Tự review correctness

Baseline main6939a62/v7, production implementation458ac44, harness mới33beea6. Phạm vi gồm Provider/registry/binding/journal/collector/projection/DTO và protocol9GET. **Không xác lập thêm production defect có đủ evidence trong phạm vi đã rà.** Không phải kết luận code không có lỗi; static review và test mock không thay nghiệm thu provider thật.

| Boundary đã rà | Obligation, probe và cơ chế bác bỏ nghi vấn |
|---|---|
| [PostVerificationSession](../android/app/src/main/java/com/socialpilot/app/data/repository/metrics/PostVerificationSession.java) → [journal](../android/app/src/main/java/com/socialpilot/app/data/repository/metrics/PostVerificationJournal.java) | PARTIAL không được ghi AVAILABLE; exact current grant/root/ownership ref/prior journal phải giữ trước CAS. Live NEW_VS failed và DB toàn cột exact xác nhận không có write trái phép. |
| [Default Provider](../android/app/src/main/java/com/socialpilot/app/data/repository/analytics/DefaultAnalyticsProvider.java) → [factory](../android/app/src/main/java/com/socialpilot/app/data/repository/analytics/AnalyticsProductionFactory.java) → [Room source](../android/app/src/main/java/com/socialpilot/app/data/local/analytics/RoomAnalyticsSource.java) | Cùng DB/store/planner/API_THAT; immutable query/UUID được validate trước collect và commit, replay không promote sequence, không fallback RAM. Device migration/replay/rollback là history đã pin; source hiện tại không đổi production. |
| [Mapper](../android/app/src/main/java/com/socialpilot/app/data/local/analytics/SnapshotProjectionInputs.java) → [calculator](../android/app/src/main/java/com/socialpilot/app/domain/analytics/AnalyticsCalculator.java) | Mapper giữ clock/source/definition; same collection/tag không hợp thức hóa clock lệch. Regression hiện tại ép sequential clocks và missing component → null/reason. Default alignment null có chủ đích, không phải thiếu wiring có thể tự gán tag để sửa. |
| [Repository](../android/app/src/main/java/com/socialpilot/app/data/repository/analytics/DefaultAnalyticsRepository.java) → queued consumer | Hai refresh còn active với completion cũ queued, revision/query đổi, cancel trước delivery phải loại callback cũ. JVM cases `newestAttemptWinsEvenWhenOlderCompletionIsAlreadyQueued`, revisionChange/cancel/queryChange PASS; generation/publication/current-scope guards được kiểm tại delivery. Chưa có ACK mới từ Thiện. |
| [Confirmed plan](../android/app/src/metricTest/java/com/socialpilot/app/core/Sp046ConfirmedPlan.java) / [host protocol](../scripts/sp046-confirmed-protocol.cjs) → client/result | Probe wrong target/grant/order/nonce/budget/repeat; failed NEW_VS không mở NEW_VR, không reset lịch sử. JVM+Node guards PASS; live chỉ1request, receipt used/failed tồn tại sau restart. |

[Review machine-readable](evidence/sp-046/confirmed-target-2026-12-11/self-review.json). Chưa review dashboardSP047/goalSP048, performance tải lớn hoặc thay human approval; không mở rộng phạm vi để thay việc của consumer.

Đã đọc lại review `COMMENTED` ngày08/12 tại ee716c1 và hai inline P2 cũ. Missing/deleted/malformed frozen plan hiện bị `durable.validate` chặn trước collect/commit; mapper durable không có planner/restore hợp lệ sẽ throw, không đi cache path. Mixed follower/post job hiện được planner project theo cohort và query độc lập. Hai nhóm regression nằm trong source production đã kiểm; lịch sử device v8 đã ghi riêng. Không phát hiện hai execution cũ còn tái hiện qua source hiện hành. **Chưa có human re-review/approval mới**, không tự resolve thread hoặc ghi reviewer đã chấp nhận fix.

## Để hoàn thành SP-046 còn cần gì

| Owner / SP | Việc đã làm ngay | Đầu vào còn cần |
|---|---|---|
| Nghị — SP018/045/046 | Đúng owner/target/root/grant, direct share verify đã chạy; mọi omission được giữ null, packet đã lọc và [Provider escalation draft](sp-046-provider-inputs-2026-12-11.md) sẵn để người phụ trách dùng. | Provider trả count hợp lệ hoặc xác nhận chính thức phạm vi/điều kiện field cho grant/target này. Sau đó cần plan/authorization riêng phù hợp; không retry NEW_VS đã dùng hoặc tự mở tám phase đang khóa. |
| Minh — Channel/OAuth SP018; hỗ trợ Nghị SP046 | Đã đối chiếu source OAuth lấy Page token và kiểm Page ID; chưa chứng minh current runtime omission do OAuth. | Xác nhận từ cấu hình/grant hiện có: Page task, app mode/access level/feature entitlement áp dụng và loại principal; chỉ metadata không bí mật. Không yêu cầu reconnect khi chưa có căn cứ, không dùng GET debug/token/permissions ngoài budget. |
| Nghị — SP020/046 | Registry/formula/null policy và regression clock lệch đã kiểm; không sửa provenance. | Nguồn/contract có independent compatible observedAt/basis/bounds. Endpoint tuần tự và shared collection ID chưa đáp ứng. Hoặc đề xuất semantics mới được chấp thuận; không tự giảm gate. |
| Nghị; Minh nếu cần OAuth — SP018/066/020 | Đã kiểm tài liệu provider về denominator và ghi lựa chọn/giới hạn trong Provider inputs. | Equivalent supported impression hoặc định nghĩa rate mới được chấp thuận; quyền Insights phù hợp nếu sau này chọn nguồn đó. Không alias views/reach hoặc cộng organic/paid khi chưa có equivalence proof. |
| Thiện — SP020/046 consumer | Typed DTO/query0.1.0, binding458ac44, lifecycle/null/filter checklist và review draft đã cập nhật. | ACK thực tế binding/query/F3.N4/formula/filter/null/freshness/cancel/lifecycle. Không ghi ACK hoặc tính công thức thay trong UI. |

**Không đề xuất GET lặp lại lúc này:** response direct URL và published_posts đều đã thiếu shares trên target user xác nhận. Thêm budget không tự giải quyết thiếu provider data/alignment/impression; cần thay đổi đầu vào có căn cứ trước. Không thay công thức/acceptance bằng một definition khác mà không ghi nhận quyết định.

Đối chiếu ba tiêu chí [Issue48](https://github.com/nigPeter2503/Social_Pilot/issues/48): (1) fixture/time-zone và dữ liệu thật follower đã đối chiếu, real numeric post E/ER còn blocked; (2) zero/permission/definition policies có tests, live omission không biến thành0/AVAILABLE; (3) typed DTO/query/binding đã có, consumer ACK còn chờ. Follower evidence giữ riêng, không chứng minh post E/ER. Phần code/test/docs có thể review với các giới hạn đã nêu; chưa đủ để báo feature hoàn thành/sẵn sàng nghiệm thu toàn bộ. PR127 giữ Draft, không comment/requestreview/merge/đóngIssue/Done.
