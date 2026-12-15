> Current cancellation fix and retest (13/12): [packet](sp-042-refresh-cancel-fix-2026-12-13.md). Code source 2049861798448a757a946120e400c1679352fb16;807JVM and44 API23/36 fixture executions. The12/12 sources/counts below remain historical.

# SP-042 — readiness cho review code, 12/12/2026

**Đủ đầu vào để review code trong phạm vi đã triển khai; chưa đủ nghiệm thu toàn bộ SP.** 

Tested source: `4e1ff9dc7a6d339975862e5c6203adba7d0b1e75`; main `45cb2f9`. [Kết quả](evidence/sp-042/review-readiness-2026-12-12/results.json) · [Source/APK/signer](evidence/sp-042/review-readiness-2026-12-12/source-apk-manifest.json). Commit publication sau đó chỉ đóng gói docs/evidence, không đổi Android source đã kiểm.

Candidate production v7 không đổi schema hoặc code trong lượt này. Hai probe reviewer (Room chưa mở/đã mở) không tái hiện crash; không sửa implementation dựa trên nghi ngờ. Artifact probe được loại khỏi APK cuối, cặp APK cuối đã đối chiếu hash với cả hai AVD.

## Kiểm tra đã chốt

- Bốn tác vụ Gradle offline đạt; 805/805 JVM, 57 suites, không failure/error/skip; lint 0 lỗi/73 cảnh báo. 
- API23 và API36 riêng, package `com.socialpilot.app.sp042qa`: mỗi API 18+2+2+1 ca/pha đạt, tổng 46 executions. Gồm Inbox/Room/VI–EN/lifecycle, seed/resume qua PID mới, filter/cache/sync times và worker cancellation.
- APK app/test cuối khớp SHA256 trên cả hai AVD; signer đã ghim. Không default route, proxy đóng; fixtures/provider stubs không cấp quyền hoặc gây collection thật. Không boot/ghi AVD gốc, SP045_Live hay clone SP046 giữ evidence.

## Còn thiếu và ai xử lý

Minh/SP-022/SP-024 chưa có phản hồi mới sau [yêu cầu B0](https://github.com/nigPeter2503/Social_Pilot/issues/44#issuecomment-7651420399): READ_COMMENTS chưa xác minh, tokenExpiresAt=null, hai target root/cache chưa có. Đây là chặn live acceptance, không ngăn review inbox và gate mặc định khóa. Không sửa metadata hoặc ghi AVAILABLE để vượt gate.

P0 offline đã xong. B0 chưa có URL/budget được duyệt. P1 ownership/import dự kiến 2 GET, P2 first pages 2 GET, P3 repeated refresh tối đa 4 GET đều khóa; tổng 8 không gồm B0 và không phải đề nghị duyệt cả gói. Pagination/replies chưa có ngân sách.

## Kết luận chuyển trạng thái

Reviewers có thể review code hiện hữu ngay; không cần tiêu GET hoặc có sẵn hai approval trước khi bắt đầu review.  Hai human approvals đúng head, xử lý finding và CI xanh là điều kiện merge sau review. Live nghiệm thu là gate riêng. Lượt này chuẩn bị/cập nhật packet và PR body; không tự đánh Done, merge, request reviewer hoặc đổi Draft trên GitHub từ một yêu cầu kiểm tra/báo cáo.
