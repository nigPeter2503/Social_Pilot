# Một đồng hồ UTC và một khóa Reply dùng chung trong app

Refs #35, #26, #55 · SP-033/034, dùng bởi SP-043/044. Nối [TrustedUtcStore](trusted-utc-store-2026-12-28.md)
với journal và Keystore thật của khóa Reply. Không đổi schema, không đổi `BackendReplyClock`.

**Production vẫn khóa.** `AppContainer.trustedUtc()` tạo với `limits = null`, `policyRevision = null`:
không gửi yêu cầu giờ, không lưu mốc, không tạo khóa, không dọn marker.

## Cách dùng cho Reply và quota

```java
TrustedUtcRuntime utc = container.trustedUtc();          // luồng IO, luôn cùng một instance
ReplyKeyLifecycle.Result key = utc.openKey();            // luồng nền, mỗi mẫu tối đa 10 giây, có thể phải chờ mẫu đang đọc
var clock = new ReplyRuntimeFactory.ClockInputs(utc.clock(), utc.highWater(), utc.policyRevision());
```

- Gọi `openKey()` trước lần đọc giờ đầu tiên. Lưu mốc rồi mà chưa tạo khóa thì reboot hoặc API 23 sẽ phải chờ đối soát.
- Không gọi thẳng `provisionFirstInstall()` và không tạo `TrustedUtcStore` hay `BackendUtcTransport` thứ hai.
- `openKey()` thay cho `ReplyRuntimeFactory.lookupExistingKey(...)`, vì tự đối chiếu dữ liệu cũ trong database.
- `policyRevision` là `null` thì `ReplyRuntimeFactory` trả `CLOCK_POLICY_UNAPPROVED`.

## Quy tắc khóa và mốc giờ

| Tình huống | Kết quả |
|---|---|
| Cài mới, mẫu đầu được nhận | Lưu mốc, sau đó mới tạo khóa |
| Mẫu đầu bị từ chối hoặc lưu lỗi | `MISSING`, chưa ghi journal, chưa tạo khóa |
| Mất mốc hoặc mất cả database, còn khóa hoặc journal | Đồng hồ trả `STORAGE_UNAVAILABLE`, không gửi yêu cầu |
| Không đọc được Keystore | Đồng hồ và khóa đều đóng |
| Mất khóa, journal còn, hoặc database còn dữ liệu gắn khóa hay quota | `CONTINUITY_LOST`, không tạo khóa thay thế |
| App dừng sau khi tạo khóa, trước khi ghi `READY` | Lần sau có giờ tin cậy thì hoàn tất đúng khóa đó |
| App dừng trước khi tạo khóa | `CONTINUITY_LOST`, chờ đối soát |
| Đã lưu mốc, chưa có khóa, cùng lần boot | Lần gọi sau lấy mẫu mới rồi tạo khóa |
| Đã lưu mốc, chưa có khóa, đã reboot hoặc thiếu bootCount | `MISSING`, không tạo khóa, chờ đối soát |
| Reboot hoặc thiếu bootCount khi đã có mốc và khóa | Đọc được khóa cũ, đồng hồ trả `RECONCILIATION_REQUIRED`, giữ nguyên mốc |

Đồng hồ và khóa dùng chung một danh sách bảng gắn khóa trong `TrustedUtcStore`. Thêm bảng mới có định danh gắn khóa
hoặc quota thì thêm vào danh sách này. Bản nháp và lần ngắt chưa có giờ không gắn khóa nên không chặn cài mới. Không có hàm đặt lại mốc hoặc khóa.

## Dọn marker agent

Khi mở app, chỉ gọi `prune(agentHistory::pruneRetired)` nếu có marker đã ghi giờ ngắt. Hàm cần một mốc đã lưu
và một mẫu mới. Hàm không tự lấy mẫu đầu tiên, việc đó thuộc `openKey()`.

Reply dùng `ReplyRuntimeFactory.Binding.prune()` với `clock()` và `highWater()` ở trên, không dùng hàm này:
`ReplyCleanupJournal.purge` cần cả mẫu còn hạn và mốc trước đó để xóa đủ claim, reservation và liên kết.

**Còn hở:** marker agent luôn có `firstDisconnectUtcMs = null`, vì ngắt kênh không chờ mạng và luật hiện tại
không cho điền giờ sau. Do đó marker thật chưa bao giờ hết hạn, kể cả khi mở ngưỡng. Cần Minh chốt cách lấy D0
cho cả agent và Reply (`DisconnectTime`) trước khi mở dọn theo TTL.

## Mở trên RC

Mức Minh chốt ngày 30/12 cho kiểm thử RC là `new Limits(2_000, 86_400_000)`. Test truyền giá trị này trực tiếp.
Bản app không có công tắc bật. Mở production là một PR riêng, thay hai giá trị `null` sau khi đủ điều kiện ở #55.

## Đã kiểm ngày 31/12/2026

Trên `main` `135ebfc4` cộng thay đổi này, máy ảo API 37, gói QA riêng. Backend giả, Room, Keystore và journal thật.

- `TrustedUtcRuntimeDeviceTest`: hai luồng cùng mở khóa, mất mốc, mất database, mất khóa, reboot, thiếu bootCount, app dừng giữa lúc tạo khóa, mốc 30 ngày.
- `TrustedUtcRuntimeRestartTest`: `seed`, `am force-stop`, `stopped`, `adb reboot` (`boot_count` 1 → 2), `rebooted`.
  Sau khi dừng app thì nhận mẫu mới, sau reboot thì từ chối và giữ mốc cũ.
- Đổi thử hai quy tắc (tạo khóa trước mốc, bỏ kiểm lịch sử khóa) thì 10 ca báo lỗi như mong đợi.

Chưa kiểm: API 23 thật, HTTPS thật qua `AppContainer`, RC chung, khôi phục dữ liệu từ máy khác.
