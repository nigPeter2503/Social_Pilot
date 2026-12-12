# SP-042 → SP-043 / SP-052: selected comment

12/12/2026 · Owner Nghị · input main 6939a62 / production v7. No consumer ACK or human approval recorded.

Call public `InboxViewModel.selectComment(CommentInbox.Row, SelectionCallback)` from the View. This performs a fresh current-revision query/cache read on IO and returns on main only while the Activity is attached and its generation still matches. Null means selection is no longer valid. No intent/target consisting only of a native comment ID is provided.

The public `InboxRepository.SelectedComment` carries:

- `selection().query()`: platform/account/channel/revision, external account/post, target/thread, query fingerprint, API version and history context; cursor-free.
- `selection().comment()`: stable localPostId, native post/comment, parentState/parentCommentId (UNKNOWN remains unknown), content/source/sourceRef and observed reply capability.
- `selection().status()`: current read connection/error/freshness/paging and attempt/complete timestamps. Cache does not authorize a write.
- `postContext()`: local cached PublishedPost metadata/provenance, nullable if unavailable. No GET is issued for labels/context.
- `currentReplyCapability()`: capability stored in the current Channel transaction, nullable when unverified/missing. It is separate from the capability in the observation.

SP-043 must re-resolve ownership on use, require current same channel/revision/root/source and explicit REPLY_COMMENT/AVAILABLE with a currently usable credential, validate parent relation, and bind the user's approved text to this exact tuple. Recheck immediately before any dispatch. A later disconnect or grant change invalidates this snapshot. READ_COMMENTS never authorizes reply. Draft/composer/send/reconciliation persistence remains SP-043; no fake draft/reply or handled write was added.

SP-052 receives the [packet](../evidence/sp-042/2026-12-12/results.json) and [acceptance report](../sp-042-verification-2026-12-12.md). Local fixtures are ready for consumer review. Two real threads, real refresh and real restart acceptance remain pending. Minh reviews auth/lifecycle; Thiện reviews language/offline UX. Neither has ACKed this revision.
