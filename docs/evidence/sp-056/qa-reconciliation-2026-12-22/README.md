# Đối soát QA lượt 1, review và phạm vi UI · 22/12/2026

Nghị cập nhật từ head hồ sơ `51fbd54c13dfa411edcfdae209abeeb2232f0663`. Đây là supplement có provenance riêng; giữ nguyên raw evidence cũ và ma trận 44 required + 2 optional, 0 accepted, `rc=null`, `locked=false`.

## APK QA 72c31abe

[Biên nhận Thiện tại SP-052](https://github.com/nigPeter2503/Social_Pilot/issues/54#issuecomment-7907515097) ghi cài sạch, nâng Room 7→8 giữ nháp và hash bản cài trên API23. OAuth trên máy nhận còn BLOCKED. [Bàn giao file tại SP-058](https://github.com/nigPeter2503/Social_Pilot/issues/60#issuecomment-7949116600) trỏ [draft release QA](https://github.com/nigPeter2503/Social_Pilot/releases/tag/untagged-3f850c7e82988bcf8b53), cần quyền repo. Release ID 492711667, target `72c31abe7c8d9d7faf706b5bdabed58a353a5753`, draft=true; không phải common RC.

Nghị đã tải file APK asset 921257172 (10.718.442 bytes), tự tính SHA-256 và kiểm bằng aapt/apksigner:

| Trường | Kết quả độc lập |
|---|---|
| APK SHA-256 | `6397227d654ca59ad675c1b415da169e6b9ae8a855515b13800a14f78013976d` |
| Package/version | `com.socialpilot.app` / `0.1.0` / versionCode 1 |
| minSdk/targetSdk | 23 / 36 |
| Chứng thư SHA-256 | `98534b04852399eca599b142305591b5c15e831196896e77fb7f5db45e11e5e7` |
| Chữ ký | apksigner verify thành công; Android Debug |
| Receipt asset 921257462 | 1.727 bytes, SHA-256 `14938c489de0fc81191f63b3d892d2d53031ceedfb63bf7411574c18dc7e3ae1` |

Hash APK/receipt khớp digest asset GitHub và biên nhận của Thiện. SHA source là provenance owner/release đã công bố; checksum không tự chứng minh reproducible build. Không đưa APK hoặc keystore vào Git. Lượt này không cài lại APK QA72c31abe, không chạy lại nâng cấp/OAuth trên Samsung; các kết quả đó vẫn thuộc owner/source/device gốc.

Liên hệ ma trận: QA cài sạch/nâng cấp là bằng chứng chuẩn bị SP-052/SP-058; OAuth liên quan F1.B1/B3 còn phải kiểm trên máy nhận. Không nâng trạng thái dòng nào từ metadata/hash hoặc từ việc tải được APK. APK này không chứa bản tích hợp reply M2 #167 và không thay production reply APK.

## Review mới đã nhận

Thiện approve đúng source: #127 `f111db19`, #149 `890f8cc9`, #150 `f9b60522`, #152 `276f78ed`, #153 `51fbd54c`, #167 `cbf4ae50`. #151 `a75db5f2` chưa có approval đúng head khi đối soát. Chi tiết URL/source ở [capture](capture.json). Approval #153 này thuộc head trước supplement, không tự gán cho head tài liệu mới.

Review #167 của Thiện ghi 985 JVM, 39 ca binding/HTTPS/recovery API23 + 1 composer UI; đó là lượt của reviewer, tách khỏi 985 JVM/39 API37 trong evidence tác giả M2. Không cộng thành tổng test độc lập hoặc đổi source của log cũ.

## Phạm vi UI

Nghị đã đọc token/theme main `9086b14e5f4be1a9451906d341fda60a2876e315` và xem ảnh sáu màn lịch sử SP-068. Xác nhận hướng tím/Be Vietnam Pro và dùng chung token/style cho phần TV4; phản hồi chi tiết tại [UI response](ui-response.md), sẽ liên kết ở #110/#111. Đây là đối chiếu tài liệu/source/ảnh, không phải visual/device acceptance mới. Minh vẫn chốt phạm vi chung SP-069.

## Gate còn mở

Common RC Android/backend + HTTPS/callback; SP-052 expected/actual/ngày/người; máy thứ hai, signoff/video SP-058; production binding/key/clock/authority/lifecycle và nguồn Goal/P1/P2 chưa đủ. Auto OFF. Không Meta/AI thật hoặc chi phí mới. Các validator và kết quả review #168 của phiên này được lưu riêng theo source; không trộn với QA72c31abe.

## Kết quả công bố và kiểm #168

- [Review #168](https://github.com/nigPeter2503/Social_Pilot/pull/168#pullrequestreview-6462146061) đã gửi COMMENT và đọc lại đúng source `a6e88098aac3437cc2f781201f8196c2eddb744b`; không có finding được xác lập trong phạm vi đã kiểm. [Nội dung review](pr168-review.md), [log build](pr168-gradle.log), [JUnit summary 913 tests/73 suites](pr168-junit-summary.json). Build app/test APK PASS, 0 failure/error/skip, lint 0 lỗi/116 cảnh báo. Emulator API37 riêng không boot xong nên chưa chạy lại instrumentation; đã đóng đúng tiến trình do phiên tạo.
- [Phản hồi UI #110](https://github.com/nigPeter2503/Social_Pilot/issues/110#issuecomment-7955082262) và [liên kết SP-069 #111](https://github.com/nigPeter2503/Social_Pilot/issues/111#issuecomment-7955083565) đã đọc lại nội dung khớp. Không đóng issue hoặc quyết định thay Minh.
- [APK metadata](apk-badging.txt) và [signature verification](apk-signature.txt) ghi kết quả độc lập. Các warning META-INF của apksigner được giữ nguyên; lệnh verify exit 0.
