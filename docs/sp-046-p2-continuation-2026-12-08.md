> Trạng thái mới: mainv7 đã merge, production8 đã tích hợp/kiểm trong [báo cáo v8](sp-046-production-v8-2026-12-11.md). Các gate/capture bên dưới là lịch sử.

# SP-046 hai P2 · 08/12/2026

Tô Lãng Nghị (TV4). Source **71845d6981fa81daf0ef58b606de9ff2718c2267**, baseline ee716c1. Main hiện **b5dc95fee71c52e07222c64a8a8c05cc401e19b1**/v6; branch production AppDatabase vẫn v5. Đây là candidate, không đăng ký8 hoặc runtime analytics DB thứ hai.

## Root cause và sửa

Missing/deleted UUID được collector biến thành Refresh rồi mapper rơi vào read history không frozen. Nay validate plan trước collect, đọc lại plan trong chính transaction materialize; mapper không có planner cũng không được dùng đường cache cho durable UUID. Cache registration dùng read(query) riêng. Replay commit tồn tại trả payload/UUID cũ, không cần plan hoàn tất và không promote sequence. Lỗi provider của plan hợp lệ vẫn commit lỗi + retained-good.

Mixed job từng được thêm toàn bộ vào mọi query, nên bài đúng owner nhưng ngoài cohort chặn follower. Nay resolve external post sang local PublishedPost trong transaction, lọc target theo scope/cohort/definition-query-version, giữ collectionId/startedAt/scope/version/period cho phần được chọn. Query không target liên quan trả null/không persist execution hoặc commit. Một query commit lỗi không chặn cohort phù hợp khác. Ownership guards tại persist/materialize và sample window được giữ.

## Evidence

[3 ca đỏ API36](evidence/sp-046/p2-2026-12-08/red-api36.txt): unknown plan vẫn commit, race xóa plan sau collect vẫn promote, mixed job ném Frozen plan post ownership mismatch. Build app/test APK, JVM735/735 (49 suites), lint0 lỗi/8 warning; API23/API36 **mỗi 37 candidate cases +6 offline/process-restart phases PASS**. Analytics75/75. Providers hoàn toàn FAKE/MO_PHONG. Có regression missing/deleted/malformed/unbound mapper, race, replay bỏ finished plan, valid-plan provider failure, hai cohort, query irrelevant/foreign/missing/stale, independent query failure, exact refs/post-window/B-r+1/metadata/rollback/cleanup/retention. [Results](evidence/sp-046/p2-2026-12-08/results.json), [source blobs/APK SHA](evidence/sp-046/p2-2026-12-08/source-manifest.json).

Lint từng bắt stream() yêu cầu API24; thay bằng loop, không nâng minSdk23 hoặc baseline lint. Native mmap/disk-full build failure được giữ riêng, không tính PASS. QA package sp046qa riêng để không downgrade/xóa data v7 của QA SP-045.

## Gate còn đóng

Production fresh/mọi1–7→8, shared builder/consumer và hòa giải AppContainer/handoff: **NOT_RUN_WAIT_MAIN_V7_SHA**. Không dùng43 invocations/API hoặc ACK cũ làm nghiệm thu production. Không tự merge #119. Sau main thực sự có7, pin exact SHA, giữ wiring cả hai phía rồi tích hợp8 và kiểm đầy đủ.

SP-045 source 076a16f706350ea03e9b0a220d0380f521fe172c đã có follower thật trên clone được user cho phép:6 GET, hai mốc1→1 mỗi kênh, arithmetic expected/actual delta0 growth0%, exact inputs2/2. Đó không phải projection production8; không claim consumer đã bound. Xem #119. Review mới của source này/CI publication head cần đọc riêng, không lấy ee716c1 làm head hiện hành mãi.
