# SP-043 · Nút gửi bản duyệt và binding ứng viên

Inbox có bước xác nhận gửi riêng sau duyệt nháp. ViewModel truyền cổng ReplySendAccess từ AppContainer, mặc định unavailable. DurableReplyComposer giữ revision/generation, kiểm approval hiện tại, loại lượt gửi đã xếp hàng khi có edit/đổi selection, và trả kết quả qua UI executor. Callback về sau đổi scope hoặc rời màn bị bỏ.

SqlReplyDraftAccess.sender nối draft đã mở với CandidateReplyDispatcher, kiểm exact text/revision/generation trước khi claim. Dispatcher và MetaManualReplyTransport của commit 0d233882 dùng cho binding sau khi authority, key, schema và scope lock được lifecycle owner cung cấp. Chỉ gửi khi người dùng xác nhận riêng.

Đã kiểm 11 JVM gồm 6 DurableReplyComposer và 5 transport, cùng 7 ca instrumentation API37 gồm UI Inbox fixture và 6 ca SQLite/store/dispatch. Nguồn transport gồm POST vào parent edge Facebook/Instagram, chặn quyền stale, redirect và retry HTTP503. Server trong test là fake; không sử dụng credential thật.

Các mục cần để mở ca gửi thật

| Người | Đầu vào / việc tiếp |
|---|---|
| Minh | Quyền hiện hành, account/channel/revision, ownership và ROOT trên đúng APK. Phạm vi đã duyệt tối đa 1 reply/kênh trên bài E100, Facebook trước rồi Instagram. Scope Samsung hiện tại giữ bằng chứng của bản cài đó. |
| Đạt | Bind kho claim/key, base/schema phát hành, cùng scope lock giữa revoke và dispatch; stable account, clock, prune và đối soát. |
| Thiện | Đối chiếu UI send/UNKNOWN và consumer trên bản QA chung; bộ cài/OAuth QA lượt 1 vẫn dùng 72c31abe theo Minh. |
| Nghị | Nối production authority/content/tone stamps và storage được release. Hoàn thiện lưu replyId và readback đúng parent/nội dung trước live; dựng APK sau binding và kiểm cả hai preflight. |

Phần UI trên chính cache E100 chưa kiểm lại vì AVD TV4_Inbox_QA không có trong inventory host. UI vừa kiểm dùng package qa.tv4sp043 với dữ liệu tổng hợp trên Pixel_9. Live send và AI calls ở lượt này đều 0.

Kiểm cuối trên APK vừa build: toàn bộ 956 JVM PASS, 0 skipped; assembleDebug/assembleDebugAndroidTest/lintDebug thành công, lint 0 errors và 114 warnings. Chạy thiết bị cần pm clear riêng package fixture trước khi seed; lượt chạy lại sạch PASS 7/7. Lượt chạy giữ data cũ báo trùng published_posts, không dùng làm bằng chứng PASS.
