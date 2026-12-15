# SP-042 — offline preflight and request gate

12/12/2026 · Asia/Saigon · Nghị. Base e877535, new exact content [manifest](evidence/sp-042/preflight-2026-12-12/manifest.json). [Machine results](evidence/sp-042/preflight-2026-12-12/results.json). **0 Meta GET /0 write authorized or run; no live phase permit exists.**

Independent full-copy SP042_OfflinePreflight AVD, API37, com.socialpilot.app.manualqa. Installed pinned app/test APK only on this disposable copy. Isolated InboxPreflightRunner supplies a plain Application and test in-memory WorkManager, never AppContainer or Channel.restore(). Existing migration6→7 applied only to the copy. Original source disk SHA256/size/UTC mtime ticks all MATCH after audit. Audit copy deleted and proxy stopped. SP045/046 clones and original app were not booted/updated. First-boot empty namespace was rejected and disks restored before final preflight; it is not evidence that the original grant is absent.

| Local item | Facebook | Instagram |
|---|---|---|
| Channel /revision |177aaa57-8803-4f30-ae25-68f82da5a07b /1 |38f06776-583a-44d1-8c70-1ef90b264a90 /1 |
| Account |1427548503779474 |17841459976957663 |
| Credential local read |SUCCESS |SUCCESS |
| Effective status |CONNECTED |CONNECTED |
| Effective/data-access expiry stored UTC |2027-03-02T15:07:52Z |2027-03-02T15:08:04Z |
| Token expiry |**null /unknown** |**null /unknown** |
| READ_COMMENTS |**UNVERIFIED /NOT_CHECKED** |**UNVERIFIED /NOT_CHECKED** |
| Historical target native ID |1427548503779474_122109617565532657 |18111630677338097 |
| Target local root in this install |**null** |**null** |

No pending publish job or unfinished persisted WorkManager job;1 other FB root,0 comments/queries/memberships. Token SUCCESS is only successful local decryption; scope strings/status/expiry metadata do not establish live provider validity. Nothing writes AVAILABLE, renews a token or invents a root. [Filtered preflight](evidence/sp-042/preflight-2026-12-12/preflight.json) contains no token/Authorization/cursor/secret ref. Full raw app database was not retained.

## Gate implementation and checks

- QA-only debug class InboxRequestGate; default locked budget0. Immutable per-phase exact URL/method GET; no writes, query additions, target changes, cursor or cross-phase budget carryover. A caller must separately possess user authorization; the factory is not approval.
- Application interceptor validates and reserves budget **before proxy CONNECT/DNS/socket**. Network interceptor rechecks proof and consumes a single-use private ticket before each HTTP dispatch. A failed transport consumes its permit.32 simultaneous simulated calls with budget1 admit only1.
- Current proof rehashes installed APK/signer and rereads Channel/revision/account, grant fingerprint, credential status, all expiry fields, root/provenance and pending jobs. Source digest is host-attested in the build receipt, not reconstructed from source code on-device. Any null/mismatch/expiry/reauth/missing READ capability blocks. P2/P3 additionally require current local root. All current tuples therefore remain blocked, including P1 through the existing port.
- Explicit proxy required; retry/redirect/authenticator disabled.302/429/503 and disconnect tested locally with MockWebServer;503 follow-up is rejected by used ticket before second request. close prevents new dispatch; scoped session cancels its own client, not a module's shared worker.
- InboxScopedSession wires the same gated client into ChannelCommentAccess.importPost and its production Room repository refresh. It never constructs AppContainer; normal inbox UI/AppContainer clients are **not** globally intercepted. Future online work must use this isolated session; ordinary refresh or legacy SP041 collect harness is not authorized. A later offline UI run can consume the cache only with network blocked.
- Deny-only host proxy listened before clone boot and never implements upstream sockets. Airplane1/Wi-Fi0/data0 were verified. Host socket snapshot is supplementary, not a full packet capture or proof from app counters alone. Live TLS/proxy allow phase remains NOT_RUN and locked; no claim of live fault-injection acceptance.

Required four Gradle tasks PASS, **805 JVM/57 suites,0 failures/errors/skips**,10 gate tests; lint0 errors/73 warnings. Final offline preflight instrumentation1/1 PASS on API37, locked denial admitted/dispatched0. Earlier46 inbox/UI API23/36 checks remain source-specific to e877535, not re-labelled as tests of this QA-only addition.

## Inputs and locked phases

Minh/SP022/024 must confirm actual operation-grant/expiry provenance for these exact tuples and the allowed first-verification/bootstrap contract. Existing ChannelCommentAccess.importPost rejects unless READ_COMMENTS is already AVAILABLE; merely approving an owner GET P1 cannot bypass this. The historical SP041 bootstrap did owner/probe/capability CAS before import, but its broad collect harness is not authorized here. No synthetic capability or owner ACK is supplied by this packet.

| Phase | Current state / budget | Opens only when |
|---|---|---|
| P0 offline |DONE;0 GET |This receipt; recheck again at future live phase |
| B0 capability/expiry/bootstrap |**BLOCKED**, no live URL allowance and0 approved GET |Minh supplies existing same-scope evidence or confirms minimal sequence/endpoint/expiry handling. Any required metadata/probe GET gets its own exact URL/budget proposal and user approval; do not inherit oldSP041 budget. |
| P1-FB/P1-IG ownership/import |LOCKED; proposed1 GET each |B0 resolved, exact current-proof receipt and separate phase approval |
| P2-FB/P2-IG first page |LOCKED; proposed1 GET each |P1 creates real local root, READ_COMMENTS verified/current, separate approval |
| P3-FB/P3-IG repeated refresh |LOCKED; proposed2 GET each |Initial query terminal/complete, tuple rechecked and separate approval |
| Continuation/replies |LOCKED;0 approved |Response-dependent exact scope/page budget reviewed separately; never auto-follow cursor |

The previous8 known-URL GET ceiling only covers P1/P2/P3 first pages; it **excludes B0** and cannot be treated as a complete live acceptance budget. There is no request to approve8 GET wholesale now. Owner URLs in the proposal are corrected to the actual port's fields=id,from{id}/id,owner{id}; no provider request was made to discover this.

Nghị handles gate/cache/target binding and phase receipts; Minh provides auth/capability/expiry/bootstrap input. No schema/shared contract changed; no input requested from Đạt. Thiện's UI consumer review remains separate from this preflight gap. Technical owner input is not user live approval or two-reviewer approval. An input request comment will be posted on Issue44 under the current user instruction, not a formal review request.
