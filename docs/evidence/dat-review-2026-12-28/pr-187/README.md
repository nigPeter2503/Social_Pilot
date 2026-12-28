# Đối chiếu Đạt — PR #187

Source tested: `65d035000c984332012872a3c558eab5c2649ee2`. Commit tiếp theo chỉ chứa tài liệu/bằng chứng; không coi log cũ là kiểm thử của source mới.

Đã xử lý phản hồi Đạt: bỏ tạo candidate schema trùng trong ReplyL1ChannelDeviceTest, đổi expected database version của ProductionCommentWiringDeviceTest từ 7 thành 12. Room 12 có trusted_utc(id, utcMs, elapsedRealtimeMs, rttMs, bootCount nullable), singleton id=1 và trigger chặn số âm. Migration không tạo mẫu thời gian; bảng trống không phải bằng chứng first install. Bảng không gắn cascade disconnect.

Migration regression kiểm fresh và mọi đường nâng cấp hỗ trợ: trusted_utc ban đầu trống, id duy nhất, bootCount null được phép và các giá trị âm bị từ chối. AVD kiểm migration reply, comment, L1 concurrent disconnect và wiring production. HighWater/AcceptancePolicy và client M2 thuộc PR sau khi #187 merge, không được triển khai trong sửa schema này. Build ban đầu thiếu import PrimaryKey đã được sửa trước build cuối.

## Kiểm chứng

- JDK 21; Android SDK cục bộ. Lệnh: `gradlew.bat assembleDebug assembleDebugAndroidTest testDebugUnitTest lintDebug -PsocialpilotQaSuffix=.qa.dat187 --offline --console=plain --max-workers=2`.
- JVM: 1131 tests, 0 failures, 0 errors, 0 skipped; 113 suites.
- Lint: 0 errors, 120 warnings; warning hiện hữu không được tính là 0.
- AVD: 12 pass / 0 fail / 0 skip (OK (12 tests)); Pixel_9 read-only, emulator-5554, airplane=1, wifi=0. Chỉ cài package QA.
- APK hashes, JUnit XML hashes, lint và raw logs: [receipt.json](receipt.json).
- Không merge/deploy, không chứng nhận RC hoặc Meta permission live. Các PR được kiểm độc lập, chưa kiểm tổ hợp sau merge.
