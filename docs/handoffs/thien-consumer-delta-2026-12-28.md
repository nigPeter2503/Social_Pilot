# Thiện — consumer delta for API192/193

Current consumer review-fix source: **dd8ad2e9de359055c4749069c2036df983b7c438**,
including main **740a877c** and the shared UI #189. The original delivery source
523268486a0504717470b60e4199f52979473654/base adb0bf69 remains historical.
Latest [review-fix receipt](../evidence/sp-049/review-fixes-2026-12-28/README.md).
This supersedes only the old “no Goal form/callsite” gap, not the ACK/mapping
already received on 26 December.

## Goal form / save / observe / deliver / cancel

All paths below are under android/app/src/main/java/com/socialpilot/app/.

| Step | Concrete callsite |
| --- | --- |
| Enter form | ui/AnalyticsDashboardActivity.java → analyticsGoalForm; one selected channel, create or select an existing Goal |
| List/reopen saved Goal | GoalFormAccess.list → SqlGoalStore.currentInScope → guarded goal_heads/revisions, then producer metadata validates channelId/revision; dashboard summary and picker use this list |
| Load input | ui/goal/GoalFormViewModel.java → start → GoalFormAccess.prepare |
| Save | ui/goal/GoalFormActivity.java → save click → GoalFormViewModel.save |
| API192 adapter | data/repository/goal/GoalFormAccess.java → bind/save → access.editor().saveRevision |
| Observe | GoalFormViewModel.observe → GoalFormAccess.observe → GoalProgressSubscription.observeProgress |
| Deliver | API192 subscription → exact GoalReadEnvelope.Result → ViewModel generation fence → Activity renderer |
| Cancel | Activity.onStop / Cancel / ViewModel.onCleared / channel invalidation → stop + subscription.cancel |
| Bind after release | core/AppContainer.java → bindGoalConsumer(inputs, drafts) |

The producer supplies a Prepared value containing authoritative GoalDefinition,
baseline sources and expected previous revision. The form sends original count text,
never reconstructs scope/reference IDs, units/version/cohort/timezone or progress.
SAVED/INVALID/CONFLICT/STALE_SCOPE remain distinct; conflict does not retry overwrite.
Each saved revision disables a second save from that stale form. Edited text survives
Activity recreation. Channel invalidation fences delivery immediately and clears
the form; IO observer registration/removal is serialized against clearing.
The UI preserves actualDecimal/rawProgressDecimal, reason and completion.

Listing deliberately does not use AnalyticsProjector/DashboardData.goals, which
the current projector leaves empty. The store reads persisted heads under current
scope/revision authority; existing typed producer metadata validates the channel.
Current observations are not used to compute the list. Missing identity/authority
is unavailable, not an empty zero-goal list. No extra create/prepare call is made
just to discover persisted goals. Summary refresh cannot cancel a pending picker.

TextWatcher owns input persistence; onStop does not write blank not-yet-loaded
fields. Table invalidation fences old delivery and reloads the selected Goal, even
when another channel changed; missing authority still keeps the form unavailable.
Consecutive invalidations preserve reload intent while stopped screens stay stopped.
Known INVALID/STALE_SCOPE removes the uncommitted submittedGoalId; unknown outcomes
retain it for reconciliation. GoalFormActivity uses shared system/IME insets.

Needed from Nghị/Đạt for **production**, not for the implemented UI:

- Reviewed Room13 registration/migration after reply12.
- GoalRuntimeFactory.Inputs: current guard, raw references, producer, current
  authority/clock, committed-update notifications and IO/UI executors.
- drafts(selection) → Prepared: authoritative next revision, previous revision,
  baseline and source IDs from the real producer. The first FB demo r2 Goal remains
  FOLLOWER_LEVEL / Asia/Ho_Chi_Minh / seven days / target baseline+1 as agreed.
- Actual baseline/current IDs and provider reuse/freshness proof. They are not
  fabricated by the form. Missing inputs keep goalForms unavailable.

Runtime rebinding is an owner-controlled IO action before opening/recreating the
consumer. Cancel and close existing UI before replacing a producer; do not turn a
live existing observer into authority for the new binding.

## Report access / history / cancellation

The report UI code already existed; it is retained in source52326848.
The API193 factory is now directly reachable at AppContainer.bindReportConsumer.

| Step | Callsite |
| --- | --- |
| Conditional binding | AppContainer.bindReportConsumer → WeeklyReportRuntimeFactory.bind |
| Generate/access | ui/report/WeeklyReportViewModel constructor → WeeklyReportBackend(container.ai, container.weeklyReports, IO, UI) |
| Frozen source/admission | data/report/WeeklyReportBackend.generate → load / admit / gateway |
| Complete | WeeklyReportBackend.finish → complete(ticket, envelope), then generation-guarded delivery |
| History | WeeklyReportViewModel.loadHistory → container.weeklyReports.history(selection), selection + history-generation check |
| Cancel | WeeklyReportActivity edits/channel change/Cancel/onStop → model.cancel; onCleared → controller.close |
| Reopen/history restore | WeeklyReportActivity.restoreIfReady/onStart → guarded loadHistory |

Preserve typed DTO, sourceSetHash, logicalRequestId versus gatewayRequestId,
definition/version/unit/period/timezone/citations and unavailable states. The UI
does not recalculate claims. API193 constructs numeric claims from the frozen
source and validates the complete report; compact model output is not numeric
evidence. Default binding remains unavailable while Room14 and typed/current
producer inputs are missing. No P1/P2 weekly dataset or live inference is claimed.

## Receipts and gates

See [execution packet](../evidence/sp-049/consumer-2026-12-28/README.md).
Independent PR receipts, the consumer composition, candidate store restart and
common-RC acceptance are reported separately.

Inbox target QA is **WAIT_TARGET_APK_PREFLIGHT**: Nghị supplies the integrated APK
and exact installation/channel/revision/thread; Minh preflights that artifact
before Thiện checks filter/refresh/timestamp/offline/restart. #190's 27 AVD and
#191's 62 AVD are author receipts, not Thiện target QA.

SP058 remains **WAIT_COMMON_RC**. #54/#60 still lack the new common Android/backend
SHA, endpoint/JAR/hash and verified deployment/callback handoff. QA72 is prior QA,
not the current RC. APK/hash/signer in this packet identify QA fixtures only.
Clean install/upgrade on final RC, machine2/signoff and the video on that same RC
remain pending. Auto OFF; no E100 rerun, new OAuth, live Meta or paid AI.

## Review followup 29/12

Integration source mới `1657b350976fca0e4f0c2468c586b613c300ae97` ghép main `a026f683`, giữ Goal consumer cùng Inbox bootstrap: [receipt](../evidence/sp-049/main-integration-2026-12-29/README.md), 1.146 JVM/build/lint và API23 32/32 PASS. Đây là bản ghép tiếp theo; không đổi source của receipt API36 cũ.

Goal consumer executable source cập nhật `39d4ac416adeed085904785f4d3c66a1e2e76950`: [receipt và callsite thay đổi](../evidence/sp-049/review-fixes-2026-12-29/README.md). Listing tách per-goal source miss, known identity mismatch vẫn đóng; create resolve trên IO sau explicit choice. Mapping/ACK cũ không yêu cầu gửi lại. Phần source ngày 28/12 bên trên là lịch sử, không đại diện head mới.
