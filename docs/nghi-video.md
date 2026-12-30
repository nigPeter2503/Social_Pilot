# SP056 · phiếu quay RC

Theo [44 cảnh](evidence/sp-056/updates-2026-12-17/storyboard-steps.json). Che dữ liệu cá nhân. Quay đầu vào, thao tác và đọc lại kết quả. Ghi cả lỗi hoặc chặn. Mở thử video và đối chiếu SP052 trước khi giao SP057/058.

| Máy | Model/API | SHA Git | SHA256 signer | versionCode/package | SHA256 APK cài | Người kiểm/ngày | Xác nhận |
|---|---|---|---|---|---|---|---|
| A | | | | | | | |
| B | | | | | | | |

## 1 · F1.B1

Owner-approved OAuth targets; RC endpoint/callback thật

Kết nối → chọn Facebook Page, rồi Instagram Professional → quay về Kênh

Kỳ vọng — OAuth thật với Facebook Page và Instagram Professional. Nhận đúng Page ID và Instagram user ID liên kết, hiển thị hai đích đăng riêng. Hai tài khoản cùng nền tảng không thay hai nền tảng đã chọn.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 2 · F1.B2

READ/REPLY/METRICS capability cùng account/revision/time

Kênh → mở chi tiết từng tài khoản → xem từng capability

Kỳ vọng — Hiển thị trạng thái, tài khoản/Page và khả năng đăng, đọc/trả lời comment, mention, số liệu. Đối chiếu quyền thực tế cho từng kênh.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 3 · F1.B3

Test grant lifecycle do Minh cung cấp; không reconnect trong lượt chuẩn bị

Kênh → mở browser hệ thống → cancel/expired/revoked case rồi mở lại

Kỳ vọng — Mở trình duyệt hệ thống. Thử refresh, hết hạn và thu hồi token. Refresh thành công khi được cấp quyền. Thiếu cơ chế refresh phải ghi bị chặn/đạt một phần.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 4 · F1.B4

A/r,B/r, late callback và cleanup refs đã seed trên QA

Chạy tác vụ A và B → ngắt A → restart → mở B và draft chung

Kỳ vọng — Ngắt một kênh rồi mở lại app. Token, dữ liệu và job liên quan không còn. Kênh khác và bản nháp dùng chung vẫn đúng. Kết quả về muộn không khôi phục dữ liệu.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 5 · F2.B1

20 brief fixture index; timeline branch start/end

Tạo brief → chọn hai kênh → bấm chạy → mở log từng nhánh

Kỳ vọng — Một topic tạo brief chung và khởi chạy song song hai nhánh riêng. Log chứng minh thời gian thực thi chồng lấp.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 6 · F2.B2

SP031 sampleId + per-step expected và failure case

Mở session → lần lượt dàn ý/bản nháp/tự rà/mô tả ảnh/ảnh/gói

Kỳ vọng — Mỗi kênh có dàn ý, bản nháp, kết quả tự rà, mô tả ảnh, ảnh và gói kết quả. Lỗi ghi đúng bước.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 7 · F2.B3

Image capability/model/key/budget thật chỉ sau gate; template fixture tách

Cấu hình ảnh từng kênh → tạo với API → chạy ca template riêng

Kỳ vọng — Mỗi kênh có cấu hình kích thước/phong cách. Thử cả API sinh ảnh và trường hợp không có API để xác nhận template hoạt động.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 8 · F2.B4

Checkpoint seed/recover hai tiến trình; requestId trước/sau

Chạy session → xem stream → xoay → đóng process → mở lại session

Kỳ vọng — Stream xuất hiện trước khi hoàn tất. Tích lũy đủ nội dung đúng thứ tự. Xoay màn hình/đổi Fragment không tạo lệnh mới. Process bị kết thúc khôi phục checkpoint và báo gián đoạn.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 9 · F2.B5

Future/HTTP cancel evidence; B immutable source refs

Chạy hai nhánh → hủy A → đợi callback → chỉ thử lại A khi đủ điều kiện

Kỳ vọng — Hủy giữa chừng phải hủy Future và HTTP Call, bỏ qua callback muộn. Chạy lại riêng nhánh lỗi. Nhánh còn lại và kết quả đã lưu không mất. Không ghi đè sau hủy.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 10 · F2.B6

Redacted trace; null usage khác0, không key/context PII

Nhật ký → chọn session/kênh/bước → xem prompt/result/usage

Kỳ vọng — Xem prompt, kết quả, token và chi phí theo từng bước/kênh. Phân biệt số liệu thiếu với 0. Không xuất hiện key hoặc token bí mật.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 11 · F3.B1

Brief valid/invalid payload và version/target IDs

Tạo topic/brief → nhập goal/audience/tone/VI–EN/targets → lưu → mở lại

Kỳ vọng — Nhập và lưu topic, mục tiêu, đối tượng, giọng văn, VI/EN và kênh đích. Dữ liệu đúng được chuyển vào brief chung.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 12 · F3.N1

URL allowlist và source attribution; no new fetch in preparation

Tạo từ URL → nhập public URL → xem nguồn → thử URL lỗi → nhập tay

Kỳ vọng — URL công khai tạo bài chia sẻ kèm nguồn. URL lỗi/bị chặn có thông báo và nhập tay, không bịa nội dung nguồn.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 13 · F3.N3

ACTION_SEND text/plain fixture URL, cancel creates0post

Từ app khác → Share link → chọn SocialPilot → hủy → mở lại form

Kỳ vọng — Chia sẻ link từ app khác qua ACTION_SEND mở đúng form với URL. Luồng hủy không tạo bài hoặc tự đăng.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 14 · F3.N4

SP046 query payload + approved RSS fixture; thiếu dữ liệu state

Tạo nội dung → mở gợi ý bài hiệu quả/RSS → chọn một nguồn

Kỳ vọng — Có gợi ý từ bài hiệu quả và từ nguồn xu hướng RSS/Atom đã chọn, kèm nguồn/lý do. Thiếu dữ liệu có trạng thái rõ.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 15 · F4.B1

Version approval immutable, online/offline cases

Preview → thử xếp hàng khi chưa duyệt → duyệt → sửa text/ảnh → thử lại

Kỳ vọng — Bài chưa duyệt không vào hàng đợi. Sửa nội dung/ảnh sau duyệt làm mất hiệu lực duyệt. Kiểm tra cả luồng online và offline.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 16 · F4.B2

Owner-verified capability limits; no invented character limit

Preview hai kênh → sửa text tại dưới/đúng/vượt giới hạn

Kỳ vọng — Preview riêng hai kênh, sửa tay, đếm ký tự. Thử dưới/đúng/vượt giới hạn đã kiểm chứng. Vượt giới hạn không được gửi.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 17 · F4.B3

Frozen selected range and source version; fake AI response

Editor → bôi chọn đoạn → viết lại → đổi ảnh đúng kênh → xem approval

Kỳ vọng — Chọn một đoạn để viết lại, giữ phần còn lại. Sinh lại ảnh theo đúng kênh và yêu cầu duyệt lại bản thay đổi.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 18 · F4.N1

SP040 history source versions and parent relation

Editor → Lịch sử → chọn bản cũ → khôi phục → kiểm current/approval

Kỳ vọng — Xem và khôi phục phiên bản. Không mất phiên bản cũ và không kế thừa nhầm trạng thái duyệt.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 19 · F4.N2

Hook selection oracle with single-line and multiline caption

Editor → Tạo3hook → chọn hook2 → đối chiếu phần thân

Kỳ vọng — Sinh đủ 3 hook. Chọn một hook chỉ thay phần mở đầu và giữ phần thân.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 20 · F4.N3

Per-channel support/unsupported evidence; edit invalidates approval

Ảnh → alt text → sửa/lưu → preview → owner-approved publish case

Kỳ vọng — Tạo, sửa và lưu alt text. Gửi cùng ảnh nếu API hỗ trợ, báo rõ nếu không thể truyền lên kênh.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 21 · F5.B1

Owner-approved exact content/account/version; one channel failure

Preview đã duyệt → chọn từng kênh → đăng → xem trạng thái riêng

Kỳ vọng — Đăng lên hai kênh với trạng thái độc lập: nháp, chờ, đang đăng, đã đăng/lỗi/đã bàn giao. Một kênh lỗi không đổi kết quả kênh kia.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 22 · F5.B2

Durable queue UUID/current approved revision, OS constraints

Tắt mạng → xếp hàng bản đã duyệt → restart → bật mạng theo gate

Kỳ vọng — Mất mạng vẫn xếp hàng bài đã duyệt. Đóng/mở app không mất job. Có mạng và đủ điều kiện hệ điều hành thì tiếp tục.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 23 · F5.B3

Stable action identity; UNKNOWN không auto POST; count provider thật

Bấm enqueue hai lần → timeout sau dispatch → restart → mở đối soát

Kỳ vọng — Thử bấm hai lần, retry, khởi động lại và mất phản hồi sau khi server nhận. Kiểm tra bài thực tế. Kết quả chưa rõ phải dừng đối soát, không đăng lại mù quáng.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 24 · F5.B4

RetryAfter and bounded retry fixture; UNKNOWN nonretry

Mở job network/429/permission failure → xem retry/backoff/reason

Kỳ vọng — Lỗi mạng/429 có backoff và giới hạn thử. Lỗi quyền/nội dung hiện lý do và bước xử lý. Không retry tự động khi chưa rõ kết quả đăng.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 25 · F5.B5

Provider reply/post ID + URL; no fake handoff-success URL

Job thành công → bấm permalink → đối chiếu native post trên từng kênh

Kỳ vọng — Sau API thành công lưu mã bài và URL đúng từng kênh. Mở đúng bài gốc. Đã bàn giao không được tự gán link/thành công giả.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 26 · F6.B1

SP041/042 scoped cached IDs; B0 target refs khi có RC

Inbox → chọn kênh/bài/handled → mở một thread mỗi kênh

Kỳ vọng — Comment thật của hai kênh hiển thị cùng hộp thư. Lọc đúng theo kênh, bài và trạng thái xử lý.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 27 · F6.B2

B0 approved GET list; dedup/paging/cache attempts theo scope

Inbox → kéo refresh hai lần → mở các trang → xem last sync

Kỳ vọng — Kéo làm mới và job nền cập nhật comment, xử lý phân trang. Đồng bộ lặp không nhân bản. Hiển thị lần cập nhật gần nhất.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 28 · F6.B3

dataset60/hash + PredictionImportTest runner; hiện app binding chưa có

Mở composer đã nối trên RC → phân loại sample → mở evaluator60

Kỳ vọng — Bộ kiểm thử có đủ câu hỏi, khen, góp ý, tiêu cực và spam. Lưu nhãn từng mẫu, số sai và ma trận nhầm lẫn để đánh giá.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 29 · F6.B4

context-traces.json + R01–R08; UNKNOWN/sparse khóa send; UI/transport còn chờ

Chọn ROOT/KNOWN → xem post/tone → tạo gợi ý → sửa exact text → duyệt → owner send/readback

Kỳ vọng — AI dựa trên bài và giọng văn. Người dùng sửa rồi gửi. Câu gửi xuất hiện đúng comment trên nền tảng. Thử lại không gửi lặp.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 30 · F6.B5

faq-policy-oracle/runtime-cases; giữ production OFF; no toggle live

Cấu hình auto-reply → xem OFF → trình bày deny/near-FAQ → mô phỏng OFF/ON/OFF

Kỳ vọng — Mặc định tắt. Chỉ khen/FAQ đã xác nhận được gửi. Toàn bộ ca tiêu cực, thông tin cá nhân, không chắc chắn và quá hạn mức trong bộ thử đều phải bị chặn.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 31 · F7.B1

query complete/zero/zero-denominator/above100; post/group reason riêng

Dashboard → mở post → mở nguồn từng metric → đọc0/null/rate

Kỳ vọng — Đối chiếu thích/reaction, comment, chia sẻ, impression nếu có và công thức tương tác. Thiếu quyền/dữ liệu hoặc mẫu số 0 không hiển thị thành 0%.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 32 · F7.B2

chart-gap + two historical scoped observations, not full week

Dashboard → tăng trưởng → chọn kỳ → mở point/gap/source details

Kỳ vọng — Lưu ít nhất hai thời điểm thực tế cho bài/kênh. Biểu đồ đúng thời điểm và giá trị, giữ khoảng trống khi bỏ lỡ lịch.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 33 · F7.B3

query-responses.json; E20/rate5; không trộn observed0.2/legacy

Dashboard → follower/tuần/top → chuyển scope cùng definition

Kỳ vọng — Có follower theo thời gian, tương tác theo tuần, top bài và so sánh kênh. Đối chiếu bằng dữ liệu có cùng định nghĩa. Đối chiếu tổng follower với nguồn của từng kênh.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 34 · F7.N1

topic-weighted6%, FORMAT UNKNOWN/image; hour local0 vs UTC17

Phân tích nhóm → topic → format → giờ đăng → đổi zone

Kỳ vọng — Phân nhóm theo chủ đề, định dạng và giờ đăng. Số liệu tổng hợp khớp dữ liệu gốc và múi giờ cấu hình.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 35 · F7.N2

typed full/sparse/stale/conflict; UI/history/model gate chưa có; P1/P2 real WAIT

Báo cáo → chọn nguồn/kỳ/zone/VI–EN → tạo → xem citation/partial/hypothesis → lịch sử

Kỳ vọng — Nêu biến động và đề xuất dựa trên snapshot. Số liệu khớp nguồn, nguyên nhân chưa chứng minh được ghi là giả thuyết. Thiếu dữ liệu không bịa kết luận.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 36 · F7.N3

goal requests/responses; INVALID/CAS conflicts; Room/form/restart chờ

Mục tiêu → nhập100/120/hạn → lưu → xem110/95/125 rồi sửa goal

Kỳ vọng — Lưu chỉ số, mức đích và hạn đạt. Tiến độ tính từ dữ liệu thực, cập nhật sau đồng bộ và xử lý trường hợp chưa có số liệu.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 37 · F8.B1

Keys not captured; VERIFIED/prices/budget needed; no real AI in preparation

Cài đặt AI → chọn provider/model/key → owner-approved text task mỗi provider

Kỳ vọng — Key hợp lệ của OpenAI và Gemini đều thực hiện được một tác vụ văn bản. Đổi provider không mất bản nháp hoặc usage đã ghi.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 38 · F8.B2

Controlled fixtures/owner-approved network capture, no secret in evidence

Cài đặt key → xem mask → thử invalid/revoked/network → xóa → kiểm backup/log

Kỳ vọng — Thử key đúng/sai, bị thu hồi và lỗi mạng. Key được che, mã hóa, xóa được và không nằm trong backup/log. Kiểm tra network: chỉ gửi tới provider tương ứng, không qua backend nhóm.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 39 · F8.B3

Registry source + exact capability status, not synthetic VERIFIED

Chọn model theo task → thử model thiếu capability → ảnh template

Kỳ vọng — Chọn và lưu model cho viết bài, phân loại comment, sinh ảnh. Model không có khả năng phù hợp bị chặn. Thiếu API ảnh dùng template.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 40 · F8.B4

Gateway IDs/usage actual, image-cost separate, null vs0

Usage → ngày/tháng/provider → mở request chi tiết

Kỳ vọng — Usage từng lệnh tổng hợp đúng theo ngày/tháng và provider. Ảnh ghi chi phí riêng nếu không có token. Số ước tính có nhãn và không biến usage thiếu thành 0.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 41 · F8.N1

Atomic budget reserve/settle; no new spending in preparation

Đặt fixture caps → chạy hai nhánh/retry → chạm trần → xem partial/cancel

Kỳ vọng — Thử trần ngày/tháng với hai nhánh song song và retry: giữ trước ngân sách, không mở lệnh mới khi hết. Dừng nhánh, lưu kết quả một phần và thử hủy lệnh đang chạy nếu hỗ trợ.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 42 · F8.N2

Stable request/attempt IDs; no fallback on unknown charged outcome

Fixture provider chính fail availability → xem fallback → kiểm dedup/usage

Kỳ vọng — Gây lỗi khả dụng ở provider chính: dùng provider phụ có key/model phù hợp và còn ngân sách. Ghi log, cộng chi phí chung, không tạo kết quả/ảnh trùng.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 43 · F9.B1

UI locale does not translate existing generated content or call AI

Cài đặt ngôn ngữ → VI rồi EN → đi lại các màn/error/offline

Kỳ vọng — Đổi ngôn ngữ trên toàn bộ luồng chính, trạng thái lỗi và thông báo. Kiểm tra chuỗi thiếu và bố cục.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |

## 44 · F9.B2

Same RC/source refs/timestamp; permissions/old data clearly shown

Đồng bộ theo gate → airplane mode → restart → mở drafts/Inbox/analytics

Kỳ vọng — Sau đồng bộ, bật chế độ máy bay và khởi động lại: vẫn xem bản nháp, comment, số liệu đã lưu. Nhận biết dữ liệu cũ và chức năng cần mạng.

| Máy | Video | Từ | Đến | Thực tế |
|---|---|---|---|---|
| A | | | | |
| B | | | | |
