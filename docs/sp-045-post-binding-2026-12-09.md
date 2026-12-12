# SP-045 POST binding · 09/12/2026

Owner Tô Lãng Nghị (TV4). Source **325297dec1fcb129661b231fe9a2f14ecc7af502**, change base 86da6c4c4b1d480c39f1bbe7b66814b4d3eb4015. Main b5dc95fee71c52e07222c64a8a8c05cc401e19b1/v6; AppDatabase v7 unchanged. [Source/APK manifest](evidence/sp-045/post-binding-2026-12-09/source-manifest.json), [results](evidence/sp-045/post-binding-2026-12-09/results.json).

## Thay đổi và contract

Provider trước luôn dùng null POST binding, kể cả khi PublishedPost đã có ownership đúng. Nay AppContainer truyền chính PublishedPostRepository trên cùng AppDatabase. Mỗi read có binding closure riêng; lookup external ID → local PublishedPost dưới current scope/revision. Callback/provider IO ở ngoài Room transaction. Thiếu root/sai ownership giữ lỗi identity; lỗi storage trả LOCAL_ERROR, không empty success.

Regression đỏ API36 tái hiện expected REJECTED/actual SUCCESS khi capability từ absent thành explicit UNVERIFIED nhưng giống fallback. Sửa so capability thực lưu (kể cả presence), không so getter mặc định; giữ quyết định mới và loại response cũ. Source/app/test overlay ca đỏ được pin riêng trong evidence. Ca này xanh trên cả hai API; source test cuối dùng loop để giữ minSdk23.

Bằng chứng riêng phải pin exact local ID, ownership evidence, target/query/version/period, media type, credential/session/expiry/scopes và quyết định operation/per-metric. Kiểm lại trước wire và khi nhận response; thay credential, permission decision hoặc media/decision trong GET loại phản hồi cũ. Không ghi grant từ metadata, READ_COMMENTS, follower hoặc generic READ_POST_METRICS. PostRequest.sameTarget được public thêm, semantics/DTO cũ giữ nguyên; collection ID tách khỏi authorization target.

**Production EvidenceSource vẫn UNVERIFIED.** Đã có ownership/target binding port, chưa có producer ghi/khôi phục bằng chứng verification bền vững hoặc POST probe/live. Evidence.verifiedGrant chỉ dùng trong RAM, không serialize/re-pin bằng chứng cũ vào credential hiện hành. Đây là phần triển khai còn lại của Nghị, không phải đang chờ người dùng cấp lại Meta grant. Không đổi schema/version/export, không thêm DB runtime/TTL.

## Kiểm thực chạy

Gradle offline/no-daemon/max-workers1/Xmx512m: assembleDebug, testDebugUnitTest, lintDebug, assembleDebugAndroidTest PASS; thêm test runner MetricLiveRunner bằng property deviceTestRunner. JVM **759/759, 50 suites**, lint **0/73**. API23/API36 mỗi **12 POST cases +100 production/startup invocations =112** trên cùng APK pair/source; providers hoàn toàn FAKE/MO_PHONG, kể cả API_THAT namespace.

Ca POST kiểm exact target và giá trị0; coordinator → Room giữ local post ID/collection ID; 401 giữ last-good và commit diagnostic trước reconnect. Có wrong post/query/version/root/local ID/ownership evidence, thiếu per-metric grant, generic grants, credential revision/new permission/media decision trong GET, concurrent queries, storage failure và recreated default provider không tự có durable evidence.

Production runs [89,5,1,1] gồm migration fresh/mọi1–6→7, editor/queue/comment/Snapshot/FK/rollback/cleanup/offline/restart. Bốn invocation startup/inventory mỗi API chứng minh pending publish/disk WorkManager không đổi bốn DB/WAL checksum trong isolated runner. Analytics75/75, IG fixture/sanitized, Draft/schema validators PASS; 14 root v6/exports1–6 nguyên vẹn.

Fixture đầu dùng IG account ID sai định dạng khiến 11 ca lỗi setup + cleanup; đã sửa ID giả đúng contract, không nới guard. Log đỏ này không phải lỗi production hoặc red→green của binding. Các log before-collection là lượt trước bổ sung assertion Room/401, giữ riêng và không cộng vào112 của source hiện hành.

## Phạm vi chưa hoàn tất

POST durable evidence producer/probe/live, các race NOT_RUN còn trong results, full UI, production projection7→8/consumer vẫn chưa chạy. Sáu GET follower ngày08/12 chỉ thuộc source076a16f trên authorized clone; không chạy lại trên source mới, không import/backfill original. Không thêm request Meta; budget còn0. SP-046 source71845d6/headb068751 giữ nguyên; không tự merge #119 hoặc mở gate8.
