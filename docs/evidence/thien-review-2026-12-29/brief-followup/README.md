# SP-035 — reset page for a newly saved brief

Tôi sửa finding trên #201: đang ở trang 2, tạo brief rồi chọn chạy AI thì Bản nháp quay về trang 1 để thấy brief mới. Sửa assignment của brief cũ vẫn giữ trang hiện tại.

Executable/test source: `f9564aae0f3ca5b968e7fddb7b01649e6a90aa40`. Không sửa DAO/schema hay giới hạn render 20 card/trang; toàn bộ lịch sử vẫn đọc được qua phân trang.

[Wrapper log](build.txt): assembleDebug/testDebugUnitTest/lintDebug/assembleDebugAndroidTest PASS, 1.148 JVM. [API36 device log](device-api36.txt): 7 PASS, 0 fail/skip: 2 paging (300 rows và save observer new/assigned), 2 Room history, 3 migration. Regression điều khiển observer save thật với dữ liệu synthetic, không gọi AI; không nhận là demo live hoặc common RC.

[APK hashes](apk-hashes.json), QA package `com.socialpilot.app.qa.thienbrief`. Các receipt trước vẫn giữ đúng source riêng, không cộng lượt chạy.
