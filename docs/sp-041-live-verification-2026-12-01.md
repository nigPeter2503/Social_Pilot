# SP-041 — nghiệm thu live Facebook và Instagram

**PASS cho hai lượt READ_COMMENTS đã chọn.** Ngày 01/12/2026, Asia/Saigon, Pixel 9/API37 `emulator-5554`. Dùng grant OAuth của chính SocialPilot, HTTPS Meta thật, AppDatabase production **socialpilot.db v5** và Android Keystore. Không dùng token Explorer, cookie Chrome hoặc fixture để nhập dữ liệu nghiệm thu.

## Source và phạm vi

Source lúc nghiệm thu là candidate/PR #87 **`61742018c906ba273d1d601fd5e7d1e2430be0fb`** + diff local, branch `fix/sp-041-pr87-retirement`, merge-base **`9991c9df48c1889f2cfd323421a073697a24cf6b`**. Sau nghiệm thu, cùng source Android/backend/harness được commit tại **`30acd12ad50f1fdd897acaa3d6d62af783c213fa`** (fix reconnect `596f140`); commit tài liệu tiếp theo không đổi mã đã kiểm. Việc ghi SHA này không phải lượt chạy test mới. Main đã fetch/ls-remote xác nhận **`5fec7587b6e5687eab4673004d30a92fd18e224f`**; không merge/rebase. Main vẫn v4; v5 là candidate đã được Đạt/Thiện giao slot 4→5 và kiểm riêng trước đó.

Giữ fix reconnect cùng bài và toàn bộ migration/production binding hiện có. Thêm cấu hình OAuth comment opt-in, giữ scopes/API version Facebook thực tế qua handoff, và live harness. [Hồ sơ chuẩn bị và sự cố ban đầu](sp-041-live-preparation-2026-12-01.md) là lịch sử; các câu NOT_RUN/0 GET ở đó được thay bởi kết quả mới dưới đây. [Kết quả máy đọc được](evidence/sp-041-live-2026-12-01-results.json) pin hash APK/JAR/test APK và source harness.

## Kết nối và quyền thật

Người dùng đăng nhập Facebook trong Chrome rồi tự xác nhận consent Meta của app `1650819950076669`. Connector/backend chạy trên localhost và HTTPS Quick Tunnel được người dùng cho phép rõ; secret nhập ẩn cục bộ, không lưu vào file/repo/chat. Redirect từng bị Meta từ chối whitelist; owner cập nhật cấu hình, bắt đầu phiên mới, rồi callback và cả hai Channel thực tế đều thành công. Không dùng health hoặc trạng thái Chrome để suy grant.

Backend trả scopes lấy từ debug_token thực tế. Live verifier kiểm scope, ownership GET và GET comments thành công rồi mới ghi READ_COMMENTS/AVAILABLE theo revision hiện hành. [Inventory cuối](evidence/sp-041-live-2026-12-01-inventory.json) có cả hai Channel CONNECTED/AVAILABLE; không chứa token, secret ref hoặc session ID.

| Provider | Channel local / revision | Tài khoản provider | Scope comment có trong grant |
|---|---|---|---|
| Facebook Page | `996a93c8-81e4-420a-ac03-943cf2179ff8` / **1** | `1427548503779474` | pages_read_engagement, pages_read_user_content |
| Instagram Professional | `32808a5f-58b6-4e7b-8a0a-15de158490c4` / **1** | `17841459976957663` | instagram_basic, pages_read_engagement, instagram_manage_comments |

## Pagination, refresh và checkpoint

API **v27.0**; historyFrom null. Hai query đang kiểm là comment gốc: FB_TOPLEVEL/pageSize2 và IG_COMMENTS/pageSize1. Count hint dùng để chọn target, không làm bằng chứng số trang hoặc tổng thread. Instagram hint6 gồm cả khả năng có replies, trong khi query gốc thực trả4; không gọi4 là toàn bộ6 comment/thread.

| Kết quả | Facebook | Instagram |
|---|---|---|
| External post/media | `1427548503779474_122109617565532657` | `18111630677338097` |
| PublishedPost local ID | `3e31f36a-3d22-453c-b79c-5641389b2ab9` | `cd5ae96d-4995-4559-9c5c-eb4da051c8f3` |
| Initial sync | **2 trang, 4 ID** | **4 trang, 4 ID** |
| Refresh | **2 trang, cùng 4 ID, 0 trùng** | **4 trang, cùng 4 ID, 0 trùng** |
| Terminal/checkpoint | COMPLETE, completedChains = 2 | COMPLETE, completedChains = 2 |
| Last complete UTC | 08:23:08.466Z | 08:27:42.336Z |
| GETs của lượt collect thành công | 7 | 11 |

Mỗi response trang được ghi HTTP status, thời gian, ID và cờ resumed/hasNext; không ghi URL phân trang/cursor/token. Có request tiếp tục bằng cursor sau trang đầu, chỉ cập nhật COMPLETE khi trang terminal trả về. Checkpoint generation, lastPageAt, lastCompleteSyncAt và completedChains được ghi lại, cursor lưu qua Keystore codec và không đưa vào evidence. [Facebook collect](evidence/sp-041-live-2026-12-01-facebook-collect.json) · [Instagram collect](evidence/sp-041-live-2026-12-01-instagram-collect.json).

ID Facebook: `122109617565532657_1022627767524864`, `122109617565532657_1365501218844524`, `122109617565532657_1502228691762700`, `122109617565532657_2070980243608488`.

ID Instagram: `17998313334104655`, `18030188072700402`, `18105580130575258`, `18133111096696939`.

Tổng instrumentation của SP-041 là **22 provider GET**, trong đó **15 GET trực tiếp /comments**: 18 GET ở hai lượt collect thành công, 2 GET dò target và 2 GET ở lượt bootstrap chưa đạt. Không gồm lưu lượng OAuth backend/token exchange. **0 POST/reply/content write của bộ chạy SP-041.** [Facebook target discovery](evidence/sp-041-live-2026-12-01-facebook-targets.json) · [Instagram target discovery](evidence/sp-041-live-2026-12-01-instagram-targets.json).

## Restart/offline và giữ kênh khác

Force-stop riêng SocialPilot, tắt Wi-Fi/data tạm thời; test kiểm NetworkStatus offline và PID mới. Dùng repository mặc định AppContainer đọc lại dữ liệu trên cùng socialpilot.db. Sau mỗi lượt, khôi phục đúng trạng thái mạng ban đầu.

- Facebook collect PID **4161** → readback cuối PID **8594**, sau khi Instagram đã collect và qua restart: OFFLINE_CACHED, cùng 4 ID và checkpoint generation **cf300813-6778-420d-8571-4f16ecc3dfb8**, không tăng lastCompleteSyncAt.
- Instagram collect PID **7561** → offline PID **8439**: OFFLINE_CACHED, cùng 4 ID và checkpoint generation **9a523393-5aa5-41e3-a831-31a5684387a8**.
- Hai lượt offline có **0 GET**; Facebook vẫn giữ dữ liệu sau toàn bộ lượt Instagram. [Facebook offline](evidence/sp-041-live-2026-12-01-facebook-offline.json) · [Instagram offline](evidence/sp-041-live-2026-12-01-instagram-offline.json).

Các kiểm chứng này là readback sau process restart trên app thật. Không cần tái tạo comment fixture, không reset database và không import ID từ Explorer.

## Build/JVM/lint và ma trận migration

Backend **53/53**, `test bootJar` PASS. Android **731/731 JVM**, build APK/androidTest PASS; harness cuối compile/lint PASS, **0 lỗi/17 warning**. Đây là các lượt đã ghi log trong gói chuẩn bị; sau đó chỉ sửa instrumentation restore/bootstrap và kiểm compile/lint lại, không sửa production Room/core.

Fresh v5, 1/2/3/4→5 và builder production đã được kiểm API23/36: **54 executions/API, 108 tổng**, bảo toàn Draft/Channel/Brief/version/approval, FK/unique/rollback, cleanup/callback r và giữ r+1/kênh B. [Evidence riêng](sp-041-continuation-2026-12-01.md). Không cộng108 vào số live, không gọi live API37 là chạy live trên API23/36. Không báo full instrumentation toàn repo xanh.

Hai lỗi harness trước nghiệm thu không được tính PASS: process instrumentation chưa gọi Channel.restore nên selected cache rỗng (0 GET); sau đó CAS bootstrap so UNVERIFIED fallback với capability chưa có trong DB (2 GET thật đã200 nhưng chưa commit root). Đã sửa harness theo đúng lifecycle/port contract: restore dữ liệu thật, so capability stored khi có và bootstrap sau probe thật. Không thay guard production hoặc tự gán quyền khi chưa có evidence provider.

## Handoff PublishedPost và cache inbox

[Mapping hai root thật](handoffs/sp-041-production-posts-2026-12-01.json) bàn giao SP-045/SP-025; [API cache/query/revision](handoffs/sp-041-published-post-input.md) cho inbox. Local UUID thuộc install/Channel/revision của lượt này, không hardcode hoặc seed sang database khác; consumer lookup bằng scope hiện hành và `(channelId, externalPostId)` trên chính DB của app. Metric operations vẫn cần kiểm riêng và Snapshot giữ slot riêng, không suy quyền metric từ READ_COMMENTS.

Nghiệm thu live của các query đã chọn đạt. Người dùng đã yêu cầu push source/evidence lên PR #87 và đăng comment nhờ review; trạng thái vẫn chờ review/CI của head công bố, chưa merge hoặc đóng issue. Đã xác minh ownership PID/executable/command rồi dừng đúng connector/backend tạm theo phạm vi người dùng cho phép; port8080 không còn listen. Kết nối/credential mã hóa và cache app được giữ nguyên. Hostname Quick Tunnel chỉ dành cho lượt này, không dùng làm endpoint triển khai lâu dài; reconnect trong lượt sau cần backend HTTPS hoạt động và cấu hình phù hợp.
