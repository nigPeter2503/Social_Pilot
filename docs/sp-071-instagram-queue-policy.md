# SP-071 · Quyết định bước kế tiếp của queue Instagram

[Issue #144](https://github.com/nigPeter2503/Social_Pilot/issues/144) thuộc [SP-026](https://github.com/nigPeter2503/Social_Pilot/issues/28). Phạm vi gồm F5.B2, F5.B3 và F5.B4. [InstagramQueuePolicy](../android/app/src/main/java/com/socialpilot/app/domain/social/InstagramQueuePolicy.java) xử lý một lần quan sát trong bộ nhớ. [Test JVM](../android/app/src/test/java/com/socialpilot/app/domain/social/InstagramQueuePolicyTest.java) dùng worker giả, không gọi Meta. Worker, form đăng, Room v7 và DTO giữ nguyên.

## Cách tích hợp sau khi có Room v8

1. Đọc lại job, scope kênh và dấu gửi ở mỗi lượt, kể cả sau restart. Tạo Scope từ channelId nội bộ và connectionRevision. Dùng current null khi đã ngắt. Job đã xóa dừng ngay. Từ chối callback khi dispatchId, scope hoặc job không còn khớp. Phân loại các giá trị không xác định theo hướng cần đối soát, tuyệt đối không mặc định NEW.
2. Đối chiếu đúng brief, kênh, approvedVersionId, caption và ảnh HTTPS đã duyệt. Kiểm luồng thủ công và dấu giữ theo [N1](social-contract.md) trước khi cho phép gọi mạng. Chỉ dùng APPROVED khi mọi điều kiện đã đủ. Nếu có nhiều lý do chặn, giữ tất cả trong kho gốc và kiểm lại sau mỗi lần xử lý. Không đưa credential, nội dung hay URL ký vào bản ghi chính sách.
3. NEW chỉ dùng khi chắc chắn chưa chuẩn bị container. Trước khi tạo, cần giành quyền chuẩn bị độc quyền và lưu dấu đang thực hiện. Sau phản hồi, lưu containerId trước bước tiếp. Mất phản hồi hoặc chưa lưu chắc chắn thì chuyển CREATE_UNCERTAIN. Không tạo lại tự động. CONTAINER_SAVED và PROCESSING chỉ đọc trạng thái. READY cần ID hợp lệ và trạng thái sẵn sàng đã xác minh.
4. CLAIM_AND_PUBLISH yêu cầu gọi PublishJobDao.claimForDispatch tại thời điểm gửi. Chỉ tiến trình vừa nhận PublishRequest hợp lệ mới được gọi publishInstagram một lần. Không tiếp tục POST từ dispatchId đã đọc sau restart. Nếu phiên bản hay revision thay đổi, dừng. Khi worker khác còn chạy, chờ nó hoàn tất. Sau khi xác nhận worker cũ đã dừng, markInterrupted và đối soát chỉ đọc.
5. MEDIA_SAVED tương ứng PUBLISHED_URL_PENDING. Ghi media ID trước khi lấy permalink. Kiểm cùng dispatch, bài, kênh và quyền sở hữu trước VERIFIED. COMPLETE chỉ đề nghị commit qua PublishJobDao.complete trong transaction còn hợp lệ. Không dùng container ID thay media ID. Sau khi lưu thành công, SUCCESS kết thúc.
6. Truyền số lần đã dùng cho đúng bước và hai mốc thời gian tuyệt đối tính bằng mili giây cùng hệ quy chiếu với now. Giữ bộ đếm qua restart. Retry-After do adapter chuyển thành mốc thời gian trước khi gọi. WAIT_BACKOFF dùng mốc muộn hơn, RETRY_LIMIT yêu cầu dừng. Chỉ lên lịch lại thao tác đã xác định an toàn. Không chuyển timeout sau gửi thành retry POST.

## Đầu vào cần thống nhất với Đạt và Nghị

Main v7 đã có khóa duy nhất trên channelId, briefId, approvedVersionId, cùng dispatchId, containerId, postId và permalink. Hiện containerId được ghi khi claim. Cần bổ sung cơ chế lưu giai đoạn chuẩn bị trước claim, chống hai worker song song, lần thử và lịch thử tiếp, nhận diện phiên bản đã duyệt, bảo toàn dấu N1 và xử lý lệnh tạo mất phản hồi. Chờ [#127](https://github.com/nigPeter2503/Social_Pilot/pull/127) vào main và Đạt xác nhận schema v8 trước khi chốt migration 8→9.

## Kiểm chứng

Tại android chạy lệnh sau.

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*InstagramQueuePolicyTest' --tests '*PublishContractTest' --tests '*InstagramGraphClientTest'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Q01–Q05 kiểm claim giả, offline, khôi phục container, kết quả tạo chưa chắc chắn và mất duyệt. Q06–Q09 kiểm dispatch bị gián đoạn, media đã biết, giới hạn thử và lỗi quyền/nội dung. Q10–Q12 kiểm callback cũ, sai owner, chặn đường thủ công và bản đã đăng.

Ngày 12/12/2026, 28 test tập trung đạt, gồm 12 ca policy. Lượt đầy đủ đầu tiên có 1 lỗi ngoài phần thay đổi ở ByokKeyVerifierTest khi 503 được nhận thành TIMEOUT. Chạy riêng lớp này đạt, sau đó cả bộ 794/794 đạt, lint 0 lỗi và 74 cảnh báo. Không sửa kiểm thử BYOK.

Kiểm thử khóa thật trong Room, Worker qua hai tiến trình, migration bảo toàn dữ liệu và đếm số bài Meta sau timeout còn thuộc #28 và [SP-052](https://github.com/nigPeter2503/Social_Pilot/issues/54).
