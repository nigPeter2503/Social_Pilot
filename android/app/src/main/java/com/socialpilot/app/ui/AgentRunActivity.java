package com.socialpilot.app.ui;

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
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.databinding.ActivityAgentRunBinding;
import com.socialpilot.app.domain.agent.ChannelBranch;
import com.socialpilot.app.domain.agent.ChannelPlatform;
import com.socialpilot.app.domain.agent.PipelineInput;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import com.socialpilot.app.domain.agent.PipelineStage;
import com.socialpilot.app.domain.agent.StageResult;
import com.socialpilot.app.domain.editor.Brief;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Stream display and independent branch controls for a saved brief. */
public final class AgentRunActivity extends AppCompatActivity {
    static final String BRIEF_ID = "briefId";
    private final Map<String, BranchViews> rows = new HashMap<>();
    private ActivityAgentRunBinding binding;
    private AgentRunViewModel model;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        binding = ActivityAgentRunBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        model = new ViewModelProvider(this).get(AgentRunViewModel.class);
        String briefId = getIntent().getStringExtra(BRIEF_ID);
        if (briefId == null) {
            finish();
            return;
        }
        AppContainer app = ((SocialPilotApplication) getApplication()).container();
        binding.agentStart.setOnClickListener(view ->
                model.start(app.io, () -> loadInput(app, briefId), app.pipeline));
        model.state().observe(this, this::renderState);
        model.snapshots().observe(this, this::render);
    }

    @Override protected void onStart() {
        super.onStart();
        model.refresh();
    }

    private void renderState(AgentRunViewModel.State state) {
        boolean ready = state == AgentRunViewModel.State.READY;
        boolean invalid = state == AgentRunViewModel.State.INVALID_INPUT;
        binding.agentStart.setEnabled(ready || invalid);
        binding.agentStatus.setVisibility(state == AgentRunViewModel.State.RUNNING
                ? View.GONE : View.VISIBLE);
        if (ready) binding.agentStatus.setText(R.string.agent_ready);
        if (invalid) binding.agentStatus.setText(R.string.agent_invalid_input);
        if (state == AgentRunViewModel.State.LOADING) {
            binding.agentStatus.setText(R.string.agent_loading);
        }
    }

    private static PipelineInput loadInput(AppContainer app, String briefId) {
        Brief brief = app.briefs.loadValidated(briefId);
        if (brief == null) return null;
        Map<String, Long> revisions = new HashMap<>();
        for (Brief.Target target : brief.targets()) {
            ChannelRepository.Snapshot channel = app.channels.find(target.channelId());
            if (channel == null || !channel.connected()
                    || !target.platform().equals(channel.scope.platform)) return null;
            revisions.put(target.channelId(), channel.scope.connectionRevision);
        }
        return PipelineInput.from(brief, revisions).input;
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
        for (ChannelBranch branch : snapshot.branches) {
            String channelId = branch.target.channelId;
            BranchViews views = rows.get(channelId);
            if (views == null) {
                views = new BranchViews(branch);
                rows.put(channelId, views);
                binding.agentBranches.addView(views.row);
            }
            views.render(branch);
        }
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
        private final MaterialButton cancel = new MaterialButton(AgentRunActivity.this);
        private final MaterialButton retry = new MaterialButton(AgentRunActivity.this);

        BranchViews(ChannelBranch branch) {
            row.setOrientation(LinearLayout.VERTICAL);
            TextView title = new TextView(AgentRunActivity.this);
            title.setText(branch.target.platform == ChannelPlatform.FACEBOOK
                    ? R.string.agent_facebook : R.string.agent_instagram);
            title.setTextAppearance(com.google.android.material.R.style.TextAppearance_MaterialComponents_Subtitle1);
            status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            cancel.setText(R.string.agent_cancel);
            cancel.setOnClickListener(view -> {
                model.cancelBranch(branch.target.channelId);
                cancel.setEnabled(false);
            });
            retry.setText(R.string.agent_retry);
            retry.setOnClickListener(view -> model.retryBranch(branch.target.channelId));
            row.addView(title);
            row.addView(status);
            row.addView(content);
            row.addView(cancel);
            row.addView(retry);
        }

        void render(ChannelBranch branch) {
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
            boolean running = branch.status == ChannelBranch.Status.RUNNING;
            cancel.setVisibility(running ? View.VISIBLE : View.GONE);
            if (!running) cancel.setEnabled(true);
            retry.setVisibility(branch.resumeStage() == null ? View.GONE : View.VISIBLE);
        }
    }
}
