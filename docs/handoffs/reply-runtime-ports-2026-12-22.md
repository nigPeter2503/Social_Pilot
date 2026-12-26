# Reply runtime ports and owner decisions

## Continuation, 26 December 2026

The inventory and proposals below retain their original 22 December source/date meaning.
K1 alias/continuity, L1 lock order and T1 deletion/quota order were accepted by Đạt in
the 25 December review of #167; they are no longer requests to redesign those decisions.
Main now contains v11 at `5937170f0559de1a9cea0ec925ec21c55da8b301`.

L1 is implemented in this continuation: prepare credentials outside scopeLock/Room,
DAO-only authority in the same DB, final ticket + DISPATCHING + nonblocking enqueue
inside the shared lock, HTTP/readback wait outside, and settlement by ticket/CAS.
ChannelRepository's RetiredWork must expose that same lock before reply is installed;
authority mutation itself takes the lock before its transaction, not just the later
cleanup hook. Existing constructors remain unbound and production reply stays unavailable.
See [red/green evidence](../evidence/sp-043/shared-l1-2026-12-26/README.md).

The current-authority/grants/lifecycle/source inputs and approved UTC origin/route/TLS/
freshness plus reconciliation after restore/TTL are still required. This patch does
not configure production, allocate v12, apply the full T1 purge or enable auto/live.

Status: IMPLEMENTED_PORTS / PROPOSED_COMPOSITION, not production release. Based on
M2 `cbf4ae503632e537eed3db5efd5bfc575bff2d5a`, #149 `890f8cc92042c255b4d1f76cbf222d8f9a51c53f`,
#151 `a75db5f2bce25cf5343d7d69518bc99cef0564a7`, main `9086b14e5f4be1a9451906d341fda60a2876e315`.
This continuation updates the existing author branch/#167. No second stack PR, schema slot or feature enablement.

## Inventory, with source at the start of this continuation

Paths in the first eight rows are under `android/app/src/main/java/com/socialpilot/app/` at M2 above.
Existing results are not new executions of this patch.

| Production stage | Existing / Done | Missing implementation | Missing external decision/runtime |
|---|---|---|---|
| Startup/composition | `core/AppContainer.java:64–66` still unavailable drafts/sender and null authority; `data/local/AppDatabase.java` still released schema only | Production singleton composition and recovery hook after approved contracts | Đạt release base/export/slot; Minh current authority. Do not replace null with permissive authority |
| Key | `data/local/reply/ReplyBinding.java` accepts a stable SecretKey, uses standard HMAC; `data/security/KeystoreRecordCipher.java` is the existing Keystore pattern | New `ReplyKeyLifecycle` + `AndroidReplyKeyStore` implement explicit provision, read-only lookup, continuity journal, no replacement | Đạt/Minh approve alias, namespace, first-install proof, backup/restore/rotation ownership |
| Clock | `ReplyStores.pruneMarkers` rejects null/rollback; `ReplyBinding.ZONE` is Asia/Ho_Chi_Minh | New `data/remote/social/BackendReplyClock.java` validates fresh response through transport and durable high-water ports | Minh backend HTTPS origin/route/auth/freshness; Đạt durable high-water binding. No endpoint found in inspected backend source/contracts |
| Authority/context → draft/approval | `data/repository/commentai/SelectedCommentContext.java`, `data/local/reply/SqlReplyStore.java` have scoped approval/generation/stamp checks | Real authority/context producer and composer binding | Minh grants/ROOT/account/revision/source; existing tone/FAQ already received |
| Shared claim/quota → handoff | `ReplyStores`, `SqlAutoReplyAdmission`, `SqlAutoReplyConfig`, `SqlQuotaStore` already share database/scopeLock and atomic final gates | Production construction from the approved shared connection | Đạt shared namespace/config/slot; no new lock in AppContainer |
| Receipt/readback → UI | `ReplyStores.settleDispatched`, `CandidateReplyDispatcher`, `ReplyReadbackVerifier`, Inbox composer already present | Actual scoped readback/transport injection on release APK | Minh right to reply/read exact target; Thiện integrated UI QA; callback replyId/settlement not reimplemented |
| Recovery/disconnect | `ReplyStores.recover/retire` + `data/repository/ChannelRepository.java` existing retirement hook; `ChannelRepository` currently uses local time and has its own monitor | Transactional first-disconnect journal and a bridge using the same ReplyStores, after lock-order/DDL approval | Minh lifecycle bridge/UTC; Đạt shared transaction ordering. Existing local time must not become trusted reply UTC |
| TTL/reconciliation | M2 first marker timestamp INSERT OR IGNORE; monotonic prune guard; missing history never proves NEVER_SENT | Full purge/reconcile protocol below is proposed, deliberately not applied | Minh privacy/history proof; Đạt FK/order/private quota retention |
| Analytics/Goal/report | #127 `f111db19`: SqlObservedStore/ObservedInputReferenceMapper; #150 `f9b60522`: Sp046GoalSourceMapper/GoalReadEnvelope/calculator/CAS; #152 `276f78ed`: frozen source/validator/citation/VI–EN/template | No new independent mapper gap established; reuse existing input packets | Actual source/definition/grant/quality, Goal choice and P1/P2 coverage; do not duplicate validators or query adapters |
| APK/QA | `tools/Inspect-ReplyApk.ps1` exists at M2; #153 `ce7885b7` contains QA72c31abe and previous worksheet/storyboard | New build/source receipt for this candidate only | Production release/binding before Nghị production build → Minh preflight → integrated QA/common RC |

## Dedicated key: implemented, not configured in AppContainer

Use `ReplyKeyLifecycle(new AndroidReplyKeyStore(ownerApprovedAlias, dedicatedContinuityPreferences))`.
Both key and preferences are installation scoped. Existing `backup_rules.xml` and
`data_extraction_rules.xml` exclude all shared preferences/database/files. No backup setting changed.
Call lookup on startup; **never** use provision as fallback after MISSING/CONTINUITY_LOST/UNAVAILABLE.
The caller must consider existing DB/markers/import/restore evidence when setting expectedContinuity.
Absence of preferences alone is not first-install proof. Application data clearing, reinstall, restore
or a changed alias requires external reconciliation, even if a new key could technically be generated.

Provision writes PROVISIONING durably before generating a non-exportable 256-bit Android Keystore
HmacSHA256 key. READY is committed after creation. A crash before generation does not retry generation;
a crash after creation can explicitly finish the journal for the same key. Lookup during this window
stays unavailable. No deletion/rotation API, secret logging or key export. Process-wide serialization
assumes the normal single app process; a multiprocess service must not provision independently.
`AVAILABLE` proves local lookup continuity, not current authority or continuity with a restored foreign DB.

Proposal K1: alias `socialpilot.reply.action.v1`, continuity preferences `reply_key_continuity_v1`,
shared namespace equal to the authoritative production source namespace, one alias across manual/auto
and reconnects; never include channel revision/config in alias. These are **unapproved values** and not
production defaults. Đạt owns configuration/release, Minh approves continuity/reconciliation rules.
Rotation proposal: disabled while any history may be unresolved; future explicit protocol must migrate
or externally reconcile old identities, never make old actions new. No rotation patch in this delta.

## UTC transport contract proposal C1

No deployed route is asserted. Suggested backend route for review: `GET /api/runtime/utc?requestId=<UUID>`
on the release owner's configured SocialPilot HTTPS origin, ordinary platform certificate/hostname
validation, redirects disabled, Cache-Control no-store on request and response. No arbitrary HTTPS Date.
Authentication, exact base URL and timeout/freshness bound remain Minh's decision. The transport rejects
HTTP errors, cross-origin redirects, cached responses, malformed/duplicate JSON keys and wrong types.

Proposed response body:

```json
{"contract":"reply-utc/1-proposal","requestId":"<echo this request UUID>","utc":"<backend UTC ISO-8601 instant>"}
```

`utc` is sampled on the backend for this request; never accepted from request input or proxy Date.
Transport parses to `Reading` only after validating the contract. Client uses a fresh UUID, validates
contract/echo/nonnegative instant, rejects rollback relative to durable high-water, commits high-water
before exposing a reading, and returns null time on every failure. No cached current-time fallback or
extrapolation from machine time. A reading is scoped to that refresh; do not retain it for later sends.
`VERIFIED` is conditional on the injected approved transport, not proof of a deployed/authorized runtime.
HighWater must be one shared, durable, backup-excluded store; missing after suspected restore is an error,
not an empty first install. Factory owns one clock instance, with bounded request duration/freshness
specified by Minh before wiring; these ports do not themselves implement HTTP or schedule quota work.

Review/build trigger: Minh approves C1 or returns exact existing DTO/route/error policy; Nghị implements
the approved HTTP transport + loopback TLS/timeout/duplicate-body tests, Đạt supplies/reviews durable
high-water adapter with release storage. No backend change or deploy is performed by this patch.

## Composition/startup/lifecycle patch specification L1 (not enabled)

Factory inputs: one released SupportSQLiteDatabase, existing key result, current scoped reply/quota
authorities, lifecycle journal port, approved UTC transport/high-water, generation, transport/readback.
Create exactly **one** `ReplyStores(db,key,replyAuthority,quotaAuthority)`. Derive manual dispatcher,
autoConfigs/autoGate/executor and disconnect/recovery from this instance's `binding.scopeLock`.
Do not create another ReplyBinding or lock in AppContainer or use a second connection for settlement.
On open: block dispatch; lookup key; reconcile interrupted journal; `stores.recover(deadGeneration)`;
check current revision/grant/parent/source and trusted UTC; then expose manual access only for the
approved runtime. Auto remains OFF until all independent evaluation/consent/QA gates are met.

Proposed journal DDL, **not registered and no Room version assigned**:

```sql
CREATE TABLE reply_cleanup_pending (
  channelId TEXT NOT NULL,
  throughRevision INTEGER NOT NULL CHECK(throughRevision >= 0),
  firstDisconnectUtcMs INTEGER CHECK(firstDisconnectUtcMs >= 0),
  phase TEXT NOT NULL CHECK(phase IN ('INVALIDATED','CONTENT_PENDING','TTL_PENDING','RECONCILE_REQUIRED')),
  PRIMARY KEY(channelId, throughRevision)
);
```

Use the original disconnect event, never a reconnect timestamp. If trusted UTC was unavailable then,
leave firstDisconnectUtcMs null; a later refresh cannot reconstruct the historical instant. Proposal:
await backend-attested original event, otherwise permit privacy deletion but block time-based prune and
all resend until reconciliation. Owner must explicitly approve this handling of untimed events.
Repeated disconnect/reconnect never replaces an existing non-null firstDisconnectUtcMs.

Disconnect sequence: commit current revision invalidation and pending journal before external work;
serialize final handoff and invalidation under the same binding lock; cancel workers/tickets; use existing
`stores.retire(channel,throughRevision,originalDisconnect,gate)` for candidate retirement. Missing time or
rollback passes no trusted timestamp, keeps pending and does not prevent disconnect. Retry at startup
and approved cleanup work; callbacks continue checking active revision even after marker purge.
`retire` returning true only covers its current candidate tables, not the full cleanup specification.

Lock-order proposal: channel lifecycle monitor → reply binding scopeLock → shared DB transaction,
with no authority callback reacquiring the channel monitor from inside the reverse path. Current
ChannelRepository and reply final gates need an owner-reviewed bridge to avoid inversion. Minh/Đạt
must confirm one transaction/lock order before production connection; do not wire by nesting arbitrary
callbacks. Test concurrent revoke/manual/auto/reconnect and dead-process recovery on the same DB.

## Full post-TTL purge proposal T1 (owner decision; no automatic execution)

1. Immediately invalidate A≤r; keep B and A/r+1. Delete covered content, approvals, source/prompt/output,
   readback payloads and attributable report/Goal/observed refs before raw data, as permitted by FK order.
   Missing clock cannot delay revision invalidation. Existing candidate private metadata may remain
   pending; minimizing it immediately needs the approved separation below.
2. Within the maximum 30 days from the **first** disconnect, retain only approved keyed anti-duplicate
   marker/terminal state and minimum non-content settlement linkage. Do not retain full receipt text,
   canonical account/comment/post identity, FAQ, prompt or draft just to satisfy a FK. Existing
   `reply_claims`, `quota_reservations`, `quota_buckets`, receipt/attempt FKs need Đạt's separation review.
3. At `now >= firstDisconnect + 30*86400s`, using two durable monotonic backend UTC observations,
   atomically invalidate again; delete dependent receipt/attempt/approval refs, private reservations,
   claims and markers in FK-safe order; finish that journal only after all listed tables and files are
   checked. Exact private-quota DDL/order must follow reviewed FeatureSql schema. Marker prune alone
   never means full purge succeeded. SQL failure rolls back and leaves pending for startup retry.
4. Deletion is **not** quota settlement/refund: UNKNOWN/UNCERTAIN is never changed to definitely-not-sent.
   Proposal after privacy purge: no local retry authorization; every later attempt requires a new
   authoritative history/reconciliation receipt. Where the provider cannot prove non-delivery, stay
   blocked. Do not invent persistent personal blocking records past TTL to bypass deletion policy.
   Retain only truly unlinked aggregate AI spend under its separate approved policy; any attributable
   reply quota/hold needs explicit retention approval, or sends remain unavailable after purge.
   Proposed order for terminal actions: auto_reply_attempts → reply_receipts/reply_attempt_payload →
   quota_reservations → reply_claims → reply_attempts → reply_approvals/reply_drafts and scoped config →
   retired_reply_markers. Enumerate terminal action IDs before scoped drafts are deleted; existing
   retirement removes draft linkage, so a reviewed non-content linkage/journal is needed for later purge.
   A quota_buckets row is account/day scoped and may be shared with A/r+1; never delete it by channel/r
   or subtract UNKNOWN as a refund. Đạt must specify safe aggregate retention/deletion before enabling.
5. Before the next send, recheck scope/grant/revision/parent and strong provider history evidence plus
   user confirmation where required. Empty page, missing local row/replyId, timeout and elapsed TTL
   cannot authorize retry. Readback/reconciliation calls require their own permitted scope.

Owner decisions: Minh approves deletion/untimed-event/history proof and retention boundaries; Đạt
approves private-quota/claim/receipt FK decomposition, durable journal and release predecessor. Proposal
affects `ReplyStores.retire/pruneMarkers`, `FeatureSql`, `SqlReplyStore`, `SqlQuotaStore`, ChannelRepository
hook and eventual AppDatabase migration. Nghị implements the approved module patch, not shared release
decisions. Queue recorded remains v9/#166 → Agent → alt text → shared reply → Goal → Weekly; no number
allocated here. Weekly business dependencies are SP-046 + SP-029, not SP-048.

Owner-review test contract: first disconnect/reconnect preserve timestamp; missing/rollback UTC still
invalidates, no prune; exact TTL−1ms/TTL/TTL+1ms; crash before/after invalidation and each purge phase;
FK fault rollback; B/r+1 survive; callback after TTL rejected; UNKNOWN never refunds or becomes retryable;
missing continuity/clock keeps auto OFF. Existing M2 coverage is reused; only new bridge/full-purge tests
are required when those contracts are accepted. Until then authority/sender stay unavailable.
