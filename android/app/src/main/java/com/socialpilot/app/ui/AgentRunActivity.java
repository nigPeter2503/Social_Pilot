package com.socialpilot.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.button.MaterialButton;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.core.AppContainer;
import com.socialpilot.app.data.local.BriefEntity;
import com.socialpilot.app.databinding.ActivityAgentRunBinding;
import com.socialpilot.app.domain.agent.ChannelBranch;
import com.socialpilot.app.domain.agent.ChannelPackage;
import com.socialpilot.app.domain.agent.ChannelPlatform;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import com.socialpilot.app.domain.agent.PipelineStage;
import com.socialpilot.app.domain.agent.StageResult;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Stream display and independent branch controls for a saved brief. */
public final class AgentRunActivity extends AppCompatActivity {
    static final String BRIEF_ID = "briefId";
    static final String START_NOW = "startNow";
    private static final String SESSION_ID = "agentSessionId";
    private AgentHistoryDialog history;
    private static final String EXPANDED = "expandedBranches";
    private final Map<String, BranchViews> rows = new HashMap<>();
    private final Set<String> expanded = new HashSet<>();
    private ActivityAgentRunBinding binding;
    private AgentRunViewModel model;
    private AppContainer app;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        binding = ActivityAgentRunBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        PrototypeChrome.applyHeroInsets(getWindow(), binding.getRoot(), binding.agentHero);
        binding.agentUp.setOnClickListener(view -> requestBack());
        binding.agentBack.setOnClickListener(view -> requestBack());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { requestBack(); }
        });
        if (state != null) {
            ArrayList<String> stored = state.getStringArrayList(EXPANDED);
            if (stored != null) expanded.addAll(stored);
        }
        model = new ViewModelProvider(this).get(AgentRunViewModel.class);
        String briefId = getIntent().getStringExtra(BRIEF_ID);
        if (briefId == null) {
            finish();
            return;
        }
        app = ((SocialPilotApplication) getApplication()).container();
        app.io.execute(() -> {
            BriefEntity brief = app.database.briefs().get(briefId);
            if (brief != null) runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) binding.agentBrief.setText(brief.topic);
            });
        });
        binding.agentStart.setOnClickListener(view -> model.startForBrief(app, briefId, app.pipeline));
        model.state().observe(this, this::renderState);
        model.offline().observe(this, offline -> {
            if (!Boolean.TRUE.equals(offline)) return;
            model.acknowledgeOffline();
            Toast.makeText(this, R.string.agent_offline, Toast.LENGTH_LONG).show();
        });
        model.snapshots().observe(this, this::render);
        model.packageChanges().observe(this, changes -> {
            PipelineSnapshot snapshot = model.snapshots().getValue();
            if (snapshot != null) render(snapshot);
        });
        model.handoff().observe(this, channelId -> {
            if (channelId == null) return;
            model.acknowledgeHandoff();
            startActivity(new Intent(this, EditorPreviewActivity.class)
                    .putExtra(EditorPreviewActivity.BRIEF_ID, briefId)
                    .putExtra(EditorPreviewActivity.CHANNEL_ID, channelId)
                    .putExtra(EditorPreviewActivity.SHOW_PREVIEW, true));
        });
        if (app.agentHistory != null) {
            history = new AgentHistoryDialog(this, app.agentHistory, app.io, briefId, app.channels::wasRetired);
            binding.agentHistory.setVisibility(View.VISIBLE);
            binding.agentHistory.setOnClickListener(v -> history.open());
        }
        String savedId = state == null ? null : state.getString(SESSION_ID);
        if (savedId != null && app.agentHistory != null) {
            model.loadSession(app, briefId, app.pipeline, savedId);
        } else if (state == null && getIntent().getBooleanExtra(START_NOW, false)) {
            model.startForBrief(app, briefId, app.pipeline);
        }
        getIntent().removeExtra(START_NOW);
    }

    private void requestBack() {
        if (!model.workInProgress()) {
            finish();
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.agent_stop_title)
                .setMessage(R.string.agent_stop_message)
                .setNegativeButton(R.string.agent_keep_running, null)
                .setPositiveButton(R.string.agent_stop_and_leave, (dialog, action) -> {
                    model.stop();
                    finish();
                })
                .show();
    }

    @Override protected void onStart() {
        super.onStart();
        model.refresh();
    }

    @Override protected void onStop() {
        if (history != null) history.close();
        super.onStop();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putString(SESSION_ID, model.currentSessionId());
        out.putStringArrayList(EXPANDED, new ArrayList<>(expanded));
        super.onSaveInstanceState(out);
    }

    private void renderState(AgentRunViewModel.State state) {
        boolean ready = state == AgentRunViewModel.State.READY;
        boolean invalid = state == AgentRunViewModel.State.INVALID_INPUT;
        binding.agentStart.setEnabled(ready || invalid);
        binding.agentStart.setVisibility(state == AgentRunViewModel.State.RUNNING ? View.GONE : View.VISIBLE);
        binding.agentBack.setText(model.workInProgress() ? R.string.sp_agent_stop_all : R.string.sp_agent_drafts);
        if (ready || invalid || state == AgentRunViewModel.State.LOADING) {
            binding.agentStatus.setVisibility(View.VISIBLE);
        }
        if (ready) binding.agentStatus.setText(R.string.agent_ready);
        if (invalid) binding.agentStatus.setText(R.string.agent_invalid_input);
        if (state == AgentRunViewModel.State.LOADING) {
            binding.agentStatus.setText(R.string.agent_loading);
        }
    }

    private void render(PipelineSnapshot snapshot) {
        binding.agentEmpty.setVisibility(snapshot.branches.isEmpty() ? View.VISIBLE : View.GONE);
        Iterator<Map.Entry<String, BranchViews>> iterator = rows.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, BranchViews> entry = iterator.next();
            if (snapshot.branch(entry.getKey()) == null) {
                binding.agentBranches.removeView(entry.getValue().row);
                iterator.remove();
            }
        }
        int finished = 0;
        for (ChannelBranch branch : snapshot.branches) {
            String channelId = branch.target.channelId;
            ChannelPackage draft = ChannelPackage.of(snapshot, channelId);
            if (draft != null && model.packageState(channelId) == AgentRunViewModel.PackageState.SAVED) finished++;
            BranchViews views = rows.get(channelId);
            if (views == null) {
                views = new BranchViews(branch);
                rows.put(channelId, views);
            }
            views.render(branch, draft);
        }
        int total = snapshot.branches.size();
        binding.agentScore.setVisibility(total == 0 ? View.GONE : View.VISIBLE);
        binding.agentCount.setText(getString(R.string.sp_agent_count, finished, total));
        binding.agentCount.setContentDescription(getString(R.string.sp_agent_completed, finished, total));
        binding.agentCountLabel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        String note = total == 0 || finished == 0 ? ""
                : getString(finished == total ? R.string.sp_agent_all_saved : R.string.sp_agent_open_ready);
        binding.agentStatus.setVisibility(note.isEmpty() ? View.GONE : View.VISIBLE);
        if (!note.contentEquals(binding.agentStatus.getText())) binding.agentStatus.setText(note);
        binding.agentBack.setText(model.workInProgress() ? R.string.sp_agent_stop_all : R.string.sp_agent_drafts);
    }

    static int stepLabel(PipelineStage step) {
        switch (step) {
            case OUTLINE: return R.string.agent_step_outline;
            case DRAFT: return R.string.agent_step_draft;
            case RULE_CHECK: return R.string.agent_step_rule_check;
            case IMAGE_PROMPT: return R.string.agent_step_image_prompt;
            case IMAGE: return R.string.agent_step_image;
            case PACKAGE: return R.string.agent_step_package;
        }
        throw new AssertionError(step);
    }

    private static int recoveryFor(StageResult stage) {
        if (stage.budgetStopped || "BUDGET_LIMIT_REACHED".equals(stage.rejection)
                || "BUDGET_NOT_SET".equals(stage.rejection) || "BUDGET_NOT_CONFIGURED".equals(stage.rejection)
                || "BUDGET_LIMIT_REACHED".equals(stage.imageReason)) return R.string.agent_recovery_budget;
        if (stage.error != null) {
            switch (stage.error.code) {
                case CONTENT_BLOCKED: return R.string.agent_recovery_content;
                case CONNECTION_FAILED:
                case TIMEOUT: return R.string.agent_recovery_network;
                case INVALID_CREDENTIAL:
                case PERMISSION_DENIED: return R.string.agent_recovery_credentials;
                case RATE_LIMITED:
                case PROVIDER_UNAVAILABLE: return R.string.agent_recovery_later;
                case QUOTA_EXHAUSTED: return R.string.agent_recovery_budget;
                default: break;
            }
        }
        if ("KEY_NOT_VERIFIED".equals(stage.block) || "KEY_NOT_USABLE".equals(stage.rejection)) {
            return R.string.agent_recovery_credentials;
        }
        if ("STALE_CHANNEL".equals(stage.imageReason) || "STALE_CHANNEL".equals(stage.rejection)) {
            return R.string.agent_recovery_connection;
        }
        if ("NO_MODEL_SELECTED".equals(stage.rejection) || "MODEL_BLOCKED".equals(stage.rejection)) {
            return R.string.agent_recovery_model;
        }
        if ("OFFLINE".equals(stage.rejection) || "OFFLINE".equals(stage.imageReason)) {
            return R.string.agent_recovery_network;
        }
        return R.string.agent_recovery_generic;
    }

    private final class BranchViews {
        private final LinearLayout row = UiKit.card(binding.agentBranches);
        private final TextView badge;
        private final TextView account;
        private final TextView status;
        private final TextView step;
        private final TextView recovery;
        private final TextView review;
        private final TextView content;
        private final View[] progress = new View[PipelineStage.values().length];
        private final LinearLayout track;
        private final MaterialButton save;
        private final MaterialButton open;
        private final MaterialButton settings;
        private final MaterialButton retry;
        private final MaterialButton retryAfterSettings;
        private final MaterialButton cancel;
        private final MaterialButton details;
        private final String channelId;
        private final String name;

        BranchViews(ChannelBranch branch) {
            channelId = branch.target.channelId;
            name = getString(branch.target.platform == ChannelPlatform.FACEBOOK
                    ? R.string.agent_facebook : R.string.agent_instagram);
            LinearLayout header = UiKit.identity(row, branch.target.platform == ChannelPlatform.INSTAGRAM, name, null);
            account = (TextView) ((LinearLayout) header.getChildAt(1)).getChildAt(1);
            badge = UiKit.badge(header);
            track = UiKit.row(row, 4);
            track.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            for (int i = 0; i < progress.length; i++) {
                progress[i] = new View(AgentRunActivity.this);
                track.addView(progress[i], new LinearLayout.LayoutParams(0, UiKit.dp(AgentRunActivity.this, 6), 1));
            }
            LinearLayout state = UiKit.column(row, 4);
            status = UiKit.text(state, R.style.TextAppearance_SocialPilot_Label, "");
            status.setId(R.id.agentBranchStatus);
            status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            step = UiKit.text(state, R.style.TextAppearance_SocialPilot_Support, "");
            recovery = UiKit.text(state, R.style.TextAppearance_SocialPilot_Body, "");
            review = UiKit.text(row, R.style.TextAppearance_SocialPilot_Body, "");
            review.setId(R.id.agentBranchReview);
            save = UiKit.fullWidth(UiKit.primary(row, getString(R.string.agent_save_again, name), 0,
                    view -> model.retrySave(channelId)));
            open = UiKit.fullWidth(UiKit.primary(row, getString(R.string.sp_agent_open, name), 0,
                    view -> model.openDraft(channelId)));
            LinearLayout fixes = UiKit.row(row, 8);
            PrototypeChrome.stackAtLargeText(fixes);
            settings = UiKit.primary(fixes, "", 0, null);
            retryAfterSettings = UiKit.textButton(fixes, getString(R.string.agent_retry_named, name), 0, this::retry);
            retry = UiKit.outline(row, getString(R.string.agent_retry_named, name), 0, this::retry);
            LinearLayout quiet = UiKit.row(row, 0);
            quiet.setShowDividers(LinearLayout.SHOW_DIVIDER_NONE);
            PrototypeChrome.stackAtLargeText(quiet);
            ((LinearLayout.LayoutParams) quiet.getLayoutParams()).setMarginStart(-UiKit.dp(AgentRunActivity.this, 8));
            cancel = UiKit.textButton(quiet, getString(R.string.sp_agent_stop_channel, name), 0, null);
            cancel.setOnClickListener(view -> {
                model.cancelBranch(channelId);
                cancel.setEnabled(false);
            });
            details = UiKit.textButton(quiet, "", 0, view -> {
                if (!expanded.add(channelId)) expanded.remove(channelId);
                renderDetails();
            });
            content = UiKit.text(row, R.style.TextAppearance_SocialPilot_Body, "");
            content.setId(R.id.agentBranchContent);
        }

        private void retry(View button) {
            button.setEnabled(false);
            if (!model.retryBranch(channelId)) button.setEnabled(true);
        }

        void render(ChannelBranch branch, ChannelPackage draft) {
            boolean running = branch.status == ChannelBranch.Status.RUNNING;
            int label = switch (branch.status) {
                case RUNNING -> R.string.agent_running;
                case CANCELLED -> R.string.agent_cancelled;
                case INTERRUPTED -> R.string.agent_interrupted;
                case FAILED -> R.string.agent_failed;
                default -> R.string.agent_finished;
            };
            PipelineStage current = branch.failedStage;
            if (running) {
                for (StageResult stage : branch.stages) {
                    if (stage.status == StageResult.Status.RUNNING
                            || stage.status == StageResult.Status.NOT_STARTED) {
                        current = stage.stage;
                        break;
                    }
                }
            }
            AgentRunViewModel.PackageState stored = model.packageState(channelId);
            boolean saved = draft != null && stored == AgentRunViewModel.PackageState.SAVED;
            boolean unsaved = stored == AgentRunViewModel.PackageState.FAILED;
            boolean outdated = stored == AgentRunViewModel.PackageState.OUTDATED;
            boolean failed = branch.status == ChannelBranch.Status.FAILED || unsaved || outdated;
            UiKit.setBadge(badge, saved ? UiKit.Tone.OK : failed ? UiKit.Tone.WARN
                            : running ? UiKit.Tone.INFO : UiKit.Tone.PLAIN,
                    saved ? R.drawable.sp_check : failed ? R.drawable.sp_warn : R.drawable.sp_clock,
                    getString(saved ? R.string.sp_agent_saved : label));
            String state = current == null ? getString(label)
                    : getString(R.string.agent_stage_status, getString(label), getString(stepLabel(current)));
            if (saved) state = getString(R.string.sp_agent_saved);
            if (!Objects.equals(status.getText().toString(), state)) status.setText(state);
            status.setVisibility(saved ? View.GONE : View.VISIBLE);
            renderSteps(current, saved, running, failed);
            int help = branch.status == ChannelBranch.Status.FAILED && current != null
                    ? recoveryFor(branch.stage(current)) : 0;
            if (unsaved) help = R.string.agent_save_failed;
            else if (outdated) help = R.string.agent_autosave_failed;
            else if (stored == AgentRunViewModel.PackageState.SAVING) help = R.string.agent_autosaving;
            recovery.setVisibility(help == 0 ? View.GONE : View.VISIBLE);
            if (help != 0) {
                String message = getString(help, name);
                if (!message.contentEquals(recovery.getText())) recovery.setText(message);
            }
            save.setVisibility(unsaved ? View.VISIBLE : View.GONE);
            String notice = branch.ruleCheck == null ? null
                    : RuleCheckText.notice(AgentRunActivity.this, branch.ruleCheck);
            review.setVisibility(notice == null ? View.GONE : View.VISIBLE);
            if (notice != null && !notice.contentEquals(review.getText())) review.setText(notice);
            StringBuilder text = new StringBuilder();
            for (StageResult stage : branch.stages) {
                if (stage.text.isEmpty()) continue;
                if (text.length() != 0) text.append("\n\n");
                text.append(stage.stage == PipelineStage.RULE_CHECK && branch.ruleCheck != null
                        ? RuleCheckText.result(AgentRunActivity.this, branch.ruleCheck, stage.text) : stage.text);
            }
            content.setText(text);
            String accountName = model.account(channelId);
            account.setVisibility(accountName == null ? View.GONE : View.VISIBLE);
            if (accountName != null) account.setText(accountName);
            open.setVisibility(saved ? View.VISIBLE : View.GONE);
            cancel.setVisibility(running ? View.VISIBLE : View.GONE);
            if (!running) cancel.setEnabled(true);
            boolean canRetry = branch.resumeStage() != null;
            boolean fixFirst = renderSettingsAction(help);
            retry.setVisibility(canRetry && !fixFirst ? View.VISIBLE : View.GONE);
            retryAfterSettings.setVisibility(canRetry && fixFirst ? View.VISIBLE : View.GONE);
            retry.setEnabled(canRetry);
            retryAfterSettings.setEnabled(canRetry);
            ((View) settings.getParent()).setVisibility(fixFirst ? View.VISIBLE : View.GONE);
            renderDetails();
        }

        private void renderSteps(PipelineStage current, boolean saved, boolean running, boolean failed) {
            boolean visible = !saved && current != null;
            track.setVisibility(visible ? View.VISIBLE : View.GONE);
            step.setVisibility(visible ? View.VISIBLE : View.GONE);
            if (!visible) return;
            int at = current.ordinal();
            for (int i = 0; i < progress.length; i++) {
                int color = i < at || i == at && running ? R.color.sp_accent
                        : i == at && failed ? R.color.sp_warning : R.color.sp_border;
                progress[i].setBackground(PrototypeChrome.rounded(AgentRunActivity.this, color, 0, 3));
            }
            String position = running && at + 1 < progress.length
                    ? getString(R.string.sp_agent_step_next, at + 1, progress.length,
                            getString(stepLabel(PipelineStage.values()[at + 1])))
                    : getString(R.string.sp_agent_step_of, at + 1, progress.length);
            if (!position.contentEquals(step.getText())) step.setText(position);
        }

        /** A setup problem is fixed in AI settings, so that action comes before trying again. */
        private boolean renderSettingsAction(int help) {
            int tab = help == R.string.agent_recovery_model ? AiKeysActivity.TAB_MODELS
                    : help == R.string.agent_recovery_budget ? AiKeysActivity.TAB_COST
                    : help == R.string.agent_recovery_credentials ? AiKeysActivity.TAB_KEYS : -1;
            settings.setVisibility(tab < 0 ? View.GONE : View.VISIBLE);
            if (tab < 0) return false;
            settings.setText(tab == AiKeysActivity.TAB_MODELS ? R.string.sp_agent_pick_model
                    : tab == AiKeysActivity.TAB_COST ? R.string.sp_agent_check_budget : R.string.sp_agent_check_key);
            settings.setOnClickListener(view -> startActivity(AiKeysActivity.intent(AgentRunActivity.this, tab)));
            return true;
        }

        private void renderDetails() {
            boolean hasContent = content.length() != 0;
            boolean openDetails = expanded.contains(channelId);
            details.setVisibility(hasContent ? View.VISIBLE : View.GONE);
            details.setText(getString(openDetails
                    ? R.string.sp_agent_hide_details : R.string.sp_agent_show_details, name));
            ((View) details.getParent()).setVisibility(hasContent || cancel.getVisibility() == View.VISIBLE
                    ? View.VISIBLE : View.GONE);
            content.setVisibility(hasContent && openDetails ? View.VISIBLE : View.GONE);
            // A text action brings its own 48dp of height, so the card needs less space under it.
            boolean endsWithAction = details.getParent() instanceof View quiet
                    && quiet.getVisibility() == View.VISIBLE && content.getVisibility() != View.VISIBLE;
            row.setPadding(row.getPaddingLeft(), row.getPaddingTop(), row.getPaddingRight(),
                    endsWithAction ? UiKit.dp(AgentRunActivity.this, 8) : row.getPaddingTop());
        }
    }
}
