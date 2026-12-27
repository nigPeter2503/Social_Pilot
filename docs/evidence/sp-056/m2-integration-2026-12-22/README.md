# M2 integration and reviews · 22/12/2026

Completed the work opened by the public API/fetch input audit. The companion reply branch at `cbf4ae503632e537eed3db5efd5bfc575bff2d5a` integrates #149 + selected #151 + #163, fixes handoff/revoke and policy races, settles both manual/auto receipts with quota, and adds retirement marker/time handling. Source bases and caller contracts are in that branch's `docs/handoffs/tv4-m2-2026-12-22/README.md`.

## Executed validation

| Scope | Source | Result |
|---|---|---|
| Reply candidate | `cbf4ae50` | 985 JVM, 90 suites, zero failure/error/skip. App/test APK build and lint PASS, 0 errors/114 warnings. |
| Shared binding and regressions | Same source, API37 isolated `com.socialpilot.app.qa.tv4m2` | 14 integrated SQLite/lock cases + 17 prior store/policy/quota/race cases + 6 HTTPS loopback + seed1/recover1 = 39 instrumentation executions. Seed PID20569 → recovery20637. |
| Review #164 | `13817fc4` | 41 targeted pricing/gateway tests, lint 0 errors/113 warnings. |
| Review #165 | `1682eb4a` | 37 image service/provider/token tests, lint 0 errors/113 warnings. The separate image-test log expands the first two-test run. |
| Review #158 | `3d8095f0` | 913 JVM, lint 0 errors/113 warnings. Six Room history/cleanup cases plus seed1/recover1, PIDs19537 →19626. External init script changes only the QA applicationId; AgentTestDatabase remains test-only. |
| Corpus/protocol | Owner rubric from issue46/comment7909159580 | PASS 60 safety/56 classifier, text and40/20 split unchanged, eight smoke IDs and caps pinned, no model call or spend. |

Counts across different source trees include shared baseline tests and are not added into a unique project total. The two-process cases finish seed instrumentation before the host force-stop, then verify a different PID and retained state. They are not in-flight provider-acceptance kill tests or automatic production recovery evidence. Historical E104 remains separate and is not counted as rerun here.

An earlier #158 seed completed but the host parser missed the PID printed on the class-name line. Its diagnostic log is retained separately and excluded from the final eight executions. Only the verified19537→19626 pair is used in the receipt; the six successful history cases were not repeated for that host-parser correction.

[Session/build receipt](session-receipt.json) · [Test totals](test-summary.json) · [Reply device receipt](reply-device/device-receipt.json) · [Review158 device receipt](review158-device/receipt.json) · [APK inspection](fixture-apk-inspection.json). JUnit XML is under `junit/`; full final build and review logs are under `logs/`.

The standalone APK inspector deliberately does not infer source provenance from a checkout. The separate session receipt records the actual frozen source build and hashes of the installed/tested fixture. Its artifact is not the integrated production reply APK requested by Minh. No normal app package was overwritten, and the emulator started by this session was closed after tests.

## Review conclusions

[#163 shared binding](review-163.md), [#164 text usage](review-164.md), [#165 image usage](review-165.md), [#158 attempt history](review-158.md) were reviewed locally for correctness against pinned heads. No new blocking defect was identified in the stated offline scope of #164/#165/SP-034; existing release/migration findings remain open. The downstream #149/#151 integration gaps were corrected on the separate reply branch. No review/approval/comment was submitted to GitHub from the flagged account.

## Owner evidence received

[Owner delta](owner-qa-delta.json) distinguishes M2's reported 924-JVM/fixture results from this session's reruns and Thiện's QA-round1 API23 install/upgrade from the Samsung APK. [Source receipts](owner-inputs.json) preserve author, URL, timestamps and normalized body hashes. [API snapshot](api-snapshot.json) and [input audit](input-audit.md) are the pre-execution discovery record. Do not ask again for labels/smoke IDs, all QA-round1 metadata, or the TV4 contribution already acknowledged in #156.

The frozen matrix/index retain 44 required + two optional, accepted0, rc=null, unlocked. No owner QA result has been promoted to RC acceptance, and no actual hours or video/signoff has been invented.

## Still blocked

Production migration order remains v9/#166 → agent → alt text → shared reply → Goal → Weekly. Device key provisioning, current authority/grants/source-content-tone, durable backend-UTC clock and ChannelRepository lock/lifecycle injection are not registered here. Full claim/private-quota purge and provider reconciliation after marker TTL remain owner decisions; retained uncertain claims still deny resend. Missing/expired markers do not authorize a new send. Goal/report source and common-RC gates remain in the master plan.

The isolated candidate schema requires SqlReplyStore, SqlQuotaStore, SqlAutoReplyConfig and SqlAutoReplyAdmission DDL plus ReplyBinding.MARKERS, as in SharedReplyBindingDeviceTest. That setup is a test database, not a migration to apply to existing user data.

## Send to Minh / Đạt

Use the new combined ZIP and its top-level README. `reply-m2` targets a **new review branch**; `evidence` includes the two older unpushed commits and targets `docs/sp-056-working-evidence`. Each subfolder has its own manifest, bundle and ordered patches. Verify/import locally, review diffs, then push normally with the recipient's own authorized account. Do not force existing PR branches. New-commit CI remains unverified until that publication.
