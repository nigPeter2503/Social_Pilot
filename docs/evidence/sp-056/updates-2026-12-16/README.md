# SP056 · main integration and independent branch review · 16/12/2026

Main 6e84da91945ee21a90299cda7a44044a604747b1 incorporates #86/#138/#142/#140/#145/#139/#155. The [main capture](main-integration.json) preserves the distinction between merge date and test baseline; SP057 still needs common-RC inputs. Earlier QA5937fa6 and all historical entries remain valid only for their own source.

## New local checks

All four Android tasks (assembleDebug, testDebugUnitTest, lintDebug, assembleDebugAndroidTest) passed for each source below. Counts are separate branch runs; never add them into one integrated acceptance result. Full JVM fail/error/skip are0. These local source commits are pinned in [sync-checks.json](sync-checks.json); final PR153 documentation commits share its checked Android tree. CI on final publication heads is reported on the PRs separately.

|PR|Execution source|JVM tests/suites|Lint errors/warnings|
|---|---|---|---|
|127|`00ac446b`|906 / 72|0/74|
|149|`50e6fab3`|851 / 64|0/74|
|150|`f13257fe`|861 / 64|0/74|
|151|`ef9ee9b9`|838 / 62|0/74|
|152|`c6e39ead`|858 / 64|0/74|
|153|`0a650dc6`|832 / 61|0/74|

PR127 source 00ac446b07c47f0d39376b646c0610600a8c3a2e: API23/36 each46 ordinary tests passed, plus3 separate restart pairs (6 invocations/API, each1 test). The pairs cover frozen request/plan and cached projection after process death with PID assertions. QA appId is sp046v8qa, providers are synthetic and historical filtered API data are replayed offline. This is not a new Meta collection, numeric0.2 runtime, or device test of each of the other five branches.

## Independent review before this sync

[Independent review capture](independent-review.json) pins PR146 ee807456 and PR1574cb73ca4, including approval URLs and raw-log hashes retained locally. PR146:810 JVM, API23 24/24; API36 23/24 with a pre-existing viewport/scroll Espresso failure, while7 profile cases pass. The same original case fails on a control editor without PR146; a scroll-only probe passes the original version/approval assertions. Do not report API36 full24PASS.

PR157:838 JVM,11 ordinary cases per API23/36 and separate seed/recover with changed PIDs. Two extra JVM probes pass without adding their count to838: backup partial requestId/attempt and restore with no new reservation/dispatch. [Probe patch](fallback-checkpoint-probe.patch) applies to the source test harness at the reviewed commit and is not production code. The initial missing local okhttp-tls cache failure is retained and the complete rerun passed. This PR157 source does NOT include the subsequently merged fix155; it cannot be used as a test of main6e84 or the six current branches. Room/ledger fixtures do not establish production durable recovery or paid provider behavior.

## Acceptance and remaining inputs

Keep44 commitments+2 Optional;0 accepted,19partial,20undetermined,5blocked; locked=false,rc=null,video NOT_RECORDED. These captures are associations and QA evidence, not new owner acceptance. Need Dat persistence/schema/CAS/retention/claim decisions; Minh account/parent/rights/UNKNOWN proof and two real report periods; Thien concrete VI/EN report templates. For final acceptance need common Android/backend RC, external HTTPS/callback, matching APK/hash/signer, SP052 integrated results, owner receipts, SP057 sync and SP058 manifest/video opened by recipient. Existing count/context/readback ACKs need not be requested again.
