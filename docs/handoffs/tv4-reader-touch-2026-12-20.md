# Meta Reader and touch/process restoration QA

## Reader

`MetaReplyReader` implements the existing `ReplyReadbackVerifier.Reader` port. With Facebook Login it reads the returned reply node at `graph.facebook.com/v27.0/{replyId}`. Facebook requests `id,message,parent{id}`; Instagram requests `id,text,parent_id`. The actual response goes through the existing exact-context/ID/parent/text verifier. Missing proof stays UNAVAILABLE; an observed mismatch stays MISMATCH. No send, paging or retry follows.

The injected Authority must supply a read-appropriate credential for this exact context: the IG Comment reference lists a Facebook User access token for Instagram API with Facebook Login. Do not assume the Page credential used for a Facebook send is the correct IG read credential. Current account/revision/capability/ownership checks remain the authority owner's responsibility. The Reader rejects absent/stale authority before HTTP and discards data if authority is revoked or the token changes before the response is returned. Lifecycle owner must still use the shared revoke/dispatch scope lock.

Requests carry the token in the Authorization header, not in the URL. Cache is disabled, redirects/auth challenges/connection retries are disabled, and HTTP503 Retry-After:0 is not repeated. Bodies are limited to 64 KiB, UTF-8 is decoded strictly, and malformed/error/incomplete responses are unavailable without echoing provider errors or credentials. Network time limit is 30 seconds. Public construction fixes the Graph host; the package-private endpoint seam is used only by MockWebServer tests.

Official references checked on 20/12/2026:

- [Facebook Comment](https://developers.facebook.com/docs/graph-api/reference/comment/) — reply node and parent field.
- [IG Comment](https://developers.facebook.com/docs/instagram-platform/instagram-graph-api/reference/ig-comment) — node GET, text/parent_id, Facebook Login host and read token requirements.
- [IG Comment parent_id change](https://developers.facebook.com/docs/graph-api/changelog/ooc-changes/oct-20-2021) — parent relation.

These contracts were checked with mock responses; no real Graph GET is claimed. AppContainer remains unbound. Bind a `ReplyReadbackVerifier(new MetaReplyReader(http, readAuthority))` into the candidate dispatcher only after production authority/storage/release contracts are ready.

## UI verification

`InboxTouchRestoreFixtureTest` uses real Android touch events through UiAutomation at on-screen button coordinates. It touches Approve and its confirmation, Send and its confirmation, and the disabled Send button after a receipt is restored. The fixture checks one SQLite attempt/receipt, exact draft text, reply ID and VERIFIED label after Activity recreation.

Two explicit instrumentation phases additionally cover actual process recreation. `processSeed` writes a fake-send receipt and persists its PID; the host calls `am force-stop` on the dedicated package; `processRestore` starts in another PID, binds only synthetic authority/candidate storage, reselects the fixture comment through the real ViewModel compose path, and checks the persisted receipt/text/disabled Send. Instrumentation can terminate the target at the end of a phase; PID proof is persisted by each phase rather than assuming it stays alive. This tests a completed receipt after process restart, not a network-in-flight crash or automatic restoration of an open dialog.

Run only in `com.socialpilot.app.qa.tv4sp043`, with clean dedicated fixture data before the full sequence:

```text
am instrument -w -e class com.socialpilot.app.ui.inbox.InboxTouchRestoreFixtureTest#touchConfirmationAndReceiptSurviveActivityRecreation PACKAGE.test/androidx.test.runner.AndroidJUnitRunner
am instrument -w -e class com.socialpilot.app.ui.inbox.InboxTouchRestoreFixtureTest#processSeed -e fixturePhase process-seed PACKAGE.test/androidx.test.runner.AndroidJUnitRunner
am force-stop PACKAGE
am instrument -w -e class com.socialpilot.app.ui.inbox.InboxTouchRestoreFixtureTest#processRestore -e fixturePhase process-restore PACKAGE.test/androidx.test.runner.AndroidJUnitRunner
```

Synthetic comment selection/authority and fake transport/readback are installed by instrumentation only. Production sender is asserted unavailable before fixture binding. These checks do not replace E100 cache UI or Samsung/common-APK signoff. No actual Meta/AI calls or acceptance changes.

## Owner inputs remaining

| Owner | Concrete deliverable |
|---|---|
| Minh | Exact integrated reply APK: current account/channel/revision, capability AVAILABLE, ROOT/ownership both channels, and current read-appropriate grants. Public API Reader contract is now implemented; no longer wait for a separate mapping document to start it. Scope Samsung and max-one-reply-per-channel approval are already received. Metric/P1/P2/common RC/SP-052 remain. |
| Đạt | Release base/schema/slot/migration including receipt, key/claim/quota binding, shared scope lock, stable identity/clock/prune/reconciliation; model/price/gold/eight smoke IDs and SP-057. |
| Thiện | Common APK/Samsung UI/consumer send/UNKNOWN/receipt/readback and Goal progressExact logs. QA release 1 72c31abe installer/hash/signer/install-upgrade/OAuth receipts → #60; SP-058 second device/signoff/video. |
| Nghị | Bind authoritative source/content/tone, production storage and read/send credentials after release contracts; build exact reply APK and run both preflights before already-approved live QA. |

Final validation: 967 Android JVM tests PASS (0 failures/errors/skips), app/test APK build PASS, lint 0 errors / 114 warnings. Pixel_9 API37 instrumentation 16/16 PASS = 14 regression/touch + 1 explicit seed + 1 explicit restore. Persisted process PIDs 6391 → 6526 differ across the force-stop boundary; exact draft/receipt/verified state restored with one attempt. Backend #162 review independently passed 54/54 tests and bootJar, review APPROVED. E103 on #153 contains logs, hashes, PID proof and review link.
