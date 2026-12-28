# Đối chiếu Đạt — PR #186

Source tested: `83a9fa4e25d92addfed399a6ed1340f1875b89f1`. Commit tiếp theo chỉ chứa tài liệu/bằng chứng; không coi log cũ là kiểm thử của source mới.

Ghi chú hủy reply — Xác nhận và đã sửa. Sau REVOKED trước handoff, chỉ một approval mới do người dùng xác nhận mới được thay thế claim khi attempt cũng REVOKED, quota RELEASED, cùng revision và không có retired marker. Transaction giữ attempt cũ và tăng CAS; ticket cũ không thể dispatch/settle. Auto reserve và approval cũ vẫn bị chặn. UNKNOWN, SUCCESS và retirement không được mở lại. Không xóa fence và không tự retry.

AVD chạy 5 lớp shared binding/quota/reply/auto gate/manual-auto race, thêm ba ca manual reapproval. Lỗi đầu tiên do test dùng hai Fixture chung config version trong cùng DB; đã tách thành hai test độc lập. Log cũ giữ nguyên, không tính là kết quả đạt. Đây là nhánh schema candidate của #186; migration Room 12 được kiểm riêng trên #187, chưa tuyên bố đã kiểm tổ hợp hai nhánh.

## Kiểm chứng

- JDK 21; Android SDK cục bộ. Lệnh: `gradlew.bat assembleDebug assembleDebugAndroidTest testDebugUnitTest lintDebug -PsocialpilotQaSuffix=.qa.dat186 --offline --console=plain --max-workers=2`.
- JVM: 1131 tests, 0 failures, 0 errors, 0 skipped; 113 suites.
- Lint: 0 errors, 120 warnings; warning hiện hữu không được tính là 0.
- AVD: 38 pass / 0 fail / 0 skip (OK (38 tests)); Pixel_9 read-only, emulator-5554, airplane=1, wifi=0. Chỉ cài package QA.
- APK hashes, JUnit XML hashes, lint và raw logs: [receipt.json](receipt.json).
- Không merge/deploy, không chứng nhận RC hoặc Meta permission live. Các PR được kiểm độc lập, chưa kiểm tổ hợp sau merge.
