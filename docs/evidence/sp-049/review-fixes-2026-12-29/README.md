# SP-049 — review followup, 29 December 2026

Tôi sửa ba finding trên #199. Executable/test source: `39d4ac416adeed085904785f4d3c66a1e2e76950`; base vẫn chứa shared UI189 / Room12. Commit tài liệu chứa hồ sơ này không thay executable source.

- Form dùng prototype_header/back, nhãn trên TextInputLayout, MaterialButton trong BottomBar, UiKit message/card; giữ các tag kiểm thử và state/lifecycle.
- Bấm Goals khi chưa bind sẽ mở giải thích thay vì im lặng. Chọn Create chỉ mở form sau khi prepare trả inputs, chạy trên IO và recheck channel/generation trước delivery.
- Producer thiếu metadata của một Goal chỉ loại Goal đó khỏi phần chọn đã xác minh và hiển thị số Goal thiếu nguồn. Goal khác vẫn mở được. Known identity/scope/channel/revision mismatch hoặc authority mất vẫn khóa toàn bộ listing. Không tự tạo metadata/baseline, không gọi prepare khi chỉ liệt kê.

Kiểm tự chạy: [wrapper log](build.txt), assembleDebug/testDebugUnitTest/lintDebug/assembleDebugAndroidTest PASS; 1.146 JVM, 0 fail/error/skip. [API36 device log](device-api36.txt): 19 PASS, 0 fail/skip (11 GoalForm + 8 GoalStore). Mixed two-Goal source availability, wrong-channel/revoked authority, shared widgets/footer, unavailable-click explanation, save/observe/cancel/lifecycle đều có assertion. Test fixture dùng candidate SQL và dữ liệu synthetic; không phải live producer hoặc production Room13 acceptance.

[APK hashes](apk-hashes.json), package `com.socialpilot.app.qa.thiengoal`. [Ảnh](goal-form-view-render.png) là decor View render trong test, không phải system screenshot hay common RC. Các bằng chứng ngày 28/12 giữ source riêng; không cộng số ca. Auto OFF; không OAuth, Meta, paid AI hay E100. Goal production inputs/common RC vẫn thiếu.
