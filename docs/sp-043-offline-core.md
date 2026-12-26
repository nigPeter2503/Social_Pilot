> Hiện tại15/12/2026: [packet mapping/claim/UNKNOWN dùng chung SP043+044](handoffs/sp043-reply-identity-storage-2026-12-15.md) thay phần đề xuất identity/retention chưa đầy đủ bên dưới. Source main5937fa6 đã có PR148/154; các mô tả base/PR unmerged bên dưới là lịch sử. Không có composer/Room/send runtime mới.

# SP-043 offline comment core — draft v1

Issue #45 / F6.B3–B4. Base main 45cb2f9f045330fcfe3a1b2dd9f5cd430c665ae1; PR148 6dd2987 unmerged. MO_PHONG only; Meta reads/writes=0, real AI=0. No runtime binding, UI, schema, database, worker or provider registration added.

## Inventory and mapping

Main has AiGateway, COMMENT_CLASSIFICATION/COMMENT_REPLY and comment cache/query contracts, but no classifier/draft/reply dispatcher. PR148's SelectedComment is an unmerged producer. Map selection.query platform/account/channel/revision/external account/post/query fingerprint/target/thread into CommentContext; map StoredComment local/native IDs, parent state/id, source/sourceRef and immutable observed content version. Supply cached post text and explicitly versioned tone from composer. UNKNOWN parent remains UNKNOWN; retained cache fields need source provenance. Native comment ID alone cannot identify a draft. Cache READ_COMMENTS or observed reply capability never authorizes a write.

## Dataset and evaluator

See evidence/sp-043/dataset60.json and dataset-lock.json: 60 synthetic, unreviewed rows, 12 per label, 30 VI/30 EN. Five labels: QUESTION requests information (question wins mixed praise/question); PRAISE appreciation; FEEDBACK actionable improvement; NEGATIVE dissatisfaction without improvement request; SPAM unrelated solicitation. Uncertain, mixed, fake PII and injection rows are included. No human label approval or calibrated threshold is claimed. Gold has a SHA256 lock. Canned predictions have three deliberate mistakes at 005/030/060. They test bookkeeping only and are not model accuracy. DatasetEvaluatorTest runs the Java evaluator, checks matrix sum/off-diagonal/error handling and emits per-ID results. Invalid/absent predictions remain errors. Model evaluation NOT_RUN.

## States and lifecycle

DRAFT → GENERATING → SUGGESTED → EDITED → APPROVED → SENDING → SUCCESS/REJECTED/UNKNOWN. Generation supersedes A with B. Edit/cancel invalidates pending suggestions and approval; approve freezes exact current text. Grant/context loss marks STALE and preserves text. SUCCESS and UNKNOWN cannot retry/edit; UNKNOWN requires reconciliation. Service checks generation/current context and gateway revision before delivery; cancel/close/disconnect drop late responses. Callback runs on gateway worker; consumer must marshal to UI and invalidate when selection/draft changes. Partial, malformed, ledger failure, admission exception and budget stop never become success. Two tasks use separate gateway requestIds/usage. No automatic retry/repair/fallback.

## Manual send and persistence proposal

Only an explicitly approved draft can claim. Gate checks fresh same scope/revision, current owned post/comment relation, known ROOT/REPLY parent, usable credential, current REPLY_COMMENT AVAILABLE and exact content version immediately before dispatch. Fake transport is exercised under draft claim lock. Real grant invalidation must share an atomic dispatch ticket with the production transport; a boolean snapshot is insufficient for a real HTTP race. Production adapter is NOT_BOUND. AI output cannot set target or authority.

Proposed durable tables (slot not assigned): ReplyDraft keyed draftId plus full scope/comment tuple/contentRevision; ReplyApproval keyed draftId/version with approved text hash; ReplyAttempt unique draftId/approvedVersion with claim/outcome/providerReplyId/evidence and reconciliation status. Transaction rechecks live revision, approval and unique claim before granting dispatch ticket. Disconnect invalidates tickets before cleanup; channel B remains. Crash after claim or timeout after possible send stays UNKNOWN; reconcile via owner-approved provider contract, never blind retry. Retain minimum hashed attempt tombstone under agreed cleanup policy; cannot claim exactly-once on provider. Memory-only tests do not prove restart safety.

## Handoff and remaining gates

Draft for Dat: label review, budget/model contract, durable schema/index/transaction/retention slot. Thien: selected-comment mapping, composer edit/approval and VI/EN review. Minh: parent/ownership/REPLY_COMMENT credential/ticket/send/reconcile contract and bootstrap. No comments or ACK sent. UI/Room/API23/36/restart, live model evaluation and true reply/readback on both channels NOT_RUN. Full SP043 is not Done. Estimated remaining owner work 8–14h plus owner decisions, human review and separate live authorization. Required Android checks and source/artifact evidence are recorded with publication; no threshold acceptance invented.
