# SP-045 · chuẩn bị root Instagram hiện tại · 09/12/2026

Owner: Tô Lãng Nghị (TV4). Chỉ xử lý Instagram; không có LinkedIn.

## Đối soát offline

- Bằng chứng live SP-041 ngày 01/12 ghi Instagram media `18111630677338097`, provider account `17841459976957663`, Channel local cũ `32808a5f-58b6-4e7b-8a0a-15de158490c4`.
- Bản cài hiện tại có provider account trùng `17841459976957663`, nhưng Channel local là `38f06776-583a-44d1-8c70-1ef90b264a90` / revision 1, v27.0. Có 0 PublishedPost Instagram và 0 capability được lưu. UUID PublishedPost của SP-041 không được chuyển sang Channel này.
- SP-041 `ChannelCommentAccess.importPost` yêu cầu READ_COMMENTS=AVAILABLE; không thể dùng trên bản cài này. READ_COMMENTS cũ cũng không chứng minh quyền metric.

## Bước đã chuẩn bị trong source

`InstagramPostOwnershipAccess` yêu cầu đúng Instagram Professional, Channel/scope/revision hiện hành, v27.0 và credential tương ứng. Nó gọi `InstagramGraphClient.verifyPostOwner` để kiểm cả media ID và owner ID; sau GET, nó so lại grant identity trong khóa Channel rồi mới ghi root qua `PublishedPostRepository.revalidateOwnership`. Không ghi READ_COMMENTS hoặc READ_POST_METRICS.

Harness cách ly thêm phase `postImport`: đúng **1 GET** tối đa, URL allowlist chính xác, không redirect/retry, chờ host arm, lưu số request đã admit/thử gửi/gửi header. URL cần phê duyệt riêng:

`GET https://graph.facebook.com/v27.0/18111630677338097?fields=id%2Cowner%7Bid%7D`

Chỉ chạy trên bản sao AVD `-read-only` sau khi app source v7 được cài vào clone và preflight xác nhận Channel/credential hiện hành. Approval 3 GET `.../insights?metric=reach` trước đây không bao gồm owner URL này. Nếu owner không khớp hoặc grant đổi, không tạo root và không chạy POST verify/T1/T2.

## Kiểm chứng và giới hạn

- Offline Gradle `compileDebugJavaWithJavac`, `compileDebugAndroidTestJavaWithJavac`, `assembleDebug`, `assembleDebugAndroidTest`: PASS.
- `lintDebug`: PASS, **0 errors/74 warnings**.
- JVM `MetricWireBudgetTest` 3/3, `InstagramGraphClientTest` 9/9, `PublishedPostRepositoryTest` 63/63: **75/75 PASS**. Owner GET khác URL, insight URL, hoặc GET thứ hai đều bị budget chặn trong fixture.
- Test Room/Keystore trên API37: **NOT_RUN_ENV_DISK**. AVD báo thiếu dung lượng ở ổ C (còn khoảng 130 MB) trước khi khởi động. Không dọn dữ liệu ngoài workspace. Ảnh userdata gốc giữ nguyên size `9702211584` và mtime UTC `2026-12-09T10:44:22.9214360Z`.
- Meta GET mới: **0**. Root bản cài hiện tại: **chưa tạo**. POST live verify/T1/T2 và media readback: **NOT_RUN**. Main vẫn v6, SP-046 vẫn chờ main v7.

Sau khi có chỗ cho AVD và một approval riêng cho owner GET, chạy preflight trên clone, thực hiện đúng phase `postImport`, đọc lại root/current grant và số GET; chỉ khi root thành công mới đề xuất lượt `IG_REACH` kế tiếp với URL và budget riêng. Media category vẫn là `UNVERIFIED_CALLER_INPUT` cho tới khi có readback độc lập.

**Cập nhật sau chuẩn bị:** AVD đã chạy được; một GET owner đã được duyệt và thực hiện trên clone. Xem [kết quả live và giới hạn](sp-045-post-owner-live-2026-12-09.md). Các trạng thái NOT_RUN phía trên mô tả thời điểm chuẩn bị, trước lượt GET đó.
