# SP-046 review draft · chưa gửi

Current production source `458ac4477fe74f64993f90589f0427e6452bbc71`: schema8/migration7→8 đã implement và QA; main `6939a62` là v7. Default Provider/registry/shared Snapshot/store/planner, durable query UUID/cohort/replay, atomic cleanup và DTO/query0.1.0 giữ nguyên. Công thức Facebook pin component IDs, tách comment top-level/stream; rate không alias views/reach thành impression.

Live clone riêng v7 đã dùng5GET: exact owner/root + reaction/comment verify; VS/VS2 shares omitted, không share AVAILABLE và không T1/T2. Offline/readback mọi cột14root tables và6snapshot/6attempt cũ exact. Root/journal giữ nguyên, production APK không đổi, test baseline restore và clone/gate tắt.

Offline source `c4c2ff01ba0491e998abfbaa5d9fbc3b4d771190`: JVM817/59, lint0error/74warning PASS; Node18/18 PASS. Hai regression mới giữ NOT_SYNCED khi chỉ có ownership/verify và từ chối clock lệch dù collection/tag giống nhau. Production/runtime harness không đổi; không boot clone hoặc gọi Graph trong lượt này. API23/36 88+6/API là capture458ac44, không gọi là chạy lại.

Phần cần review khi được phép gửi: migration/preservation; Provider discovery trênIO và grant/query boundaries; durable lifecycle/cancel/cache/cleanup; missing/0/unsupported/definition policies; alignment giữnull và provenance không bị sửa; scope của live evidence và budget không reset. Thiện cần consumer ACK binding production458ac44, filter/formula/null/freshness/lifecycle; hai human approvals và CI đúng publication head theo quy trình riêng.

Numeric real engagement/rate chưa đạt. User đã gửi link pfbid mới và xác nhận share>0/cùngPage; numericID chưa resolve. Đề xuất1GET RESOLVE_L1 chỉ ánh xạ owner/ID/permalink/share prescreen, chưa được duyệt; chínGET verify/raw sau đó phải có targetURL exact và quyền riêng. Không dùng6slots cũ sang bài mới. [Completion inputs và budget](sp-046-completion-inputs-2026-12-11.md) · [Live VS2](sp-046-vs2-2026-12-11.md).

Bản này chỉ là file nháp; không tự comment/request review/merge/Issueclose/Done. SP047/048 ngoài phạm vi.
