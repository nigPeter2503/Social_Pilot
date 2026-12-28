# SP-028 — Provider, lựa chọn model và usage dùng chung

> [2026-12-15 offline implementation and test update](evidence/sp-030-034-offline-2026-12-15.md).

Issue [#30](https://github.com/nigPeter2503/Social_Pilot/issues/30) · F8.B1, F8.B3, F8.B4 · Owner Nguyễn Đức Đạt (TV2). Phụ thuộc SP-027 (BYOK) và adapter SP-013. Bên tiêu thụ: Thiện (nội dung), Nghị (phân loại/trả lời comment, báo cáo), SP-031 pipeline, SP-029 ledger.

## 1. Đường gọi duy nhất

Mọi tác vụ AI đi qua `AppContainer.ai` (`data/ai/AiGateway`). Consumer **không** tạo `OpenAiProvider`/`GeminiAiProvider` riêng và không tự gọi `BudgetManager`. Ledger dùng chung mô tả ở [ai-budget-ledger-contract.md](ai-budget-ledger-contract.md) (SP-029).

```text
AiGateway.Call(session, channel+revision | shared, step, taskType, prompt, maxOutputTokens)
  → lựa chọn model của taskType (ModelSelectionStore)
  → registry: capability/verified/output cap/bảng giá (ModelEntry.blockFor)
  → key BYOK usable() (SP-027)
  → AiRequest mới với requestId UUID mới
  → AttemptLedger.limits() phải có trần ngày/tháng
  → AttemptLedger.reserve(request, taskType, upper bound) trong một transaction, ghim kỳ và price revision
  → một Attempt trên worker → AttemptLedger.complete(...) đúng một lần: quyết toán (settle / uncertain / release) và usage trong cùng transaction
  → callback nhận UsageRecord do ledger trả (kỳ, currency, price revision ghim lúc reserve); lỗi ghi → Finished.ledgerWriteFailed
```

- `submit()` làm I/O (đọc trạng thái key), gọi từ worker. Callback chạy tuần tự trên worker của attempt; consumer tự chuyển về main thread.
- Mỗi lần `submit` là một dispatch với requestId mới. Gateway **không** tự retry, fallback hay đổi provider. Retry do consumer quyết định và lại đi qua `submit` (reserve mới).
- `resolve(call)` trả `AiRequest` typed hoặc lý do bị chặn, không reserve. SP-031 dùng nó để dựng request cho coordinator hai nhánh, coordinator tự reserve qua cùng `BudgetManager`.
- `Submission.cancel()`: an toàn trên mọi luồng, kể cả luồng UI. Hàm chỉ đánh dấu hủy và hủy HTTP Call; không đọc ghi ledger/usage, không gọi callback trên luồng gọi. Nếu lượt còn trong hàng đợi, chính job worker đã xếp sẽ kết thúc nó: không gọi provider, release đúng một lần và trả đúng một terminal `CANCELLED` với `mayHaveDispatched=false` trên worker. Nếu cancel trùng lúc worker vừa bắt đầu, attempt tự kết thúc `CANCELLED` chưa dispatch.

| Rejection | Ý nghĩa | Có gọi BudgetManager/mạng không |
|---|---|---|
| `NO_MODEL_SELECTED` | Tác vụ chưa chọn model | Không |
| `MODEL_BLOCKED` + `Block` | `UNVERIFIED`, `CAPABILITY_UNKNOWN`, `CAPABILITY_UNSUPPORTED`, `TASK_NOT_ALLOWED`, `OUTPUT_CAP_EXCEEDED`, `PRICE_MISSING` | Không |
| `PROVIDER_NOT_REGISTERED` | Không có adapter | Không |
| `KEY_NOT_USABLE` | Key không ở trạng thái `VALID` | Không |
| `BUDGET_NOT_CONFIGURED` | Gateway dựng không có ledger (chỉ còn trong test) | Không |
| `BUDGET_NOT_SET` | Ledger có nhưng người dùng chưa đặt trần ngày/tháng | Chỉ đọc `limits()` |
| `BUDGET_LIMIT_REACHED`, `DUPLICATE_REQUEST` | Admission từ ledger | Chỉ `reserve` |
| `WORKER_UNAVAILABLE` | Executor từ chối; reservation được release, không callback | `reserve` + `release` |

Sau khi được nhận, lỗi provider đi theo `AiError.Code` của SP-013 trong terminal event.

**Trạng thái production hiện tại (từ SP-029):** `AppContainer` mở `ai_ledger.db` và truyền `BudgetLedger` vào gateway. Không lượt nào được gửi khi chưa đặt trần (`BUDGET_NOT_SET`) hoặc khi registry chưa có model đã xác minh và có giá (`MODEL_BLOCKED`). Khi chi tiêu vượt trần (quyết toán vượt reserve hoặc người dùng hạ trần), gateway hủy mọi lượt đang chạy; `Finished.budgetStopped = true` và giữ text partial.

## 2. Registry model và bảng giá

`assets/ai_model_registry.json` (đọc bằng `ModelRegistryParser`). File lỗi → registry rỗng, không có gì dispatch được. Mỗi dòng có provider, model, capability `text/streamingText/image/usage` (`SUPPORTED|UNSUPPORTED|UNKNOWN`), `maxOutputTokens`, danh sách `tasks`, `verification`, `price` và `source`.

- Một model chỉ dispatch được khi: tác vụ được phép, capability cần thiết là `SUPPORTED`, `verification = VERIFIED`, output yêu cầu ≤ cap, và có `price` với `priceRevision`, `source`, `capturedAt`.
- Ảnh (`AiTaskType.IMAGE`) dùng capability `image` riêng, không suy ra từ text. Cấu hình ảnh/template thuộc SP-032.

Giá text Standard chụp ngày 27/12/2026, tính bằng USD trên một triệu token. Luna dùng mức Short (tối đa 272.000 input token). Hai model Gemini dùng mức Standard Paid Tier, với output gồm thinking token.

| Model | Input | Cached input | Output | Nguồn giá |
|---|---:|---:|---:|---|
| `gpt-6-luna` | 0,10 | 0,01 | 0,50 | [OpenAI API Pricing](https://developers.openai.com/api/docs/pricing) |
| `gemini-3.1-flash-lite` | 0,25 | 0,025 | 1,50 | [Gemini API Pricing](https://aistudio.google.com/docs/pricing#gemini-3.1-flash-lite) |
| `gemini-3.5-flash-lite` | 0,30 | 0,03 | 2,50 | [Gemini API Pricing](https://aistudio.google.com/docs/pricing#gemini-3.5-flash-lite) |

Adapter gửi Luna với `prompt_cache_options.mode = explicit` và không đặt breakpoint. Theo OpenAI, request này không đọc hoặc ghi prompt cache. Giá cached input được lưu theo bảng niêm yết. Nếu response báo cache-write hoặc số liệu cache-write không hợp lệ, adapter giữ số token đã nhận và đánh dấu usage `PARTIAL` để ledger quyết toán `UNCERTAIN`. [OpenAI Prompt Caching](https://developers.openai.com/api/docs/guides/prompt-caching)

Adapter gửi Luna với `reasoning.effort = none`. Luna mặc định ở mức `medium`, và `max_output_tokens` tính cả token suy luận. Các lượt gọi trong app chỉ xin 256 đến 1.000 token, nên nếu để mặc định, phần suy luận có thể dùng hết trần: provider trả `incomplete`, tính tiền mà không có nội dung. Muốn dùng mức suy luận cao hơn thì phải tăng trần output của từng tác vụ trước. [OpenAI Reasoning](https://developers.openai.com/api/docs/guides/reasoning) · [Model Luna](https://developers.openai.com/api/docs/models/gpt-6-luna)

Ba model text được đánh dấu `VERIFIED` theo xác nhận của người yêu cầu rằng đã thử live trong demo. Registry giữ trần của app ở 1.024 output token mỗi request và cho phép viết nội dung, phân loại bình luận, soạn phản hồi và báo cáo. Ứng viên ảnh vẫn là `UNVERIFIED`.

`gpt-6-luna` và `gemini-3.5-flash-lite` thay các ID cũ `gpt-4.1-mini` và `gemini-2.5-flash`. Lựa chọn đã lưu với ID cũ sẽ hiển thị “chưa chọn” để người dùng chọn lại. Usage đã ghi giữ nguyên model và phiên bản giá đã ghim. [Quyết định thay model Gemini ở #15](https://github.com/nigPeter2503/Social_Pilot/issues/15#issuecomment-7932630805). [Lịch OpenAI](https://developers.openai.com/api/docs/deprecations) · [Lịch Gemini](https://aistudio.google.com/docs/deprecations#gemini-2-5-flash-models)

- Khi có quyền thử: owner xác minh model với nguồn chính thức, ghi bảng giá (link, thời điểm lấy, currency), chạy tối đa số lượt được cấp, rồi mới đổi dòng sang `VERIFIED`/`SUPPORTED` kèm `price` trong PR riêng có evidence.

### Ước tính chi phí (`PriceSheet`)

- Upper bound trước dispatch: số byte UTF-8 của prompt (tokenizer byte-level không vượt 1 token/byte) × giá input cao nhất + `maxOutputTokens` × giá output.
- Từ usage: OpenAI `input_tokens` đã gồm cached, `output_tokens` đã gồm reasoning. Gemini `promptTokenCount` gồm cached content; `thoughtsTokenCount` tính thêm như output ngoài `candidatesTokenCount`.
- Chỉ usage `REPORTED` được quyết toán. `PARTIAL` (stream đứt) hoặc `MISSING` sau khi có thể đã gửi → `markUncertain`, estimate `null`. Usage 0 chỉ khi provider thật sự trả 0.
- Rủi ro đã biết: nếu provider tính thinking ngoài cap output, chi phí thật có thể vượt upper bound; ledger SP-029 nhận settle lớn hơn reserve (ghi đúng số đã quyết toán); nếu tổng vượt trần, mọi lượt đang chạy bị dừng.

## 3. Lựa chọn model và usage

- `ModelSelectionStore` (file `ai_model_selection_v1`) lưu `provider|model` cho từng `AiTaskType`. Chỉ là cài đặt: đổi lựa chọn không chạm draft, key hay usage đã ghi. Model đã bị gỡ khỏi registry đọc ra là "chưa chọn".
- `UsageRecord` (mỗi requestId): session/channel/step, task, provider/model, kỳ `BudgetPeriod` (zone IANA + `dayKey` + `monthKey`) ghim lúc reserve, usage nguyên trạng, `SETTLED|UNCERTAIN|RELEASED`, estimate micros (chỉ khi `SETTLED`), currency, price revision.
- `UsageSummary.summarize(records, DAY|MONTH, key)`: theo provider/kỳ/currency; không trộn currency; lượt `UNCERTAIN` được đếm riêng (`complete() == false`) và không cộng như 0; trùng requestId chỉ tính một lần.
- `UsageLog` là interface; bản production là `BudgetLedger` (SP-029), cùng một bảng với reservation nên báo cáo và admission không lệch nhau. Lượt đang chạy hoặc bị ngắt đọc ra là `UNCERTAIN`.
- Kỳ dùng `Calendar`/`TimeZone` (API 23 không có `java.time` khi chưa bật desugaring). Zone không hợp lệ bị từ chối thay vì rơi về GMT.

## 4. Bàn giao

| Bên nhận | Dùng gì |
|---|---|
| Thiện (SP-036 và nội dung) | `AiTaskType.CONTENT_TEXT`, `AiGateway.submit` hoặc pipeline SP-031; hiển thị `Rejection`/`Block`/`AiError.Code` |
| Nghị (SP-043/report) | `COMMENT_CLASSIFICATION`, `COMMENT_REPLY`, `ANALYTICS_REPORT` cùng gateway; không có đường riêng |
| SP-029 | Đã làm: `AttemptLedger` (`BudgetManager` + `UsageLog`) trong `ai_ledger.db`, truyền vào `AppContainer.ai` |
| SP-031 | `resolve()` để dựng request, `PriceSheet.upperBound/fromUsage` cho `Pricing` của coordinator |
| SP-032 | Dòng registry có `IMAGE` và capability `image` riêng |

## 5. Kiểm thử

| Ca | Kết quả |
|---|---|
| `ModelPricingTest` (9): block reasons, ảnh tách capability, registry trùng/không có, upper bound, bucket OpenAI/Gemini, usage thiếu ≠ 0, provenance giá, kỳ Bangkok qua nửa đêm/cuối tháng, zone lạ | JVM, đạt |
| `UsageSummaryTest` (4): uncertain/missing không cộng 0, tách provider/kỳ/currency, trùng requestId, ràng buộc estimate | JVM, đạt |
| `AiGatewayTest` (12): không ledger → không prepare/gửi; chặn trước reserve; requestId mới mỗi lần; scope/step/cap đúng; settle một lần dù terminal lặp; kỳ ghim lúc reserve khi terminal sau nửa đêm; missing/partial → uncertain; hủy trước worker release một lần; hủy từ luồng UI (kho từ chối I/O trên luồng đó) không ném lỗi, kết thúc trên worker, không gọi provider, đúng một callback `CANCELLED`; limit; worker đầy; đổi provider giữ usage; selection bền và quên model bị gỡ; adapter OpenAI thật qua MockWebServer (header, `max_output_tokens`, usage REPORTED) | JVM, đạt |
| Registry asset | Unit test kiểm tra giá, quyền dùng ba model text và việc chặn ứng viên ảnh. |
| UI chọn model trên emulator API 37 | Đạt, xem [bằng chứng](evidence/sp-028-device-check-2026-11-23.md) |
| Ba model text qua Android | Người yêu cầu xác nhận đã thử live trong demo. Chưa có log usage hoặc transcript demo đính kèm để đối chiếu độc lập. |

Lệnh tại `android/`: `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`.
