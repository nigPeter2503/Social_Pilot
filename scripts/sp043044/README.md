# Shared reply binding for SP-043 and SP-044

The Android main source set provides ReplyBinding. Neither the schema nor a sender is
registered in AppDatabase or AppContainer. Auto-reply remains off.

## Checks on main

Run `python scripts/sp043044/verify.py` with Python 3.10+ from the repository root.
It creates a temporary SQLite file from the exported Room v8 schema and the reply
fixture. It checks rollback on exhausted quota or receipt failure, competing target
claims, stale completion, restart, cascade cleanup and the 30-day boundary. The
single-bucket SQL is a test model. Never apply this fixture to user data.

From android run `./gradlew :app:testDebugUnitTest --tests '*ReplyBindingTest' :app:lintDebug`.
The JVM tests use a synthetic key and transaction double. They do not test device
key provisioning or Room migrations.

## Reproduce the integration check

ReplyStores and ReplyStoresTest are isolated here until both stores land. Use a
temporary source copy of #149 at 890f8cc92042c255b4d1f76cbf222d8f9a51c53f.
Under android/app/src/main/java/com/socialpilot/app copy these two files from
#151 at a75db5f2bce25cf5343d7d69518bc99cef0564a7, preserving their paths.

- data/local/reply/SqlQuotaStore.java
- domain/autoreply/QuotaProtocol.java

Keep SqlReplyStore from #149 because it includes receipts. Copy ReplyBinding.java
and ReplyBindingTest.java from this PR into the same relative paths in the temporary
tree. Put ReplyStores.java next to ReplyBinding.java and ReplyStoresTest.java next
to ReplyBindingTest.java. Run the JVM command above with the additional filter
`--tests '*ReplyStoresTest'`. The standard CI build excludes this overlay.

## Integration requirements

- Use one ReplyStores instance per database and a dedicated persistent HMAC key.
  On missing key or untrusted time block the operation and reconcile. Do not
  regenerate an identity to bypass an existing claim.
- Pass binding.scopeLock to both send paths and the lifecycle owner. Recheck
  authority under the lock before transport handoff. Do not hold a database
  transaction across network I/O.
- Reserve quota and claim through one SQLite connection. After handoff, pass
  a verified reply ID to settleAuto or pass null for uncertainty. Only use
  cancelBeforeDispatch for a proven unissued RESERVED ticket. Recover dead
  generations before accepting work.
- Capture terminal markers via remember inside binding.atomic after invalidation
  and before removing the scoped private rows. Prune from the original disconnect
  time using a trusted clock. Neither expiry nor an absent marker permits a retry.
- Before production, wire both callers, provision the device key, implement scoped
  cleanup and test restart, concurrent revoke, migrations and retention on device.
  Reserve no Room version until the preceding migration is available.
