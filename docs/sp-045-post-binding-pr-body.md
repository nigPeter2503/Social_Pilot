Task **SP-045**, Refs #47 · Owner **Tô Lãng Nghị (TV4)**. Production v7/6→7 giữ nguyên.

Source mới **325297dec1fcb129661b231fe9a2f14ecc7af502** nối POST với current PublishedPost ownership và binding riêng từng query, pin credential/media/version/decision trước wire và khi callback. Guard absent/UNVERIFIED có regression đỏ API36 → xanh trên cả hai API. Generic grants/metadata không promote; production default vẫn UNVERIFIED. **Durable verification producer, POST probe/live chưa triển khai**, không phải thiếu ACK Meta chung.

- Build app/test APK PASS; JVM759/759 (50 suites), lint0/73; API23/API36 mỗi 12 POST +100 production/startup invocations =112, toàn FAKE. Coordinator/Room kiểm exact local IDs/0, retained-good và diagnostic401 trước reconnect; pending-publish/in-memory WM isolation, fresh/mọi1–6→7/editor/queue/comment/Snapshot/cleanup/restart PASS. Analytics75/75 và IG/Draft/schema validators PASS.
- Evidence: docs/sp-045-post-binding-2026-12-09.md; docs/evidence/sp-045/post-binding-2026-12-09/. Không đổi14 roots/exports1–6, version hoặc DB runtime/TTL. Các NOT_RUN ghi rõ.
- Follower real history: source076a16f, đúng6 GET ngày08/12 trên clone cùng chữ ký, FB/IG1→1, delta0/growth0%, exact inputs2/2/restart/replay. **Không re-run live trên source mới**; original app/data giữ v6, không import/backfill. Budget còn0.
- #127 hai P2 đã có candidate source71845d6/headb068751. Main vẫn v6 tại b5dc95fee71c52e07222c64a8a8c05cc401e19b1; production7→8 chỉ sau main v7 exactSHA. Không self merge/đóng issue; review Đạt cũ không approve code mới.
