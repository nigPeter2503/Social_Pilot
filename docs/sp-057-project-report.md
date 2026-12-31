# SocialPilot — Báo cáo dự án và đóng góp

Bản dự thảo do Nguyễn Đức Đạt lập ngày 01/12/2026 cho [SP-057](https://github.com/nigPeter2503/Social_Pilot/issues/59). Cập nhật ngày 11/12/2026 theo `main` tại [`6939a62a`](https://github.com/nigPeter2503/Social_Pilot/commit/6939a62afb22adf01c04f87620819b6afd7c9537). Mỗi ca kiểm dưới đây giữ revision của hồ sơ gốc. Số giờ thực tế của từng thành viên đang chờ nguồn xác nhận.

> [Working update · 2026-12-15](evidence/sp-057-working-update-2026-12-15.md) covers main `1580f453`, the provisional SP-056 counts and additional offline checks. Các thay đổi sau đó nằm ở các mục Cập nhật ngày 25/12, 26/12, 27/12, 28/12 và 31/12/2026. Mục ngày 31/12 là trạng thái mới nhất.

## Sản phẩm và cách tái lập

SocialPilot là ứng dụng Android Java/XML cho quy trình lập brief, tạo nội dung, duyệt từng phiên bản và quản lý kênh Facebook Page hoặc Instagram Professional. Android dùng ViewModel/LiveData, repository, Room và WorkManager. AI đi trực tiếp từ Android tới provider qua BYOK và ngân sách dùng chung. Backend Spring Boot giữ bí mật ứng dụng OAuth và xử lý phiên/handoff. Phạm vi sản phẩm và cách chia ownership có trong [đề xuất dự án](SocialPilot_Proposal_Java.md), [yêu cầu](requirements.md), [kiến trúc](architecture.md) và [hợp đồng Room](room-schema-contract.md).

| Phần | Cách tái lập và nguồn |
|---|---|
| Android và kiểm thử | Chuẩn bị JDK 21 và SDK 36. Trong `android/` chạy `gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`. Chạy instrumentation trên thiết bị/emulator cho Room, Keystore, lifecycle và UI. [Hướng dẫn phát triển](development.md) · [Hồ sơ baseline](build-verification.md) |
| Backend và HTTPS | Dùng [cấu hình mẫu](../backend/.env.example) để xác định tên biến, cấp giá trị thật qua môi trường tiến trình. Trong `backend/` chạy `gradlew.bat test bootJar`. Đồng bộ redirect URI HTTPS với ứng dụng Meta theo runbook của Minh. [Runbook OAuth](sp-053-oauth-deployment-runbook.md) · [Hồ sơ Quick Tunnel](evidence/sp-053-quick-tunnel-verification-2026-11-29.md) |
| BYOK và chi phí | Nhập key qua màn hình cấu hình trên thiết bị kiểm thử, lưu trong Keystore, chọn model đã được xác minh và giới hạn chi trước khi thử qua provider. [Hồ sơ BYOK](evidence/sp-027-device-check-2026-11-23.md) · [Hợp đồng secret](secret-store-contract.md) · [Hồ sơ ledger](evidence/sp-029-device-check-2026-11-23.md) |

## Sổ đóng góp

| Thành viên | Sản phẩm hoặc tài liệu truy vết được | Review có bằng chứng |
|---|---|---|
| TV1 · Ngô Gia Minh · @nigPeter2503 | OAuth Facebook [#74](https://github.com/nigPeter2503/Social_Pilot/pull/74), OAuth/đăng thử Instagram [#94](https://github.com/nigPeter2503/Social_Pilot/pull/94), ngắt kênh theo revision [#108](https://github.com/nigPeter2503/Social_Pilot/pull/108), chứng cứ triển khai OAuth [#109](https://github.com/nigPeter2503/Social_Pilot/pull/109), adapter ảnh Meta [#125](https://github.com/nigPeter2503/Social_Pilot/pull/125) và hàng đợi bản đã duyệt [#126](https://github.com/nigPeter2503/Social_Pilot/pull/126). | [#107 tại `47c03bc`](https://github.com/nigPeter2503/Social_Pilot/pull/107#pullrequestreview-6082431307) · [#118 tại `477ced2`](https://github.com/nigPeter2503/Social_Pilot/pull/118#pullrequestreview-6116130717) |
| TV2 · Nguyễn Đức Đạt · @dat532006 | Gateway/chọn model [#106](https://github.com/nigPeter2503/Social_Pilot/pull/106), ledger và nền pipeline [#107](https://github.com/nigPeter2503/Social_Pilot/pull/107), điều phối migration [#113](https://github.com/nigPeter2503/Social_Pilot/pull/113), gói sáu bước [#112](https://github.com/nigPeter2503/Social_Pilot/pull/112), giữ phiên và Room thử [#120](https://github.com/nigPeter2503/Social_Pilot/pull/120), hồ sơ ảnh [#122](https://github.com/nigPeter2503/Social_Pilot/pull/122), ca fixture log [#124](https://github.com/nigPeter2503/Social_Pilot/pull/124) và sáu màn Android [#129](https://github.com/nigPeter2503/Social_Pilot/pull/129). | [#108 tại `6e1ad2d`](https://github.com/nigPeter2503/Social_Pilot/pull/108#pullrequestreview-6108372666) · [#118 tại `477ced2`](https://github.com/nigPeter2503/Social_Pilot/pull/118#pullrequestreview-6116255339) |
| TV3 · Đỗ Phước Thiện · @PhuocThien06 | [#82](https://github.com/nigPeter2503/Social_Pilot/pull/82) brief/schema; [#83](https://github.com/nigPeter2503/Social_Pilot/pull/83) lưu phiên bản và approval; [#84](https://github.com/nigPeter2503/Social_Pilot/pull/84) VI/EN và offline; [#118](https://github.com/nigPeter2503/Social_Pilot/pull/118) preview, sửa và duyệt theo kênh. | [#89 tại `6bb2151`](https://github.com/nigPeter2503/Social_Pilot/pull/89#pullrequestreview-6115540054) |
| TV4 · Tô Lãng Nghị · @bob35306 | Hồ sơ Graph API Facebook [#75](https://github.com/nigPeter2503/Social_Pilot/pull/75), checkpoint comment theo revision [#87](https://github.com/nigPeter2503/Social_Pilot/pull/87), đọc metric [#88](https://github.com/nigPeter2503/Social_Pilot/pull/88), công thức và repository analytics [#89](https://github.com/nigPeter2503/Social_Pilot/pull/89) và hồ sơ Graph API Instagram [#95](https://github.com/nigPeter2503/Social_Pilot/pull/95). | [#107 tại `47c03bc`](https://github.com/nigPeter2503/Social_Pilot/pull/107#pullrequestreview-6078788445) · [#108 tại `6e1ad2d`](https://github.com/nigPeter2503/Social_Pilot/pull/108#pullrequestreview-6108356817) |

## Bằng chứng kiểm thử theo module

| Module | Phép thử và mức bằng chứng | Giới hạn |
|---|---|---|
| Social/OAuth | Hồ sơ của Minh ngày 29/11 ghi revision, thao tác redirect/restart qua HTTPS và phần chạy Meta thật trên Samsung. [Hồ sơ SP-053](evidence/sp-053-quick-tunnel-verification-2026-11-29.md) | Dùng kết quả cho đúng ca OAuth, quyền và revision trong hồ sơ. |
| AI/ngân sách | Hồ sơ của Đạt ngày 23/11 ghi unit/device test và kiểm tra tay UI với dữ liệu thử. [Hồ sơ SP-029](evidence/sp-029-device-check-2026-11-23.md) | Gọi AI thật qua ledger và vượt trần với provider thật mang trạng thái `NOT_RUN`. |
| Editor và bàn giao AI | Hồ sơ của Thiện trên `477ced2` ghi 428 unit test, lint/build và 8 ca Editor trên AVD API 36. #112 và #129 đưa gói sáu bước và điểm lưu gói vào `main`. Hồ sơ #135 ghi 20/20 brief offline và hai ca pipeline tới DAO trên emulator. [Hồ sơ SP-036](https://github.com/nigPeter2503/Social_Pilot/blob/477ced2037bbee6bf00bdd1bb28f73c6f16f88e5/docs/sp-036-editor-preview.md) · [Hồ sơ SP-031](evidence/sp-031-offline-briefs.md) · [Hồ sơ SP-068](evidence/sp-068-redesign-2026-12-02/README.md) | Ca AI → Editor dùng provider fixture. Chuỗi hai kênh qua dịch vụ thật chờ SP-052. |
| Khôi phục phiên AI | #134 ghi lượt seed và recover trên hai PID sau force-stop. Room thử giữ partial text, gói Instagram đã hoàn tất và khoản chi phí Facebook `UNCERTAIN`. Restore chọn provider 0 lần. [Hồ sơ SP-033](agent-checkpoint-mapping.md#13-phục-hồi-gói-và-ledger-qua-hai-tiến-trình-thử) · [#134](https://github.com/nigPeter2503/Social_Pilot/pull/134) | Room production và khôi phục qua UI sau process death còn mở. |
| Snapshot và projection analytics | #119 đã lên `main` với Room 6 → 7 cho Snapshot. Hồ sơ SP-045 ngày 11/12 ghi hai lượt thu reach thật trên clone, cùng readback Room khi offline sau restart, trên nguồn `3117e35`. [#119](https://github.com/nigPeter2503/Social_Pilot/pull/119) · [Hồ sơ live SP-045](sp-045-live-2026-12-11.md) | T1/T2 chỉ xác nhận reach trên clone của SP-045. Projection SP-046 và Room 7 → 8 còn ở draft #127. [Hồ sơ SP-046](sp-046-attempt-identity-verification-2026-11-30.md) · [#127](https://github.com/nigPeter2503/Social_Pilot/pull/127) |
| Xuất bản qua Editor | #125 và #126 thêm adapter ảnh và lưu job. #130 đã vào `main` và mở form đăng Instagram thủ công từ caption đã duyệt. Lượt kiểm #130 dùng fixture với hai revision kết nối trên API 36. [#125](https://github.com/nigPeter2503/Social_Pilot/pull/125) · [#126](https://github.com/nigPeter2503/Social_Pilot/pull/126) · [Bằng chứng #130](https://github.com/nigPeter2503/Social_Pilot/pull/130#issuecomment-7579463013) | Upload ảnh đúng phiên bản từ Editor, gửi Instagram qua hàng đợi và hai bài thật trong chuỗi SP-052 còn mở. [SP-025](https://github.com/nigPeter2503/Social_Pilot/issues/27) · [SP-026](https://github.com/nigPeter2503/Social_Pilot/issues/28) |

## TV4 evidence supplement (working copy)

Snapshot: [SP-056 matrix `working-2026-12-17-v9` at `9e5a6d37`](https://github.com/nigPeter2503/Social_Pilot/blob/9e5a6d37917a3c10f986711af4a782bf4050f6d5/docs/evidence/sp-056/matrix.json). The denominator is the **44 required rows** (33 B and 11 N). The two optional rows, F3.N2 and F6.N1, are listed separately. The matrix is unlocked and has no common RC.

| Status | Required, of 44 | Optional, of 2 |
|---|---:|---:|
| Accepted | 0 | 0 |
| Partial | 19 | 0 |
| Blocked | 5 | 0 |
| Undetermined | 20 | 2 |

M2 recomputed SHA-256 for all 65 [indexed source files](https://github.com/nigPeter2503/Social_Pilot/blob/17a349ea533aa301da245deed172ea9f0c6cd5c4/docs/evidence/sp-056/evidence-index.json) at their individual source revisions and five captured copies E061–E065. All matched. The separate [E102 receipt](https://github.com/nigPeter2503/Social_Pilot/blob/17a349ea533aa301da245deed172ea9f0c6cd5c4/docs/evidence/sp-056/reply-receipt-2026-12-20/receipt.json) records 959 JVM and 13 API 37 tests from 35918e3d. Both log hashes matched. The fixture recorded zero live replies, readbacks and AI calls. These are owner results. Hash verification does not establish execution on the release candidate.

Before signoff, link the shared Android and backend revisions, APK digest and signer, SP-052, SP-058, locked matrix, video and owner confirmations. Keep actual hours pending until supplied. [Issue handoff](https://github.com/nigPeter2503/Social_Pilot/issues/59#issuecomment-7909165637).

### TV4 delta on December 22

| Source | Owner result | Boundary |
|---|---|---|
| [#167 at `cbf4ae50`](https://github.com/nigPeter2503/Social_Pilot/commit/cbf4ae503632e537eed3db5efd5bfc575bff2d5a) | 985 JVM tests in 90 suites, lint 0 errors and 114 warnings, 39 API 37 executions | Integration candidate for SP-043 and SP-044. These results do not belong to #149, #151 or an RC. |
| [#167 at `f8ccd529`](https://github.com/nigPeter2503/Social_Pilot/commit/f8ccd529a4048d566d0613ff3816e9a05072d096) | 999 JVM tests in 92 suites, lint 0 errors and 114 warnings, 17 API 37 executions | Adds the reply key and UTC ports. They are not connected in production and auto reply stays off. |

Nghị also reviewed four M2 PRs. [#158](https://github.com/nigPeter2503/Social_Pilot/pull/158#pullrequestreview-6457422700) and [#163](https://github.com/nigPeter2503/Social_Pilot/pull/163#pullrequestreview-6457420361) received comments. [#164](https://github.com/nigPeter2503/Social_Pilot/pull/164#pullrequestreview-6457421140) and [#165](https://github.com/nigPeter2503/Social_Pilot/pull/165#pullrequestreview-6457421897) were approved. Each review applies to the head it names. The test counts come from the owner receipts and were not rerun for this report. [Combined receipt](https://github.com/nigPeter2503/Social_Pilot/issues/59#issuecomment-7946338810).

## Cập nhật ngày 25/12/2026

Đối chiếu với `main` [`d0fe9dfe`](https://github.com/nigPeter2503/Social_Pilot/commit/d0fe9dfe). Bảng này bổ sung cho các mốc ngày 11/12 và 15/12 ở trên.

| Thành viên | Đã vào `main` sau `1580f453` | Còn mở |
|---|---|---|
| TV1 · Minh | [#138](https://github.com/nigPeter2503/Social_Pilot/pull/138), [#142](https://github.com/nigPeter2503/Social_Pilot/pull/142), [#145](https://github.com/nigPeter2503/Social_Pilot/pull/145), [#160](https://github.com/nigPeter2503/Social_Pilot/pull/160) | [#162](https://github.com/nigPeter2503/Social_Pilot/pull/162), Room v9 [#166](https://github.com/nigPeter2503/Social_Pilot/pull/166) |
| TV2 · Đạt | [#139](https://github.com/nigPeter2503/Social_Pilot/pull/139), [#140](https://github.com/nigPeter2503/Social_Pilot/pull/140), [#141](https://github.com/nigPeter2503/Social_Pilot/pull/141), [#155](https://github.com/nigPeter2503/Social_Pilot/pull/155), [#159](https://github.com/nigPeter2503/Social_Pilot/pull/159), [#164](https://github.com/nigPeter2503/Social_Pilot/pull/164), [#165](https://github.com/nigPeter2503/Social_Pilot/pull/165) | [#157](https://github.com/nigPeter2503/Social_Pilot/pull/157), Room v10 [#158](https://github.com/nigPeter2503/Social_Pilot/pull/158), [#163](https://github.com/nigPeter2503/Social_Pilot/pull/163) |
| TV3 · Thiện | [#114](https://github.com/nigPeter2503/Social_Pilot/pull/114), [#115](https://github.com/nigPeter2503/Social_Pilot/pull/115), [#146](https://github.com/nigPeter2503/Social_Pilot/pull/146), [#161](https://github.com/nigPeter2503/Social_Pilot/pull/161) | [#131](https://github.com/nigPeter2503/Social_Pilot/pull/131), [#168](https://github.com/nigPeter2503/Social_Pilot/pull/168) |
| TV4 · Nghị | [#154](https://github.com/nigPeter2503/Social_Pilot/pull/154) | [#127](https://github.com/nigPeter2503/Social_Pilot/pull/127), [#149](https://github.com/nigPeter2503/Social_Pilot/pull/149), [#150](https://github.com/nigPeter2503/Social_Pilot/pull/150), [#151](https://github.com/nigPeter2503/Social_Pilot/pull/151), [#152](https://github.com/nigPeter2503/Social_Pilot/pull/152), [#153](https://github.com/nigPeter2503/Social_Pilot/pull/153), [#167](https://github.com/nigPeter2503/Social_Pilot/pull/167) |

Giờ thực tế của cả bốn thành viên vẫn chưa có nguồn. RC chung, video và xác nhận nghiệm thu chưa có. PR đã vào `main` không đồng nghĩa yêu cầu tương ứng đã đạt.

## Cập nhật ngày 26/12/2026

Đối chiếu với `main` [`5937170f`](https://github.com/nigPeter2503/Social_Pilot/commit/5937170f0559de1a9cea0ec925ec21c55da8b301), Room v11. Mười PR dưới đây vào `main` ngày 25 và 26/12. Cột cuối lấy từ review có trạng thái approve trên GitHub.

| PR | Tác giả | Nội dung | Người approve |
|---|---|---|---|
| [#127](https://github.com/nigPeter2503/Social_Pilot/pull/127) | Nghị | Công thức tương tác và chặn tỉ lệ chưa xác minh, SP-046 | Thiện, Đạt |
| [#131](https://github.com/nigPeter2503/Social_Pilot/pull/131) | Thiện | Đề xuất sửa vùng, hook và ảnh theo kênh, SP-039 | Đạt, Minh |
| [#156](https://github.com/nigPeter2503/Social_Pilot/pull/156) | Đạt | Hồ sơ kiểm offline và đối chiếu SP-056, SP-057 | Nghị, Minh |
| [#157](https://github.com/nigPeter2503/Social_Pilot/pull/157) | Đạt | Chuyển provider dự phòng khi lượt chính chưa gửi, SP-030 | Nghị, Minh |
| [#158](https://github.com/nigPeter2503/Social_Pilot/pull/158) | Đạt | Khôi phục checkpoint và nhật ký agent, Room v10, SP-033/034 | Thiện, Minh |
| [#162](https://github.com/nigPeter2503/Social_Pilot/pull/162) | Minh | Quyền reply Facebook theo cấu hình QA, SP-053 | Nghị, Đạt |
| [#163](https://github.com/nigPeter2503/Social_Pilot/pull/163) | Đạt | Định danh reply và quota dùng chung, SP-043/044 | Thiện, Minh |
| [#166](https://github.com/nigPeter2503/Social_Pilot/pull/166) | Minh | Trạng thái chuẩn bị Instagram, Room v9, SP-026 | Thiện, Đạt |
| [#168](https://github.com/nigPeter2503/Social_Pilot/pull/168) | Thiện | Chặn Agent khi offline, SP-051 | Đạt, Minh |
| [#169](https://github.com/nigPeter2503/Social_Pilot/pull/169) | Đạt | Mô tả ảnh theo phiên bản, Room v11, SP-039 | Thiện, Minh |

PR còn mở vào thời điểm đối chiếu:

| Thành viên | PR còn mở |
|---|---|
| TV1 · Minh | [#173](https://github.com/nigPeter2503/Social_Pilot/pull/173) endpoint giờ UTC, SP-024 |
| TV2 · Đạt | [#171](https://github.com/nigPeter2503/Social_Pilot/pull/171) model Gemini, SP-028. [#172](https://github.com/nigPeter2503/Social_Pilot/pull/172) chi phí ảnh theo token, SP-032. [#175](https://github.com/nigPeter2503/Social_Pilot/pull/175) đổi cỡ ảnh theo preset, SP-032. [#176](https://github.com/nigPeter2503/Social_Pilot/pull/176) thử lại từng kênh và kiểm rò key, SP-033/034 |
| TV3 · Thiện | [#170](https://github.com/nigPeter2503/Social_Pilot/pull/170) giao diện mô tả ảnh, SP-039. [#174](https://github.com/nigPeter2503/Social_Pilot/pull/174) hồ sơ QA, SP-058 |
| TV4 · Nghị | [#149](https://github.com/nigPeter2503/Social_Pilot/pull/149), [#150](https://github.com/nigPeter2503/Social_Pilot/pull/150), [#151](https://github.com/nigPeter2503/Social_Pilot/pull/151), [#152](https://github.com/nigPeter2503/Social_Pilot/pull/152), [#153](https://github.com/nigPeter2503/Social_Pilot/pull/153), [#167](https://github.com/nigPeter2503/Social_Pilot/pull/167) |

Phần khôi phục phiên AI của bảng module phía trên đã thay đổi. Room production và khôi phục qua UI sau khi app bị dừng đã có hồ sơ [Room v10 ngày 25/12](evidence/sp-033-034-room-v10-2026-12-25.md) trên AVD API 37 với provider fixture. Thử lại từng kênh sau khi khôi phục đã đạt trên cùng loại máy ảo, hồ sơ nằm trong [#176](https://github.com/nigPeter2503/Social_Pilot/pull/176). Provider thật và RC chung vẫn chưa kiểm.

Ma trận SP-056 tại [`afc521bc`](https://github.com/nigPeter2503/Social_Pilot/commit/afc521bc) của [#153](https://github.com/nigPeter2503/Social_Pilot/pull/153) giữ số đếm cũ: trong 44 yêu cầu bắt buộc có 0 đạt, 19 một phần, 5 bị chặn, 20 chưa kết luận. Hai mục tùy chọn chưa kết luận. `verify-sp-056.cjs` đạt trên head này, RC null và ma trận chưa khóa.

Còn thiếu để khóa báo cáo:

| Đầu vào | Người giao |
|---|---|
| SHA Android và backend của RC, hash JAR, endpoint, kết quả SP-052 | Minh |
| APK của RC, SHA-256, signer, kết quả cài mới và nâng cấp | Thiện |
| Ma trận đã khóa, danh sách hạn chế và video | Nghị |
| Giờ thực tế có nguồn, hoặc xác nhận chưa có số liệu | Cả bốn thành viên |

## Cập nhật ngày 27/12/2026

Đối chiếu với `main` [`9ebf2c1c`](https://github.com/nigPeter2503/Social_Pilot/commit/9ebf2c1c). Room vẫn ở v11, CI Android và backend đạt trên commit này. Mười PR dưới đây vào `main` trong ngày 27/12. Cột cuối lấy từ review có trạng thái approve trên GitHub.

| PR | Tác giả | Nội dung | Người approve |
|---|---|---|---|
| [#149](https://github.com/nigPeter2503/Social_Pilot/pull/149) | Nghị | Phân loại comment offline và lõi trả lời đã duyệt, SP-043 | Thiện, Đạt |
| [#150](https://github.com/nigPeter2503/Social_Pilot/pull/150) | Nghị | Kiểm phiên bản nguồn và tính tiến độ mục tiêu, SP-048 | Thiện, Minh |
| [#167](https://github.com/nigPeter2503/Social_Pilot/pull/167) | Nghị | Kết toán quota chung, khóa định danh và client giờ UTC cho reply, SP-043 | Thiện, Minh |
| [#170](https://github.com/nigPeter2503/Social_Pilot/pull/170) | Thiện | Giao diện mô tả ảnh theo phiên bản, SP-039 | Đạt, Minh |
| [#171](https://github.com/nigPeter2503/Social_Pilot/pull/171) | Đạt | Ghim model Gemini ứng viên cho văn bản, SP-028 | Nghị, Minh |
| [#172](https://github.com/nigPeter2503/Social_Pilot/pull/172) | Đạt | Giữ trước và kết toán chi phí ảnh theo token, SP-032 | Thiện, Nghị |
| [#173](https://github.com/nigPeter2503/Social_Pilot/pull/173) | Minh | Endpoint giờ UTC ở backend, mặc định tắt, SP-024 | Nghị, Đạt |
| [#174](https://github.com/nigPeter2503/Social_Pilot/pull/174) | Thiện | Hồ sơ bàn giao consumer và mẫu packet QA, SP-058 | Nghị, Minh |
| [#176](https://github.com/nigPeter2503/Social_Pilot/pull/176) | Đạt | Thử lại từng kênh sau khôi phục và kiểm rò key, SP-033/034 | Nghị, Minh |
| [#177](https://github.com/nigPeter2503/Social_Pilot/pull/177) | Đạt | Cập nhật báo cáo đến ngày 26/12, SP-057 | Nghị, Minh |

PR còn mở vào thời điểm đối chiếu:

| Thành viên | PR còn mở |
|---|---|
| TV1 · Minh | [#179](https://github.com/nigPeter2503/Social_Pilot/pull/179) model văn bản và giá Standard, SP-028 |
| TV2 · Đạt | [#175](https://github.com/nigPeter2503/Social_Pilot/pull/175) đổi cỡ ảnh theo preset, SP-032. [#182](https://github.com/nigPeter2503/Social_Pilot/pull/182) tắt reasoning cho Luna, SP-028. [#183](https://github.com/nigPeter2503/Social_Pilot/pull/183) cỡ, chất lượng và trần token của ảnh Flare, SP-032 |
| TV3 · Thiện | [#180](https://github.com/nigPeter2503/Social_Pilot/pull/180) giữ Luna trong bậc giá đã hỗ trợ, SP-028. [#181](https://github.com/nigPeter2503/Social_Pilot/pull/181) trần output của editor theo model, SP-039 |
| TV4 · Nghị | [#151](https://github.com/nigPeter2503/Social_Pilot/pull/151) auto reply, SP-044. [#152](https://github.com/nigPeter2503/Social_Pilot/pull/152) báo cáo tuần, SP-050. [#153](https://github.com/nigPeter2503/Social_Pilot/pull/153) ma trận SP-056 |

#149, #150 và #167 đưa mã ứng viên vào `main`. App production chưa tạo kho reply hay client giờ UTC, auto reply vẫn tắt. Mô tả của mười PR trên không ghi lượt gọi provider AI thật nào.

Ma trận SP-056 tại head `870ff421` của #153 giữ số đếm ngày 26/12: trong 44 yêu cầu bắt buộc có 0 đạt, 19 một phần, 5 bị chặn, 20 chưa kết luận. RC null và ma trận chưa khóa. Bốn đầu vào còn thiếu để khóa báo cáo giữ nguyên như bảng cuối mục ngày 26/12.

## Cập nhật ngày 28/12/2026

Đối chiếu với `main` [`740a877c`](https://github.com/nigPeter2503/Social_Pilot/commit/740a877c), Room v12, CI Android và backend đạt trên commit này. Mười bảy PR dưới đây vào `main` sau `9ebf2c1c`, từ tối 27/12 đến hết ngày 28/12. Cột cuối lấy từ review có trạng thái approve trên GitHub.

| PR | Tác giả | Nội dung | Người approve |
|---|---|---|---|
| [#151](https://github.com/nigPeter2503/Social_Pilot/pull/151) | Nghị | Quy tắc tự trả lời, mặc định từ chối, SP-044 | Thiện, Đạt, Minh |
| [#152](https://github.com/nigPeter2503/Social_Pilot/pull/152) | Nghị | Khóa nguồn báo cáo tuần và kiểm số liệu, SP-050 | Thiện, Đạt, Minh |
| [#153](https://github.com/nigPeter2503/Social_Pilot/pull/153) | Nghị | Ma trận 44 yêu cầu và chỉ mục bằng chứng, SP-056 | Thiện, Đạt, Minh |
| [#175](https://github.com/nigPeter2503/Social_Pilot/pull/175) | Đạt | Đổi cỡ ảnh theo preset của kênh, SP-032 | Nghị, Minh |
| [#179](https://github.com/nigPeter2503/Social_Pilot/pull/179) | Minh | Bật ba model văn bản và giá Standard, SP-028 | Nghị, Đạt |
| [#181](https://github.com/nigPeter2503/Social_Pilot/pull/181) | Thiện | Trần output của editor theo model, SP-039 | Đạt, Minh |
| [#183](https://github.com/nigPeter2503/Social_Pilot/pull/183) | Đạt | Cỡ, chất lượng và trần token của ảnh Flare, SP-032 | Thiện, Minh |
| [#184](https://github.com/nigPeter2503/Social_Pilot/pull/184) | Đạt | Cập nhật báo cáo đến ngày 27/12, SP-057 | Nghị, Minh |
| [#185](https://github.com/nigPeter2503/Social_Pilot/pull/185) | Nghị | Cố định địa chỉ máy chủ giả trong test giờ UTC, SP-043 | Thiện, Đạt |
| [#186](https://github.com/nigPeter2503/Social_Pilot/pull/186) | Nghị | Trả lại quota chưa gửi và cho duyệt lại thủ công, SP-043/044 | Thiện, Đạt |
| [#187](https://github.com/nigPeter2503/Social_Pilot/pull/187) | Nghị | Kho reply và bảng giờ UTC, Room v12, SP-043/044 | Thiện, Đạt |
| [#189](https://github.com/nigPeter2503/Social_Pilot/pull/189) | Đạt | Thiết kế lại các màn theo bộ thành phần chung, SP-069 | Nghị, Minh |
| [#192](https://github.com/nigPeter2503/Social_Pilot/pull/192) | Nghị | Theo dõi tiến độ mục tiêu và migration chuẩn bị, SP-048 | Thiện, Đạt |
| [#193](https://github.com/nigPeter2503/Social_Pilot/pull/193) | Nghị | Kho báo cáo và giới hạn output của model, SP-050 | Thiện, Đạt |
| [#194](https://github.com/nigPeter2503/Social_Pilot/pull/194) | Đạt | Trả khoản giữ khi yêu cầu chưa rời máy, SP-028 | Nghị, Minh |
| [#195](https://github.com/nigPeter2503/Social_Pilot/pull/195) | Đạt | Xóa ảnh không còn dùng khi mở app, SP-032 | Nghị, Minh |
| [#197](https://github.com/nigPeter2503/Social_Pilot/pull/197) | Thiện | Đọc trang báo lớn và hiện đủ brief đã lưu, SP-035/037 | Đạt, Minh |

[#180](https://github.com/nigPeter2503/Social_Pilot/pull/180) của Thiện (giữ Luna trong bậc giá đã hỗ trợ) và [#182](https://github.com/nigPeter2503/Social_Pilot/pull/182) của Đạt (tắt reasoning cho Luna) được ghép vào nhánh của #179, rồi vào `main` cùng #179.

PR còn mở vào thời điểm đối chiếu:

| Thành viên | PR còn mở |
|---|---|
| TV1 · Minh | [#198](https://github.com/nigPeter2503/Social_Pilot/pull/198) tùy chọn quyền Instagram Insights, SP-053, đã đủ approve |
| TV2 · Đạt | [#196](https://github.com/nigPeter2503/Social_Pilot/pull/196) lưu lại bản nháp và kết quả rà quy tắc, SP-031. [#200](https://github.com/nigPeter2503/Social_Pilot/pull/200) kho giờ UTC tin cậy, SP-033. [#202](https://github.com/nigPeter2503/Social_Pilot/pull/202) icon và ngôn ngữ mặc định, SP-069 |
| TV3 · Thiện | [#199](https://github.com/nigPeter2503/Social_Pilot/pull/199) form mục tiêu, SP-049. [#201](https://github.com/nigPeter2503/Social_Pilot/pull/201) phân trang brief, SP-035/037 |
| TV4 · Nghị | [#188](https://github.com/nigPeter2503/Social_Pilot/pull/188) hồ sơ AVD, SP-056. [#190](https://github.com/nigPeter2503/Social_Pilot/pull/190) Hộp thư bình luận, SP-041/042. [#191](https://github.com/nigPeter2503/Social_Pilot/pull/191) thu và làm mới số liệu, SP-046 |

Phần đã có mã trên `main` nhưng app production chưa dùng:

- **Reply:** Room v12 đã có bảng, nhưng app chưa nối kho nháp và đường gửi. Auto reply vẫn tắt.
- **Mục tiêu và báo cáo tuần:** migration 12→13 và 13→14 đã viết, chưa đăng ký vào `AppDatabase`.
- **Giờ UTC:** bảng `trusted_utc` đã có và còn trống. Phần đọc, ghi và quy tắc nhận giờ nằm ở #200. Ngưỡng production chưa chốt.
- **Ảnh AI:** `gpt-image-2.5-flare` còn `UNVERIFIED` trong registry, nên app dùng template.

Ba model văn bản đã ở trạng thái `VERIFIED`. #179 ghi căn cứ là lượt thử live trong demo, không kèm hồ sơ kết quả. [Hợp đồng AI](ai-provider-contract.md) vẫn ghi hai lượt văn bản thật là `NOT_RUN`. Cần bổ sung model, số token, chi phí và thời điểm trước khi tính là bằng chứng cho F8.B1 và F8.B4.

[Ma trận SP-056](evidence/sp-056/matrix.json) đã vào `main` qua #153, số đếm không đổi: trong 44 yêu cầu bắt buộc có 0 đạt, 19 một phần, 5 bị chặn, 20 chưa kết luận. RC null và ma trận chưa khóa. Các thay đổi sau đó chưa được phản ánh vào ma trận.

Còn thiếu để khóa báo cáo: bốn đầu vào trong bảng cuối mục ngày 26/12. Riêng giờ thực tế, [Minh đã xác nhận](https://github.com/nigPeter2503/Social_Pilot/issues/59#issuecomment-8107817344) ghi "chưa có số liệu" cho các SP của mình nếu không có nguồn, và [Nghị đã ghi "chưa có số liệu"](https://github.com/nigPeter2503/Social_Pilot/issues/59#issuecomment-8097924734) cho từng SP. Còn chờ Thiện và Đạt.

## Cập nhật ngày 31/12/2026

Đối chiếu với `main` [`40c4f808`](https://github.com/nigPeter2503/Social_Pilot/commit/40c4f808), Room v14, CI Android và backend đạt trên commit này. Hai mươi PR dưới đây vào `main` sau `740a877c`, từ ngày 29/12 đến 13:41 ngày 31/12. Cột cuối lấy từ review có trạng thái approve trên GitHub.

| PR | Tác giả | Nội dung | Người approve |
|---|---|---|---|
| [#188](https://github.com/nigPeter2503/Social_Pilot/pull/188) | Nghị | Hồ sơ máy ảo và gói thực hiện, SP-056 | Thiện, Minh |
| [#190](https://github.com/nigPeter2503/Social_Pilot/pull/190) | Nghị | Sửa lần đọc đầu và tranh chấp quyền của Hộp thư, SP-041/042 | Đạt, Minh |
| [#191](https://github.com/nigPeter2503/Social_Pilot/pull/191) | Nghị | Kiểm quyền khi Refresh và từ chối delta trùng snapshot, SP-046 | Thiện, Minh |
| [#196](https://github.com/nigPeter2503/Social_Pilot/pull/196) | Đạt | Lưu lại bản nháp bị lỗi và hiện kết quả rà quy tắc, SP-031 | Thiện, Nghị |
| [#198](https://github.com/nigPeter2503/Social_Pilot/pull/198) | Minh | Tùy chọn quyền Instagram Insights, mặc định tắt, SP-053 | Thiện, Đạt |
| [#199](https://github.com/nigPeter2503/Social_Pilot/pull/199) | Thiện | Form mục tiêu và điểm nối dữ liệu có kiểm quyền, SP-049 | Đạt, Minh |
| [#200](https://github.com/nigPeter2503/Social_Pilot/pull/200) | Đạt | Kho mốc giờ UTC và quy tắc nhận mẫu, SP-033 | Nghị, Minh |
| [#201](https://github.com/nigPeter2503/Social_Pilot/pull/201) | Thiện | Chia trang danh sách brief và bỏ tiêu đề bị cắt, SP-035/037 | Đạt, Minh |
| [#202](https://github.com/nigPeter2503/Social_Pilot/pull/202) | Đạt | Icon tím và ngôn ngữ mặc định, SP-069 | Thiện, Nghị |
| [#203](https://github.com/nigPeter2503/Social_Pilot/pull/203) | Đạt | Cập nhật báo cáo đến ngày 28/12, SP-057 | Nghị, Minh |
| [#204](https://github.com/nigPeter2503/Social_Pilot/pull/204) | Nghị | Nhật ký xóa dữ liệu reply khi ngắt kênh, SP-043 | Thiện, Đạt |
| [#205](https://github.com/nigPeter2503/Social_Pilot/pull/205) | Nghị | Kho mục tiêu trong Room 13, SP-048 | Thiện, Đạt |
| [#206](https://github.com/nigPeter2503/Social_Pilot/pull/206) | Nghị | Bộ ghép Reply dùng đồng hồ chung, SP-043 | Đạt, Minh |
| [#211](https://github.com/nigPeter2503/Social_Pilot/pull/211) | Nghị | Phụ lục ma trận và phiếu quay 44 yêu cầu, SP-056 | Thiện, Minh |
| [#212](https://github.com/nigPeter2503/Social_Pilot/pull/212) | Nghị | Danh sách kiểm Hộp thư theo từng bình luận, SP-042 | Thiện, Minh |
| [#210](https://github.com/nigPeter2503/Social_Pilot/pull/210) | Nghị | Đối chiếu khảo sát Instagram IG-01 đến IG-13, SP-066 | Thiện, Đạt |
| [#214](https://github.com/nigPeter2503/Social_Pilot/pull/214) | Nghị | Cô lập lỗi nguồn của từng mục tiêu, SP-048 | Thiện, Đạt |
| [#215](https://github.com/nigPeter2503/Social_Pilot/pull/215) | Nghị | Đăng ký Room 14 cho báo cáo tuần, SP-050 | Thiện, Đạt |
| [#207](https://github.com/nigPeter2503/Social_Pilot/pull/207) | Nghị | Giới hạn lượt đánh giá AI và kiểm soát gửi reply thủ công, SP-043 | Đạt, Minh |
| [#218](https://github.com/nigPeter2503/Social_Pilot/pull/218) | Thiện | Test Refresh chạy được trên API 23, SP-052 | Nghị, Đạt |

[#216](https://github.com/nigPeter2503/Social_Pilot/pull/216) của Nghị được ghép vào nhánh của #191, rồi vào `main` cùng #191. #208 và #209 đã đóng, phần việc được tách thành các PR nhỏ hơn, trong đó có #211 và #212.

PR còn mở vào thời điểm đối chiếu:

| Thành viên | PR còn mở |
|---|---|
| TV2 · Đạt | [#219](https://github.com/nigPeter2503/Social_Pilot/pull/219) một đồng hồ UTC và một khóa reply dùng chung, SP-033 |
| TV3 · Thiện | [#217](https://github.com/nigPeter2503/Social_Pilot/pull/217) hồ sơ review và phiếu QA, SP-058, đang được yêu cầu sửa |

Phần đã có mã trên `main` nhưng app production chưa dùng:

- **Reply:** đã có kho nháp, nhật ký xóa và bộ ghép, nhưng app chưa nối. Auto reply vẫn tắt.
- **Đánh giá AI:** bộ giới hạn lượt và chi phí đã có qua #207, app không tự cài. Chưa cấp permit nên chưa chạy đánh giá bằng model thật.
- **Mục tiêu:** bảng có từ Room v13 và đã có form. App chưa gắn nguồn dữ liệu thật nên form báo chưa khả dụng.
- **Báo cáo tuần:** bảng đã đăng ký ở Room v14 qua #215. App chưa nối nguồn dữ liệu thật vào phần tạo báo cáo.
- **Giờ UTC:** kho mốc giờ đã có trên `main`, việc nối vào app nằm ở #219. Production giữ `limits = null` theo [quyết định của Minh ngày 30/12](https://github.com/nigPeter2503/Social_Pilot/issues/55#issuecomment-8225133268), nên chưa nhận mẫu giờ nào.
- **Instagram Insights:** `INSTAGRAM_INSIGHTS_ENABLED` mặc định tắt và chưa triển khai lên backend.
- **Ảnh AI:** `gpt-image-2.5-flare` vẫn `UNVERIFIED` trong registry, nên app dùng template.

Kết quả thử với dịch vụ thật do Minh ghi ngày 30/12:

| Phép thử | Kết quả | Giới hạn |
|---|---|---|
| [Hai kênh trên bản Minh QA](https://github.com/nigPeter2503/Social_Pilot/issues/44#issuecomment-8225614186), Samsung API 36, Room 13 | Hai kênh kết nối, 8/8 lượt GET trả HTTP 200, đọc được đúng bài và bình luận gốc | App chưa có hai bài này trong Hộp thư, quyền `READ_COMMENTS` vẫn `UNVERIFIED` |
| [Số liệu hai kênh](https://github.com/nigPeter2503/Social_Pilot/issues/48#issuecomment-8225624665) | Mỗi kênh 1 follower. Facebook 30 lượt xem, Instagram reach 0 | Chưa ghi snapshot, là số trọn đời nên không dùng làm số tuần |
| [Khởi động lại và đánh thức backend Render](https://github.com/nigPeter2503/Social_Pilot/issues/55#issuecomment-8224833317) | Cả ba yêu cầu đánh thức hết hạn 10 giây, nhận phản hồi đầu sau 58 đến 74 giây | Cần gọi thử trước khi demo |
| [Lấy giờ UTC trên Samsung](https://github.com/nigPeter2503/Social_Pilot/issues/55#issuecomment-8225049544) | 7 mẫu được nhận, lưu và dùng trong dưới 40 ms | Bản test riêng, chưa chứng minh đồng hồ máy chủ luôn đồng bộ |
| [Gửi reply thật](https://github.com/nigPeter2503/Social_Pilot/issues/45#issuecomment-8225358494) | Chưa thực hiện, 0 lượt POST | Chờ quyền gửi, bình luận gốc mới và nội dung được duyệt |

Hai lượt văn bản AI thật trong [hợp đồng AI](ai-provider-contract.md) vẫn là `NOT_RUN`. Issue [#15](https://github.com/nigPeter2503/Social_Pilot/issues/15) chưa có xác nhận project, gói, đơn giá và quota.

[Ma trận SP-056](evidence/sp-056/matrix.json) giữ số đếm cũ: trong 44 yêu cầu bắt buộc có 0 đạt, 19 một phần, 5 bị chặn, 20 chưa kết luận. #211 chỉ thêm phụ lục, không đổi trạng thái mã nào. RC null và ma trận chưa khóa.

Theo [quy trình hai lượt của Minh](https://github.com/nigPeter2503/Social_Pilot/issues/54#issuecomment-8223667396), SP-052 chạy trước trên một bản tích hợp cố định, sau đó Minh và Thiện mới khóa RC bàn giao. Báo cáo chỉ khóa theo RC này.

| Đầu vào còn thiếu | Người giao |
|---|---|
| SHA Android và backend của RC, hash JAR, endpoint, kết quả SP-052 | Minh |
| APK của RC, SHA-256, signer, kết quả cài mới và nâng cấp | Thiện |
| Ma trận đã khóa, danh sách hạn chế và video | Nghị |
| Giờ thực tế có nguồn, hoặc xác nhận chưa có số liệu | Thiện |

Về giờ thực tế, Thiện đã ghi [16,81 phút cho phiên review và chuẩn bị ngày 30/12](https://github.com/nigPeter2503/Social_Pilot/issues/59#issuecomment-8226574891), và nêu rõ đây không phải tổng giờ công. Minh và Nghị đã xác nhận như mục ngày 28/12.

### Giờ công của Đạt

**Giờ thực tế: chưa có số liệu** cho mọi SP, vì không có ghi chép chấm công. Bảng dưới là **ước tính** cho giai đoạn 10/11 đến 31/12/2026, Đạt đã xem và xác nhận ngày 31/12. Không dùng bảng này làm giờ thực tế hoặc cộng với giờ của thành viên khác.

- **Dấu vết:** gộp 561 mốc thời gian của commit, PR, review và bình luận thành phiên khi cách nhau không quá 90 phút, cộng 45 phút đầu mỗi phiên. Cách này không thấy phần làm trước commit đầu tiên.
- **Dự toán:** số giờ kế hoạch ghi trong issue hoặc taskbrief.
- **Ước tính:** trung bình của dấu vết và dự toán, làm tròn 0,5 giờ. SP không có dự toán được ước lượng theo kích thước PR nên kém chắc hơn. Phần review lấy theo dấu vết.

| Mã | Phần việc | Dấu vết (giờ) | Dự toán (giờ) | Ước tính (giờ) |
|---|---|---:|---:|---:|
| SP-012 | Quy ước Room và thứ tự migration | 2,2 | 5 | 3,5 |
| SP-013 | Hợp đồng AI | 0,4 | 7 | 3,5 |
| SP-014 | Thử hai nhánh stream | 1,2 | 8 | 4,5 |
| SP-027 | Kho key và kiểm BYOK | 3,7 | 10 | 7 |
| SP-028 | Adapter văn bản và chọn model | 3,4 | 12 | 7,5 |
| SP-029 | Ledger ngân sách | 1,6 | 12 | 7 |
| SP-030 | Provider dự phòng | 2,8 | 8 | 5,5 |
| SP-031 | Chuỗi tạo nội dung hai kênh | 2,7 | 12 | 7,5 |
| SP-032 | Ảnh theo kênh và template | 2 | 10 | 6 |
| SP-033 | Stream, checkpoint và giờ UTC | 5,1 | 12 | 8,5 |
| SP-034 | Nhật ký agent | 1 | 8 | 4,5 |
| SP-057 | Báo cáo dự án | 1,2 | 6 | 3,5 |
| SP-039 | Alt text theo phiên bản | 1,7 | Không có | 4 |
| SP-043/044 | Định danh và quota Reply | 0,4 | Không có | 1 |
| SP-068 | Sáu màn Android | 1,5 | Không có | 5 |
| SP-069 | Thiết kế lại giao diện | 1,1 | Không có | 5 |
| Review | 170 lượt review trên 67 PR của thành viên khác | 31,9 | Khoảng 50, theo 0,75 giờ mỗi PR | 32 |
| **Tổng** | | **63,9** | | **115,5** |

Chưa tính họp nhóm và chuẩn bị demo, vì không có mốc thời gian để đối chiếu.

## Chốt báo cáo và bàn giao

- **Minh, SP-052** đã báo 26/26 ca fixture và 9/9 ca CommentRoom trên `b5dc95f`, Android API 36. Hai nhóm dùng runner tương ứng. Cần thêm SHA ứng viên bàn giao và kết quả liên thông hai kênh thật, phục hồi và migration trên ứng viên đó. [Kết quả SP-052 ngày 10/12](https://github.com/nigPeter2503/Social_Pilot/issues/54#issuecomment-7579476444)
- **Nghị, SP-056** cung cấp ma trận 44 mã theo baseline, trạng thái mỗi mã, bằng chứng có ngày/người xác nhận, hạn chế và video. Tổng từng trạng thái và kết luận nghiệm thu của báo cáo này đang chờ ma trận đã khóa. [Issue #58](https://github.com/nigPeter2503/Social_Pilot/issues/58)
- **Đạt, SP-057** đối chiếu số tổng, hạn chế, giờ có nguồn và link bằng chứng sau khi nhận hai đầu vào. **Thiện, SP-058** nhận revision đã khóa để đưa vào bộ bàn giao. [Issue #59](https://github.com/nigPeter2503/Social_Pilot/issues/59) · [Issue #60](https://github.com/nigPeter2503/Social_Pilot/issues/60)
