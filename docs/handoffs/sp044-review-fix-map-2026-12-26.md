# SP-044 review fix mapping — 26 December 2026

Input #151 `88352bd6cca0b075bcd96652749eac2346ac023d`, baseline M2 #167
`f8ccd529a4048d566d0613ff3816e9a05072d096`, integration main
`5937170f0559de1a9cea0ec925ec21c55da8b301` (Room v11). Necessary shared-store
delta is copied from M2, followed by the same L1 correction as #149/#167. Policy,
settings, FAQ, evaluation and quota domain source from #151 remain intact. Key/UTC
adapters and unrelated M2 UI are not pulled into this branch. No production schema
v12 or AppContainer enablement is included.

| Finding | Original M2 fix brought back | L1 / final regression |
|---|---|---|
| Race final gate→send | `SqlAutoReplyConfig.scopeLock`, `SqlAutoReplyAdmission`, `SqlAutoReplyExecutor`; one DB/binding lock shared with revoke | `Prepared.prepare` outside lock; final ticket and nonblocking `start` under lock; `ChannelRepository.RetiredWork.authorityLock` serializes authority mutation itself. `actualRevokeWhileCredentialsPreparedSendsNoRequest`, `revokeWinningSharedLockPreventsAnyHandoff`, `optOutWhilePreparingCredentialsPreventsEnqueueAndReleasesQuota` |
| SUCCESS without replyId/receipt | Completion carries String replyId; `SqlReplyStore.confirm` writes receipt, `ReplyStores` and executor settle receipt/claim/quota in one transaction | `exactReceiptAndQuotaCommitOnceAndSurviveReopen`, manual+auto receipt test; production Meta transport/reader backport and `AutoReplyReceiptHttpDeviceTest` verify exact and unavailable readback, retained replyId, reopen and no resend |
| BLOCKED leaves RESERVED quota | Executor `cancelReserved` performs REVOKE CAS and quota settlement together | `policyChangedBeforeDispatchReleasesOnlyTheRevokedReservation`; `dispatchedClaimRejectsRefundAndStaleReservedCas` rejects stale REVOKE and keeps held count via UNKNOWN; repeated settlement changes nothing |

Other checks: last quota-slot race, manual/auto single claim, late/duplicate callback,
receipt transaction failure/rollback, cancellation, disconnect during pending HTTP,
pending readback, lost-callback reopen. [Per-branch receipt and logs](../evidence/sp-044/shared-l1-2026-12-26/README.md).

The quota API returning true means a state transition occurred; it does not mean a
refund. A purported undispatched proof after DISPATCHING becomes UNKNOWN with the
counter held, as the existing QuotaProtocol requires. The regression checks state,
CAS and counters rather than assuming a false return.

Minh/Đạt need to review the new head. Their CHANGES_REQUESTED and all threads remain
open; CI does not resolve them. No review request/comment was sent by this work.
Auto remains OFF; runtime authority/current grants, UTC origin/TLS/freshness and
reconciliation/preflight are still separate gates.
