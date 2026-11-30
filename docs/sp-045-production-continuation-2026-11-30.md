# SP-045 · Persistence và binding follower, 30/11/2026

Phạm vi phiên: làm phần độc lập theo yêu cầu người dùng khi chưa có slot Snapshot/grant app. Code local **`23cf3c68bc86d5c3bf6520c9d17d47680faabb73`**, base **`81b46d03dd60f341b9440984cac7f969d0866096`**, worktree `D:/CNTT/mobile/Social_Pilot-SP045-production`, nhánh `feat/sp-045-production-snapshots`. Chưa push, mở PR, gửi review, merge hoặc đóng issue. Giờ thực: **—**.

Revision test cuối **`36dfa5e7e655cee6fc9e44c34160f635c0f32452`** chỉ sửa harness lịch ngày; source runtime vẫn như `23cf3c6`. Hồ sơ/manifest được commit riêng sau các revision này.

## Base, remote và đầu vào

- Fetch thành công; `ls-remote` cuối lượt vẫn pin main `81b46d0`. Merge-base là main này. Không reset/clean/stash các worktree lịch sử hoặc đưa file người dùng từ worktree khác vào nhánh.
- [Issue #47](https://github.com/nigPeter2503/Social_Pilot/issues/47) còn mở. REST xác nhận [#88](https://github.com/nigPeter2503/Social_Pilot/pull/88) đã merge, head `4cc5141`, squash `2c52ee0`. Danh sách PR mở không có PR tiếp nối SP-045. Issue cho phép nhánh riêng `feat/sp-045-*`; không có child-ticket ID đã xác minh để viện dẫn. Dùng `Refs #47`, không đóng issue qua PR candidate này.
- Main có SP-022, SP-024, SP-035/SP-036, SP-066. `AppDatabase` **v4**, builder giữ đủ `1→2→3→4`. Không còn blocker “chưa có Channel/SP-024/SP-066”.
- [PR #113](https://github.com/nigPeter2503/Social_Pilot/pull/113), head `cd4e7ecd70b8870b0dfc520988c0161be56c5bcc`, đề xuất `4→5` cho **SP-041**, còn chờ xác nhận; nội dung để Snapshot/MetricSample chờ lượt riêng. Đây không phải slot SP-045. Không chọn v5/v6 hoặc sửa shared database để né gate.
- Remote #87 đã ở `236cc71e2b5425d2d38353cab21b2541b9e00faf`; #89 đã ở `6bb2151fd177c9d8c04f3cb0e4dce829eb125697`. Bản attempt identity được tham khảo nay đã push lên #89, chưa có trong main. Không kéo implementation SP-041/SP-046 vào nhánh này.

| Artifact trên base | Git blob |
|---|---|
| AppDatabase `4.json` | `9a9e2846ca59126e3c4c46608696032d8069a140` |
| Room contract | `42ca82a558641d1394e426a78014210449f3f4b8` |
| Analytics contract | `3a4da36222dfed7830a47342c2de612f7096a4b4` |
| Social contract | `2317cfccc453ee82d1b1ddb6f07ba49ade9ac7ea` |

## Code và giới hạn production

[SnapshotRows](../android/app/src/main/java/com/socialpilot/app/data/local/snapshot/SnapshotRows.java) và [SnapshotRoomQueries](../android/app/src/main/java/com/socialpilot/app/data/local/snapshot/SnapshotRoomQueries.java) là entity/SQL DAO; [SnapshotDao](../android/app/src/main/java/com/socialpilot/app/data/local/snapshot/SnapshotDao.java) vẫn là storage port. [RoomSnapshotDao](../android/app/src/main/java/com/socialpilot/app/data/local/snapshot/RoomSnapshotDao.java) triển khai port trên chính Room database được truyền vào, không mở database khác.

- Registry bất biến theo definition ID, so semantics rồi INSERT/ABORT; không REPLACE. Sample FK tới snapshot/definition, snapshot và attempt FK tới Channel. `periodKey` NOT NULL là `NONE` hoặc JSON tuple hai bounds; từ chối một bound thiếu/đảo kỳ. Namespace nằm trong khóa collection: API_THAT và MO_PHONG có thể dùng cùng key mà không ghi đè nhau.
- Scope/account/platform/external ID, connected/revision, expiry và subject ownership được kiểm trong transaction ghi cùng database với Channel. POST resolver/owner bắt buộc dùng root cùng transaction; binding mặc định dùng `PostOwnership.UNAVAILABLE` vì main chưa có PublishedPost production. Không cấp local FK bằng native ID.
- Writer hiện hành giữ snapshot ID, mẫu tốt/zero/timestamp/provenance khi retry; lưu thêm execution attempt ID và outcome/error/deadline nguyên tử. Mọi lỗi transaction rollback registry/header/sample/attempt. Failure không thay last-good.
- `read` transaction trả tất cả subject: snapshot có observedAt trong khoảng đóng `[from,through]`, attempt theo completedAt, last-good từng subject/definition/requested period và lastAttempt kể cả trước from. Mẫu tốt chọn observedAt → collectedAt → snapshotId. Matching snapshot trả đủ sample, consumer phải lọc kỳ nghiệp vụ `[start,end)` riêng. REAUTH cache được đọc; stale/missing/disconnected scope và lỗi storage ném lỗi, không thành empty success.
- JSON chỉ chứa model metric/attempt đã chuẩn hóa, không ChannelInfo, token/reference credential, URL/body lỗi. SocialError được dựng lại qua constructor. Test fake transport xác nhận attempt payload không chứa secret/reference. Definition là semantics công khai dùng chung, cleanup giữ registry, không lưu metadata riêng kênh ở đó.

[ChannelMetricProvider](../android/app/src/main/java/com/socialpilot/app/data/repository/metrics/ChannelMetricProvider.java) dùng `ChannelRepository.find/credential`, kiểm account/platform/external/revision/token-reference và API version của Channel. Follower adapter giữ admission, recheck sau credential và response guard. UNVERIFIED không gọi HTTP; không suy grant từ Explorer/quyền đăng. POST binding từ chối trước HTTP; chưa có per-query/media/version metric grants production. Auth từ provider được lưu attempt trước, rồi listener đánh dấu REAUTH_REQUIRED qua đúng revision. Không đổi mapping reach/impression/media fields hoặc fix 503/Retry-After đã có.

[AppContainer](../android/app/src/main/java/com/socialpilot/app/core/AppContainer.java) có nhánh tạo Room adapter/provider/coordinator khi database implement `RoomSnapshotDao.Schema`; constructor test injection giữ nguyên. **Shared v4 chưa đăng ký Schema, nên default APK hiện vẫn có collector null/DEPENDENCIES_UNAVAILABLE.** Không tuyên bố app đã thu thật. Để mở nhánh đã chuẩn bị: owner đăng ký bốn entity, `snapshotQueries()` và concrete `snapshotChannels(){ return channels(); }`, cấp migration/export và giữ builder thật. Candidate test chứng minh port/binding trên DB có đủ schema, không chứng minh default production đã bật.

## Worker, lịch ngày và disconnect

Manual vẫn dùng chain APPEND_OR_REPLACE theo channel/revision. `scheduleDailyFollower` tạo unique periodic trigger 24 giờ, delay ban đầu một ngày, CONNECTED, KEEP; caller chỉ bật sau admission/schema. Trigger cấp UUID được journal bền vững theo subscription anchor/slot trước enqueue; re-dispatch cùng slot dùng lại Work ID/collection/start. Work input và retry/deadline giữ ở one-shot/Room. Ngày bị lỡ không backfill sample. TestDriver tiến slot là **MO_PHONG**, không phải T1/T2. **Chưa đăng ký subscription cho Channel thật**; không cam kết chạy đúng phút.

SP-024 hook được thêm sau AI/image/ledger/publish retirement hiện có: cancel coordinator/HTTP và await WorkManager tag cancellation → xóa journal lịch → transaction dọn snapshot/attempt đúng channel/r. Lỗi cancel/journal/storage ném lại cho `finishRetirement` giữ CLEANUP_PENDING/recovery. Guard nhận DISCONNECTED cùng r, từ chối CONNECTED r, chỉ dọn r khi current đã là r+1; không xóa B hoặc definition chung. Test trigger tiêm lỗi giữa hai DELETE chứng minh rollback và retry. Shared production hook chưa có snapshot table để nghiệm thu end-to-end; candidate cleanup và Worker cancellation được kiểm riêng.

## Android build, JVM và lint

Windows, JDK21 `D:/CNTT/mobile/.reviews/pr70-tools/jdk-21.0.13+9`, SDK `C:/Users/ASUS/AppData/Local/Android/Sdk`, Gradle/AGP/Room giữ phiên bản repo.

```powershell
# android/; JAVA_HOME và ANDROID_HOME trỏ tới các đường dẫn trên
.\gradlew.bat --offline --no-daemon --console=plain :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest
```

Baseline main trước sửa: BUILD SUCCESSFUL, 83 tasks executed. Lượt cuối code: BUILD SUCCESSFUL, 84 actionable (18 executed/66 up-to-date); **428/428 JVM, 35 suite, 0 failure/error/skip**, lint **0 lỗi/8 cảnh báo** (bằng baseline). APK app/androidTest build đạt. Log: `.reviews/sp045-production-baseline.log`, `.reviews/sp045-acceptance-build.log`. Lượt giữa có lỗi Comparator API24 và duplicate Channel DAO accessor; đã sửa bằng comparator tương thích API23 và concrete delegate, không suppress hoặc nâng dependency. Binding test bắt lỗi sourceRef có `/`; đã sửa thành nhãn `SP-045:...`.

## Room candidate và kiểm thiết bị

AVD `Pixel_9`, `emulator-5588`, **API37**, image duy nhất đang cài. **API23/36 NOT_RUN**. Test DB candidate nằm trong androidTest, ghép toàn bộ root v4 + bốn bảng Snapshot, test version v4 chỉ để kiểm cùng roots, **không phải cấp slot/version production**.

- [SnapshotRoomDeviceTest](../android/app/src/androidTest/java/com/socialpilot/app/data/local/snapshot/SnapshotRoomDeviceTest.java): **14/14 PASS**. DDL proposal áp sau các migration root thật từ từng v1/v2/v3/v4, Room validate toàn schema khi mở candidate; giữ Draft 42/11/7, NULL/topic/time, sequence sau xóa 50, Channel/Brief/Version/Approval đã tồn tại. Đây là kiểm **additive DDL candidate**, không phải `Migration(4,target)` đã đăng ký production.
- Bao gồm unique/FK/NULL-period/conflict, rollback sau lưu attempt, replay đồng thời, retry partial giữ zero/provenance, namespace cùng key, last-good trước from, biên thời gian/tie-break, stale read, identity hai attempt trùng metadata, serialize invalidation/write, cleanup tombstone/reconnect/B và lỗi cleanup retry.
- [ChannelMetricBindingDeviceTest](../android/app/src/androidTest/java/com/socialpilot/app/data/repository/metrics/ChannelMetricBindingDeviceTest.java): **4/4 PASS**, ChannelRepository thật + Room candidate + **FAKE interceptor**. Kiểm UNVERIFIED 0 HTTP; credential/IG version/target chính xác; zero, replay 0 HTTP thêm; auth diagnostic commit trước reconnect; wrong version/revision bị chặn. Test dùng namespace API_THAT để kiểm production adapter, transport vẫn giả, không tạo live evidence.
- MetricWorkDeviceTest: **5 ca thường lệ PASS**, gồm ca lịch ngày mới; `offlineProcessRestart` bỏ qua khi thiếu tham số hai pha. Tổng lượt chọn ba class: 24 reported, **23 PASS/1 assumption skip**, không tính skip là đạt. Log `.reviews/sp045-device-acceptance.txt`.
- Lượt raw xác nhận sau đó bắt được test lịch phụ thuộc thứ tự `getWorkInfosForUniqueWork`: đợi successor BLOCKED trước khi mở constraint parent gây timeout 90 giây (`sp045-device-final-raw.txt`, 1 FAIL/1 skip). Sửa harness ở `36dfa5e` để mở mọi constraint trước khi đợi terminal, không sửa collector hoặc bỏ ca. Chạy lại cả ba class: **23 PASS/1 skip/0 FAIL**, log `sp045-device-order-fixed.txt`; APK test mặc định build lại đạt (`sp045-order-independent-test-build.log`).
- Room process death hai pha queue → force-stop → resume PASS, test assert PID mới và cùng snapshot/collection/attempt; đã chạy thêm khi Wi-Fi/data AVD tắt, rồi khôi phục mạng. Log `.reviews/sp045-room-process-*.txt`, `.reviews/sp045-room-offline-*.txt`. Tất cả dữ liệu **MO_PHONG**; không HTTP Meta.
- Worker hai kịch bản offline/process death, mỗi kịch bản queue/resume: **4/4 invocation PASS** với `MetricDeviceRunner`. Lượt thường PID 15336→15404 giữ Work `58adac1a-119e-45fa-a548-24a061de8452`, collection `e6365899-a5d0-4c3e-b61e-6fe255e55775`, started `1796052763065`; 0 call khi offline, 1 call sau resume. Lượt reconnect chặn Work `0ce73ae5-d2d8-4485-a000-86bdda014610`, 0 old call/1 fresh call. Đây là provider/DAO **MO_PHONG** của runner hiện có, không phải Room production; tombstone cùng r được kiểm riêng trên candidate. Log `.reviews/sp045-worker-*.txt`; build runner dùng `'-PdeviceTestRunner=com.socialpilot.app.core.MetricDeviceRunner'` (quote toàn tham số trong PowerShell).

## Full instrumentation và đối chứng baseline

Chạy `adb shell am instrument -w -r com.socialpilot.app.test/androidx.test.runner.AndroidJUnitRunner`:

| Cây | Tổng | PASS | FAIL | Assumption skip |
|---|---:|---:|---:|---:|
| Code SP-045 | 103 | 96 | 4 | 3 |
| Main nguyên bản `81b46d0`, worktree baseline riêng | 84 | 77 | 4 | 3 |

Cùng bốn ca lỗi: `SampleRepositoryInstrumentedTest.oldCheckpointCannotHideNewOrphanedJob`, `enqueueFailureKeepsPreviousCheckpointAndAllowsRetry`; và hai ca MainActivityConnection `openConfirmationCannotAcknowledgeAfterSessionChanges`, `cancelDisconnectLeavesBothChannelsAndConfirmDisconnectKeepsFacebook`. Hai lỗi SampleRepository chỉ xuất hiện khi cùng process sau nhóm WorkManager; chạy cô lập trên code mới **3/3 PASS**. Hai lỗi UI cùng `NoSuchMethodException: InputManager.getInstance` trên API37/Espresso hiện khóa. Ba skip: Worker two-phase thiếu tham số, hai ca UI gated có sẵn. Không sửa/xóa/bỏ qua test để báo xanh; **full suite không xanh**.

Log `.reviews/sp045-full-device-suite.txt`, `sp045-full-device-baseline.txt`, `sp045-sample-isolated.txt`; baseline build `sp045-baseline-device-build.log`.

Full suite sau sửa harness chạy lại trên `36dfa5e`: `sp045-full-device-final.txt`; giữ kết luận đối chứng ở bảng trên, không dùng lượt fail do thứ tự test để nhận là regression runtime.

## Validators và diff

Tại root, mọi entry point đã được kiểm có thật và chạy lại:

```powershell
node docs/contracts/verify-analytics-examples.cjs
node docs/api-verification/facebook/verify-fixtures.cjs
node docs/api-verification/instagram/verify-fixtures.cjs
node docs/api-verification/instagram/verify-api-fixtures.cjs
node docs/verify-sp-045-draft-fixture.cjs
git diff --check
git diff --cached --check
```

Analytics **75/75**, Facebook **55/55**, hai validator Instagram và Draft fixture PASS. Host Draft validator không thay bằng chứng Room phía trên. Backend không sửa nên không chạy test/bootJar. Không tự nhận CI/approval từ local.

## T1/T2 và handoff tiếp theo

**Facebook Page follower, IG Professional follower và post T1/T2 đều NOT_RUN; 0 Meta request, 0 production snapshot ID.** Candidate readback đạt không thay production readback. Không nhập payload Explorer/SP-066 vào history thật. Chưa có T1 thì chưa hẹn T2 cụ thể; T2 là lần đo thực kế tiếp sau T1 theo subscription/phạm vi được xác nhận, khác collection, observedAt tăng, cùng scope/revision/definition/source/version/window; số không đổi vẫn hợp lệ.

1. **Đạt/Thiện**: giao artifact/SHA slot riêng Snapshot sau thứ tự schema đã thống nhất; Nghị đăng ký database/migration/export và chạy fresh + mọi upgrade trên API23/36. Không lấy `4→5` của SP-041.
2. **Minh**: Channel test/revision, account/API version và evidence grant READ_FOLLOWER_COUNT trên credential của app; xác nhận target/role và quyền thử. Không gửi token vào tài liệu/chat. Admission UNVERIFIED vẫn đóng; cần owner cập nhật capability qua evidence đúng operation/revision, không bypass để thử live.
3. **Nghị/SP-041**: PublishedPost production local/native owner cho POST; sau đó mới nối resolver và PostAdapters theo query/media/version/metricGrants.
4. **Nghị + Thiện/SP-046**: mapping commit identity ở [handoff cập nhật](handoffs/sp-045-analytics-input.md#persistence-candidate-2026-11-30). DAO hiện chỉ commit từng subject; query nhiều scope/subject phải có projection commit riêng, không mượn `lastAttempt` của một subject.

Đường găng follower giờ là **slot Snapshot + grant app → production migration/readback → T1 → lượt T2 thực → SP-046 reconciliation**. POST thêm root SP-041. SP-047 vẫn chỉ được nhận dữ liệu fixture có nhãn cho đến khi nguồn production và đối soát đạt. Gói này sẵn để review candidate/code local, chưa đủ nghiệm thu SP-045.
