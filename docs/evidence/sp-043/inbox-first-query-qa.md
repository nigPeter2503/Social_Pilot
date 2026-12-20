# SP-042 / SP-043 · Tạo truy vấn Inbox đầu tiên

Trên [APK Samsung `72c31abe`](https://github.com/nigPeter2503/Social_Pilot/issues/44#issuecomment-7882498977), hai kênh đã kết nối nhưng chưa có bài, truy vấn hoặc cache. `ChannelCommentAccess.importPost` yêu cầu `READ_COMMENTS=AVAILABLE` trước khi đọc quyền sở hữu và lưu bài. Nút làm mới dùng truy vấn đã lưu.

`CommentRoomDeviceTest.firstInboxQueryPerChannelIsDiscoverableAfterOfflineReopen` bắt đầu với Room trống và hai kết nối giả lập. Ca này kiểm import bị chặn khi quyền chưa xác minh, rồi cung cấp quyết định quyền bằng fixture. Mỗi kênh có một bài và một bình luận giả. Hàm import, refresh, lưu Room và lọc Inbox chạy qua đường ứng dụng. Sau khi đóng và mở lại Room trong chế độ offline, test kiểm đúng bình luận và mốc đồng bộ của từng kênh. Bốn lượt đọc đều do interceptor trả kết quả, gồm hai lượt kiểm quyền sở hữu bài và hai lượt đọc bình luận.

Từ thư mục `android`, dựng APK app và APK test cho package QA riêng:

```powershell
.\gradlew.bat --offline '-PsocialpilotQaSuffix=.qa.inboxfirst' '-PdeviceTestRunner=com.socialpilot.app.core.CommentDeviceRunner' :app:assembleDebug :app:assembleDebugAndroidTest
```

Trên thiết bị QA, cài hai APK vừa dựng và chạy đúng phương thức:

```powershell
adb shell am instrument -w -e class 'com.socialpilot.app.core.CommentRoomDeviceTest#firstInboxQueryPerChannelIsDiscoverableAfterOfflineReopen' com.socialpilot.app.qa.inboxfirst.test/com.socialpilot.app.core.CommentDeviceRunner
```

Đã dựng hai APK từ head `5eb3fdaf` kèm ca kiểm mới bằng Gradle 9.3 và JDK 25. Trên AVD riêng API 37, instrumentation báo `OK (1 test)`.

| Hiện vật QA | SHA-256 |
|---|---|
| APK app | `166199cfc78f06be8785740b893ee5a46f2c26be0925bfde64c7f2bd9c50aa8b` |
| APK instrumentation | `3b914f17730a1b8967a009242f2dbba119df65efc8cb86a7049d52a99e6cef96` |

Lượt Samsung thật còn cần backend QA xin scope đọc, kết nối lại đúng hai kênh, xác minh quyền đọc và ghi biên nhận cho một bài demo mỗi kênh. [Đầu vào Samsung](https://github.com/nigPeter2503/Social_Pilot/pull/149#issuecomment-7882501674)

Nguồn backend của lượt Samsung `72c31abe` đã có cờ `FACEBOOK_COMMENT_READ_ENABLED` và nhánh xin `pages_read_user_content` cho Facebook hoặc `instagram_manage_comments` cho Instagram qua Facebook Login. Người quản lý Render có thể bật cờ trên host QA rồi yêu cầu cấp quyền lại, dùng đúng hai đích đã ghi trong preflight. [Cấu hình backend](https://github.com/nigPeter2503/Social_Pilot/blob/72c31abe7c8d9d7faf706b5bdabed58a353a5753/backend/src/main/resources/application.properties) · [Luồng OAuth](https://github.com/nigPeter2503/Social_Pilot/blob/72c31abe7c8d9d7faf706b5bdabed58a353a5753/backend/src/main/java/com/socialpilot/oauth/facebook/FacebookOAuthUrlBuilder.java)
