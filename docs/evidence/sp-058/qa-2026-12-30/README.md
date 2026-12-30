# Thiện — review và biên nhận QA ngày 30/12/2026

[Packet](packet.json) ghi riêng kết quả review/fixture và phần nghiệm thu chưa chạy. RC chưa khóa, 0 acceptance được thêm từ hồ sơ này. [SP-058](https://github.com/nigPeter2503/Social_Pilot/issues/60).

## Bản đích và hai thread

Minh đã bàn thông tin APK QA `com.socialpilot.app.qa.minhlink`, Android5f4e1d16/Room13, backend43798bca, SM-G990E/API36, cùng APK hash/signer tại [#60](https://github.com/nigPeter2503/Social_Pilot/issues/60#issuecomment-8225500506). Đây là thông tin owner báo, tôi chưa tự kiểm bản cài và chưa coi là common RC. Không dựng lại gói có signer khác rồi nhận là cùng APK.

[Preflight mới](https://github.com/nigPeter2503/Social_Pilot/issues/44#issuecomment-8225614186) đã xác minh hai kênh r1 và GET4 comment mỗi bài. Nhưng app còn0 published_posts/0 comment_queries tương ứng, READ_COMMENTS vẫn UNVERIFIED. Nghị cần đưa đúng bài qua repository rồi sync trên app; Minh preflight lại APK. Giờ GET của owner trong packet **không phải** lastCompleteSyncAt. Không ghi DB/capability thủ công để biến ca này thành đạt.

Chưa nhận đủ bốn ID từng thread nên expectedFullIdSet/actualAppIdSet giữ null. So sánh bộ platform/channelId/revision/postId/commentId, không chỉ commentId. Không dùng r2/E100 hay ID của fixture thay r1. Hai root D2 lịch sử chỉ đọc đối chiếu, không gửi lại.

## Cách ghi lượt QA thật

Dùng [case sheet](cases.csv): mỗi lượt/VI–EN/máy ghi expected, actual, tập ID đầy đủ và link log/ảnh. Lọc riêng từng bài để ghi giờ sync trước/sau Refresh; Refresh lỗi phải giữ giờ thành công cũ. Restart offline cần đóng tiến trình, mở lại và so ID/dấu xử lý/timestamp, không chỉ xoay màn hình hoặc mở lại Room.

Chụp riêng loading, sync thành công với tập rỗng và thiếu quyền trong VI/EN. Một bộ lọc không có dòng không chứng minh thread đã sync rỗng. Nghị/Minh cần chỉ định thread rỗng và grant kiểm thử được phép; tôi không tự thu hồi hay cấp lại OAuth. Kiểm job bài vẫn QUEUED khi follower lỗi; Goal save/reopen; Report history offline/cancel. Reply thật chỉ sau root mới, quyền và nội dung cuối được chốt; đọc lại đúng text trên đúng thread, SUCCESS/UNKNOWN không tự resend.

Hai phiếu máy A/B giữ null cho tới khi có RC/thiết bị. Ghi model/API, SHA Android/backend, hash APK cài và signer, package/versionCode, người/ngày, cài sạch/nâng cấp, từng kết quả và bằng chứng. Không thay máy thật thứ hai bằng emulator. Quay theo 44 mã trong storyboard hiện có; ghi từ/đến, nguồn và kết quả thực tế, mở thử trước bàn giao. Hai mục tùy chọn tách riêng.

## Những phần còn chờ

Mỗi blocker trong packet ghi bước, owner và đầu vào cần giao. **ETA null nghĩa chưa được owner xác nhận, không phải bỏ sót deadline.** Tôi không tự đặt ngày thay người bàn giao. Minh đã cho tích hợp UTC/QA ngay, không chờ Render Support; production vẫn limits=null đến khi chốt nguồn giờ, shared clock/keyHistory, reboot/restore và RC. Xem [quyết định #55](https://github.com/nigPeter2503/Social_Pilot/issues/55#issuecomment-8225133268).

Goal cần baseline/current r1 thật và quyền; Report cần nguồn đúng hai kỳ, không lấy lifetime/30-12 backfill P1/P2. RC/hai máy/video còn chờ; các ca này giữ BLOCKED. QA72/preset/mapping/ACK đã nhận, không xin lại.

## Giờ thực tế

Packet ghi giờ bắt đầu/kết thúc phiên review và fixture bằng giờ hệ thống; elapsed là thời gian phiên kể cả build/test, không phải tổng giờ nhân công trước đây. Quay video phiên này0 phút; QA hai máy thật chưa chạy. Giờ công cá nhân lịch sử giữ null để Thiện xác nhận, không bịa số cộng vào SP-057.
