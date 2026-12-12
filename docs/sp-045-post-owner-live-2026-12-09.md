# SP-045 · Instagram owner/root trên clone · 09/12/2026

Owner Tô Lãng Nghị (TV4). Phạm vi chỉ Instagram, không có LinkedIn. Đây là evidence trên AVD **read-only clone**, chưa ghi vào bản cài gốc và chưa phải POST metric nghiệm thu.

## Preflight 0 GET

Build APK v7 và runner cách ly đúng package `com.socialpilot.app.manualqa` bằng init script local đã dùng ở lượt SP-045 trước. Inventory trên clone trước migration: database v6, Instagram Channel `38f06776-583a-44d1-8c70-1ef90b264a90` / revision 1, Graph v27.0, credential `SUCCESS`, connected, `pendingPublishJobs=0`. Migration v6→v7 chạy chỉ trong runner cách ly; Channel và credential giữ nguyên. Room readback có 0 Instagram PublishedPost trước owner GET. Không launch app production, không restore WorkManager disk.

## Owner GET đã duyệt

Người dùng duyệt tối đa **1 GET** `https://graph.facebook.com/v27.0/18111630677338097?fields=id%2Cowner%7Bid%7D` trên clone. `postImport` khóa đúng URL và budget 1, tắt redirect/retry, xác minh media ID và owner ID bằng Graph client, so lại grant identity rồi ghi root qua Room production repository.

Report cho biết `admittedOperations=1`, `networkAttempts=1`, `sentRequests=1`, `OWNER_VERIFIED_ROOT_COMMITTED`; không có lượt insights nào. [Report](evidence/sp-045/post-owner-live-2026-12-09/owner-report.json) · [instrumentation](evidence/sp-045/post-owner-live-2026-12-09/owner-instrument.txt) · [ready receipt](evidence/sp-045/post-owner-live-2026-12-09/owner-ready.json).

Readback offline sau process restart: 1 root với external ID `18111630677338097`, local ID **mới trên clone** `677a4911-da51-41fb-8e9d-9d9189b378fc`, cùng Channel/revision/provider account, `source=API_THAT`, `ownershipEvidenceRef=ig-media-owner`. Capability array vẫn rỗng; owner GET không cấp READ_COMMENTS hay READ_POST_METRICS. Không dùng local UUID cũ từ SP-041. [Sanitized Room readback](evidence/sp-045/post-owner-live-2026-12-09/post-readback.json).

## Giới hạn bằng chứng mạng

Proxy host được mở mặc định đóng với gate và trần 1 kết nối, nhưng [audit](evidence/sp-045/post-owner-live-2026-12-09/proxy-audit.jsonl) không thấy kết nối nào và không tạo ledger. Android báo global/default proxy là `none`. Vì vậy **không dùng proxy làm bằng chứng giới hạn GET**. Bằng chứng đếm request là `MetricWireBudget` trong app, URL allowlist chính xác, `sentRequests=1`, Graph client tắt redirect/retry, và owner response đã qua kiểm tra. Không khẳng định host chặn được mọi đường mạng.

Proxy và AVD clone đã dừng. Ảnh userdata gốc giữ nguyên size `9702211584` và mtime UTC `2026-12-09T10:44:22.9214360Z` trước/sau. [Kết quả máy đọc được](evidence/sp-045/post-owner-live-2026-12-09/results.json) · [hash source và APK](evidence/sp-045/post-owner-live-2026-12-09/source-apk-hashes.json).

## Kết luận và bước kế

Đã xác minh ownership và tạo root **trên clone**. POST `IG_REACH` verify/T1/T2, media readback độc lập và runtime bản gốc vẫn **NOT_RUN**. Trước lượt insights, cần mở lại clone có root hoặc tạo root mới bằng phép owner GET riêng; bản sao read-only không giữ thay đổi sau khi dừng. Lượt insights phải có preflight fresh, URL/budget được chốt riêng và phương án kết nối host được kiểm chứng trước khi dùng. Source/hồ sơ lượt này còn ở working tree local, chưa push PR, chưa review head mới.
