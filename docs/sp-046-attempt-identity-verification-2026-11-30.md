# SP-046 — Kiểm chứng attempt identity và merge local, 30/11/2026

## Đầu vào và cây tích hợp

- PR #89 head: `c3fd3dd30534c697453900b2a2b73a838b024158`.
- Review mới nhất của Đạt: [6104559308](https://github.com/nigPeter2503/Social_Pilot/pull/89#pullrequestreview-6104559308), COMMENTED, 29/11 20:03:35 UTC; [finding P2](https://github.com/nigPeter2503/Social_Pilot/pull/89#discussion_r4732948134).
- Main ban đầu: `5127ff867aa7d0915a57df8abe559b225bc55922`; merge local `d4da3a6d8c4d281d061937c5e2125833fc1d83eb`.
- Main tiến thêm trong lúc kiểm: `81b46d03dd60f341b9440984cac7f969d0866096` (SP-035/SP-036 và SP-067); merge tiếp local `364d43a` và chạy lại kiểm chứng cuối.
- Base SHA payload PR `ac38888c7038eaa8135933acac72d565ab29f2e5` không được dùng thay tip main.
- Kiểm lại remote 30/11/2026 **21:53:02 +07:00**: head `c3fd3dd`, main `81b46d0`, review `6104559308` không đổi. GitHub vẫn dirty vì chưa push bản sửa local.
- Worktree riêng `D:/CNTT/mobile/Social_Pilot-PR89-attempt-fix`, branch `fix/sp-046-attempt-identity-20261130`. Không checkout/reset/clean/stash các worktree cũ; không stage hồ sơ untracked của người dùng.

Conflict thực tế chỉ có add/add ở [handoff SP-045](handoffs/sp-045-analytics-input.md).
Diff hai phía cho thấy main chứa nguyên file PR và thêm sáu dòng (ba đoạn cùng dòng trống).
File resolve byte-identical blob main: giữ chung fixture/DTO cũ, cả bổ sung Instagram 21/11,
mapping/evidence 23/11, MO_PHONG và manifest T1/T2 NOT_RUN. Giữ nguyên test/SHA lịch sử,
GAUGE/LATEST, POST reach DISTINCT_TOTAL/LIFETIME, IG-11 grant và 0/null/reason.
Merge `81b46d0` không tạo thêm conflict; đã đọc thay đổi CONTRIBUTING và code tự merge.
AppDatabase hiện v4/migrations 1→2→3→4; không chọn slot mới cho analytics.

## Nguyên nhân và bản sửa

`sameAttempt` trước đây chỉ so timestamp/state/offline/multiset lỗi. Hai commit độc lập
có metadata giống nhau bị coi là một, nên cache A follower 10 được trả SUCCESS dù
refresh B follower 15 chưa được đọc lại. Metadata equality chỉ kiểm integrity, không xác định commit.

[Attempt/source port](../android/app/src/main/java/com/socialpilot/app/domain/analytics/AnalyticsSource.java)
bắt buộc `String attemptId` không null/rỗng, không giữ constructor cũ sinh fallback.
[Repository](../android/app/src/main/java/com/socialpilot/app/data/repository/analytics/DefaultAnalyticsRepository.java)
so ID trước và giữ nguyên kiểm metadata/multiset lỗi theo code/nextAction.
[Source mô phỏng](../android/app/src/test/java/com/socialpilot/app/data/repository/analytics/SimulatedAnalyticsSource.java)
cấp UUID mới mỗi execution tại synchronized commit cùng samples/attempt/errors, rồi
refresh và readCached trả cùng khóa lưu trong batch. Fixture seed có UUID riêng;
copy/rehydrate giữ ID đã lưu, không cấp lại lúc đọc. Không dùng counter reset theo instance.

Đã cập nhật tất cả caller `Attempt`: fixture, source mô phỏng, repository/projector và
consumer tests. DTO consumer/AnalyticsRepository/query 0.1.0 và analytics fixtures chuẩn
không đổi. [Contract source và đối chiếu storage port](handoffs/sp-046-source-query-proposal.md#khóa-commit-và-đối-chiếu-storage-port-trên-main).

Phạm vi fix gồm 12 file: `AnalyticsSource.java`, `DefaultAnalyticsRepository.java`;
7 file test `AnalyticsFixture`, `SimulatedAnalyticsSource`, `AnalyticsRepositoryRegressionTest`,
`AnalyticsDashboardConsumerTest`, `DefaultAnalyticsRepositoryTest`, `AnalyticsProjectorTest`,
`AnalyticsProjectorRegressionTest`; hai handoff SP-046 và hồ sơ kiểm chứng này.
File handoff SP-045 được resolve trong merge commit riêng, không chỉnh bằng chứng lịch sử.

## Regression đỏ → xanh

Lệnh đỏ tại `android` với JDK21/SDK36 trên cây merge main `5127ff8`:

```powershell
.\gradlew.bat --offline --no-daemon --console=plain :app:testDebugUnitTest --tests '*AnalyticsRepositoryRegressionTest'
```

Trước sửa guard: **25 test, 1 fail**, đúng `identicalMetadataFromDifferentAttemptCannotConfirmStaleReadback`:
`expected:<FAILED> but was:<SUCCESS>`. Ca readback đúng B và deserialize có sẵn vẫn xanh.
Đã chạy lại đỏ sau khi thêm ID và cập nhật source/caller, nhưng chưa thêm so ID vào repository:
vẫn cùng failure (hai ID khác nhau, toàn bộ metadata bằng nhau). Log/XML đỏ lưu riêng, không bị ghi đè.

Sau sửa, hai suite repository regression/consumer đều xanh. Bốn test mới kiểm:

- A/B trùng toàn bộ metadata, khác khóa, readback A: FAILED/CACHE_READ_FAILED, follower 10, timestamp/provenance tốt giữ nguyên, chỉ một terminal FAILED.
- Readback đúng B thành object mới: SUCCESS, follower 15 đã publish trước terminal.
- Readback unavailable: FAILED/CACHE_READ_FAILED, giữ projection tốt cũ.
- UUID ổn định qua nhiều read, khác nhau giữa execution cùng input/clock và sau khi tạo lại source với history RAM được truyền lại.

Giữ test deserialize SocialError mới cùng code/nextAction → PARTIAL; đổi error code với
**cùng ID** → FAILED; stale metadata khác vẫn bị loại. Các guard query/revision, ownership,
namespace, cancel callback queued và old attempt hoàn tất sau attempt mới vẫn được chạy.
PARTIAL consumer tiếp tục giữ follower mới 15 + tương tác tuần cũ 20 cùng bounds, coverage,
timestamp/provenance/freshness cũ và lỗi mới. Repository mới đọc lại cùng source RAM;
đây là **MO_PHONG**, không phải kiểm disk persistence/process death/Room.

## Kiểm chứng cây cuối

```powershell
# android/ — Temurin 21.0.13+9, Android SDK 36, Gradle Wrapper 8.13
.\gradlew.bat --offline --no-daemon --console=plain :app:assembleDebug :app:testDebugUnitTest :app:lintDebug --rerun-tasks
# root
node docs/contracts/verify-analytics-examples.cjs
git diff --check
git diff --cached --check
git ls-files -u
```

Kết quả trên cây sau merge `81b46d0` và fix:

| Kiểm tra | Kết quả thực chạy |
|---|---|
| Assemble + JVM + lint | BUILD SUCCESSFUL, 54/54 Gradle tasks executed, 1m19s |
| JVM | **533/533**, 43 suites, 0 failure/error/skip; regression repository 26 và consumer 4 đều đạt |
| Lint | **0 lỗi, 8 cảnh báo** |
| Analytics fixture contract | **75/75**, MO_PHONG |
| JSON/link | **39** JSON thay đổi parse được; **44** relative links/anchors của 4 handoff/evidence files đạt |
| Git | Diff/staged diff không whitespace errors; index không unmerged; không conflict markers trong file sửa/resolve |

Mọi task Android ở lượt cuối đều thực thi lại; không dùng log 161 test của reviewer
hay log build trước khi main tiến thêm làm kết quả bản sửa. Sandbox ban đầu chặn DNS
và lock Gradle cache; đã chạy lại thành công với quyền cần thiết, cache offline/JDK21/SDK36.

Evidence local (không commit build/log): `D:/CNTT/mobile/.reviews/pr89-attempt-fix-20261130/`.
Gồm `red.log`, `red-regression.xml`, `red-with-ids.log`, `red-with-ids-regression.xml`,
`green-targeted.log`, `final-android.log`, snapshot remote, kết quả tổng hợp và revision/tree cuối.
`android-main5127ff8.log` là lần build trước khi main tiến thêm, không dùng thay kết quả cuối.

## Giới hạn production

SP-022/Channel và SP-066 đã vào main. `CollectionAttempt`/`SnapshotDao`/`SnapshotWriter`
đã được đọc để tránh mâu thuẫn giữa ID theo subject/collection và commit projection query.
Chưa triển khai AnalyticsSource/DAO/binding AppContainer production, chưa chọn migration
slot, chưa xác minh đủ grants/PublishedPost ownership và T1/T2. Room/device/process-death,
rollback/query plan và live T1/T2 **NOT_RUN**, ngoài phạm vi source mô phỏng này.
Không gọi provider trả phí, không publish bài hoặc dùng dữ liệu live để tái hiện.
Không push/force-push/merge PR/đăng review/comment/đổi Project. Merge sạch và kết quả ở đây
là local; không khẳng định GitHub hết conflict hay CI bản sửa đã xanh, không coi approval
fixture/repository là nghiệm thu dashboard production.
