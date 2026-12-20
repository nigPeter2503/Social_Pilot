# E102 · Reply ID, readback and Inbox UI candidate

Source and artifact hashes are in `receipt.json`. This supplements E101; the acceptance matrix remains unchanged (44 required + 2 optional, accepted 0, RC null, unlocked).

Completed candidate work:

1. `ReplySendResult` carries provider ID through dispatcher, SQLite draft access, Composer and ViewModel to Inbox. Candidate `reply_receipts` commits with terminal SUCCESS in one transaction, restores with exact context/current authority, and is deleted with the private draft while keyed claims remain. Receipt-write failure rolls back SUCCESS and never opens an automatic retry.
2. `ReplyReadbackVerifier` compares context key, reply ID, direct parent ID and exact text. Missing/read error is UNAVAILABLE; inconsistent observation is MISMATCH. Acceptance and readback are displayed separately. The provider Reader remains unbound pending current authority/response mapping.
3. Three dedicated UI fixture cases cover confirmation, pending duplicate click, success with ID/verified label, UNKNOWN retry disabled, dialog reopen, and stale callback after selection switch. SQLite cases cover reopen, authority/scope denial, private cleanup, receipt failure rollback and readback mismatch without second send.
4. Production checklist is `docs/handoffs/tv4-reply-receipt-2026-12-20.md` on source PR #149. No release Room schema/migration is installed here. Existing candidate databases require migration/rebuild before this candidate schema revision.

Validation: all 959 JVM tests passed; build app/test APK passed; lint 0 errors / 114 warnings. Pixel_9 API37 package `com.socialpilot.app.qa.tv4sp043`, clean fixture data, 13 instrumentation cases. The initial UI run hit Espresso 3.6.1 / API37 InputManager API incompatibility; the final fixture uses public WindowInspector and View.performClick on the real confirmation button instead of injected touch. This is a view/event-handler check, not a physical touch/device signoff. Final log records the outcome. No real Meta reply, Graph readback, AI call or UI test on E100 cache occurred.

| Owner | Still needed |
|---|---|
| Minh | Exact reply APK account/channel/revision, REPLY_COMMENT AVAILABLE and ROOT ownership both channels; provider parent/text response mapping/current authority; metric/version, baseline/current and P1/P2 coverage; common RC/SP-052. Max 1 reply/channel, exact text and E100 targets already received. |
| Đạt | Release base/schema/slot/migration including receipt table; key/claim/quota binding and shared revoke/dispatch lock; identity/clock/prune/reconciliation; model/price/gold/eight smoke IDs, SP-057. |
| Thiện | Common APK UI/consumer verification, Goal progressExact form/logs; installer/OAuth QA release 1 72c31abe APK/hash/signer/install/upgrade/two OAuth receipts → #60; SP-058 second device/signoff/video on common RC. |
| Nghị | Bind production authority/source/content/tone/storage and actual provider Reader after release contracts; build exact reply APK and perform both preflights before the approved live sequence. |
