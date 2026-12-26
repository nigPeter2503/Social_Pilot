# Reply receipt/readback candidate and production binding checklist

This extends #149's manual send flow. `ReplySendResult` carries outcome, provider reply ID and a separate verification status. Existing `send()` callers retain their outcome-only API. Composer and Inbox use `sendResult()`; the Inbox shows the ID and whether readback verified, mismatched or remains pending. SUCCESS means provider acceptance plus durable local receipt, not readback verification.

`SqlReplyStore.confirm()` writes the ID and terminal SUCCESS in one candidate-database transaction. Failure rolls back SUCCESS; no automatic resend follows. A restart can load the receipt using exact context and current authority. UNKNOWN/pending attempts remain blocked. Receipt rows follow private draft deletion; keyed claims remain. This adds `reply_receipts` to the **candidate schema only**. It does not install a Room migration or modify the release schema. Existing candidate databases require a migration/rebuild before using this revision; only the isolated test database is rebuilt here.

`ReplyReadbackVerifier.Reader` must return the current context key, observed reply ID, direct parent ID and exact text. Verification compares all four. Missing/read errors return UNAVAILABLE, mismatch returns MISMATCH. Neither resends a reply. A provider reader is not bound by default. Tests use fake read observations and fake sends; real Graph GET/readback and Meta reply remain unexecuted.

| Owner | Binding / concrete deliverable | Required verification |
|---|---|---|
| Đạt | Release base/SHA, migration slot/order for candidate draft/approval/attempt/claim/receipt tables; production `SqlReplyStore` and key-backed `Protector`; quota `Reservation` on the same SQLite transaction. | Upgrade with existing attempts/receipts, rollback on quota/receipt failure, no loss of deduplication claims. |
| Đạt + Minh | Stable identity, trusted clock/zone, marker TTL/prune/settlement; one scope lock used by both lifecycle revoke and dispatcher. | Revoke cannot race dispatch; payload/receipt deletion preserves required keyed claims; no expired attempt is blindly retried. |
| Minh | Current account/channel/revision, capability and ownership/ROOT proof for the exact APK; provider response contract for reply parent/text and grant access. | Both channel preflights before the already-approved one-reply-per-platform QA, Facebook first. |
| Nghị | Construct `SelectedCommentContext.Authority` with authoritative source/content/tone stamps; bind `replyDrafts`, `replyContextAuthority`, `replySender` in AppContainer after release contracts; implement provider `Reader` with current authority and response mapping. | Receipt restored with exact context, stale grant cannot read/send, parent/content verification on real platform before counting QA success. |
| Thiện | Integrated APK UI/consumer check for confirmation, SUCCESS/UNKNOWN, ID and verification labels, selection changes and reopening. | Candidate fixture results do not replace checks on the common APK. |
| Thiện | Installer/OAuth QA release 1 stays Android/backend `72c31abe`: APK/link/hash/signer, install/upgrade and both OAuth receipts → #60. | Reply APK gets its own source SHA/hash after the bindings above are ready. |

Already received: Minh's one manual reply per channel, exact text and E100 targets; Samsung scope receipt; Render URL/callback; AI budget. These approvals are not requested again.

Still needed beyond reply: Minh metric/version/baseline/current and P1/P2 coverage for analytics/Goal/report; Đạt model/tier/priceRevision/gold/eight smoke IDs and SP-057; Thiện Goal progressExact form/logs and SP-058 device/signoff/video; common RC/SP-052. No acceptance or RC state changes in this candidate work.

Validation on this source tree: 959 JVM tests (0 failures/errors/skips), debug app/test APK builds PASS, lint 0 errors / 114 warnings. Pixel_9 API37 clean dedicated fixture package: 13/13 instrumentation PASS (1 scope UI + 3 send receipt UI + 9 SQLite). UI uses public WindowInspector/View.performClick to exercise confirmation handlers because existing Espresso input injection is incompatible with API37; physical touch and common-device signoff remain pending. Logs/receipt published as E102 on #153.
