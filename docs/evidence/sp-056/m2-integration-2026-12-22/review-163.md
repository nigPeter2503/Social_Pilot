# Local review #163 · shared reply binding

Scope: correctness at `dd907a85d3fb4c5731177e09d14eaf18d1cead4b`, including the isolated ReplyStores adapter and its consumers in #149/#151. Compared against #149 `890f8cc9` with receipts and #151 `a75db5f2`. No GitHub review was submitted.

The handed-off binding is sufficient to integrate a candidate, and has been integrated in the separate reply-m2 branch. The database instance, application lock and persistent key remain explicit dependencies. Target identity excludes reconnect revision and post mapping; remember does not renew the first disconnect timestamp. Network handoff is outside SQLite transactions; callback settlement must still use ticket/CAS.

The downstream findings in issue #45/#46 required code changes beyond simply copying this PR: SqlAutoReplyExecutor previously lacked the shared handoff/revoke lock, returned only a boolean callback and could not atomically persist the receipt with quota settlement. The integrated candidate addresses these paths and records regression results in the session receipt. It also rejects configuration/claim/quota participants using different SQLite connections.

The integration additionally supplies manual receipt/quota settlement and serializes opt-out/config mutations with handoff. Validation at cbf4ae50: 985 JVM, 14 shared-binding SQLite cases and the companion regression/process checks. ReplyBindingTest and ReplyStoresTest copied from this PR are included in those JVM totals, not added a second time.

Sources: [ReplyBinding](https://github.com/nigPeter2503/Social_Pilot/blob/dd907a85d3fb4c5731177e09d14eaf18d1cead4b/android/app/src/main/java/com/socialpilot/app/data/local/reply/ReplyBinding.java), [ReplyStores](https://github.com/nigPeter2503/Social_Pilot/blob/dd907a85d3fb4c5731177e09d14eaf18d1cead4b/scripts/sp043044/ReplyStores.java), [owner findings](https://github.com/nigPeter2503/Social_Pilot/issues/46#issuecomment-7909144003).

Remaining limitation: pruning the retired-marker table alone is not a full release retention/claim-purge protocol. Candidate attempts/claims and unresolved quota holds are deliberately still retained to block resend; deletion/reconciliation after the retention boundary must be settled before production. Backend trusted UTC, device key provisioning, shared ChannelRepository lifecycle injection and schema predecessor order remain release dependencies. No AppDatabase/AppContainer registration or live enablement is included.
