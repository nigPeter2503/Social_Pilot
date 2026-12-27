# AVD follow-up for #167 and #175 — 27 December 2026

Reviewer/operator: `bob35306`. These are new executions on API 37, not a reuse of the earlier API 36/37 receipts. No production source was changed. This evidence branch preserves the PR heads under review.

## Results by source

| Source | Selected executions | Result |
|---|---:|---|
| #167 `03d2c4c2a81bd985f4cf0fa96865435a452a8c18` | 54 | All selected checks eventually executed and passed under their required QA preconditions; see initial attempts below |
| #175 current head `3a655c3014f104d1c7ad954dbe72d07bd73cb6ae` | 4 | TemplateRendererDeviceTest 4/4, no skip or failure |
| #175 proposed merge resolution `2894fbca934a9ae17606ca73c00e23e01ef9e82e` | 4 | Same class 4/4, no skip or failure; this is not the current PR head |

Do not combine these sources into one accepted release or add these numbers to JVM totals. `summary.json` records the source groups, final receipt and the identities of the initially skipped tests that were rerun. APK/test-APK SHA-256 and package are in the four `*-artifact.json` files. `device.json` records API 37 / Android 17 / x86_64 / 16KB page size and the emulator fingerprint.

## #167 coverage

- **34 core checks:** L1 manual and actual ChannelRepository revoke/disconnect, shared auto/manual claims, SQLite reply/receipt/quota and late/duplicate callbacks. `167-shared-38.log` contains 34 pass + 4 package-guard skips; only its 34 executed checks are counted here.
- **4 Inbox checks:** selected-channel scope, SUCCESS/UNKNOWN blocking resend after dialog reopen, and stale receipt after selection changes. `167-dedicated-inbox-4.log` records the final 4/4 on the required package `com.socialpilot.app.qa.tv4sp043`. Their identities match all four earlier skips.
- **6 auto/key checks:** AutoReplyGateDeviceTest 4, ManualAutoClaimRaceDeviceTest 1, AndroidReplyKeyStoreDeviceTest 1. `167-auto-key-6.log`.
- **6 HTTPS checks:** ReplyHttpIntegrationDeviceTest with local mock TLS, including exact payload/readback and UNKNOWN paths. `167-https-6.log`.
- **Auto recovery, seed 1 + recover 1:** force-stop between completed phases; PID 8434 → 8510. UNKNOWN claim and quota remain held and do not reopen retry. `167-auto-seed.log`, `167-auto-recover.log`.
- **Key recovery, seed 1 + recover 1:** persisted seed PID 8586; recover asserts a different process, the same HMAC result and non-exportable key. `167-key-seed.log`, `167-key-recover.log`, `process-pids.json`. The recover PID value is not claimed because this test writes it to Android stdout rather than the instrumentation status channel; the inequality assertion executed and passed.

The two seed/recover pairs contribute four executions. Seed completed before the host force-stop; these pairs do not establish a kill during key generation or network dispatch.

## #175 coverage

The real Canvas/Bitmap test covers both channel presets, source images with matching ratio, square/wide images and 4096px input: correct output dimensions, equal scale on both axes, centered crop, square marker preserved and corners covered. The other three cases cover template rendering, private file storage and current Room connection revision. Logs are `175-current-pixels-4.log` and `175-resolved-pixels-4.log`.

At the GitHub checks for this run, Đạt had not applied the proposed resolution: #175 still had head `3a655c30` and merge conflicts against main. Minh had not updated #179: head remained `7bee742a`, so the existing cache-write Request changes remains. A passing pixel test does not resolve Git conflicts or establish correct cost accounting in #179.

## Initial attempts and harness corrections

1. The first #167 selection used `.qa.minhsync`; the four Inbox tests require the literal `.qa.tv4sp043` package and correctly skipped. `initial-package-attempt.json` and the original 38-test log preserve this. Rebuilt the same source with `-PsocialpilotQaSuffix=.qa.tv4sp043`; did not remove the test guards.
2. The first dedicated Inbox run had three passes and one UNIQUE constraint failure while seeding `published_posts`. The read-only emulator snapshot retained old synthetic fixture data. Cleared only the dedicated QA package on that emulator overlay, then reran all four on clean fixture data: 4/4. `167-dedicated-inbox-initial-data.log` and `inbox-snapshot-data-attempt.json` preserve the failure. The fixture is not repeatable against arbitrary old seed data; retain the clean-QA precondition. No production app data was cleared and no application fix is claimed.
3. The local host runner initially mixed progress output into its returned PID string and expected the key PID in instrumentation status. Corrected the runner to separate progress and read the synthetic seed PID from QA preferences. The preliminary seed execution and host parsing attempts are retained separately and excluded from the final counts. No app/test source changed to satisfy these checks.

## Environment and reproduction

Used the installed Pixel_9 AVD in read-only/headless mode, host GPU with Vulkan and cameras disabled. It cold-booted successfully in about 29 seconds; it did not restore an incompatible snapshot. Original AVD data remains unchanged after the overlay is discarded. System volume was not changed.

APK metadata was checked before every install. Packages were only `.qa.minhsync`, `.qa.tv4sp043`, `.qa.review175` and `.qa.minh175`. The target package `com.socialpilot.app` was not installed over, cleared or opened for these tests. No Meta or paid AI request was made; HTTP was local fixture traffic.

`inbox-package-build.log` records the build of the required Inbox package from source `03d2c4c2`. The earlier `.qa.minhsync` APKs were reused from the successful source-pinned build; their digests are recorded. The copied PowerShell scripts preserve the actual local sequence and paths, including recovery from host harness errors; they are not a generic single-command release runner.

No Android→Render clock measurement, production high-water/restore policy, AppContainer reply enablement, migration release, live provider evaluation, common RC signoff or SP-056 acceptance is established. Auto reply remains OFF. The release order remains reply 11→12, Goal 12→13, weekly 13→14.
