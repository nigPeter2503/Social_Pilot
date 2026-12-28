# Conditional reply runtime seam — SP-043/044

Latest execution source: `b146b604612e4478a988348c6d82310b13e89bbb`.
Required DAO-only HistoryAuthority now gates reservation and handoff independently
of current grant and marker/journal presence. UNKNOWN → purge → same target on a new
revision without provider-history proof remains BLOCKED, with no new claim/handoff
or quota refund. [Latest build](history-gradle.txt), [14 device methods](history-device.txt)
and [exact APK/testAPK receipt](history-receipt.json): 14 pass/0 failure/0 skip;
1136 JVM/114 suites, 0 failure/error/skip; lint0 errors/120 warnings. This includes
the 7 journal methods again; do not add these to the initial 13-method run below.

Initial execution source `f0bf90c9f8babe5b165c06dc5d5d61ffffde4436`, integration base
`63a0b3bb` (journal + unmerged schema #187 / quota #186). Prepared branch only;
avoid duplicate predecessor PRs. No production AppContainer binding or real send enabled.

DurableUtcHighWater implements the shared clock's HighWater port. It synchronously
commits WRITING then READY; interruption between commits rejects restart until
reconciliation. Missing storage, lost continuity, rollback and failed commits withhold
time. Explicit initialization requires independent first-install proof supplied by
the owner. Neither load/save nor factory provisions/resets state. Preferences adapter
uses commit, and the caller supplies dedicated backup-excluded preferences. No
forward-jump threshold/restore policy or first-install proof is invented.

ReplyRuntimeFactory requires released v12, existing key, namespace, UTC transport,
high-water/policy, DAO-only authority/quota admission, prepared transport/readback,
original disconnect attestation and cancellation port. One factory binds once to
one ReplyStores/DB/clock/scopeLock; changing input objects requires explicit lifecycle
recomposition. Authority callbacks receive the same SQLite connection and must not
call ChannelRepository or perform IO. Missing owner inputs/key/clock continuity fail
closed. Current authority is rechecked per operation. Auto is not exposed/enabled.

Credential preparation and UTC network happen outside the scope lock/transaction;
the existing transport.clock factory supplies total10s/no retry and <1s freshness
including durable save. The same Result is checked at reservation and handoff.
Thread-local request readings are removed on completion. Prune uses the same clock's
withTrustedTime and the journal; disconnect never waits for UTC. RetiredWork returns
exactly stores.binding.scopeLock and ignores the old hook's device-time argument.
Only an injected original-event attestation can supply the first disconnect time.

K1 lookup helper pins alias socialpilot.reply.action.v1 / preferences reply_key_continuity_v1,
calls lookupExisting only and never provisions/replaces a key on failure. Any first
provisioning still requires external proof/DB-history checks and owner reconciliation.

| Verification | Actual |
|---|---|
| Initial-head app/testAPK/full JVM/lint | [BUILD SUCCESSFUL](gradle.txt), 1136 methods/114 suites, 0 failure/error/skip; lint0 errors/120 warnings |
| Factory/lifecycle local TLS and journal regression | [13 device methods PASS](device.txt): 6 factory +7 existing journal; 0 failure/skip |
| Device/artifact | [receipt](receipt.json), read-only Pixel_9 API37/Android17/x86_64/16KB; QA package only |

New JVM coverage: explicit first-install proof, durable reopen/rollback, WRITING crash,
restore/lost continuity, failed save blocks consumer without retry. Device factory
coverage: missing inputs/key/continuity, singleton/lock and successful synthetic send/
readback, preferences adapter reopen, withdrawn authority, revoke during blocked UTC,
post-handoff late success keeping UNKNOWN/quota, stale time before reservation. These
are labelled synthetic owner/provider fixtures, not live reply authority.

An earlier build began before final key-helper/device-test edits; it is not used as
the initial APK receipt. All required tasks reran on f0bf90c9 before that device run;
the later history gate was independently rebuilt and retested on b146b604 above.
No backend changes/tests, real app data, Meta/paid AI, deployment or common RC signoff.

Remaining gates: #186/#187 integration; concrete DAO authority/current installation/
account/channel/revision/grants/ROOT/source-content-tone; independent UTC deploy SHA/
ready-restart-cold-start measurements; owner production jump/restore/reconciliation
policy and continuity proof; compose this seam with all existing AppContainer cleanup
participants before Nghị release APK → Minh exact-APK preflight → Thiện integrated QA.
The factory is not a substitute for those runtime inputs and the default app remains unavailable.
