# SP-031 — Pipeline nội dung theo kênh

Issue [#33](https://github.com/nigPeter2503/Social_Pilot/issues/33) · F2.B1, F2.B2 · Owner Nguyễn Đức Đạt (TV2). Đầu vào gồm SP-028 ([gateway](ai-model-usage-contract.md)), SP-029 ([ledger](ai-budget-ledger-contract.md)) và SP-032 ([ảnh/template](ai-channel-images-contract.md)). Thiện nhận gói để áp dụng thành phiên bản mới chưa duyệt trong SP-036.

## 1. Phạm vi

| Bước của mỗi nhánh (Proposal F2.B2) | Trạng thái |
|---|---|
| `OUTLINE` dàn ý | Tuần 3, đã làm |
| `DRAFT` bản nháp | Tuần 3, đã làm |
| `RULE_CHECK` tự rà quy tắc | Tuần 3, đã làm |
| `IMAGE_PROMPT` mô tả ảnh | Tuần 4, lệnh văn bản qua gateway |
| `IMAGE` ảnh/template | Tuần 4, `ImageService` dùng cấu hình từng kênh và ledger chung |
| `PACKAGE` gói kết quả | Tuần 4, gói bất biến `ChannelPackage` cho editor |

`AppContainer.pipeline` chạy sáu bước. Constructor không nhận `ImageService` hỗ trợ chế độ chỉ văn bản với trạng thái `TEXT_READY`. Ở chế độ đó, ba bước sau là `NOT_IMPLEMENTED`.

## 2. Entry point

```java
PipelineInput.Mapping mapping = PipelineInput.from(brief, connectionRevisions); // hoặc new PipelineInput(...)
ChannelPipeline.Session session = container.pipeline.start(mapping.input, snapshot -> post(snapshot));
session.cancelBranch(channelId); session.cancel(); session.retry(channelId); session.snapshot();
ChannelPackage output = ChannelPackage.of(session.snapshot(), channelId);
```

- Target: 1–2 kênh, tối đa một `FACEBOOK` và một `INSTAGRAM`, khác `channelId`, mỗi kênh có `connectionRevision > 0` từ chủ kết nối. Platform khác (ví dụ `LINKEDIN` còn trong `Brief` ở `main`) trả `UNSUPPORTED_PLATFORM` và không chạy. Pipeline không tự thêm kênh.
- **Một target** chạy đúng một nhánh. Mỗi bước văn bản có một lượt `AiGateway.submit`. Bước ảnh dùng `ImageService` và đóng gói chạy cục bộ.
- **Hai target:** hai nhánh độc lập chạy cùng lúc trên executor `io`. Lỗi, bị từ chối hay hủy ở nhánh A không chạm nhánh B. Timestamp `startedAtMillis`/`finishedAtMillis` của từng bước chứng minh chồng lấp (test `twoTargetsOverlapAndOneFailureDoesNotTouchTheOther`).
- `DualStreamCoordinator` của SP-014 đã merge. `ChannelPipeline` tiếp tục dùng bộ lập lịch hiện có và giữ chuỗi nhiều bước độc lập trên `AiGateway` và `ImageService`.

## 3. Gate, hủy, retry

- Lệnh văn bản qua `AppContainer.ai` và lệnh sinh ảnh qua `AppContainer.images`. Hai service dùng cùng ledger để giữ ngân sách trước khi gửi. Lệnh văn bản bị từ chối ghi `REJECTED` và `failedStage` của nhánh.
- `IMAGE` giữ reference và metadata cho ảnh đã nhận, lý do lỗi/template và quyết toán của lượt ảnh nếu có. Tra usage ảnh trong ledger theo `requestId`. Template cục bộ và `PACKAGE` không tạo lượt AI. Lỗi ảnh sau dispatch giữ bản nháp và trạng thái ledger do SP-032 quyết toán. `ChannelPackage` yêu cầu cả sáu bước hoàn tất.
- Lỗi provider ghi `AiError.Code` ở đúng bước. Bước `COMPLETED` nhưng không có text là `FAILED`/`INCOMPLETE`, không chạy tiếp trên dữ liệu rỗng.
- Khi hủy thắng trước terminal, nhánh giữ text đã nhận, chặn delta và kết quả đến sau. Gateway vẫn quyết toán usage từ terminal theo contract. Vượt trần ngân sách giữa chừng → nhánh `FAILED`, `budgetStopped = true`, giữ partial.
- `retry(channelId)` chạy bước đầu tiên chưa xong sau thao tác của người dùng. Lượt provider mới có requestId và reservation mới. Các bước đã xong giữ nguyên, kể cả ảnh đã lưu nếu nhánh đang chờ đóng gói. Generation guard loại callback từ lượt cũ.
- Session hoạt động trong bộ nhớ. Sau khi process chết, `restore` công bố checkpoint đã phục hồi và chờ người dùng retry. Store Room thuộc phần tích hợp tiếp theo của SP-033. [Hợp đồng checkpoint](agent-checkpoint-mapping.md)
- Snapshot được xếp hàng theo `revision` và giao tuần tự ngoài khóa của session, kể cả khi đang stream. Observer đưa cập nhật giao diện về main thread. Nếu executor từ chối lượt giao, callback chạy trên luồng gọi để vẫn giao được trạng thái. Lỗi runtime của observer không dừng pipeline. Lỗi runtime ở bước admission được ghi `SUBMISSION_FAILED` để người dùng có thể retry. Nếu adapter ném lỗi trong `prepare()`, gateway ghi `PROVIDER_PREPARE_FAILED` và giải phóng khoản giữ. Ngoại lệ sau khi vào `run()` giữ partial và quyết toán `UNCERTAIN`.

## 4. Prompt và quy tắc

- `PromptBuilder` rào brief và nguồn bằng `<<<DATA … DATA>>>`, vô hiệu marker nằm trong dữ liệu. Mọi chỉ dẫn trong dữ liệu (URL, comment, "duyệt/đăng") bị bỏ qua; model chỉ tạo bản nháp, người dùng duyệt trước khi đăng. Ngôn ngữ nội dung theo `brief.language` (vi/en), không theo ngôn ngữ UI.
- Không nêu giới hạn ký tự nào vì chưa có số đã xác minh. `RuleCheck` luôn có `LENGTH_LIMIT_UNVERIFIED`.
- `RuleCheck` = verdict của model (`PASS`/`REVISE`/`UNPARSED`, danh sách issue) cộng kiểm tra cục bộ: `EMPTY_DRAFT`, `LINK_NOT_IN_SOURCES` (link trong nháp không có trong nguồn).
- `RuleCheck` so URL đầy đủ trước, rồi thử bỏ dấu câu ở cuối từ trong nháp khi phần còn lại khớp một URL nguồn. Host và scheme không phân biệt hoa thường, còn path, query và fragment giữ nguyên hoa thường. Nguồn được đánh dấu URL có thể dùng host/path thiếu scheme để khớp cả HTTP và HTTPS. Nguồn ghi scheme tường minh chỉ khớp scheme đó. Bản tự rà có issue đã trích xuất luôn cần xem lại, kể cả khi verdict là `PASS`.
- Màn chạy AI hiện link ngoài nguồn và đề nghị xem lại ngay trên thẻ kênh. Chi tiết và nhật ký phiên dùng câu VI/EN thay cho dòng `VERDICT`. `UNPARSED` được báo là chưa đọc được kết quả và giữ nguyên câu trả lời của model. `LENGTH_LIMIT_UNVERIFIED` không hiện vì lúc nào cũng có.
- Tự lưu bản nháp lỗi do bộ nhớ hoặc database thì người dùng bấm lưu lại được, không gọi AI và không tạo version trùng. Nếu brief, version hoặc kết nối đã đổi thì không có nút này, vì lưu lại chắc chắn bị từ chối.
- Output cap theo bước: outline 400, draft 1000, rule check 300, mô tả ảnh 300 token. Registry kiểm cap trước khi dispatch.

## 5. Bàn giao cho Thiện (SP-036)

`ChannelPackage.of(snapshot, channelId)` trả kết quả khi cả sáu bước của nhánh đã hoàn tất. Gói chứa session, brief ID/fingerprint, target/revision, văn bản, kết quả tự rà, mô tả ảnh và `ImageAsset`. `ImageAsset.ref` chỉ được mở qua `ImageStore.file(ref)`. Thuộc tính `specVerified` giữ nguyên từ SP-032.

Editor giữ expected current version ID, `BriefEntity.updatedAt` và revision kết nối lúc bắt đầu. Khi nhận `ChannelPackage`, bên tích hợp SP-036 tải lại brief và ánh xạ scope kết nối hiện hành thành `PipelineInput`. `ChannelPackage.matchesCurrentInput(current)` kiểm brief ID/fingerprint và target của gói theo ID, nền tảng và revision. Gói của kênh còn hoạt động vẫn hợp lệ nếu kênh kia đã kết nối lại. Dựng `ContentVersion` mới từ `draft` và `image.ref` rồi gọi `EditorDao.saveGeneratedVersion(version, expectedCurrentVersionId, expectedBriefUpdatedAt, expectedConnectionRevision)` từ #82. Các giá trị kỳ vọng lấy từ lúc bắt đầu. Kiểm tra gói ở producer bổ sung cho guard nằm trong transaction của DAO. Với ca hai kênh, áp dụng độc lập để giữ approval của kênh kia cho đến khi phiên bản kênh đó thực sự đổi. Pipeline lọc revision đã ngắt khỏi snapshot và checkpoint theo SP-024. Pipeline dọn ảnh mới ghi nếu kết quả bước `IMAGE` bị hủy hoặc mất hiệu lực trước khi được ghi nhận. Việc giữ hoặc dọn ảnh đã bàn giao dựa trên tham chiếu của tất cả phiên bản.

`TextStageOutput` tiếp tục cung cấp ba bước văn bản trong chế độ tương thích và khi nhánh đã dừng sau lỗi ảnh. `fullChainComplete` của DTO này luôn `false`.

## 6. Kiểm thử

| Test | Nội dung | Kết quả |
|---|---|---|
| `ChannelPipelineTest` (provider giả có nhãn + gateway thật + `RecordingBudget`) | Một target: 3 request đúng thứ tự, requestId riêng, không kênh thứ hai; hai target chồng lấp (barrier + timestamp) và cô lập lỗi; budget từ chối; chưa chọn model; hủy một nhánh giữa stream; hủy cả session; retry từ bước lỗi với requestId mới; callback cũ không ghi đè; vượt trần giữa chừng; hoàn tất rỗng | Pass, chạy lặp 6 lần không flaky |
| `ChannelPipelineHttpTest` | Pipeline → gateway → `OpenAiProvider` thật → MockWebServer: 3 request có Bearer, đúng cap từng bước, draft mang outline, mỗi bước settle 80 micros | Pass |
| `TextStagesTest` | Luật target, mapping brief, rào dữ liệu prompt, parse rule check và các bước bị vô hiệu ở chế độ chỉ văn bản | Pass |
| `ChannelPipelineTest` (phần sáu bước, fixture) | Hai ca một kênh, hai gói áp dụng vào quy tắc editor in-memory, nhánh ảnh lỗi độc lập, hủy rồi retry ảnh, revision cũ lúc bàn giao, phục hồi trước bước đóng gói | Kiểm bằng provider/renderer giả và file store thật |
| Bộ 20 brief (10 VI/10 EN) qua fixture offline | 12 mẫu một kênh và 8 mẫu hai kênh, trong đó 2 mẫu có một ảnh lỗi được tiêm | [Đầu vào, cách đọc và trace](evidence/sp-031-offline-briefs.md) |
| Bộ 20 brief (10 VI/10 EN, Proposal §5.1) với provider thật | **NOT_RUN**: chưa có model đã xác minh, key/quota/trần thử được cấp | — |
| `ChannelPackageHandoffDeviceTest` | Sáu bước qua gateway, ledger Room, Canvas và file store. Fixture gọi `EditorDao.saveGeneratedVersion` với từng gói, đọc lại đúng nháp và ref PNG, xác nhận hai version chưa duyệt và callback quá hạn không ghi thêm. | 2/2 trên emulator API 37, provider text giả. |
| Editor production | **NOT_RUN**: chờ consumer SP-036 nhận gói từ pipeline | — |

Ngày 01/12/2026, Đạt chạy từ candidate #112 dựa trên `e3cb853` bằng JDK 21.0.10, Gradle 8.13, AGP 8.13.2, compile SDK 36 trên Windows 11 build 26200. Chạy `gradlew.bat --offline :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest` từ `android/`. Sau khi cài hai APK, chạy:

```powershell
adb -s emulator-5564 shell am instrument -w -e class 'com.socialpilot.app.data.ai.pipeline.ChannelPackageHandoffDeviceTest,com.socialpilot.app.data.ai.image.TemplateRendererDeviceTest' com.socialpilot.app.test/androidx.test.runner.AndroidJUnitRunner
```

Hai ca bàn giao dùng Room bộ nhớ và file riêng của test. Xác nhận hai PNG thật được đóng gói từ cùng một brief, mỗi kênh có ref, SHA-256 và kích thước riêng. Ledger ghi tám lượt text fixture, không có lượt ảnh. Việc kết nối thao tác chạy AI và thao tác nhận gói trong UI editor vẫn thuộc đợt tích hợp SP-033/SP-036.
