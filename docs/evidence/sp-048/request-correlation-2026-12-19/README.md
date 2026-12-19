# 03 · SP-048 · Tương quan callback Goal và cache

Trên head gốc #150 `17f7a9c0ef4257d6c31001f18acc518571617d27`, cùng goal và revision, R1 tính 50% từ `actual-s1`, R2 tính 125% từ `actual-s2`. Cả hai nguồn cùng scope, có leaf và collection khác nhau, và có raw ref khả dụng trong DB ứng viên. Trước sửa, probe đỏ vì `deliver(R2, result1)` trả true dù cache key S2 chưa tồn tại. [Log đỏ](goal-red-api36.txt)

| Phép kiểm | Sau sửa |
|---|---|
| R1 hoàn tất hợp lệ | Reader giữ 50%, DB có 1 cache row và 2 refs |
| Ghép S1 vào R2 trước khi cache S2 có dữ liệu | Trả false, giữ nguyên value R1; key S2 vẫn trống, DB giữ 1 row và 2 refs |
| R2 hoàn tất hợp lệ | Reader giữ 125%, DB có 2 cache rows và 4 refs |
| Ghép S1 vào R2 hoặc giao lại callback R1 sau khi R2 đã nhận | Cả hai trả false. Value và cache payload S2 giữ nguyên, vẫn 2 rows và 4 refs |
| Mở lại và đọc S2 | Lấy 125%, giữ `leaf` ở baseline và `actual-s2` ở actual |
| Thiếu provenance | Trả `MISSING_SOURCE` cho đúng request, value null; cache và refs giữ 2/4 |

Hai log ghi HEAD gốc vì runner build từ checkout detached. Log đỏ dùng probe trước sửa. Log xanh dùng mã reader và hồi quy trong commit chứa hồ sơ này.

Bản sửa ràng buộc `Calculation` với đúng instance `Request` ngay khi tính. Consumer SP-049 giữ cặp `request` và `calculation` trong cùng callback. Gọi `deliver(request, calculation)` và render từ `reader.value()` sau khi nhận true. Khi đổi scope hoặc rời màn, gọi `cancel()`. `restore(request)` đọc cache theo bộ nguồn và giữ `calculatedAt` cũ. Để hiển thị trạng thái cập nhật, chạy lại calculate/deliver. Contract vẫn là `sp048-count-goal/0.1.0`. Binding SP-049 còn chờ authority, nguồn metric thật và release slot. [Bàn giao trên #150](https://github.com/nigPeter2503/Social_Pilot/pull/150#issuecomment-7863264387)

`assembleDebug`, `assembleDebugAndroidTest`, 36 JVM (GoalCalculator, GoalReadEnvelope, GoalRevisionEditor, GoalConsumerSamples và Sp046GoalSourceMapper) và `git diff --check` đều qua. JVM giữ hồi quy zero/null, phần trăm âm/trên 100 và cùng leaf ở hai vai trò. API36 qua 6 ca `GoalStoreDeviceTest` và 2 lượt `GoalStoreProcessDeathTest`, PID 3130 → 3172. [Log xanh](goal-green-api36.txt) · [Mã reader](../../../../android/app/src/main/java/com/socialpilot/app/data/repository/goal/PersistedGoalReader.java)
