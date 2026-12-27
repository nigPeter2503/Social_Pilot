# SP-057 · Working update for the W4–W5 handoff

Prepared by Nguyễn Đức Đạt (M2) on 2026-12-15. This supplement updates the [project report](../sp-057-project-report.md) at [main 1580f453](https://github.com/nigPeter2503/Social_Pilot/tree/1580f453a9325badc02ae75aa078822ec8e38eba). The earlier [report PR #139](https://github.com/nigPeter2503/Social_Pilot/pull/139) targets the December 11 baseline. This update does not replace the release manifest. The PR states below are as of December 15. The matrix counts use the December 22 snapshot. Later merges are listed in the project report.

## What changed after 6939a62a

| Owner | Traceable work | Evidence boundary |
|---|---|---|
| M1 · Ngô Gia Minh · @nigPeter2503 | [OAuth and HTTPS #109](https://github.com/nigPeter2503/Social_Pilot/pull/109), [AVD and reconnect checks #143](https://github.com/nigPeter2503/Social_Pilot/pull/143) at 1580f453 | Earlier OAuth evidence remains tied to its own deployment. A run on the release build is pending. |
| M2 · Nguyễn Đức Đạt · @dat532006 | [Gateway #106](https://github.com/nigPeter2503/Social_Pilot/pull/106), [ledger #107](https://github.com/nigPeter2503/Social_Pilot/pull/107), [pipeline #112](https://github.com/nigPeter2503/Social_Pilot/pull/112), [Android UI #129](https://github.com/nigPeter2503/Social_Pilot/pull/129) | [Stream cancellation #155](https://github.com/nigPeter2503/Social_Pilot/pull/155) is open at 111a8a86. The [offline results](sp-030-034-offline-2026-12-15.md) include additional unpublished changes. |
| M3 · Đỗ Phước Thiện · @PhuocThien06 | [Editor #118](https://github.com/nigPeter2503/Social_Pilot/pull/118), [dashboard #85](https://github.com/nigPeter2503/Social_Pilot/pull/85) at 45cb2f9f | The dashboard uses labelled sample data. Real analytics still need source verification. |
| M4 · Tô Lãng Nghị · @bob35306 | [Snapshot database v7 #119](https://github.com/nigPeter2503/Social_Pilot/pull/119), [inbox filters and offline cache #148](https://github.com/nigPeter2503/Social_Pilot/pull/148) at f740c0c1 | [Projection #127](https://github.com/nigPeter2503/Social_Pilot/pull/127) and [translations #154](https://github.com/nigPeter2503/Social_Pilot/pull/154) remain open. |

Actual hours are unavailable for each of the four members. Planned hours and commit timestamps are excluded. The three M2 reviews on [#138](https://github.com/nigPeter2503/Social_Pilot/pull/138#pullrequestreview-6337457885), [#142](https://github.com/nigPeter2503/Social_Pilot/pull/142#pullrequestreview-6337458780) and [#145](https://github.com/nigPeter2503/Social_Pilot/pull/145#pullrequestreview-6337459754) apply only to the reviewed revisions. An approval does not establish integration or acceptance.

## Reconciliation with SP-056

Snapshot: [matrix `working-2026-12-17-v9` at `9e5a6d37`](https://github.com/nigPeter2503/Social_Pilot/blob/9e5a6d37917a3c10f986711af4a782bf4050f6d5/docs/evidence/sp-056/matrix.json) from [#153](https://github.com/nigPeter2503/Social_Pilot/pull/153), with `locked=false` and `rc=null`. The denominator is the **44 required rows** (33 B and 11 N). The two optional rows, F3.N2 and F6.N1, are counted separately. The project report uses the same snapshot and denominator.

| Matrix status | Required, of 44 | Optional, of 2 | Examples or full list of blockers |
|---|---:|---:|---|
| Accepted | 0 | 0 | No accepted entries in the working matrix |
| Partial | 19 | 0 | F2.B1, F2.B2, F8.B2, F8.B4 and F8.N1 include earlier evidence |
| Blocked | 5 | 0 | F6.B3, F6.B4, F6.B5, F7.N2, F7.N3 |
| Undetermined | 20 | 2 | Includes F2.B3–B6, F8.B1, F8.B3 and F8.N2 |

No status has been promoted using a local test. For release, reconcile the locked [SP-056 matrix](https://github.com/nigPeter2503/Social_Pilot/issues/58) with the [SP-052 run](https://github.com/nigPeter2503/Social_Pilot/issues/54) on the same SHA. Record the tester, time, device, actual result and artifact for every change. Recheck video and download access with the recipient before [SP-058 packaging](https://github.com/nigPeter2503/Social_Pilot/issues/60).

## Reproduction boundaries

1. Follow the [architecture](../architecture.md) and [development setup](../development.md). Use JDK 21 and Android SDK 36. Run `gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :app:lintDebug --continue` in `android`. See the [local verification record](sp-030-034-offline-2026-12-15.md) for the failed checks.
2. Follow [M1's runbook](../sp-053-oauth-deployment-runbook.md) and the [backend environment template](../../backend/.env.example). In `backend`, run `gradlew.bat test bootJar`. Use a process environment for server credentials. For illustration, `SOCIALPILOT_OAUTH_API_BASE_URL=https://qa.example.invalid/` is intentionally unreachable. Register the actual HTTPS redirect exactly as deployed. The [previous tunnel evidence](sp-053-quick-tunnel-verification-2026-11-29.md) does not confirm a current deployment.
3. Use the Android key settings on a controlled device. Follow the [BYOK](sp-027-device-check-2026-11-23.md), [model](../ai-model-usage-contract.md) and [ledger](../ai-budget-ledger-contract.md) instructions. Keep provider keys out of the repository, logs and recordings. All three [registry entries](../../android/app/src/main/assets/ai_model_registry.json) remain blocked. Device fixtures use synthetic credentials, local images and scripted responses. No live OAuth, external post, billable generation, pricing approval or production schema upgrade is claimed.
