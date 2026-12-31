# HighWater và AcceptancePolicy dùng chung cho reply, quota và dọn marker agent

Refs #173, #187 · SP-033/034, dùng bởi SP-043/044. Phần này hiện thực hai cổng mà
[client UTC dùng chung](shared-utc-client-2026-12-26.md) để trống, trên bảng `trusted_utc` của Room 12.
Không đổi `BackendReplyClock`, không đổi schema.

## Cách dùng

```java
var store = new TrustedUtcStore(db, new BackendUtcTransport(approvedOrigin),
        TrustedUtcStore.device(context), keyHistory, limits);
BackendReplyClock clock = store.clock(); // một instance cho reply, quota và dọn marker agent
```

Dùng `store.clock()` thay cho `transport.clock(...)`, vì phép so cần mốc monotonic và RTT của đúng mẫu vừa đọc.
`keyHistory` trả `true` khi đã có khóa reply hoặc journal khác `EMPTY`. Lỗi đọc phải ném exception để cổng đóng.
Không tạo hoặc provision khóa trong callback này.

## Quy tắc

| Tình huống | Kết quả |
|---|---|
| Bảng trống, không có lịch sử | Cài mới, nhận mẫu nếu lệch giờ máy trong ngưỡng |
| Bảng trống nhưng còn attempt, claim, receipt, quota, marker, lần ngắt đã có giờ hoặc khóa reply | `STORAGE_UNAVAILABLE`, không gửi yêu cầu, chờ đối soát |
| Chỉ có bản nháp hoặc lần ngắt chưa có giờ | Vẫn là cài mới |
| Cùng lần boot, UTC lệch monotonic quá ngưỡng cộng RTT hai mẫu | `RECONCILIATION_REQUIRED`, không lưu |
| Đã có mốc và máy đã reboot | `RECONCILIATION_REQUIRED`, không lưu, kể cả khi UTC khớp giờ máy |
| Đã có mốc, thiếu bootCount ở một trong hai mẫu (API 23) | `RECONCILIATION_REQUIRED`, không lưu, kể cả khi UTC khớp monotonic |
| Giờ lùi so với mốc đã lưu | `ROLLBACK` |
| `limits` là `null` (chưa có ngưỡng production) | Từ chối mọi mẫu |

Giờ máy chỉ dùng để từ chối, không bao giờ dùng để chấp nhận một bước nhảy.
Không có hàm đặt lại mốc: đặt lại là thao tác đối soát có người xác nhận.

**Hệ quả cần biết trước khi nối:** mỗi lần máy khởi động lại, cổng đóng cho tới khi có bước đối soát.
Trên API 23, chỉ mẫu đầu tiên được nhận. Bước đối soát chưa có trong app. Cần chốt căn cứ độc lập và ai xác nhận
trước khi mở reply, quota live hoặc dọn marker.

## Thứ tự bắt buộc khi nối

Lấy và lưu mẫu UTC đầu tiên trước, sau đó mới gọi `provisionFirstInstall()`. Có khóa mà bảng trống bị coi là mất dữ liệu.

## Còn chờ

- Ngưỡng production do Minh chốt sau khi đo QA (#173). Mức dùng cho QA là 2 giây cộng RTT hai mẫu trong cùng lần boot, và 24 giờ so với giờ máy cho mẫu đầu tiên.
  Khi đo, ghi riêng độ lệch UTC, RTT và kết quả nhận mẫu. Production giữ `limits = null` cho tới khi chốt.
- Căn cứ đối soát sau reboot và khi thiếu bootCount.
- Origin HTTPS đã duyệt và kết quả đo QA.

**Cập nhật 31/12/2026:** đã nối vào `AppContainer` qua [TrustedUtcRuntime](trusted-utc-runtime-2026-12-31.md),
vẫn với `limits = null`. Gate reply, quota live và dọn marker vẫn đóng.
