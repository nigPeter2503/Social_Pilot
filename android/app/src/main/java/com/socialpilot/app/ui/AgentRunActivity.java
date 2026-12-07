package com.socialpilot.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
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
import java.util.Set;

/** Stream display and independent branch controls for a saved brief. */
public final class AgentRunActivity extends AppCompatActivity {
    static final String BRIEF_ID = "briefId";
    static final String START_NOW = "startNow";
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
        binding.header.headerTitle.setText(R.string.agent_title);
        binding.header.headerBack.setOnClickListener(view -> finish());
        binding.agentBack.setOnClickListener(view -> finish());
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
        model.snapshots().observe(this, this::render);
        model.handoff().observe(this, handoff -> {
            if (handoff == null) return;
            model.acknowledgeHandoff();
            BranchViews branch = rows.get(handoff.channelId);
            if (branch != null) branch.open.setEnabled(true);
            if (handoff.saved) {
                binding.agentHandoffStatus.setVisibility(View.GONE);
                startActivity(new Intent(this, EditorPreviewActivity.class)
                        .putExtra(EditorPreviewActivity.BRIEF_ID, briefId)
                        .putExtra(EditorPreviewActivity.CHANNEL_ID, handoff.channelId)
                        .putExtra(EditorPreviewActivity.SHOW_PREVIEW, true));
            } else {
                binding.agentHandoffStatus.setText(R.string.sp_agent_open_error);
                binding.agentHandoffStatus.setVisibility(View.VISIBLE);
            }
        });
        if (state == null && getIntent().getBooleanExtra(START_NOW, false)) {
            model.startForBrief(app, briefId, app.pipeline);
        }
        getIntent().removeExtra(START_NOW);
    }

    @Override protected void onStart() {
        super.onStart();
        model.refresh();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putStringArrayList(EXPANDED, new ArrayList<>(expanded));
        super.onSaveInstanceState(out);
    }

    private void renderState(AgentRunViewModel.State state) {
        boolean ready = state == AgentRunViewModel.State.READY;
        boolean invalid = state == AgentRunViewModel.State.INVALID_INPUT;
        binding.agentStart.setEnabled(ready || invalid);
        binding.agentStart.setVisibility(state == AgentRunViewModel.State.RUNNING ? View.GONE : View.VISIBLE);
        binding.agentBack.setVisibility(state == AgentRunViewModel.State.RUNNING ? View.VISIBLE : View.GONE);
        binding.agentStatus.setVisibility(state == AgentRunViewModel.State.RUNNING
                ? View.GONE : View.VISIBLE);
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
            if (draft != null) finished++;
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
        binding.header.headerSubtitle.setText(getString(R.string.sp_agent_completed, finished, snapshot.branches.size()));
        binding.header.headerSubtitle.setVisibility(snapshot.branches.isEmpty() ? View.GONE : View.VISIBLE);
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

    private final class BranchViews {
        private final LinearLayout row = new LinearLayout(AgentRunActivity.this);
        private final TextView status = new TextView(AgentRunActivity.this);
        private final TextView content = new TextView(AgentRunActivity.this);
        private final TextView account = new TextView(AgentRunActivity.this);
        private final MaterialButton open = new MaterialButton(AgentRunActivity.this);
        private final MaterialButton cancel = new MaterialButton(AgentRunActivity.this);
        private final MaterialButton retry = new MaterialButton(AgentRunActivity.this);
        private final MaterialButton details = new MaterialButton(AgentRunActivity.this);
        private final String channelId;
        private final String name;

        BranchViews(ChannelBranch branch) {
            channelId = branch.target.channelId;
            name = getString(branch.target.platform == ChannelPlatform.FACEBOOK
                    ? R.string.agent_facebook : R.string.agent_instagram);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackgroundResource(R.drawable.sp_card);
            int padding = PrototypeChrome.dp(AgentRunActivity.this, 12);
            row.setPadding(padding, padding, padding, padding);
            details.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    androidx.core.content.ContextCompat.getColor(AgentRunActivity.this, R.color.sp_inset_surface)));
            details.setTextColor(androidx.core.content.ContextCompat.getColor(AgentRunActivity.this, R.color.sp_ink));
            TextView title = new TextView(AgentRunActivity.this);
            title.setText(name);
            title.setTextAppearance(R.style.TextAppearance_SocialPilot_Section);
            status.setTextAppearance(R.style.TextAppearance_SocialPilot_Support);
            status.setId(R.id.agentBranchStatus);
            content.setTextAppearance(R.style.TextAppearance_SocialPilot_Body);
            content.setId(R.id.agentBranchContent);
            account.setTextAppearance(R.style.TextAppearance_SocialPilot_Support);
            status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            open.setText(getString(R.string.sp_agent_open, name));
            open.setOnClickListener(view -> {
                binding.agentHandoffStatus.setVisibility(View.GONE);
                model.openDraft(app, channelId);
            });
            cancel.setText(R.string.agent_cancel);
            cancel.setOnClickListener(view -> {
                model.cancelBranch(branch.target.channelId);
                cancel.setEnabled(false);
            });
            retry.setText(R.string.agent_retry);
            retry.setOnClickListener(view -> model.retryBranch(branch.target.channelId));
            details.setOnClickListener(view -> {
                if (!expanded.add(channelId)) expanded.remove(channelId);
                renderDetails();
            });
            row.addView(title);
            row.addView(account);
            row.addView(status);
            addAction(open);
            addAction(cancel);
            addAction(retry);
            addAction(details);
            row.addView(content);
        }

        private void addAction(MaterialButton button) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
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
            status.setText(current == null ? getString(label)
                    : getString(R.string.agent_stage_status, getString(label), getString(stepLabel(current))));
            StringBuilder text = new StringBuilder();
            for (StageResult stage : branch.stages) {
                if (stage.text.isEmpty()) continue;
                if (text.length() != 0) text.append("\n\n");
                text.append(stage.text);
            }
            content.setText(text);
            String accountName = model.account(channelId);
            account.setVisibility(accountName == null ? View.GONE : View.VISIBLE);
            if (accountName != null) account.setText(getString(R.string.sp_agent_account, accountName));
            open.setVisibility(model.canOpen(draft) ? View.VISIBLE : View.GONE);
            open.setEnabled(true);
            boolean running = branch.status == ChannelBranch.Status.RUNNING;
            cancel.setVisibility(running ? View.VISIBLE : View.GONE);
            if (!running) cancel.setEnabled(true);
            retry.setVisibility(branch.resumeStage() == null ? View.GONE : View.VISIBLE);
            status.setTextColor(androidx.core.content.ContextCompat.getColor(AgentRunActivity.this,
                    draft != null ? R.color.sp_success : branch.status == ChannelBranch.Status.FAILED
                            ? R.color.sp_error : R.color.sp_muted));
            renderDetails();
        }

        private void renderDetails() {
            boolean hasContent = content.length() != 0;
            boolean openDetails = expanded.contains(channelId);
            details.setVisibility(hasContent ? View.VISIBLE : View.GONE);
            details.setText(getString(openDetails ? R.string.sp_agent_hide_details : R.string.sp_agent_show_details, name));
            content.setVisibility(hasContent && openDetails ? View.VISIBLE : View.GONE);
        }
    }
}
