# SP-045 continuation · 10/12/2026

Owner: Tô Lãng Nghị (TV4). Scope: Facebook Page and Instagram Professional only.
Issue: [#47](https://github.com/nigPeter2503/Social_Pilot/issues/47).
Publication head and exact-head CI readback are kept in the workspace `SP045-SP046-PUBLICATION-2026-12-09.json` receipt; earlier CI is not evidence for this source.

## Issue #47 acceptance

| Criterion | Evidence on this source | Remaining |
| --- | --- | --- |
| Two real times and source/definition per metric | The six authorized follower GETs on source `076a16f` produced two distinct Room collections per Page/Professional Channel, with `followers_count`, GAUGE, v27.0, collection IDs and readback. The current continuation changes owner import and its Channel transaction, not follower mapping. | POST `IG_REACH` verify/T1/T2 on this source is NOT_RUN. Historical follower clone data was discarded and is not in the integrated app. |
| Missing/permission/gap, account reconciliation, reach separate from impression | JVM and Room fixture tests cover zero, null/gap, last-good, 401/429 and exact ownership. IG reach maps to `REACH_COUNT` lifetime; IG/FB impressions without verified mapping remain unavailable. | Real-provider POST failure/permission evidence is NOT_RUN. Do not infer media type from a metric GET. |
| Dedup, finite backoff, delete hook, migration/platform reconciliation | Existing production v7/6→7 code and focused Room/worker tests cover stable collection IDs, retry, A/B Channel, retention and delete. Schema validator: 14 v6 roots, 18 v7 tables, exports 1–6 unchanged. | API 23/36 on this source NOT_RUN: only API 37 image is installed. Main is still v6; integration/review/merge pending. |

## Code and local checks

`InstagramPostOwnershipAccess` accepts only a connected current Instagram Professional grant, exact media ID and v27.0 credential. Graph returns exact media and owner IDs before import. The final complete grant check and root write now share one Room transaction, so a different ChannelRepository/process cannot commit a grant rotation between them. Ownership grants neither `READ_COMMENTS` nor `READ_POST_METRICS`. The new device fixture checks a durable root, wrong owner and a grant rotation during GET with zero rows after rejection.

`postPrepare` inventories the existing database before opening the production v7 builder. The isolated runner avoids `SocialPilotApplication` and disk WorkManager. The owner/live harness still requires an exact URL, positive budget, host arm and zero redirects/retries. No provider request was sent in this continuation.

- Gradle: `:app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest` PASS. JVM **774/774**, 53 suites, 0 failure/error/skip; lint **0 errors/74 warnings**.
- Fixture validators: Facebook **55 checks**, Instagram fixture/API, Draft and production schema PASS. All are FAKE/MO_PHONG.
- API 37 isolated owner test: **3/3 PASS** on the default-package test AVD with fixture HTTP; [log](evidence/sp-045/continuation-2026-12-10/owner-api37.txt).
- API 37 comment tests with their required `CommentDeviceRunner`: **10/10 PASS**; [log](evidence/sp-045/continuation-2026-12-10/comment-api37.txt).
- The first combined device run was **75/76** because one comment test requires `CommentDeviceRunner`, not `MetricLiveRunner`. It is not counted as a PASS run. A separate clean metric-only run is recorded in [focused log](evidence/sp-045/continuation-2026-12-10/focused-clean-api37.txt) once complete.
- API 23/36, current-install `manualqa` package, live Meta POST and full UI: **NOT_RUN**. The Android host only has an API 37 image. A new empty test AVD cannot prove the current-install credential or post root.

The first API 37 owner run had an assertion error: after grant rotation, lookup under the old scope correctly returns `SCOPE_MISMATCH`. The corrected test queries `published_posts` directly and proves zero rows. This failed iteration is excluded from PASS counts. An earlier normal-runner attempt was killed while the fresh Play Store AVD booted; it also counts zero tests.

## Live gate and proposed budget (not approved)

The prior owner GET allowance of 1/1 was exhausted on a stopped read-only clone. That clone's local PublishedPost UUID is not in the original `com.socialpilot.app.manualqa` installation. The earlier 3 insights GET allowance is not transferred to this proposal. Current new Meta budget: **0**.

One continuous clone must retain the same Room root across owner import → POST verify → T1 → T2 → offline/restart readback. Before any GET, perform 0-GET preflight of the exact `manualqa` APK/test APK hashes, v6→v7 migration, Channel/account/revision/v27.0/credential expiry/scopes, zero pending publish jobs, current grant, local post rows, in-memory WorkManager, and Room readback. The host gate must actually receive a controlled Android proxy connection and fail closed with the gate shut; the previous owner session did not prove this. Stop on any mismatch, proxy failure, abnormal counter or owner/permission rejection.

| Phase | Exact method/URL | Maximum GET | Expected output |
| --- | --- | ---: | --- |
| Owner import | `GET https://graph.facebook.com/v27.0/18111630677338097?fields=id%2Cowner%7Bid%7D` | 1 | Exact media/owner, new local root in the same persistent clone; no metric grant. |
| POST capability verify | `GET https://graph.facebook.com/v27.0/18111630677338097/insights?metric=reach` | 1 | Durable exact-target journal only, no sample/attempt/T1. |
| T1 | Same IG reach URL | 1 | First real `REACH_COUNT` lifetime collection, or null/gap with reason. |
| T2 | Same IG reach URL at a later real time | 1 | Second independent collection, then offline/restart Room readback of both IDs. |

**Total proposed: 4 GET, 0 approved, 0 used.** No request is permitted until a fresh approval for these endpoints/budgets and a passing host gate. A failed owner or verify stops later phases and retains diagnostic evidence without minting `AVAILABLE`. Media remains `UNVERIFIED_CALLER_INPUT` because the metric GET does not independently classify IMAGE/VIDEO/CAROUSEL.

## Publication and review boundary

`channels.capabilitiesJson` stores a v1 envelope once a POST decision/journal exists. This source reads legacy arrays and the envelope; an older binary cannot read the envelope after upgrade. Channel/OAuth consumer review and two approvals from members other than the author are required. PR #119 is open; prior review comments and CI on its old head do not approve this source. Do not merge, close Issue #47 or mark Done before live acceptance, two approvals, green exact-head CI and tracker update. SP-046 production 7→8 waits for the exact SHA of merged main v7.
