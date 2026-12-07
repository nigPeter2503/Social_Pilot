# SocialPilot — Báo cáo dự án và đóng góp

Bản dự thảo do Nguyễn Đức Đạt lập ngày 01/12/2026 cho [SP-057](https://github.com/nigPeter2503/Social_Pilot/issues/59). Phạm vi đã vào `main` đối chiếu tại [`5fec758`](https://github.com/nigPeter2503/Social_Pilot/commit/5fec7587b6e5687eab4673004d30a92fd18e224f). Các bản đang review được ghi theo revision tương ứng. Chưa có số giờ thực tế có nguồn xác nhận cho từng thành viên.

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
| TV1 · Ngô Gia Minh · @nigPeter2503 | [#74](https://github.com/nigPeter2503/Social_Pilot/pull/74) OAuth Facebook; [#94](https://github.com/nigPeter2503/Social_Pilot/pull/94) OAuth/đăng thử Instagram; [#108](https://github.com/nigPeter2503/Social_Pilot/pull/108) ngắt kết nối theo revision; [#109](https://github.com/nigPeter2503/Social_Pilot/pull/109) chứng cứ triển khai OAuth. | [#107 tại `47c03bc`](https://github.com/nigPeter2503/Social_Pilot/pull/107#pullrequestreview-6082431307) · [#118 tại `477ced2`](https://github.com/nigPeter2503/Social_Pilot/pull/118#pullrequestreview-6116130717) |
| TV2 · Nguyễn Đức Đạt · @dat532006 | [#106](https://github.com/nigPeter2503/Social_Pilot/pull/106) gateway/chọn model; [#107](https://github.com/nigPeter2503/Social_Pilot/pull/107) ledger, text pipeline, ảnh/template và checkpoint nền; [#113](https://github.com/nigPeter2503/Social_Pilot/pull/113) điều phối chuỗi migration Room. | [#108 tại `6e1ad2d`](https://github.com/nigPeter2503/Social_Pilot/pull/108#pullrequestreview-6108372666) · [#118 tại `477ced2`](https://github.com/nigPeter2503/Social_Pilot/pull/118#pullrequestreview-6116255339) |
| TV3 · Đỗ Phước Thiện · @PhuocThien06 | [#82](https://github.com/nigPeter2503/Social_Pilot/pull/82) brief/schema; [#83](https://github.com/nigPeter2503/Social_Pilot/pull/83) lưu phiên bản và approval; [#84](https://github.com/nigPeter2503/Social_Pilot/pull/84) VI/EN và offline; [#118](https://github.com/nigPeter2503/Social_Pilot/pull/118) preview, sửa và duyệt theo kênh. | [#89 tại `6bb2151`](https://github.com/nigPeter2503/Social_Pilot/pull/89#pullrequestreview-6115540054) |
| TV4 · Tô Lãng Nghị · @bob35306 | [#75](https://github.com/nigPeter2503/Social_Pilot/pull/75) hồ sơ Graph API Facebook; [#88](https://github.com/nigPeter2503/Social_Pilot/pull/88) lưu metric và kiểm phục hồi; [#89](https://github.com/nigPeter2503/Social_Pilot/pull/89) công thức và repository analytics; [#95](https://github.com/nigPeter2503/Social_Pilot/pull/95) evidence Graph API Instagram. | [#107 tại `47c03bc`](https://github.com/nigPeter2503/Social_Pilot/pull/107#pullrequestreview-6078788445) · [#108 tại `6e1ad2d`](https://github.com/nigPeter2503/Social_Pilot/pull/108#pullrequestreview-6108356817) |

## Bằng chứng kiểm thử theo module

| Module | Phép thử và mức bằng chứng | Giới hạn |
|---|---|---|
| Social/OAuth | Hồ sơ của Minh ngày 29/11 ghi revision, thao tác redirect/restart qua HTTPS và phần chạy Meta thật trên Samsung. [Hồ sơ SP-053](evidence/sp-053-quick-tunnel-verification-2026-11-29.md) | Dùng kết quả cho đúng ca OAuth, quyền và revision trong hồ sơ. |
| AI/ngân sách | Hồ sơ của Đạt ngày 23/11 ghi unit/device test và kiểm tra tay UI với dữ liệu thử. [Hồ sơ SP-029](evidence/sp-029-device-check-2026-11-23.md) | Gọi AI thật qua ledger và vượt trần với provider thật mang trạng thái `NOT_RUN`. |
| Editor | Hồ sơ của Thiện trên `477ced2` ghi 428 unit test, lint/build và 8 ca editor trên AVD API 36; PR lưu hai review của cùng head. [Hồ sơ SP-036](https://github.com/nigPeter2503/Social_Pilot/blob/477ced2037bbee6bf00bdd1bb28f73c6f16f88e5/docs/sp-036-editor-preview.md) | Đầu vào sáu bước từ AI sang editor chờ tích hợp [#112](https://github.com/nigPeter2503/Social_Pilot/pull/112). |
| Analytics | Hồ sơ của Nghị ngày 30/11 ghi hồi quy attempt identity và lệnh kiểm chứng cây tích hợp; live T1/T2 giữ `NOT_RUN` theo hồ sơ này. [Hồ sơ SP-046](sp-046-attempt-identity-verification-2026-11-30.md) | Phân biệt fixture attempt identity và phép thử API trên dữ liệu nền tảng. Migration comment trong [#87](https://github.com/nigPeter2503/Social_Pilot/pull/87) còn review tại `30a8974`. |

## Chốt báo cáo và bàn giao

- **Minh, SP-052** cung cấp SHA ứng viên tích hợp, kết quả liên thông, phục hồi, migration và bảo mật. [Issue #54](https://github.com/nigPeter2503/Social_Pilot/issues/54)
- **Nghị, SP-056** cung cấp ma trận 44 mã theo baseline, trạng thái mỗi mã, bằng chứng có ngày/người xác nhận, hạn chế và video. Tổng từng trạng thái và kết luận nghiệm thu của báo cáo này đang chờ ma trận đã khóa. [Issue #58](https://github.com/nigPeter2503/Social_Pilot/issues/58)
- **Đạt, SP-057** đối chiếu số tổng, hạn chế, giờ có nguồn và link bằng chứng sau khi nhận hai đầu vào. **Thiện, SP-058** nhận revision đã khóa để đưa vào bộ bàn giao. [Issue #59](https://github.com/nigPeter2503/Social_Pilot/issues/59) · [Issue #60](https://github.com/nigPeter2503/Social_Pilot/issues/60)
