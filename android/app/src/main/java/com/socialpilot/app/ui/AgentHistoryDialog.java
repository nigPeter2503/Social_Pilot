package com.socialpilot.app.ui;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.format.DateFormat;
import android.text.format.DateUtils;
import android.text.style.StyleSpan;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.socialpilot.app.R;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.ai.pipeline.AgentDao;
import com.socialpilot.app.data.ai.pipeline.AgentText;
import com.socialpilot.app.data.ai.pipeline.RoomAgentStore;
import com.socialpilot.app.domain.agent.ChannelBranch;
import com.socialpilot.app.domain.agent.ChannelPlatform;
import com.socialpilot.app.domain.agent.PipelineStage;
import com.socialpilot.app.domain.agent.StageResult;
import com.socialpilot.app.domain.contract.ai.UsageRecord;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;

/** Read-only history for a single brief. Deletion never touches the editor, files or budget. */
final class AgentHistoryDialog {
    private final AgentRunActivity screen;
    private final RoomAgentStore store;
    private final Executor io;
    private final String briefId;
    private final AiGateway.ConnectionCheck retired;
    private AlertDialog dialog;
    private int generation;

    AgentHistoryDialog(AgentRunActivity screen, RoomAgentStore store, Executor io, String briefId,
                       AiGateway.ConnectionCheck retired) {
        this.screen = screen;
        this.store = store;
        this.io = io;
        this.briefId = briefId;
        this.retired = retired;
    }

    @androidx.annotation.VisibleForTesting
    AlertDialog currentDialog() {
        return dialog;
    }

    void open() {
        load(() -> {
            List<RoomAgentStore.History> sessions = new ArrayList<>();
            for (String id : store.sessions(briefId)) {
                RoomAgentStore.History session = store.history(id);
                if (session != null) sessions.add(session);
            }
            return sessions;
        }, this::list);
    }

    void close() {
        generation++;
        if (dialog != null) dialog.dismiss();
        dialog = null;
    }

    private interface Result<T> { void accept(T result); }

    private <T> void load(Callable<T> work, Result<T> result) {
        int ticket = ++generation;
        try {
            io.execute(() -> {
                try {
                    T value = work.call();
                    screen.runOnUiThread(() -> {
                        if (ticket == generation && !screen.isDestroyed() && !screen.isFinishing()) {
                            result.accept(value);
                        }
                    });
                } catch (Exception unavailable) {
                    screen.runOnUiThread(() -> {
                        if (ticket == generation) message(R.string.agent_log_unavailable);
                    });
                }
            });
        } catch (RuntimeException rejected) {
            message(R.string.agent_log_unavailable);
        }
    }

    private void list(List<RoomAgentStore.History> sessions) {
        if (sessions.isEmpty()) {
            message(R.string.agent_no_history);
            return;
        }
        show(new MaterialAlertDialogBuilder(screen).setTitle(R.string.agent_history)
                .setAdapter(new Sessions(sessions), (d, index) ->
                        load(() -> store.history(sessions.get(index).snapshot.sessionId), this::details))
                .setNegativeButton(R.string.sp_close, null));
    }

    /** One row per run: when, which channels, how it ended and what it cost. The id stays out of sight. */
    private final class Sessions extends BaseAdapter {
        private final List<RoomAgentStore.History> sessions;

        Sessions(List<RoomAgentStore.History> sessions) {
            this.sessions = sessions;
        }

        @Override public int getCount() { return sessions.size(); }
        @Override public Object getItem(int index) { return sessions.get(index).snapshot.sessionId; }
        @Override public long getItemId(int index) { return index; }

        @Override public View getView(int index, View recycled, ViewGroup parent) {
            RoomAgentStore.History session = sessions.get(index);
            LinearLayout row = new LinearLayout(screen);
            row.setOrientation(LinearLayout.VERTICAL);
            UiKit.gap(row, 8);
            row.setBackgroundResource(R.drawable.sp_row);
            int side = UiKit.dp(screen, 24);
            row.setPadding(side, UiKit.dp(screen, 14), side, UiKit.dp(screen, 14));
            LinearLayout top = UiKit.row(row, 8);
            UiKit.grow(UiKit.text(top, R.style.TextAppearance_SocialPilot_Section, time(session)));
            PipelineStage stopped = null;
            boolean done = true;
            List<String> names = new ArrayList<>();
            LinearLayout channels = UiKit.row(row, 8);
            for (ChannelBranch branch : session.snapshot.branches) {
                if (retired.matches(branch.target.channelId, branch.target.connectionRevision)) continue;
                channels.addView(UiKit.channelTile(screen, branch.target.platform == ChannelPlatform.INSTAGRAM, 24));
                names.add(channelName(branch));
                for (StageResult stage : branch.stages) {
                    if (stage.status == StageResult.Status.COMPLETED) continue;
                    done = false;
                    if (stopped == null || stage.stage.ordinal() < stopped.ordinal()) stopped = stage.stage;
                    break;
                }
            }
            UiKit.grow(UiKit.text(channels, R.style.TextAppearance_SocialPilot_Body, String.join(", ", names)));
            TextView badge = UiKit.badge(top);
            UiKit.setBadge(badge, done ? UiKit.Tone.OK : UiKit.Tone.WARN,
                    done ? R.drawable.sp_check : R.drawable.sp_warn,
                    screen.getString(done ? R.string.agent_log_done : R.string.agent_failed));
            UiKit.text(row, R.style.TextAppearance_SocialPilot_Support, summary(session, done ? null : stopped));
            return row;
        }
    }

    private String summary(RoomAgentStore.History session, PipelineStage stopped) {
        Set<String> calls = new HashSet<>();
        long micros = 0;
        String currency = null;
        boolean uncertain = false;
        for (AgentDao.Step step : session.steps) {
            UsageRecord charge = session.charges.get(step.requestId);
            if (charge == null || !calls.add(step.requestId)) continue;
            if (charge.settlement == UsageRecord.Settlement.SETTLED) {
                micros += charge.estimateMicros;
                currency = charge.currency;
            } else if (charge.settlement != UsageRecord.Settlement.RELEASED) uncertain = true;
        }
        List<String> parts = new ArrayList<>();
        if (stopped != null) parts.add(screen.getString(R.string.agent_log_stopped_at,
                screen.getString(AgentRunActivity.stepLabel(stopped))));
        parts.add(screen.getString(R.string.agent_log_calls, calls.size()));
        if (currency != null) parts.add(screen.getString(R.string.agent_log_cost, amount(micros), currency));
        if (uncertain) parts.add(screen.getString(R.string.agent_log_uncertain));
        return String.join(". ", parts);
    }

    private String time(RoomAgentStore.History session) {
        long started = 0;
        for (AgentDao.Step step : session.steps) {
            if (step.startedAt > 0 && (started == 0 || step.startedAt < started)) started = step.startedAt;
        }
        if (started == 0) return screen.getString(R.string.agent_log_not_started);
        String clock = DateFormat.getTimeFormat(screen).format(started);
        return DateUtils.isToday(started) ? screen.getString(R.string.agent_log_today, clock)
                : DateUtils.formatDateTime(screen, started, DateUtils.FORMAT_SHOW_DATE
                        | DateUtils.FORMAT_NUMERIC_DATE | DateUtils.FORMAT_SHOW_YEAR) + ", " + clock;
    }

    private String channelName(ChannelBranch branch) {
        return screen.getString(branch.target.platform == ChannelPlatform.INSTAGRAM
                ? R.string.agent_instagram : R.string.agent_facebook);
    }

    private String status(AgentDao.Step step) {
        return screen.getString(switch (step.status) {
            case "COMPLETED" -> R.string.agent_log_done;
            case "RUNNING" -> R.string.agent_running;
            case "CANCELLED" -> R.string.agent_cancelled;
            case "INTERRUPTED" -> R.string.agent_interrupted;
            case "NOT_STARTED" -> R.string.agent_log_not_started;
            default -> R.string.agent_failed;
        });
    }

    private static void heading(SpannableStringBuilder text, String value) {
        int start = text.append("\n\n").length();
        text.append(value).setSpan(new StyleSpan(Typeface.BOLD), start, text.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private static String amount(long micros) {
        return BigDecimal.valueOf(micros, 6).stripTrailingZeros().toPlainString();
    }

    private void show(MaterialAlertDialogBuilder builder) {
        if (dialog != null) dialog.dismiss();
        dialog = builder.create();
        Window window = dialog.getWindow();
        if (window != null) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
    }

    private void details(RoomAgentStore.History history) {
        if (history == null || !briefId.equals(history.snapshot.briefId)) {
            message(R.string.agent_log_unavailable);
            return;
        }
        SpannableStringBuilder text = new SpannableStringBuilder(screen.getString(R.string.agent_log_topic,
                history.topic == null ? screen.getString(R.string.agent_log_hidden) : history.topic));
        for (ChannelBranch branch : history.snapshot.branches) {
            String channel = branch.target.channelId;
            if (retired.matches(channel, branch.target.connectionRevision)) {
                message(R.string.agent_log_unavailable);
                return;
            }
            heading(text, channelName(branch));
            for (StageResult result : branch.stages) {
                for (AgentDao.Step step : history.steps) {
                    if (!channel.equals(step.channelId) || !result.stage.stepId.equals(step.stepId)
                            || step.connectionRevision != branch.target.connectionRevision) continue;
                    heading(text, screen.getString(R.string.agent_log_attempt,
                            screen.getString(AgentRunActivity.stepLabel(result.stage)), step.attempt, status(step)));
                    if (step.reason != null) text.append("\n").append(step.reason);
                    if (step.content != null && !"package".equals(step.stepId)) {
                        String input = AgentText.display(step.content.input);
                        text.append("\n").append(screen.getString(R.string.agent_log_input,
                                input == null ? screen.getString(R.string.agent_log_hidden) : input));
                    }
                    if (step.attempt == result.attempt || step.content != null) {
                        String output = step.content == null ? result.text : step.content.output;
                        if (step.attempt == result.attempt && result.stage == PipelineStage.RULE_CHECK
                                && branch.ruleCheck != null) {
                            output = RuleCheckText.log(screen, branch.ruleCheck, output);
                        }
                        String visible = AgentText.display(output);
                        if (visible == null) text.append("\n").append(screen.getString(R.string.agent_log_hidden));
                        else if (!visible.isEmpty()) text.append("\n").append(visible);
                        if (step.attempt == result.attempt && result.image != null) text.append("\n").append(result.image.kind.name())
                                .append(", ").append(String.valueOf(result.image.widthPx)).append(" × ")
                                .append(String.valueOf(result.image.heightPx));
                    }
                    UsageRecord charge = history.charges.get(step.requestId);
                    if (charge == null) {
                        boolean local = "package".equals(step.stepId)
                                || ("image".equals(step.stepId) && step.requestId == null && step.attempt == result.attempt && result.image != null);
                        text.append("\n").append(screen.getString(local
                                ? R.string.agent_log_local : R.string.agent_log_missing));
                    } else {
                        text.append("\n").append(String.valueOf(charge.provider)).append(", ").append(charge.model)
                                .append("\n").append(screen.getString(R.string.agent_log_tokens,
                                        count(charge.usage.inputTokens), count(charge.usage.outputTokens),
                                        count(charge.usage.totalTokens)))
                                .append("\n").append(cost(charge));
                    }
                }
            }
        }
        show(new MaterialAlertDialogBuilder(screen).setTitle(time(history)).setMessage(text)
                .setNegativeButton(R.string.sp_close, null)
                .setNeutralButton(R.string.agent_log_delete, (d, which) -> confirm(history.snapshot.sessionId)));
    }

    private String count(Long count) {
        return count == null ? screen.getString(R.string.agent_log_missing) : count.toString();
    }

    private String cost(UsageRecord record) {
        switch (record.settlement) {
            case SETTLED:
                return screen.getString(R.string.agent_log_cost,
                        amount(record.estimateMicros),
                        record.currency);
            case RELEASED: return screen.getString(R.string.agent_log_released);
            default: return screen.getString(R.string.agent_log_uncertain);
        }
    }

    private void confirm(String id) {
        show(new MaterialAlertDialogBuilder(screen).setTitle(R.string.agent_log_delete).setMessage(R.string.agent_log_confirm)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.agent_log_delete, (d, which) ->
                        load(() -> { store.delete(id); return R.string.agent_log_deleted; }, this::message)));
    }

    private void message(int label) {
        Toast.makeText(screen, label, Toast.LENGTH_SHORT).show();
    }
}
