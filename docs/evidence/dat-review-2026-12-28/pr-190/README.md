# Đối chiếu Đạt — PR #190

Source tested: `8ad7f1b070e8f4d433c3c3af3ea2c7c8fd9bbb4d`. Commit tiếp theo chỉ chứa tài liệu/bằng chứng; không coi log cũ là kiểm thử của source mới.

N1 — Đã sửa. Nghị nối consumer sau commit bài Facebook và sau kiểm quyền sở hữu media Instagram; Minh review callsite publish. Chỉ tạo query/việc đọc khi scope và READ_COMMENTS còn hợp lệ. Thành công đăng bài vẫn bền vững nếu bootstrap thất bại; Inbox là đường phục hồi, không đăng lại bài. Instagram đăng xong nhưng chưa đọc được ownership cần reconciliation đọc/import lại.

N3 — Đã sửa. “Đã xử lý” là người dùng tự đánh dấu, độc lập với receipt trả lời. Inbox có đánh dấu/bỏ đánh dấu; trạng thái lưu Room và không bị payload Graph ghi đè. Mutation kiểm channel CONNECTED, revision và membership của lựa chọn hiện tại. Không có thay đổi schema.

AVD gồm full Facebook publish MockWebServer, completion/replay không POST lại, thiếu quyền, Instagram reconciliation/import, bootstrap Inbox và mark/unmark/reopen/stale selection. Các Graph response đều giả lập. Hai log lỗi ban đầu được giữ: fixture native ID không hợp lệ và tên package test gõ sai; chúng không được tính đạt.

## Kiểm chứng

- JDK 21; Android SDK cục bộ. Lệnh: `gradlew.bat assembleDebug assembleDebugAndroidTest testDebugUnitTest lintDebug -PsocialpilotQaSuffix=.qa.datn1 --offline --console=plain --max-workers=2`.
- JVM: 1131 tests, 0 failures, 0 errors, 0 skipped; 113 suites.
- Lint: 0 errors, 120 warnings; warning hiện hữu không được tính là 0.
- AVD: 10 pass / 0 fail / 0 skip (OK (10 tests)); Pixel_9 read-only, emulator-5554, airplane=1, wifi=0. Chỉ cài package QA.
- APK hashes, JUnit XML hashes, lint và raw logs: [receipt.json](receipt.json).
- Không merge/deploy, không chứng nhận RC hoặc Meta permission live. Các PR được kiểm độc lập, chưa kiểm tổ hợp sau merge.
