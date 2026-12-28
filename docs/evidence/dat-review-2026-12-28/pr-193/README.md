# Đối chiếu Đạt — PR #193

Source tested: `314b644fd23b37cd260176b1b08ba397c2e9f360`. Commit tiếp theo chỉ chứa tài liệu/bằng chứng; không coi log cũ là kiểm thử của source mới.

Ghi chú 512 token — Xác nhận rủi ro về thiết kế, chưa kết luận mọi request thực tế đều thất bại. Model chỉ trả sourceKey/language và mã interpretation/hypothesis/action giới hạn. App sao chép toàn bộ claims số liệu từ frozen source rồi chạy validator đầy đủ. Không bắt model chép mọi dòng số liệu trong 512 token. Response legacy có claims vẫn phải hợp lệ nguyên vẹn; không sửa sai, không retry/repair JSON và không publish partial.

JVM regression kiểm compact protocol, duplicate key/source mismatch, claims đầy đủ và tích hợp qua gateway tới callback kèm ledger. Ngân sách output vẫn 512. Không gọi provider trả phí; chưa có bằng chứng model live hay cam kết mọi compact response đều vừa token.

## Kiểm chứng

- JDK 21; Android SDK cục bộ. Lệnh: `gradlew.bat assembleDebug testDebugUnitTest lintDebug --offline --console=plain --max-workers=2`.
- JVM: 1133 tests, 0 failures, 0 errors, 0 skipped; 113 suites.
- Lint: 0 errors, 120 warnings; warning hiện hữu không được tính là 0.
- AVD: Không chạy AVD cho thay đổi protocol/service thuần JVM này.
- APK hashes, JUnit XML hashes, lint và raw logs: [receipt.json](receipt.json).
- Không merge/deploy, không chứng nhận RC hoặc Meta permission live. Các PR được kiểm độc lập, chưa kiểm tổ hợp sau merge.
