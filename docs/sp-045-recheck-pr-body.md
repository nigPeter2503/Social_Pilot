Task **SP-045**, Refs #47 · Owner **Tô Lãng Nghị (TV4)**.

Snapshot production v7/6→7 giữ nguyên, bổ sung hardening explicit follower verification và cô lập live harness. Source production/live **076a16f706350ea03e9b0a220d0380f521fe172c**; current source **6557ed5c77d278b6fcf3c87085f6d0a39becbb5e** chỉ khác thêm fixture unfinished-work count, mọi production/live-harness blob giữ nguyên. Main pin b5dc95fee71c52e07222c64a8a8c05cc401e19b1/v6.

- Hai probe defects có regression đỏ→xanh: DB lookup async/LOCAL_ERROR callback và old session/expiry/credential result không overwrite grant mới. Cancel/concurrent/CAS giữ guard UNVERIFIED.
- App/test APK, JVM759/759, lint0/73; API23/API36 mỗi100 invocations (94 cases+2 restart+4 startup/inventory). Validators75/schema/IG/Draft PASS FAKE.
- Đúng6 real Meta GET theo user approval trên read-only clone nâng6→7 cùng chữ ký: verify+T1+T2 mỗi kênh, FB/IG đều1→1. Exact IDs qua restart/replay,0 HTTP ở readback/replay; delta0/growth0%, input2/2, no exclusions. Original app/data vẫn v6, không import/backfill clone samples.
- Evidence: docs/sp-045-recheck-live-2026-12-08.md và docs/evidence/sp-045/recheck-2026-12-08/. Capture-time manifests giữ parent/state; current sources pin như trên.
- POST binding chưa hoàn thiện; các NOT_RUN trong checklist được ghi rõ. #127 candidate 71845d6981fa81daf0ef58b606de9ff2718c2267 sửa 2 P2; production7→8 đợi main v7 và exact SHA, không tự merge #119. Review cc25866 chỉ migration scope, không là review mới. Không đóng issue/goal-write/UI/AI expansion.
