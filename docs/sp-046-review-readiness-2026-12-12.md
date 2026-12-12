# SP-046 — readiness cho review code, 12/12/2026

**Đủ đầu vào để review code trong phạm vi đã triển khai; chưa đủ nghiệm thu toàn bộ SP.** Phạm vi ready là production/DTO 0.1.0; opt-in 0.2.0 còn Draft, không gộp thành tính năng đã xong.

Tested source: `248078653184137d36d13f71c47b69175ab2c46a`; main `45cb2f9`. [Kết quả](evidence/sp-046/review-readiness-2026-12-12/results.json) · [Source/APK/signer](evidence/sp-046/review-readiness-2026-12-12/source-apk-manifest.json). Commit publication sau đó chỉ đóng gói docs/evidence, không đổi Android source đã kiểm.

Đã merge main 45cb2f9 vào candidate, commit 2480786. Delta chỉ thêm dashboard MO_PHONG đã merge của main và route/strings; analytics/domain/schema và draft 0.2.0 không đổi so với 5010af3. Kiểm lại hai P2 của Đạt: thiếu/hỏng plan không promote cache; mixed job chỉ materialize target liên quan từng query/cohort. Không sửa nhánh của Thiện.

## Kiểm tra đã chốt

- Bốn tác vụ Gradle offline đạt; 856/856 JVM, 65 suites, không failure/error/skip; lint 0 lỗi/71 cảnh báo. 45/45 Node protocol tests đạt.
- API23 và API36 riêng, package `com.socialpilot.app.sp046v8qa`: mỗi API 37+1+1+1 ca/pha đạt, tổng 80 executions. Gồm default binding, durable plan/cohort, migration/replay, dashboard mẫu mới, SEED/RESUME/GUARDS của capture thật đã lọc. Không dùng replay làm lượt provider mới.
- APK app/test cuối khớp SHA256 trên cả hai AVD; signer đã ghim. Không default route, proxy đóng; fixtures/provider stubs không cấp quyền hoặc gây collection thật. Không boot/ghi AVD gốc, SP045_Live hay clone SP046 giữ evidence.

## Còn thiếu và ai xử lý

DTO 0.2.0 vẫn là test-only draft tại artifact 5010af3; [đề nghị Đạt/Thiện chốt](https://github.com/nigPeter2503/Social_Pilot/pull/127#issuecomment-7654946742) chưa có phản hồi mới. Nghị chưa đưa draft vào collector/Room/repository production. Sau quyết định mới triển khai opt-in, kiểm fake/Room/restart/readback, pin build/preflight và xin ngân sách riêng. Consumer PR147 còn finding nhãn Page [đã báo](https://github.com/nigPeter2503/Social_Pilot/pull/147#pullrequestreview-6314002589); không nhận là nghiệm thu UI tích hợp.

Sáu GET mới BUNDLE_VERIFY/FOLLOWER_VERIFY/T1_BUNDLE/T1_FOLLOWER/T2_BUNDLE/T2_FOLLOWER vẫn approved0/used0. Ledger cũ 17/23; sáu slot target khác giữ khóa. Quyết định contract không mở runtime hoặc ngân sách. Numeric observed rate thật còn thiếu; legacy E/ER null là hành vi đúng theo guard.

## Kết luận chuyển trạng thái

Reviewers có thể review code hiện hữu ngay; không cần tiêu GET hoặc có sẵn hai approval trước khi bắt đầu review. Nếu yêu cầu Ready bao gồm hoàn thiện runtime/DTO 0.2.0 thì **chưa đủ**; phải đi hết quyết định contract → implementation → fake/Room/restart trước. Hai human approvals đúng head, xử lý finding và CI xanh là điều kiện merge sau review. Live nghiệm thu là gate riêng. Lượt này chuẩn bị/cập nhật packet và PR body; không tự đánh Done, merge, request reviewer hoặc đổi Draft trên GitHub từ một yêu cầu kiểm tra/báo cáo.
