# SP-032 — Ảnh theo kênh và template dự phòng

Issue [#34](https://github.com/nigPeter2503/Social_Pilot/issues/34) · F2.B3, F8.B3, F8.B4 · Owner Nguyễn Đức Đạt (TV2). Phụ thuộc SP-028 (lựa chọn model/BYOK), SP-029 (ledger). Bên nhận: Thiện (gắn ảnh vào version), Minh SP-025 (publish), pipeline SP-031 tuần 4.

## 1. Cấu hình theo kênh

`ImageSpec.defaults(platform)` đặt `PROVISIONAL`, truyền `specVerified=false` vào asset và ghim `providerSize` là `1024x1024` cho Facebook, `1024x1280` cho Instagram. Model ảnh vẫn `UNVERIFIED` nên app tiếp tục dùng template. Khi model vượt qua các gate còn lại nhưng thiếu `providerSize`, service trả template với lý do `IMAGE_SIZE_UNVERIFIED`.

### Cấu hình đề xuất để Thiện đối chiếu với editor

Tài liệu OpenAI và Meta được đối chiếu ngày **01/12/2026**. Kích thước ở cột thử API là đề xuất dựa trên tài liệu. Cả hai kênh giữ `PROVISIONAL` đến khi có xác nhận của Thiện và bằng chứng trên bản tích hợp.

| Kênh | Template trong app | Ứng viên cho lượt thử Images API | Ràng buộc khi đăng ảnh |
|---|---|---|---|
| Facebook Page | PNG **1080 × 1080**, tỉ lệ 1:1. Phong cách ảnh vuông gọn, không chữ. Template xanh, điểm nhấn vàng. [PNG thiết bị](evidence/sp-032-template-facebook-2026-11-23.png) | `1024x1024`, 1:1. Giữ bố cục vuông và chủ thể rõ. | Page Photos chấp nhận PNG và JPEG, tối đa 10 MB. Meta khuyến nghị PNG không quá 1 MB để tránh vỡ hình. Mẫu 1200 × 630 của SP-010 dùng cho ca đăng thử. [Meta Page Photos](https://developers.facebook.com/docs/graph-api/reference/page/photos/) · [Hồ sơ SP-010](evidence/sp-010-photo-alt-text-2026-11-12.md) |
| Instagram Professional feed | PNG **1080 × 1350**, tỉ lệ 4:5. Phong cách dọc sáng, chủ thể nổi bật, không chữ. Template tím–cam, điểm nhấn trắng. [PNG thiết bị](evidence/sp-032-template-instagram-2026-11-23.png) | `1024x1280`, 4:5. Giữ chủ thể nổi bật theo khung dọc. | Đầu vào đăng ảnh qua `image_url` là JPEG, tối đa 8 MB. Meta nhận tỉ lệ 4:5 đến 1,91:1, điều chỉnh chiều rộng về khoảng 320–1440 px và dùng sRGB. PNG nội bộ cần được chuẩn bị thành JPEG ở biên publish SP-025. [Meta IG User Media](https://developers.facebook.com/documentation/instagram-platform/instagram-graph-api/reference/ig-user/media) · [Hồ sơ SP-065](sp-065-instagram-oauth-verification.md) |

Đề xuất thử `POST /v1/images/generations` với `gpt-image-2.5-flare-2026-09-08`, `quality=low`, `output_format=png`, `n=1` và `size` tường minh. API công bố hỗ trợ kích thước tùy chọn cho snapshot này khi hai chiều chia hết cho 16, tỉ lệ trong khoảng 1:3–3:1 và thỏa giới hạn model. Hai ứng viên trên đáp ứng các tiêu chí đó theo tài liệu. Hai độ phân giải template 1080 px không dùng trực tiếp làm `size` cho Flare. Adapter gửi `quality` khi bảng giá tính theo token. [OpenAI Images API](https://developers.openai.com/api/reference/resources/images/methods/generate) · [Trang model Flare](https://developers.openai.com/api/docs/models/gpt-image-2.5-flare)

## 2. Luồng `ImageService`

```text
generate(request) → model IMAGE đã chọn → blockFor(IMAGE): capability image SUPPORTED, VERIFIED, có giá perImage hoặc imageTokens
  → provider có adapter → key BYOK usable → spec có providerSize → ledger có trần
  → đăng ký job đang chạy → reserve(perImage × 1, hoặc trần token của đúng size) → nếu bị dừng vì vượt trần ngay sau reserve thì không gửi, release một lần, FAILED + budgetStopped
  → claimDispatch(requestId) trong ledger trước khi chạy provider → một lần gọi API → AttemptLedger.complete(...): quyết toán và usage trong cùng transaction, kỳ ghim lúc reserve; lỗi ghi → Result.ledgerWriteFailed, settlement null, khoản giữ vẫn tính
  → PNG hợp lệ → đưa về đúng kích thước preset nếu khác → kiểm revision kênh → lưu file → kiểm revision lại → ImageAsset(GENERATED)
```

- **Không gọi được (trước dispatch) → template ngay**, không tốn phí, ghi `fallbackReason` (`NO_MODEL_SELECTED`, `MODEL_BLOCKED:<block>`, `KEY_NOT_USABLE`, `IMAGE_SIZE_UNVERIFIED`, `IMAGE_SIZE_UNPRICED`, `BUDGET_NOT_SET`, `BUDGET_LIMIT_REACHED`...). Capability `UNKNOWN` hay thiếu giá theo ảnh không bao giờ được coi là hỗ trợ.
- Khi provider báo lỗi và xác nhận chưa dispatch, service release khoản giữ rồi dùng template. Lỗi tải credential ghi `KEY_NOT_USABLE`, lỗi chuẩn bị khác ghi `PROVIDER_PRE_DISPATCH_FAILED`. Result giữ request ID và trạng thái quyết toán của lượt sinh; asset template chỉ mang template ID. Nếu ghi ledger thất bại, Result báo `ledgerWriteFailed` và khoản giữ vẫn được theo dõi.
- **Lỗi provider có thể đã dispatch → `FAILED`**, reservation giữ `UNCERTAIN`. Người dùng/pipeline có thể gọi `template()` bằng thao tác riêng. Text đã sinh được giữ nguyên.
- **Chi phí riêng khi không có token:** `PriceSheet.perImage` (đơn vị tiền/ảnh), `AiCostEstimate.image()`. Token usage nếu provider trả vẫn được lưu nhưng không dùng để tính tiền.
- **Chi phí theo token:** `PriceSheet.imageTokens` ghim `quality` và trần token ảnh ra cho từng `size`. Không nhận `quality=auto` vì số token khi đó không có trần. Khoản giữ trước là số byte UTF-8 của prompt × giá text cộng trần token × giá ảnh ra. Size chưa có trần thì dùng template với lý do `IMAGE_SIZE_UNPRICED`. Quyết toán theo `ImageTokenUsage`. Usage thiếu hoặc lệch thì ảnh vẫn được giữ, khoản chi ở `UNCERTAIN`. Chi phí thật cao hơn khoản giữ vẫn được ghi đủ, theo quy tắc chung của ledger SP-029. Một bảng giá không được có cả `perImage` và `imageTokens`.
- **Kích thước đầu ra:** Thiện xác nhận ngày 26/12/2026 file cuối cho editor là Facebook 1080 × 1080 và Instagram 1080 × 1350 ([#34](https://github.com/nigPeter2503/Social_Pilot/issues/34)). Ảnh API có kích thước khác đi qua `ImageResizer`: phóng hoặc thu hai chiều cùng một tỉ lệ, phần dư cắt đều quanh tâm, không kéo giãn. `1024x1024` và `1024x1280` cùng tỉ lệ với preset nên không bị cắt. Ảnh đã đúng kích thước được lưu nguyên byte. Nếu đổi kích thước lỗi, kết quả là `FAILED` với lý do `IMAGE_RESIZE_FAILED`, không lưu file và khoản chi giữ nguyên theo quyết toán.
- **Hủy:** trước khi chạy → không gửi. Trong lúc chạy → hủy HTTP Call. Nếu ảnh vẫn về thì vẫn quyết toán (đã bị tính phí) nhưng **không lưu file**. Vượt trần ngân sách giữa chừng → `FAILED`, `budgetStopped = true`.
- **Revision:** kiểm trước khi lưu file. Sau khi lưu, `AppContainer` chốt kết quả giao ảnh qua `ChannelRepository` dưới cùng khóa với ngắt và kết nối lại, dựa trên revision đang hoạt động trong Room. Job template, fallback và generated đều được theo dõi đến hết callback. Nếu hook hủy trước khi chốt kết quả hoặc revision đã cũ, service xóa file của job và trả `CANCELLED` hoặc `STALE`. Lượt đã gửi vẫn đi qua quyết toán hiện có.
- Nếu đọc revision lỗi trước dispatch, trước khi lưu hoặc lúc chốt giao ảnh, job còn hoạt động kết thúc bằng `FAILED` với mã `REVISION_CHECK_FAILED`. Lỗi trước dispatch không gọi provider. Lỗi sau dispatch vẫn giữ kết quả quyết toán, không bàn giao ảnh và dọn file nếu đã lưu.
- Callback chạy ngoài khóa. Pipeline kiểm lại revision khi nhận ảnh và trước khi đóng gói. Nếu mất hiệu lực ở điểm giao ảnh, pipeline dọn file chưa được nhận. Khi editor nhận gói, editor kiểm revision và expected current trong cùng transaction ghi version. File đã bàn giao đi qua quy tắc tham chiếu của editor.

## 3. Lưu trữ

- `ImageStore` trong `files/ai_images` (thư mục riêng của app, đã loại khỏi backup). Ghi file tạm `.tmp`, `fsync`, rồi rename; crash không để lại ảnh dở dưới một reference hợp lệ.
- Reference là tên mờ `img_<uuid>.png`; `file(ref)` từ chối mọi chuỗi khác (không path traversal, không absolute path).
- `ImageAsset` chỉ có: channel + revision, loại (`GENERATED`/`TEMPLATE`), `ref`, MIME, kích thước, số byte, SHA-256, `specVerified`, `requestId` (chỉ ảnh sinh), `templateId`, `fallbackReason`. Không URL ký tạm, không credential. Adapter OpenAI từ chối phản hồi chỉ có URL.
- **Xóa theo reference:** dùng một `ImageStore` cho mỗi thư mục trong suốt vòng đời process. `cleanup(referenced)` chỉ xét file đã có lúc mở store, nên file đang ghi hoặc vừa trả cho editor được giữ đến lượt dọn sau khi mở lại app. `ImageCleanup` chạy một lần khi mở app: trong một transaction, lấy ref của mọi version (kể cả bản cũ còn khôi phục được) và mọi phiên AI chưa xóa, rồi xóa phần còn lại. Không đọc đủ danh sách thì không xóa gì. Lượt bị hủy hoặc stale xóa file do chính lượt đó tạo.
- Gắn ảnh vào version tạo version mới chưa duyệt theo contract SP-036 (approval cũ mất hiệu lực); việc này thuộc Thiện.

## 4. Adapter và registry

- `OpenAiImageProvider`: `POST /v1/images/generations` với `model`, `prompt`, `size`, `n = 1`; đọc `data[0].b64_json`. Định dạng wire chỉ mới kiểm bằng MockWebServer. Giới hạn body 40 MB, không theo redirect, không retry.
- Registry có ứng viên `gpt-image-2.5-flare` (`IMAGE`) với capability và giá theo tài liệu công khai, `quality=low`. Dòng này vẫn `UNVERIFIED` nên không gửi request nào. App dùng template cho đến khi có một lượt gọi thật đạt trên project của nhóm.
- Màn hình AI hiện có thêm dòng chọn model cho "Ảnh theo kênh".

### Nguồn giá cho GPT-Image-2.5 Flare

Bảng dùng giá **Standard**, USD trên một triệu token, tra ngày **01/12/2026**. Direct Images API không áp dụng giá cached input. [OpenAI Pricing](https://developers.openai.com/api/docs/pricing) · [Hướng dẫn tính phí ảnh](https://developers.openai.com/api/docs/guides/image-generation#calculating-costs)

| Thành phần | Đơn giá | Trường usage để đối chiếu |
|---|---:|---|
| Text đầu vào | 5 USD / 1 triệu | `usage.input_tokens_details.text_tokens` |
| Ảnh đầu vào nếu có | 8 USD / 1 triệu | `usage.input_tokens_details.image_tokens` |
| Ảnh đầu ra | 30 USD / 1 triệu | `usage.output_tokens_details.image_tokens` khi provider trả chi tiết. Đối chiếu `usage.output_tokens` cho phản hồi chỉ có ảnh. |

Với `T` token text vào, `I` token ảnh vào và `O` token ảnh ra, ước tính là `(5*T + 8*I + 30*O) / 1_000_000` USD. Ví dụ số học với 100 token text, 0 token ảnh vào và 1.000 token ảnh ra cho **0,03050 USD**. Đó là số minh họa, chưa phải dữ liệu đo cho hai preset. Phần ảnh đầu ra thay đổi theo kích thước và chất lượng. Usage chưa đủ để tính giữ trạng thái chưa rõ. [Schema usage](https://developers.openai.com/api/reference/resources/images/methods/generate) · [Đơn giá và giới hạn theo tier](https://developers.openai.com/api/docs/models/gpt-image-2.5-flare)

### Số token ảnh ra theo kích thước

Lấy từ [bộ tính của OpenAI](https://developers.openai.com/api/docs/guides/image-generation#calculating-costs) ngày **27/12/2026**, chọn GPT-Image-2.5 (Sunburst và Flare). Đây là số ước tính của OpenAI, chưa đối chiếu với usage thật.

| Quality | `1024x1024` (Facebook) | `1024x1280` (Instagram) |
|---|---:|---:|
| `low` | 196 token, 0,00588 USD | 173 token, 0,00519 USD |
| `medium` | 439 token, 0,01317 USD | 378 token, 0,01134 USD |
| `high` | 1.756 token, 0,05268 USD | 1.510 token, 0,04530 USD |

Registry ghim `quality=low` và giữ trước **400 token** cho mỗi ảnh, khoảng gấp đôi số ước tính, tức 0,012 USD. Cộng prompt 4.000 byte, khoản giữ là 0,032 USD, nằm trong trần 0,05 USD mỗi lượt [Minh duyệt ở #34](https://github.com/nigPeter2503/Social_Pilot/issues/34). Prompt trên 7.600 byte sẽ vượt trần đó. Nếu chọn `medium`, cần nâng số token giữ trước. `high` vượt 0,05 USD ở ảnh vuông nên không dùng được với trần hiện tại.

Hai kích thước thỏa quy tắc công bố cho GPT-Image-2.5: mỗi cạnh chia hết cho 16 và không quá 3.840 px, tỉ lệ từ 1:3 đến 3:1, tổng từ 655.360 đến 8.294.400 pixel. Chúng cùng tỉ lệ với preset 1080 × 1080 và 1080 × 1350.

`ImageService` reserve và settle theo bảng giá này qua `PriceSheet.imageTokens`. Trước khi bật còn cần xác nhận quyền dùng model và quota còn lại của project, rồi đối chiếu usage của lượt gọi đầu. Giới hạn được công bố theo tier không xác nhận quyền dùng của project thử. API thật vẫn `NOT_RUN`.

## 5. Kiểm thử

| Test | Nội dung | Kết quả |
|---|---|---|
| `ImageServiceTest` (provider/renderer giả có nhãn, store thật trên thư mục tạm, `RecordingBudget`) | Template khi chưa có model/bị chặn (không reserve); capability UNKNOWN/thiếu giá ảnh bị chặn; sinh ảnh reserve 40 000 micros, settle một lần, chỉ lưu ref; lỗi sau dispatch giữ uncertain và không tự fallback; lỗi trước dispatch release và dùng template; hết trần/thiếu size/chưa đặt trần → template; hủy giữa chừng vẫn tính phí nhưng không file; vượt trần dừng job; revision cũ → `STALE` không file; hai kênh khác spec; template hỏng không lưu; dừng vì trần giữa reserve và dispatch không gửi và release một lần; lỗi ghi ledger báo `ledgerWriteFailed`, không hiện là đã quyết toán; usage dùng kỳ ledger ghim qua nửa đêm | Pass |
| `ImageTokenSettlementTest` (adapter HTTP thật với MockWebServer, giá và trần là fixture) | Giữ theo trần của size, gửi đúng `quality`, quyết toán theo token; thiếu chi tiết giữ ảnh và `UNCERTAIN`; vượt khoản giữ ghi đủ; size chưa có trần hoặc provider không ghim được `quality` thì không gửi; từ chối `auto` và bảng giá mơ hồ | Pass |
| `ImageStoreAndProviderTest` | Commit nguyên tử, cleanup giữ ref đang dùng, từ chối path lạ; PNG header; layout co chữ/xuống dòng/cắt "…"; MockWebServer: request đúng size/n/model/Bearer, base64 → bytes, URL-only/malformed → `PROTOCOL_ERROR`, HTTP 401/403/429/500/400, key sai không gửi, hủy Call | Pass |
| `TemplateRendererDeviceTest` (emulator) | Canvas thật: hai kênh đúng kích thước và màu; template qua service lưu ref trong thư mục riêng | Pass, xem [evidence](evidence/sp-032-device-check-2026-11-23.md) |
| `ImageServiceTest`, `TemplateRendererDeviceTest` (đổi kích thước) | JVM: ảnh đúng cỡ giữ nguyên byte; lỗi, hết bộ nhớ hoặc sai cỡ không lưu file và giữ quyết toán; hủy khi đang đổi cỡ không để lại file. Thiết bị: ảnh cùng tỉ lệ, ảnh vuông, ảnh ngang và ảnh 4096 px đều phủ kín preset, hình vuông ở tâm vẫn vuông | JVM: Pass. Thiết bị: Pass trên AVD API 37, 4/4 ca của lớp, ngày 26/12/2026 |
| API ảnh thật | **NOT_RUN**: chưa có model ảnh đã xác minh, size, giá theo ảnh, key/quota/trần thử | — |
| Alt-text nghiệp vụ | Thuộc SP-039 của Thiện, chưa làm ở đây | — |
