package com.socialpilot.app.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.socialpilot.app.R;
import com.socialpilot.app.data.ai.AiKeyRepository.KeyStatus;
import com.socialpilot.app.data.ai.ByokKeyVerifier.Outcome;
import com.socialpilot.app.databinding.ActivityAiKeysBinding;
import com.socialpilot.app.databinding.ItemAiKeyBinding;
import com.socialpilot.app.databinding.ItemLinkRowBinding;
import com.socialpilot.app.domain.ai.BudgetInput;
import com.socialpilot.app.domain.ai.UsageSummary;
import com.socialpilot.app.domain.contract.ai.AttemptLedger;
import com.socialpilot.app.domain.contract.ai.AiTaskType;
import com.socialpilot.app.domain.contract.ai.ModelEntry;
import com.socialpilot.app.domain.contract.ai.AiRequest.Provider;
import com.socialpilot.app.ui.AiKeysViewModel.Busy;
import com.socialpilot.app.ui.AiKeysViewModel.Notice;
import com.socialpilot.app.ui.AiKeysViewModel.ProviderState;
import java.util.ArrayList;
import java.util.List;

/** BYOK settings. The full key is only ever in the input field until it is saved. */
public final class AiKeysActivity extends AppCompatActivity {
    static final int TAB_KEYS = 0;
    static final int TAB_MODELS = 1;
    static final int TAB_COST = 2;
    private static final String TAB = "aiSettingsTab";
    private AiKeysViewModel model;
    private ActivityAiKeysBinding binding;
    private int tab;

    /** Opens the part of AI settings that a failed run needs. */
    static Intent intent(Context context, int tab) {
        return new Intent(context, AiKeysActivity.class).putExtra(TAB, tab);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Keeps typed keys out of screenshots and the recent-apps thumbnail.
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
        binding = ActivityAiKeysBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        PrototypeChrome.applyInsets(getWindow(), binding.getRoot());
        PrototypeChrome.stackAtLargeText(binding.aiTabs);
        binding.header.headerTitle.setText(R.string.ai_keys_title);
        binding.header.headerBack.setOnClickListener(view -> finish());
        binding.aiTabKeys.setOnClickListener(view -> showTab(TAB_KEYS));
        binding.aiTabModels.setOnClickListener(view -> showTab(TAB_MODELS));
        binding.aiTabCost.setOnClickListener(view -> showTab(TAB_COST));
        showTab(savedInstanceState == null ? getIntent().getIntExtra(TAB, TAB_KEYS) : savedInstanceState.getInt(TAB));
        model = new ViewModelProvider(this).get(AiKeysViewModel.class);
        bind(binding.openAiKey, Provider.OPENAI, R.string.provider_openai);
        bind(binding.geminiKey, Provider.GEMINI, R.string.provider_gemini);
        AiModelsViewModel models = new ViewModelProvider(this).get(AiModelsViewModel.class);
        models.state().observe(this, state -> renderModels(models, state));
        binding.saveBudgetButton.setOnClickListener(view -> models.setLimits(
                String.valueOf(binding.dailyLimitInput.getText()), String.valueOf(binding.monthlyLimitInput.getText())));
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt(TAB, tab);
        super.onSaveInstanceState(out);
    }

    private void showTab(int next) {
        tab = next;
        View[] panels = {binding.aiKeysTab, binding.aiModelsTab, binding.aiCostTab};
        View[] buttons = {binding.aiTabKeys, binding.aiTabModels, binding.aiTabCost};
        for (int i = 0; i < panels.length; i++) {
            panels[i].setVisibility(i == next ? View.VISIBLE : View.GONE);
            buttons[i].setSelected(i == next);
        }
    }

    private void renderModels(AiModelsViewModel models, AiModelsViewModel.State state) {
        UiKit.setMessage(binding.dispatchStatus, state.dispatchEnabled ? UiKit.Tone.INFO : UiKit.Tone.WARN,
                getString(state.dispatchEnabled ? R.string.ai_dispatch_enabled : R.string.ai_dispatch_locked));
        binding.taskModels.removeAllViews();
        for (AiModelsViewModel.TaskRow row : state.rows) {
            String title = getString(row.fallback ? R.string.ai_fallback_title : taskTitle(row.task));
            List<String> labels = new ArrayList<>();
            labels.add(getString(R.string.ai_model_none));
            for (ModelEntry option : row.options) labels.add(modelName(option));
            int selected = row.options.indexOf(row.selected) + 1;
            ItemLinkRowBinding item = UiKit.linkRow(binding.taskModels, taskIcon(row), title, modelStatus(row),
                    row.options.isEmpty() ? null : view -> UiKit.choose(this, title, labels, selected, position -> {
                        ModelEntry model = position == 0 ? null : row.options.get(position - 1);
                        if (row.fallback) models.selectFallback(row.primary, model);
                        else models.select(row.task, model);
                    }));
            item.rowValue.setVisibility(View.VISIBLE);
            item.rowValue.setText(row.selected == null ? getString(R.string.ai_model_none) : row.selected.model());
        }
        if (state.saveFailed) Toast.makeText(this, R.string.ai_model_save_error, Toast.LENGTH_SHORT).show();
        binding.usageSummary.setText(usageText(state));
        renderBudget(state);
    }

    private void renderBudget(AiModelsViewModel.State state) {
        AttemptLedger.Limits limits = state.limits;
        AttemptLedger.Spend spend = state.spend;
        boolean set = limits != null && spend != null;
        binding.budgetStatus.setVisibility(set && spend.uncertainAttempts == 0 ? View.GONE : View.VISIBLE);
        binding.dailyMeter.setVisibility(set ? View.VISIBLE : View.GONE);
        binding.monthlyMeter.setVisibility(set ? View.VISIBLE : View.GONE);
        if (!set) {
            UiKit.setMessage(binding.budgetStatus, UiKit.Tone.WARN, getString(R.string.ai_budget_not_set));
        } else {
            meter(binding.dailyUsed, binding.dailyBar, spend.dayMicros, limits.dailyMicros, limits.currency);
            meter(binding.monthlyUsed, binding.monthlyBar, spend.monthMicros, limits.monthlyMicros, limits.currency);
            if (spend.uncertainAttempts != 0) UiKit.setMessage(binding.budgetStatus, UiKit.Tone.INFO,
                    getString(R.string.ai_budget_uncertain, spend.uncertainAttempts));
            // Prefill once; never overwrite what the user is typing.
            if (isEmpty(binding.dailyLimitInput)) binding.dailyLimitInput.setText(BudgetInput.format(limits.dailyMicros));
            if (isEmpty(binding.monthlyLimitInput)) binding.monthlyLimitInput.setText(BudgetInput.format(limits.monthlyMicros));
        }
        int notice;
        switch (state.budgetNotice) {
            case SAVED: notice = R.string.ai_budget_saved; break;
            case INVALID_AMOUNT: notice = R.string.ai_budget_invalid; break;
            case DAILY_ABOVE_MONTHLY: notice = R.string.ai_budget_daily_above_monthly; break;
            case SAVE_FAILED: notice = R.string.ai_budget_save_error; break;
            default: return;
        }
        Toast.makeText(this, notice, Toast.LENGTH_SHORT).show();
    }

    private static boolean isEmpty(android.widget.EditText input) {
        return input.getText() == null || input.getText().length() == 0;
    }

    private void meter(TextView label, ProgressBar bar, long used, long limit, String currency) {
        label.setText(getString(R.string.ai_budget_used, BudgetInput.format(used), BudgetInput.format(limit), currency));
        long share = limit <= 0 ? 0 : Math.min(1000, used * 1000 / limit);
        // A sliver stays visible so a small spend never reads as nothing spent.
        bar.setProgress(used > 0 ? Math.max(10, (int) share) : 0);
    }

    private String modelName(ModelEntry model) {
        return getString(R.string.ai_model_option, providerName(model.provider()), model.model());
    }

    private static int taskIcon(AiModelsViewModel.TaskRow row) {
        if (row.fallback) return R.drawable.sp_refresh;
        return switch (row.task) {
            case COMMENT_CLASSIFICATION -> R.drawable.sp_archive;
            case COMMENT_REPLY -> R.drawable.sp_nav_comments;
            case ANALYTICS_REPORT -> R.drawable.sp_chart;
            case IMAGE -> R.drawable.sp_expand;
            default -> R.drawable.sp_pencil;
        };
    }

    private String modelStatus(AiModelsViewModel.TaskRow row) {
        if (row.options.isEmpty()) return getString(R.string.ai_model_no_options);
        if (row.fallback && row.selected == null) return getString(R.string.ai_fallback_label);
        if (row.selected == null) return row.task == AiTaskType.IMAGE ? getString(R.string.ai_task_image_hint) : "";
        return switch (row.block) {
            case NONE -> "";
            case UNVERIFIED -> getString(R.string.ai_model_block_unverified);
            case CAPABILITY_UNKNOWN -> getString(R.string.ai_model_block_capability_unknown);
            case CAPABILITY_UNSUPPORTED -> getString(R.string.ai_model_block_capability_unsupported);
            case TASK_NOT_ALLOWED -> getString(R.string.ai_model_block_task);
            case OUTPUT_CAP_EXCEEDED -> getString(R.string.ai_model_block_output_cap);
            default -> getString(R.string.ai_model_block_price);
        };
    }

    private String usageText(AiModelsViewModel.State state) {
        if (state.today == null) return getString(R.string.ai_usage_unavailable);
        StringBuilder text = new StringBuilder();
        for (List<UsageSummary.Row> rows : java.util.Arrays.asList(state.today, state.month)) {
            for (UsageSummary.Row row : rows) {
                text.append(getString(R.string.ai_usage_row, providerName(row.provider), row.periodKey,
                        BudgetInput.format(row.estimatedMicros),
                        row.currency, row.settledRequests, row.uncertainRequests, row.releasedRequests)).append("\n");
            }
        }
        if (text.length() == 0) return getString(R.string.ai_usage_empty);
        return text.toString().trim();
    }

    private String providerName(Provider provider) {
        return getString(provider == Provider.OPENAI ? R.string.provider_openai : R.string.provider_gemini);
    }

    private static int taskTitle(AiTaskType task) {
        switch (task) {
            case COMMENT_CLASSIFICATION: return R.string.ai_task_comment_classification;
            case COMMENT_REPLY: return R.string.ai_task_comment_reply;
            case ANALYTICS_REPORT: return R.string.ai_task_analytics_report;
            case IMAGE: return R.string.ai_task_image;
            default: return R.string.ai_task_content_text;
        }
    }

    private void bind(ItemAiKeyBinding card, Provider provider, int title) {
        card.providerTitle.setText(title);
        card.saveKeyButton.setOnClickListener(view -> {
            card.keyInputLayout.setError(null);
            if (model.save(provider, String.valueOf(card.keyInput.getText()))) card.keyInput.setText("");
        });
        card.checkKeyButton.setOnClickListener(view -> model.check(provider));
        card.deleteKeyButton.setOnClickListener(view -> model.delete(provider));
        model.state(provider).observe(this, state -> render(card, state));
    }

    private void render(ItemAiKeyBinding card, ProviderState state) {
        boolean busy = state.busy != Busy.NONE;
        KeyStatus status = state.status;
        boolean hasKey = status != null && status.state != com.socialpilot.app.data.ai.AiKeyRepository.KeyState.NOT_SET;
        card.keyProgress.setVisibility(busy ? View.VISIBLE : View.GONE);
        card.saveKeyButton.setEnabled(state.busy != Busy.SAVING && state.busy != Busy.DELETING && state.busy != Busy.LOADING);
        card.checkKeyButton.setEnabled(!busy && hasKey);
        card.deleteKeyButton.setEnabled(state.busy != Busy.DELETING && state.busy != Busy.LOADING && hasKey);
        card.keyStatus.setText(busy ? busyText(state.busy) : hasKey ? statusText(status) : "");
        card.keyStatus.setVisibility(busy || hasKey ? View.VISIBLE : View.GONE);
        card.keyActions.setVisibility(hasKey ? View.VISIBLE : View.GONE);
        renderBadge(card.keyBadge, status);
        int outcome = outcomeText(state.outcome);
        card.keyOutcome.setVisibility(outcome == 0 || busy ? View.GONE : View.VISIBLE);
        if (outcome != 0) UiKit.setMessage(card.keyOutcome, UiKit.Tone.WARN, getString(outcome));
        if (state.notice == Notice.FORMAT_ERROR) {
            card.keyInputLayout.setError(getString(R.string.ai_key_format_error));
        } else if (state.notice == Notice.STORE_ERROR) {
            Toast.makeText(this, R.string.ai_key_store_error, Toast.LENGTH_LONG).show();
        } else if (state.notice == Notice.DELETE_ERROR) {
            Toast.makeText(this, R.string.ai_key_delete_error, Toast.LENGTH_LONG).show();
        } else if (state.notice == Notice.DELETED) {
            Toast.makeText(this, R.string.ai_key_deleted, Toast.LENGTH_SHORT).show();
        }
        if (state.notice != Notice.NONE && state.notice != Notice.FORMAT_ERROR) model.acknowledgeNotice(state.provider);
    }

    private void renderBadge(TextView badge, KeyStatus status) {
        var state = status == null ? null : status.state;
        if (state == null) {
            badge.setVisibility(View.GONE);
            return;
        }
        badge.setVisibility(View.VISIBLE);
        switch (state) {
            case NOT_SET -> UiKit.setBadge(badge, UiKit.Tone.PLAIN, 0, getString(R.string.ai_key_badge_none));
            case UNVERIFIED -> UiKit.setBadge(badge, UiKit.Tone.INFO, R.drawable.sp_clock,
                    getString(R.string.ai_key_badge_saved));
            case VALID -> UiKit.setBadge(badge, UiKit.Tone.OK, R.drawable.sp_check,
                    getString(R.string.ai_key_badge_valid));
            default -> UiKit.setBadge(badge, UiKit.Tone.WARN, R.drawable.sp_warn,
                    getString(R.string.ai_key_badge_bad));
        }
    }

    private String busyText(Busy busy) {
        switch (busy) {
            case SAVING: return getString(R.string.ai_key_saving);
            case CHECKING: return getString(R.string.ai_key_checking);
            case DELETING: return getString(R.string.ai_key_deleting);
            default: return getString(R.string.ai_key_loading);
        }
    }

    private String statusText(KeyStatus status) {
        if (status == null) return getString(R.string.ai_key_loading);
        switch (status.state) {
            case UNVERIFIED: return getString(R.string.ai_key_state_unverified, status.maskedHint);
            case VALID:
                return getString(R.string.ai_key_state_valid, status.maskedHint,
                        UiKit.time(this, status.checkedAtMillis == null ? 0 : status.checkedAtMillis));
            case INVALID: return getString(R.string.ai_key_state_invalid, status.maskedHint);
            case PERMISSION_DENIED: return getString(R.string.ai_key_state_permission, status.maskedHint);
            case UNREADABLE: return getString(R.string.ai_key_state_unreadable);
            default: return getString(R.string.ai_key_state_not_set);
        }
    }

    private static int outcomeText(Outcome outcome) {
        if (outcome == null) return 0;
        switch (outcome) {
            case RATE_LIMITED: return R.string.ai_key_outcome_rate_limited;
            case PROVIDER_UNAVAILABLE: return R.string.ai_key_outcome_provider_unavailable;
            case TIMEOUT: return R.string.ai_key_outcome_timeout;
            case NETWORK_ERROR: return R.string.ai_key_outcome_network;
            case UNEXPECTED_RESPONSE: return R.string.ai_key_outcome_unexpected;
            case OFFLINE: return R.string.ai_key_outcome_offline;
            case SUPERSEDED: return R.string.ai_key_outcome_superseded;
            case STATUS_STORAGE_FAILED: return R.string.ai_key_outcome_status_storage_failed;
            default: return 0; // Definite outcomes are already shown by the key state.
        }
    }
}
