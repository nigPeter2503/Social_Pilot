package com.socialpilot.app.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import com.socialpilot.app.data.ai.pipeline.ChannelPipeline;
import com.socialpilot.app.data.ai.pipeline.RoomAgentStore;
import com.socialpilot.app.domain.agent.PipelineInput;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/** Launches the real run screen in the second process with a prepared, synthetic brief. */
public final class AgentRecoveryUi {
    private AgentRecoveryUi() {}

    public static PipelineSnapshot reopen(RoomAgentStore store, ChannelPipeline pipeline, PipelineInput input,
                                          long revision, Map<String, String> parents, String sessionId) {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var intent = new Intent(instrumentation.getTargetContext(), AgentRunActivity.class)
                .putExtra(AgentRunActivity.BRIEF_ID, input.briefId);
        ArrayDeque<Runnable> jobs = new ArrayDeque<>();
        AtomicReference<PipelineSnapshot> result = new AtomicReference<>();
        try (ActivityScenario<AgentRunActivity> screen = ActivityScenario.launch(intent)) {
            screen.onActivity(activity -> {
                var model = new ViewModelProvider(activity).get(AgentRunViewModel.class);
                model.loadWithHistory(jobs::add, () -> new AgentRunViewModel.RunInput(input, revision,
                        parents, Collections.emptyMap()), store, pipeline, sessionId);
            });
            jobs.remove().run();
            instrumentation.waitForIdleSync();
            screen.onActivity(activity -> {
                var model = new ViewModelProvider(activity).get(AgentRunViewModel.class);
                result.set(model.snapshots().getValue());
                assertNotNull(result.get());
                assertEquals(sessionId, result.get().sessionId);
                assertFalse(model.workInProgress());
                ViewGroup branches = activity.findViewById(R.id.agentBranches);
                assertEquals(2, branches.getChildCount());
                TextView label = branches.getChildAt(0).findViewById(R.id.agentBranchStatus);
                assertTrue(label.isShown());
                assertEquals(activity.getString(R.string.agent_stage_status,
                        activity.getString(R.string.agent_interrupted),
                        activity.getString(R.string.agent_step_outline)), label.getText().toString());
                TextView content = branches.getChildAt(0).findViewById(R.id.agentBranchContent);
                assertEquals("partial", content.getText().toString());
                assertTrue(jobs.isEmpty());
            });
        }
        return result.get();
    }
}
