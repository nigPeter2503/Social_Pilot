# SP-045 recheck và follower live · 08/12/2026

Tô Lãng Nghị (TV4). Source production/live **076a16f706350ea03e9b0a220d0380f521fe172c**; current QA source **6557ed5c77d278b6fcf3c87085f6d0a39becbb5e**. Commit sau live chỉ sửa fixture đếm work chưa hoàn tất, không đổi production hoặc live harness. [Manifest/source blobs](evidence/sp-045/recheck-2026-12-08/source-manifest.json), [capture live](evidence/sp-045/recheck-2026-12-08/live/source-manifest.json). Main pin **b5dc95fee71c52e07222c64a8a8c05cc401e19b1**, v6; production Snapshot của #119 vẫn v7.

## Root cause và diff

- Hai ca đỏ API23: session/expiry đổi trong GET vẫn cấp AVAILABLE; DB lookup ban đầu ném đồng bộ khỏi verifyFollower. Lookup nay chạy trên adapter executor; grant CAS so credentialRevision/reference, session, expiry, scopes, version và prior capability trong transaction. Callback sau transaction; cancel trước delivery suppresses callback/write. Nếu delivery đã vào Pending monitor thì cancel đợi delivery kết thúc, không rollback một callback đã bắt đầu.
- Startup thường enqueue publish và restore WorkManager/prototype. MetricLiveRunner dùng Application tối giản, Test WorkManager trong RAM trước ContentProviders; inventory không mở Room/restore/cleanup. Hai QA có pending publish + disk marker, 4 checksum DB/WAL trước/sau không đổi.
- Actual inventory: tái hiện LOW_MEMORY; tiếp theo phát hiện lệch DEX default-interface và JUnit reflection đụng ChannelMetricProvider chưa có trong APK v6. Tách inventory độc lập, build test tương thích DEX cho install cũ; cấp RAM/đưa overlay sang D và không chạy Gradle cùng AVD thật. Không kết luận token hỏng từ crash. Inventory v6 đọc được hai credential SUCCESS/CONNECTED/r1/v27.0, pending publish 0.
- Fixture lặp lại đếm cả CANCELLED history (đỏ expected1/actual2); sửa đếm đúng 1 unfinished work. Giữ canceled records, không prune hoặc đổi TTL.

## Kiểm mới

Build app/test APK, JVM **759/759 (50 suites)**, lint **0 lỗi/73 warning**. API23/API36 **mỗi 89+5 ca, 2 pha offline/restart, 4 startup/inventory =100 invocations**. Providers QA là FAKE/MO_PHONG kể cả namespace API_THAT. Analytics75/75; IG/Draft/schema validators PASS, giữ 14 root v6/exports1–6, DDL v7 khớp fresh. [Results/checklist](evidence/sp-045/recheck-2026-12-08/results.json).

Lệnh: Gradle offline/no-daemon/max-workers1, Xmx512m, :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest; run-device.ps1 và run-isolation.ps1 với từng serial QA. Build dùng cùng source; logs giữ cả lỗi native memory/disk và lint API23 trước sửa.

## Live được cho phép: đúng 6 GET

User cho phép Facebook và Instagram, tối đa3 GET/kênh. Cài APK v7 cùng certificate f51587a94475ef68f9be08d490ac03f16a8aad1d85a469ec9aaa8141b4b3332d lên bản sao AVD read-only; **không nâng/clear install gốc**. Builder thật nâng6→7, reopen và đọc Channel/credential trước online. Proxy TLS không giải mã, chỉ SNI graph.facebook.com, nonce ready sau startup cô lập, ledger bền6 toàn phiên/3 mỗi Channel; adapter chỉ exact HTTPS GET, không redirect/retry ngầm. Trước T1, sau hai probe vẫn0 snapshot/0 attempt.

Cả hai kênh T1=1, T2=1, cách nhau khoảng190 giây, mỗi mốc có collection/snapshot/attempt riêng. Readback ở PID mới và replay T1 giữ nguyên IDs/startedAt/payload,0 provider operation/0 HTTP; cuối mỗi kênh đúng2 snapshot/2 attempt. WorkManager DB/WAL SHA256 không đổi. Proxy và clone đã dừng, budget còn0. [App readbacks và exact IDs](evidence/sp-045/recheck-2026-12-08/live/reconciliation.json), [proxy audit](evidence/sp-045/recheck-2026-12-08/live/proxy-audit.jsonl).

Expected tính độc lập bằng số nguyên/rational từ các giá trị đã đọc lại: delta0/growth0%; existing compiled AnalyticsCalculator JVM replay cho actual giống hệt,2/2 input mỗi kênh, exclusions[]. Đây là cặp quan sát thật cùng ngày; không backfill lịch sử trước T1, không là nghiệm thu production projection v8. Clone giữ Room qua process restart; sau khi dừng clone, dữ liệu ephemeral bị bỏ, JSON evidence không chứa token/Keystore được giữ. Original userdata vẫn9103212544 bytes, mtime2026-12-02T15:33:42.4499101Z và app gốc vẫn v6.

## Chưa chạy/còn lại

Full UI instrumentation NOT_RUN. NOT_RUN: cancel đúng trong capability-write boundary; credential-reference-only/expiry-only integration cases riêng; một ca kết hợp disconnect/reconnect trong GET với B/r+1; concurrent journal same label trước first commit; fault injection thật401/permission/network/storage (chỉ FAKE/JVM/Room). Các ca đã có coverage được liệt kê riêng, không mặc định toàn checklist PASS. POST binding vẫn null/chưa hoàn thiện target/query/media/version, không chuyển thành chờ user cấp quyền Meta lại.

SP-046 candidate source **71845d6981fa81daf0ef58b606de9ff2718c2267** sửa hai P2; production7→8 vẫn WAIT_MAIN_V7_SHA. Không merge/đóng issue, không mở rộng SP-048 write/SP-047 UI/AI report. Review Đạt tại cc25866 chỉ bao migration đã kiểm, không là review code probe/harness mới.
