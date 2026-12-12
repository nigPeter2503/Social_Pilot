# SP-042 — locked GET phases

Current authorization: **0 GET, 0 write**. Nothing below is approved or executed. No budget inherited from SP-041/045/046. Offline inventory is in [results](evidence/sp-042/2026-12-12/results.json).

The primary install has no channels/cache. The copied manualqa install has Channel FB `177aaa57-8803-4f30-ae25-68f82da5a07b`/r1/account1427548503779474 and IG `38f06776-583a-44d1-8c70-1ef90b264a90`/r1/account17841459976957663; stored capability arrays are empty. Its only root is FB `abbd6400-7e2c-414a-9158-568b230f9f76` for native `1427548503779474_122117042619532657`, not the historical SP-041 thread. No root/UUID is to be copied across installs. This inventory is not a usable credential/grant preflight.

Proposed targets below reuse the *native* historical SP-041 threads for comparison, subject to separate authorization. Their **local root IDs in the future acceptance clone are UNKNOWN**. Therefore collection phases stay locked until ownership import returns the exact new local IDs and a phase-specific scope receipt is reviewed.

| Phase | Method and exact first-page URL | Scope / purpose | Maximum | Stop/readback |
|---|---|---|---:|---|
| P0 offline | No HTTP | Pin source/APK/signer/DB/install/current revision/capability/grant/expiry/pending jobs and recreate a dedicated clone | 0 | Missing/null/mismatch stops dependent phases. Minh/SP-022 resolves grant/capability gap; no OAuth/provider metadata in this task. |
| P1-FB (locked) | GET https://graph.facebook.com/v27.0/1427548503779474_122109617565532657?fields=id%2Cfrom%7Bid%7D | Current FB channel/account above only if P0 still matches; verify owner, import scoped root | 1 request / 1 page | Wrong owner/revision/permission stops. Read back generated local ID + provenance. Owner GET does not mark READ_COMMENTS AVAILABLE. |
| P1-IG (locked) | GET https://graph.facebook.com/v27.0/18111630677338097?fields=id%2Cowner%7Bid%7D | Current IG channel/account above only if P0 still matches; verify owner/import | 1 request / 1 page | Same stop rule; read back generated local ID. |
| P2-FB (locked on P1 + READ_COMMENTS) | GET https://graph.facebook.com/v27.0/1427548503779474_122109617565532657/comments?fields=id%2Cmessage%2Ccreated_time%2Cfrom%2Cparent&filter=toplevel&limit=2 | Exact local root from P1, FB_TOPLEVEL, selected thread first page | 1 request / 1 page | No retry/redirect. More pages means partial; record IDs/attempt time, do not advance complete time. |
| P2-IG (locked on P1 + READ_COMMENTS) | GET https://graph.facebook.com/v27.0/18111630677338097/comments?fields=id%2Ctext%2Ctimestamp&limit=1 | Exact local root from P1, IG_COMMENTS top-level first page | 1 request / 1 page | Same stop rule; do not claim all replies. |
| P3 refresh (locked) | Exact P2 first-page URLs, no additional query parameters | Only after collection is terminal/complete and exact tuple is re-approved; two refreshes per platform | 4 first-page requests total | Compare exact IDs, 0 duplicates, attempt vs complete timestamps; if continuation appears, stop without following it. |

Known-URL ceiling across these independently locked phases: **8 GET** (2 ownership +2 initial first pages +4 refresh first pages); **0 writes**. This ceiling does **not** cover full pagination and cannot establish full-thread acceptance by itself. Continuation URLs/cursors are response-dependent: separate locked proposal/approval required after response; never publish a raw cursor. A new connection/revision/account/native target requires a new proposal. No sequential phase is authorized by approving only an earlier phase.

Before any live run: adapt/test a per-dispatch fail-closed allowlist/budget harness around the actual binding (including owner/collection/background dispatch); disable automatic retries/redirects; listener before boot, proxy deny/probe and host audit; pin APK/source/database/current scope and pending work. Existing unbounded SP-041 live harness is not authorized for this task. Do not press the normal inbox refresh button against these credentials to bypass the phase gate. The code's normal production coordinator can paginate; the live phase gate must reject every non-approved dispatch. Client counters alone are insufficient.

Nghị/SP-041/042 prepares scoped import/binding and the gate; Minh/SP-022/024 resolves actual Channel/grant mismatch; user approves each concrete live phase separately. Đạt is only needed if a real schema/shared-contract change becomes necessary. No such change is proposed here.

## Offline preflight follow-up

See [latest preflight/gate packet](sp-042-offline-preflight-2026-12-12.md). Local credential read SUCCESS for both tuples does not establish provider validity. Both tokenExpiresAt null, READ_COMMENTS UNVERIFIED/NOT_CHECKED, target roots absent. B0 auth/expiry/bootstrap owner input is required **before** asking approval for P1. Existing importPost requires READ_COMMENTS AVAILABLE. The8GET ceiling excludes B0; do not approve it wholesale or run any phase. Unknown pagination remains locked. Owner fields corrected from source to id,from{id} and id,owner{id}, not obtained through live GET.
