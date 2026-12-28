package com.socialpilot.app.ui;

import android.content.Intent;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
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
        PrototypeChrome.applyInsets(getWindow(), binding.getRoot());
        binding.header.headerTitle.setText(R.string.sp_agent_scope);
        binding.header.headerBack.setOnClickListener(view -> requestBack());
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
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                params.bottomMargin = PrototypeChrome.dp(this, 12);
                binding.agentBranches.addView(views.row, params);
            }
            views.render(branch, draft);
        }
        String summary = getString(R.string.sp_agent_completed, finished, snapshot.branches.size());
        if (finished > 0 && finished < snapshot.branches.size()) summary += "\n" + getString(R.string.sp_agent_open_ready);
        if (!summary.contentEquals(binding.agentStatus.getText())) binding.agentStatus.setText(summary);
        binding.agentBack.setText(model.workInProgress() ? R.string.sp_agent_stop_all : R.string.sp_agent_drafts);
    }

    private int stepLabel(PipelineStage step) {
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

    private MaterialButton branchAction(int layout) {
        return (MaterialButton) getLayoutInflater().inflate(layout, binding.agentBranches, false);
    }

    private final class BranchViews {
        private final LinearLayout row = new LinearLayout(AgentRunActivity.this);
        private final TextView status = new TextView(AgentRunActivity.this);
        private final TextView content = new TextView(AgentRunActivity.this);
        private final TextView account = new TextView(AgentRunActivity.this);
        private final View[] progress = new View[3];
        private final TextView recovery = new TextView(AgentRunActivity.this);
        private final TextView review = new TextView(AgentRunActivity.this);
        private final MaterialButton save = branchAction(R.layout.item_workspace_outline_action);
        private final MaterialButton open = new MaterialButton(AgentRunActivity.this);
        private final MaterialButton cancel = branchAction(R.layout.item_workspace_text_action);
        private final MaterialButton retry = branchAction(R.layout.item_workspace_outline_action);
        private final ImageButton details = new ImageButton(AgentRunActivity.this);
        private int cardTone = -1;
        private final String channelId;
        private final String name;

        BranchViews(ChannelBranch branch) {
            channelId = branch.target.channelId;
            name = getString(branch.target.platform == ChannelPlatform.FACEBOOK
                    ? R.string.agent_facebook : R.string.agent_instagram);
            row.setOrientation(LinearLayout.VERTICAL);
            int padding = PrototypeChrome.dp(AgentRunActivity.this, 16);
            row.setPadding(padding, padding, padding, padding);
            TextView title = new TextView(AgentRunActivity.this);
            title.setText(name);
            title.setTextAppearance(R.style.TextAppearance_SocialPilot_Section);
            status.setTextAppearance(R.style.TextAppearance_SocialPilot_Label);
            status.setTextSize(13);
            ViewCompat.setAccessibilityHeading(title, true);
            status.setId(R.id.agentBranchStatus);
            content.setTextAppearance(R.style.TextAppearance_SocialPilot_Body);
            content.setId(R.id.agentBranchContent);
            account.setTextAppearance(R.style.TextAppearance_SocialPilot_Support);
            status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            open.setText(getString(R.string.sp_agent_open, name));
            open.setOnClickListener(view -> model.openDraft(channelId));
            cancel.setText(getString(R.string.sp_agent_stop_channel, name));
            cancel.setOnClickListener(view -> {
                model.cancelBranch(branch.target.channelId);
                cancel.setEnabled(false);
            });
            retry.setText(getString(R.string.agent_retry_named, name));
            retry.setOnClickListener(view -> {
                retry.setEnabled(false);
                if (!model.retryBranch(channelId)) retry.setEnabled(true);
            });
            android.util.TypedValue ripple = new android.util.TypedValue();
            getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true);
            details.setBackgroundResource(ripple.resourceId);
            details.setImageResource(R.drawable.sp_nav_drafts);
            details.setImageTintList(android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(AgentRunActivity.this, R.color.sp_accent)));
            details.setOnClickListener(view -> {
                if (!expanded.add(channelId)) expanded.remove(channelId);
                renderDetails();
            });
            LinearLayout header = new LinearLayout(AgentRunActivity.this);
            header.addView(PrototypeChrome.channelTile(AgentRunActivity.this,
                    branch.target.platform == ChannelPlatform.INSTAGRAM, 39));
            LinearLayout identity = new LinearLayout(AgentRunActivity.this);
            identity.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams identityParams = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
            identityParams.setMarginStart(PrototypeChrome.dp(AgentRunActivity.this, 10));
            header.addView(identity, identityParams);
            identity.addView(title);
            identity.addView(account);
            int target = PrototypeChrome.dp(AgentRunActivity.this, 48);
            header.addView(details, target, target);
            row.addView(header);
            LinearLayout track = new LinearLayout(AgentRunActivity.this);
            track.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            for (int i = 0; i < progress.length; i++) {
                View segment = new View(AgentRunActivity.this);
                LinearLayout.LayoutParams part = new LinearLayout.LayoutParams(
                        0, PrototypeChrome.dp(AgentRunActivity.this, 4), 1);
                if (i != 0) part.setMarginStart(PrototypeChrome.dp(AgentRunActivity.this, 4));
                track.addView(segment, part);
                progress[i] = segment;
            }
            LinearLayout.LayoutParams trackParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            trackParams.topMargin = PrototypeChrome.dp(AgentRunActivity.this, 8);
            trackParams.bottomMargin = PrototypeChrome.dp(AgentRunActivity.this, 6);
            row.addView(track, trackParams);
            row.addView(status);
            recovery.setTextAppearance(R.style.TextAppearance_SocialPilot_Support);
            row.addView(recovery);
            review.setTextAppearance(R.style.TextAppearance_SocialPilot_Body);
            review.setId(R.id.agentBranchReview);
            LinearLayout.LayoutParams reviewParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            reviewParams.topMargin = PrototypeChrome.dp(AgentRunActivity.this, 6);
            row.addView(review, reviewParams);
            save.setText(getString(R.string.agent_save_again, name));
            save.setOnClickListener(view -> model.retrySave(channelId));
            addAction(save);
            addAction(open);
            addAction(cancel);
            addAction(retry);
            row.addView(content);
        }

        private void addAction(MaterialButton button) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            params.topMargin = PrototypeChrome.dp(AgentRunActivity.this, 8);
            row.addView(button, params);
        }

        void render(ChannelBranch branch, ChannelPackage draft) {
            int label;
            switch (branch.status) {
                case RUNNING: label = R.string.agent_running; break;
                case CANCELLED: label = R.string.agent_cancelled; break;
                case INTERRUPTED: label = R.string.agent_interrupted; break;
                case FAILED: label = R.string.agent_failed; break;
                default: label = R.string.agent_finished;
            }
            PipelineStage current = branch.failedStage;
            if (branch.status == ChannelBranch.Status.RUNNING) {
                for (StageResult stage : branch.stages) {
                    if (stage.status == StageResult.Status.RUNNING
                            || stage.status == StageResult.Status.NOT_STARTED) {
                        current = stage.stage;
                        break;
                    }
                }
            }
            String state = current == null ? getString(label)
                    : getString(R.string.agent_stage_status, getString(label), getString(stepLabel(current)));
            AgentRunViewModel.PackageState stored = model.packageState(channelId);
            boolean saved = draft != null && stored == AgentRunViewModel.PackageState.SAVED;
            if (saved) state = getString(R.string.sp_agent_saved);
            if (!Objects.equals(status.getText().toString(), state)) status.setText(state);
            int help = branch.status == ChannelBranch.Status.FAILED && current != null
                    ? recoveryFor(branch.stage(current)) : 0;
            boolean unsaved = stored == AgentRunViewModel.PackageState.FAILED;
            boolean outdated = stored == AgentRunViewModel.PackageState.OUTDATED;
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
            boolean running = branch.status == ChannelBranch.Status.RUNNING;
            cancel.setVisibility(running ? View.VISIBLE : View.GONE);
            if (!running) cancel.setEnabled(true);
            boolean canRetry = branch.resumeStage() != null;
            retry.setVisibility(canRetry ? View.VISIBLE : View.GONE);
            retry.setEnabled(canRetry);
            boolean failed = branch.status == ChannelBranch.Status.FAILED || unsaved || outdated;
            int color = saved ? R.color.sp_success : failed ? R.color.sp_warning
                    : running ? R.color.sp_accent : R.color.sp_muted;
            status.setTextColor(ContextCompat.getColor(AgentRunActivity.this, color));
            PrototypeChrome.setStatusMark(status, saved ? R.drawable.sp_check
                    : failed ? R.drawable.sp_warn : R.drawable.sp_clock);
            int tone = saved || failed || running ? color : 0;
            if (cardTone != tone) {
                cardTone = tone;
                PrototypeChrome.setAccentedCard(row, tone);
            }
            int filled = saved ? 3 : draft != null ? 2 : current == null ? 0 : current.ordinal() < 3 ? 1 : 2;
            for (int i = 0; i < progress.length; i++) {
                progress[i].setBackground(PrototypeChrome.rounded(AgentRunActivity.this,
                        i < filled ? color : R.color.sp_border, 0, 4));
            }
            renderDetails();
        }

        private void renderDetails() {
            boolean hasContent = content.length() != 0;
            boolean openDetails = expanded.contains(channelId);
            details.setVisibility(hasContent ? View.VISIBLE : View.GONE);
            details.setContentDescription(getString(openDetails
                    ? R.string.sp_agent_hide_details : R.string.sp_agent_show_details, name));
            details.setSelected(openDetails);
            content.setVisibility(hasContent && openDetails ? View.VISIBLE : View.GONE);
        }
    }
}
