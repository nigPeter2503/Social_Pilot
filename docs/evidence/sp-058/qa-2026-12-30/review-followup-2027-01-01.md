# Bổ sung theo review #217

Tôi bổ sung phiếu kiểm, không ghi kết quả thật khi chưa có nguồn/bản đích. Receipt30/12 giữ nguyên source và các lượt FAIL/SKIP. Actual/evidence chưa có vẫn để trống, status BLOCKED, không đổi ma trận/RC.

## Goal — baseline/current và ca baseline đến muộn

[Phiếu nguồn](goal-source-proof.csv) ghi từng scope/channel/revision, definition/version/unit/source, kỳ7ngày Asia/Ho_Chi_Minh, baseline/current snapshot ID và raw reference, observedAt/collectedAt, authority/quyền và bằng chứng mở lại.

- Nghị thu baseline qua producer, có observedAt **không sau periodStart**, không stale/reset và đủ coverage. Giá trị nhập phải khớp baseline được xác minh. Không lấy GET đối chiếu hoặc mẫu revision cũ làm baseline.
- Thu current từ **một quan sát riêng** cùng nguồn/scope/channel/revision/definition/version/unit, khác baseline ID, trong [periodStart,periodEnd), không vượt thời điểm tính. Target = baseline hợp lệ +1. Lưu/mở lại Goal phải đọc đúng immutable revision và source IDs, không tính lại metric ở UI.
- Ca riêng GOAL-LATE-BASELINE: giữ periodStart, đưa baseline có observedAt > periodStart qua producer/validator. Kỳ vọng GoalCalculator trả INCOMPATIBLE_SOURCE; GoalRevisionEditor trả INVALID/BASELINE_SOURCE/INVALID_SOURCE với sourceReason INCOMPATIBLE_SOURCE, không ghi revision/head/cache của Goal đang thử và không báo đạt tiến độ. Ghi expected/actual reason, số hàng trước/sau và log. Không sửa timestamp hoặc lùi ngày để làm mẫu hợp lệ.
- Contract đối chiếu: domain/goal/GoalCalculator.validate (source.at > g.start) và GoalRevisionEditor.saveRevision. Đây là expected đã kiểm từ code, **không phải kết quả producer thật đã chạy**. Các hàng reopen/late giữ BLOCKED đến khi có cặp nguồn đúng kỳ.

## Inbox F6.B2 — worker nền và phân trang tới terminal

[Dấu vết từng trang](inbox-pages.csv) ghi worker ID/attempt/enqueue-start-finish, thời điểm đóng UI, cursor thật và full top-level ID set qua từng trang. Bản public chỉ ghi hash/che cursor và link evidence đã che, không đăng token hay payload riêng tư.

1. Pin APK/hash/signer/SHA, scope/revision/ownership và tập ID kỳ vọng. Nghị chọn thread thật có phân trang nếu hai thread cũ chỉ trả một trang. Không tự bịa cursor để nhận ca paging đã đạt.
2. Refresh/enqueue worker, đóng Activity/đưa app ra nền, **không force-stop trong ca worker chạy nền**. Ghi UI closed cùng trạng thái WorkManager và checkpoint.
3. Với mỗi trang: ghi cursor vào/ra, expected/actual top-level tuple, terminal flag, lastCompleteSyncAt trước/sau. Trước terminal không được nhận partial sync là complete; sau trang terminal, lastCompleteSyncAt mới được ghi cho đúng query/thread.
4. Refresh lại cùng thread tới terminal: full set không thiếu/trùng, handled state giữ nguyên; thread khác không đổi. Ca lỗi trang giữa giữ mốc sync thành công cũ và bằng chứng lỗi, không báo EMPTY đã sync.
5. Sau terminal mới force-stop, bật offline, mở lại: so full ID set, handled và lastCompleteSyncAt; không gọi provider. Loading/EMPTY hợp lệ/thiếu quyền chạy riêng VI/EN.

Actual worker/cursor/trang/ID/timestamp chưa có nên để trống và BLOCKED. Không thay ca nền bằng mở lại Room hay xoay màn hình; không dùng fixture/mock làm bằng chứng phân trang thật.

## Quyền Meta và giờ công

Theo biên bản TV4 ngày01/01 tại PR222, Nghị tự quyết định thao tác trên tài sản đồ án và tự ghi provenance/quyền theo nguồn; Thiện không là cổng duyệt từng lượt. Các blocker còn lại là APK/thiết bị, binding/producer, dữ liệu đúng kỳ và điều kiện UTC/AI thực tế, không phải chờ Thiện/Minh duyệt từng reply. Quyền Meta không thay permit AI hoặc limits UTC.

Giờ từng SP của Thiện thiếu nguồn được ghi **chưa có số liệu**.16,81phút là thời lượng phiên kiểm ngày30/12, không quy đổi/phân bổ thành tổng giờ công SP hoặc cộng vào số ước tính của người khác.

## Review và kiểm tự chạy ngày01/01

- #219 source9d03a3de: wrapper app/testAPK,1154JVM/0fail/error/skip và lint đạt. API23 **41/41PASS,0skip** (Runtime18/Store7/ReplyFactory16), Keystore/Room thật và backend/boot input fixture. Không nhận các lời gọi restart trong test là reboot thật, không claim HTTPS/RC hay thiết bị thật đã kiểm.
- #207 delta49cbba37: wrapper app/testAPK,1176JVM/0fail/error/skip và lint đạt; API23 ReplyFactory **17/17PASS,0skip**. Ba file production và regression ReplyFactory khớp blob đã merge tại9720a963; không nhận toàn bộ cây source giống nhau vì Room14 thuộc PR khác. Đã ACK ở #45 vì phần code này đã vào main.
- #220 đã approve head7f77c09b sau khi đối chiếu20PR với first-parent history740a877c→40c4f808, phần đóng góp Thiện, link và cách tách giờ thực tế/ước tính. #222 đã approve head10ca0624, không đặt Thiện làm gate Meta.

Log theo từng source nằm trong reviews/2027-01-01; chúng không nâng acceptance của Goal/Inbox thật trong hai phiếu phía trên. Bốn mươi bốn mã,0accepted và RCnull giữ nguyên.
