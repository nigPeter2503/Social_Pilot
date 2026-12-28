# Luna — giới hạn theo bảng giá short-context

Source sửa `247874e3eb05907bbd05760096c6e14b85164141`, dựa trên #179 `70764962`. Tôi không sửa hoặc push nhánh tác giả.

Theo [trang model](https://developers.openai.com/api/docs/models/gpt-6-luna), prompt trên 272K input token có hệ số input/cache 2× và output 1,5×. [Explicit caching không breakpoint](https://developers.openai.com/api/docs/guides/prompt-caching) đã xử lý cache-write, nhưng không tắt hệ số long-context.

Probe dùng PriceSheet đã compile từ #179 và giá đọc trực tiếp từ registry: input272001/output10 được tính27206micros, trong khi tier tương ứng là54408micros. AiRequest và adapter chưa giới hạn input. Không gọi provider thật. Đây không phải một phép đo token hóa của prompt thật, mà là kiểm quyết toán từ usage được báo.

## Sửa

- Chỉ Luna dùng bound ứng dụng 256000 byte UTF-8 cho prompt; đây không phải context limit của provider. Byte bound thấp hơn ngưỡng tier và được kiểm trước credential/HTTP. Prompt lớn trả UNSUPPORTED_CAPABILITY và giải phóng khoản giữ, không gửi request.
- Nếu Luna vẫn trả usage input >272000, đánh PARTIAL để giữ UNCERTAIN, không quyết toán theo rate short-context. Giữ nguyên kiểm cache-write của tác giả.
- Không thay rate, model selection, schema hoặc cấp quyền chạy API thật. Gemini giữ hành vi hiện có.

## Kiểm

- Hai test hồi quy chạy trước sửa đều lỗi: over-limit vẫn gửi HTTP và usage dài vẫn SETTLED. [JUnit đỏ](red.xml).
- Sau sửa, build app, 1021 unit test và lint đạt. [AiGatewayTest cuối](green.xml) gồm ba ca mới: chặn byte bound (ASCII và Unicode), từ chối settle usage tier dài, đúng boundary vẫn gửi/quyết toán.
- Từ thư mục android: `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug --offline --max-workers=2`.
- MockWebServer và credential/usage fixture, không API thật/chi tiền. Không gán số test này cho head #179 chưa nhận patch.

Nhờ Đạt nhận bản sửa và Nghị/Minh kiểm lại chính sách bound/price tier trước khi bật registry trên main. Phần output cap consumer editor theo PR riêng SP039.
