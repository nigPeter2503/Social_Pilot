package com.socialpilot.app.ui;

import android.view.Window;
import android.view.WindowManager;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.socialpilot.app.R;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.ai.pipeline.AgentDao;
import com.socialpilot.app.data.ai.pipeline.AgentText;
import com.socialpilot.app.data.ai.pipeline.RoomAgentStore;
import com.socialpilot.app.domain.agent.ChannelBranch;
import com.socialpilot.app.domain.agent.PipelineStage;
import com.socialpilot.app.domain.agent.StageResult;
import com.socialpilot.app.domain.contract.ai.UsageRecord;
import java.math.BigDecimal;
import java.util.List;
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
        load(() -> store.sessions(briefId), this::list);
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

    private void list(List<String> ids) {
        if (ids.isEmpty()) {
            message(R.string.agent_no_history);
            return;
        }
        show(new MaterialAlertDialogBuilder(screen).setTitle(R.string.agent_history)
                .setItems(ids.toArray(new String[0]), (d, index) ->
                        load(() -> store.history(ids.get(index)), this::details))
                .setNegativeButton(android.R.string.cancel, null));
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
        StringBuilder text = new StringBuilder(screen.getString(R.string.agent_log_topic,
                history.topic == null ? screen.getString(R.string.agent_log_hidden) : history.topic));
        for (ChannelBranch branch : history.snapshot.branches) {
            String channel = branch.target.channelId;
            if (retired.matches(channel, branch.target.connectionRevision)) {
                message(R.string.agent_log_unavailable);
                return;
            }
            text.append("\n\n").append(branch.target.platform).append(" · ").append(channel);
            for (StageResult result : branch.stages) {
                for (AgentDao.Step step : history.steps) {
                    if (!channel.equals(step.channelId) || !result.stage.stepId.equals(step.stepId)
                            || step.connectionRevision != branch.target.connectionRevision) continue;
                    text.append("\n\n").append(screen.getString(R.string.agent_log_attempt,
                            step.stepId, step.attempt, step.status));
                    if (step.reason != null) text.append(" · ").append(step.reason);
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
                        if (step.attempt == result.attempt && result.image != null) text.append("\n").append(result.image.kind)
                                .append(" · ").append(result.image.widthPx).append(" × ").append(result.image.heightPx);
                    }
                    UsageRecord charge = history.charges.get(step.requestId);
                    if (charge == null) {
                        boolean local = "package".equals(step.stepId)
                                || ("image".equals(step.stepId) && step.requestId == null && step.attempt == result.attempt && result.image != null);
                        text.append("\n").append(screen.getString(local
                                ? R.string.agent_log_local : R.string.agent_log_missing));
                    } else {
                        text.append("\n").append(charge.provider).append(" · ").append(charge.model)
                                .append("\n").append(screen.getString(R.string.agent_log_tokens,
                                        count(charge.usage.inputTokens), count(charge.usage.outputTokens),
                                        count(charge.usage.totalTokens)))
                                .append(" · ").append(charge.usage.state).append("\n").append(cost(charge));
                    }
                }
            }
        }
        show(new MaterialAlertDialogBuilder(screen).setTitle(R.string.agent_history).setMessage(text)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.agent_log_delete, (d, which) -> confirm(history.snapshot.sessionId)));
    }

    private String count(Long count) {
        return count == null ? screen.getString(R.string.agent_log_missing) : count.toString();
    }

    private String cost(UsageRecord record) {
        switch (record.settlement) {
            case SETTLED:
                return screen.getString(R.string.agent_log_cost,
                        BigDecimal.valueOf(record.estimateMicros, 6).stripTrailingZeros().toPlainString(),
                        record.currency);
            case RELEASED: return screen.getString(R.string.agent_log_released);
            default: return screen.getString(R.string.agent_log_uncertain);
        }
    }

    private void confirm(String id) {
        show(new MaterialAlertDialogBuilder(screen).setMessage(R.string.agent_log_confirm)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.agent_log_delete, (d, which) ->
                        load(() -> { store.delete(id); return R.string.agent_log_deleted; }, this::message)));
    }

    private void message(int label) {
        Toast.makeText(screen, label, Toast.LENGTH_SHORT).show();
    }
}
