# Runtime binding / APK gate · 21/12/2026

Status: BLOCKED. No production binding changed and no new integrated APK built. E104 is fixture evidence, OAuth QA 72c31abe is a separate installed artifact. Neither is reply-integrated-ready. No Meta POST or AI call is authorized in this handoff; next Samsung step is preflight only.

## Trace and concrete contracts

Paths below are under `android/app/src/main/java/com/socialpilot/app/`.

| Connection / caller and interface | Existing implementation | Required contract / owner deliverable | Work possible now |
|---|---|---|---|
| Inbox selection → `SelectedCommentContext.Authority.current(Facts)`; `ui/inbox/InboxViewModel` | `data/repository/commentai/SelectedCommentContext.resolve` checks scope, provenance, ROOT and exact observed Facts; AppContainer returns null | Đạt: identify authoritative producer/version contract and release base. Minh: current capability/account/revision and dedicated QA ROOT on the eventual APK. Nghị must bind confirmed source/content/tone versions, never infer them from timestamps | Trace complete; keep null until real producer contract exists |
| Context → draft → approval: `ReplyDraftAccess`; `DurableReplyComposer` | `SqlReplyDraftAccess`, `data/local/reply/SqlReplyStore` CAS save/approve; AppContainer unavailable | Đạt: release SHA, schema version, migration slot/order, receipt migration and key-backed Protector ownership/rotation | Candidate exists and E104 covers it; no candidate DDL installed into production |
| Approval → claim/quota: `SqlReplyDraftAccess.sender` → `CandidateReplyDispatcher` | Approved text/version/generation checked; durable claim then dispatch fence | Đạt: shared identity namespace/key, same-transaction Reservation, quota settlement protocol, scope lock shared with disconnect | Do not invent namespace, key, quota reservation or a separate lock |
| Dispatcher → transport | `MetaManualReplyTransport`, one attempt, current `Authority` grant, context-key check | Minh: exact-APK current capability preflight; Đạt: authoritative grant resolver/lock contract; Nghị binds separate current read/send access | HTTP implementation already complete; static GET receipts do not constitute runtime grant resolver |
| Transport → receipt → Reader | `SqlReplyStore.confirm` atomic SUCCESS/receipt; `ReplyReadbackVerifier` + `MetaReplyReader` | Đạt: production receipt schema and lifecycle; Nghị: current read authority binding | Preserve accepted/verified distinction; mismatch/unavailable never resend |
| Receipt → UI / recovery / cleanup | `InboxViewModel`, `ReplySendAccess.restored`; store `interruptPending` and cleanup ports | Đạt: startup interruption/settlement owner, stable identity/trusted clock, prune/TTL and disconnect ordering using same lock; Thiện: common APK UI/upgrade receipts | E104 explicitly invokes recovery in fixture; not automatic production recovery. Keep dependent features unavailable |

No independent runtime connection has all its production contracts confirmed in the repository or latest inputs. Binding the existing HTTP adapters alone would bypass the unresolved durable authority/claim/lifecycle boundary.

## Received inputs (Minh-reported, independently read on GitHub this session)

- #127 comment 7900083858: six successful GETs, ownership/read, follower=1 each; Authority.current remains BLOCKED.
- #149 comments 7900578437 / 7900681255: ROOT belongs to each target post; OAuth APK metadata received; exact integrated APK requested; app REPLY_COMMENT UNVERIFIED/NOT_CHECKED.
- Samsung FB channel `fadff296-a0d7-456c-b67f-4e37fa6347c1` r2; IG `998a2ea0-b264-42af-a59d-bbaabcf077c6` r1. Historical SP-045 scope differs.
- #150 comment 7900126903: follower PROVIDED; FOLLOWER_LEVEL/FOLLOWER_COUNT GAUGE/LATEST COUNT proposed; baseline MISSING/current BLOCKED, DELTA MISSING. Minh chooses channel/period/baseline; Đạt delivers producer provenance/sample contract.
- #152 comment 7900185273: demo/report/AI/delete-on-disconnect consent received. P1 [30/11,07/12) dataset MISSING; P2 [07/12,14/12) weekly coverage MISSING, Asia/Ho_Chi_Minh. GET21/12 lies outside both. No invented sample IDs or historical scope stitching.
- Thiện still supplies install/upgrade/OAuth logs, common APK UI/Goal progressExact, second-device/signoff/video; do not request OAuth APK metadata again.

## APK inspection tool

Run `tools/Inspect-ReplyApk.ps1 -Apk <APK> -BuildTools <SDK/build-tools/version> -Output <manifest.json> -Kind instrumentation-fixture` (or oauth-qa/reply-candidate). Optional `-ArtifactUrl` records the actual accessible artifact link.

The tool verifies signature with apksigner, reads package/version from APK with aapt, cross-checks Gradle output metadata, hashes the APK before/after, and records all signer certificates. Variant comes from adjacent Gradle metadata. It deliberately emits androidSourceSha=null/sourceArtifactBinding=UNVERIFIED for existing artifacts: inspecting a checkout cannot prove what built an APK. inspectedSourceHead is a full SHA of the inspected checkout only. A future release handoff must add a clean build receipt tying source SHA/tree/build command/toolchain to the exact hash/artifact before readiness can change. Tool status stays BLOCKED pending runtime gate review.

Compare signer with OAuth Samsung signer `8b7c167fd4bc1dc8e62402f86dad03e0308d6c8840a5dda681d9ac6c4b1a17cc`; application ID and signer differences require explicit install-path assessment preserving existing data/connections. No installation or data deletion was performed.

New validation: actual existing fixture APK metadata/signature/hash inspected; this is not a fresh Android build or device run. Reused E104: 23 instrumentation PASS including 7 new, one intentionally interrupted seed excluded; build/lint 0 errors/114 warnings. JVM967 belongs to E103. See #153 for receipt.
