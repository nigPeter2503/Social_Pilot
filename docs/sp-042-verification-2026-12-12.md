> Readiness hiện hành: [review code / live acceptance tách riêng](sp-042-review-readiness-2026-12-12.md). Đã chạy lại 46 API23/36 executions trên source 4e1ff9d; 805 JVM và bốn tác vụ Gradle đạt. Các số và capture phía dưới giữ nguồn lịch sử.

# SP-042 — review packet, 12/12/2026

Local implementation and fixture verification complete; **real acceptance pending**. Owner Nghị, Issue44 (F6.B1/F9.B2), branch feat/sp-042-unified-comment-inbox. Integrated main **45cb2f9f045330fcfe3a1b2dd9f5cd430c665ae1**, production v7. Preserved16 candidate files outside repo with SHA-256; checkpoint829f73b, integration99f736e then24e1547. No schema/migration/shared-container change relative to main. SP-045 stays completed; SP-046/PR127 remains separate.

Exact tested content/APK hashes: [source/APK manifest](evidence/sp-042/2026-12-12/source-apk-manifest.json); [results/limits](evidence/sp-042/2026-12-12/results.json). Publication commit must match this content manifest. APKs are local only, not committed; signer certificate SHA256 f51587a94475ef68f9be08d490ac03f16a8aad1d85a469ec9aaa8141b4b3332d. Date zone Asia/Saigon.

Implemented scoped read-only discovery/projection, dedup with parent conflict rejection, channel/post/handled filters, local labels and fallback, process-persistent filter preferences + SavedStateHandle, Room/Channel/connectivity observation, generation guards, explicit cache reload versus provider refresh, cancellation of own coordinator listeners and current-scope selected-comment/context/capability readback. Reattach never refreshes provider. A failed ownership read hides possibly retired rows while leaving disk cache intact. Permission/reauth/offline/no-cache/partial/freshness and attempt/complete time are per query. UI does not write handled or offer reply.

| Verification | Expected | Actual / source |
|---|---|---|
| Required Gradle tasks, JDK21/SDK/cache already installed, offline | app/JVM/lint/test APK green | PASS; [build](evidence/sp-042/2026-12-12/build.txt), 795 JVM /56 suites, 0 failure/error/skip, 13 inbox tests; lint0 errors/73 warnings. Read Gradle task output for executed versus cached tasks. |
| API23 and API36, independent SP042_QA AVDs / com.socialpilot.app.sp042qa | source-specific UI/Room/lifecycle/normal production v7 binding | Per API18 default-runner suite +2 seed +2 resume +1 Worker cancellation with FixtureApp =23 executions; 46 total. No phase stubs counted in default suite. |
| VI and EN |8 repository states, auth/permission/network errors, read-loading/read-error, cached rows retained | Both locale renderer tests PASS per API, MO_PHONG only. Controls and rows can scroll; view captures are supplemental, not full accessibility/large-font approval. |
| Identity / overlap | same native ID in different platform/channel/revision stays separate; same scoped query overlap dedups; conflicting known parent fails closed |9 projection JVM tests PASS; existing coordinator MockWebServer tests cover page overlap/retry/offline/sync metadata. |
| Refresh ownership | duplicate query definitions attach once; cancel rejects late callback and preserves other consumer |4 inbox refresh listener tests PASS; normal port delegates to AppContainer.comments().refresh. Real refresh NOT_RUN. |
| Lifecycle | saved filter survives recreation/PID; stopped queued callback cannot replace current state; Channel invalidation clears old scope | instrumentation PASS on both APIs; invalidation input is simulated event, not proof of every real disconnect UI race. Real Room cleanup regression keeps B/new revision. |

| Query/filter (MO_PHONG Room fixture) | Expected IDs | Actual |
|---|---|---|
| ALL channels/posts, ALL | FACEBOOK:other, FACEBOOK:same, INSTAGRAM:other, INSTAGRAM:same | exact match |
| ALL channels/posts, HANDLED | FACEBOOK:same, INSTAGRAM:same | exact match |
| ALL channels/posts, UNHANDLED | FACEBOOK:other, INSTAGRAM:other | exact match |
| IG + local-fixture-ig, ALL | INSTAGRAM:other, INSTAGRAM:same | exact match |
| IG + local-fixture-ig, HANDLED | INSTAGRAM:same | exact match |
| IG + local-fixture-ig, UNHANDLED | INSTAGRAM:other | exact match |
| Restart offline, new PID | same4 IDs, lastCompleteSyncAt123, lastAttemptAt200; persisted UNHANDLED/channel/post filter | exact readback on both APIs; timestamps are explicitly synthetic, not modified real timestamps |
| Clean FB revision1 | IG:other, IG:same remain | exact match |

Room rows are in named **sp042-mo-phong-cache** databases, never production history; renderer fixtures remain in memory. Query options are unfiltered, preserve empty selection and are recreated from current cache/root labels. Real spinner filter→ID reconciliation is still pending because the audited installs have no comment cache.

Offline read-only inventory on a new independent disk copy (removed after audit): primary package DBv7 has0 channels/posts/queries/comments; manualqa DBv6 has2 channels,1 FB post and0 queries/comments, capability arrays empty. [Primary](evidence/sp-042/2026-12-12/cache-inventory.json) · [manualqa](evidence/sp-042/2026-12-12/cache-inventory-manualqa.json). Original AVD hash/size/mtime all match; SP045/046 clones were not modified or booted. Only sanitized IDs/counts/sync metadata were retained; temporary raw DBs deleted. Proxy denies all forwarding; [host audit](evidence/sp-042/2026-12-12/cache-host-audit.json) is a point-in-time loopback snapshot, not a complete packet capture. No live phase/OAuth/provider refresh was run, task Meta budget0 GET/0 write.

| Acceptance gate | Result | Remaining / owner |
|---|---|---|
| Issue44: real comments +filters | NOT_MET_API_THAT; fixture projection/Room passed | Current scoped cache/grant and two real threads, real filter→ID comparison / Nghị+Minh SP-041/022 |
| Issue44: offline/restart/cache/sync/VI–EN | PARTIAL: fixture lifecycle/Room/locale passed | Two API_THAT threads/sync times after new PID / Nghị SP-042 |
| W4–5 F6.B1 | NOT_MET_API_THAT | Real scope/filter and repeated refresh0 duplicates / Nghị, separate approved GET phases |
| W4–5 F9.B2 | NOT_MET_API_THAT | Real cache unavailable on audited target namespaces / Nghị+Minh |
| W4–5 states in VI/EN | PASS_MO_PHONG at test level; review pending | Thiện/SP-051 consumer/visual/accessibility review; no ACK claimed |

[Locked GET proposal](sp-042-get-proposal-2026-12-12.md) is **not authorization** and has missing local roots/grant gates; unknown pagination remains separately locked. [Selected-comment handoff](handoffs/sp-042-selected-comment.md) names the actual public API and revalidation obligations. Minh/SP-052 receives this packet when asked; no review request/comment was sent. Two real approvals and exact-head green CI are required later. Do not mark Issue44/Project Done or merge from this packet.

[Iterations](evidence/sp-042/2026-12-12/iterations.json) records initial NewApi/wrong-runner/capture/clone failures. Historical755JVM/v6 candidate receipts remain history, not current results. Full migration matrix/large-font manual audit/live2threads/real refresh/restart are NOT_RUN on this source. No schema change requires a new slot from Đạt in this implementation.

Offline preflight follow-up: [new gate/preflight packet](sp-042-offline-preflight-2026-12-12.md) records805JVM/57suites and1 offline diagnostic execution on new QA-only source; earlier46 UI/Room checks above remain pinned to their original source. Both current credentials decrypt, but token expiry unknown/capability unverified/root absent keep live blocked. No GET or write.
