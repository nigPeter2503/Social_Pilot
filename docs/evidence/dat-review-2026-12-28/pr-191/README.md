# Đối chiếu Đạt — PR #191

Source tested: `b97fe093e7f8d73179318ee3130c1cd70f986182`. Commit tiếp theo chỉ chứa tài liệu/bằng chứng; không coi log cũ là kiểm thử của source mới.

N2 — Đã sửa tiếp trong SP-046, giữ #47 đóng theo phạm vi collector SP-045 đã nghiệm thu. AppContainer quan sát thay đổi Room channels và phục hồi lịch khi khởi động: có quyền follower thì đúng một lịch unique theo channel/revision, lượt đầu được phép chạy ngay; ngắt kênh hủy việc và journal. Thiếu quyền follower chỉ hủy lịch follower, không hủy thu bài còn hợp lệ. Dashboard “Làm mới” enqueue follower và các query bài đã lưu được provider chấp nhận; worker vẫn kiểm grant hiện tại. Chưa hỗ trợ LinkedIn, không backfill hay gọi Graph khi chỉ mở cache.

N8 — Không phải lỗi theo contract hiện hành. analytics-data-contract yêu cầu giữ observedAt của từng phản hồi, không gán mốc chung giả cho các phản hồi khác nhau. alignmentId là bằng chứng cửa sổ đo đã review, không phải collectionId. Với các mẫu instant chưa có bằng chứng alignment, mốc chung phải bằng chính xác; lệch mili giây bị INCOMPATIBLE_PERIOD là hành vi hiện tại. Regression mới cho hai bài cùng collection nhưng lệch 1 ms xác nhận bị loại và provenance giữ nguyên. Muốn xếp hạng các mẫu này cần chốt định nghĩa/version cửa sổ hoặc dung sai riêng; PR không tự nới luật.

AVD kiểm channel event thực sự tạo lịch, reconcile lặp không tạo thêm, disconnect hủy, scope cũ không được admission; kiểm dispatch daily lặp cùng slot giữ ID và slot sau sinh collection mới.

## Kiểm chứng

- JDK 21; Android SDK cục bộ. Lệnh: `gradlew.bat assembleDebug assembleDebugAndroidTest testDebugUnitTest lintDebug -PsocialpilotQaSuffix=.qa.datn2 --offline --console=plain --max-workers=2`.
- JVM: 1132 tests, 0 failures, 0 errors, 0 skipped; 113 suites.
- Lint: 0 errors, 120 warnings; warning hiện hữu không được tính là 0.
- AVD: 2 pass / 0 fail / 0 skip (OK (2 tests)); Pixel_9 read-only, emulator-5554, airplane=1, wifi=0. Chỉ cài package QA.
- APK hashes, JUnit XML hashes, lint và raw logs: [receipt.json](receipt.json).
- Không merge/deploy, không chứng nhận RC hoặc Meta permission live. Các PR được kiểm độc lập, chưa kiểm tổ hợp sau merge.
