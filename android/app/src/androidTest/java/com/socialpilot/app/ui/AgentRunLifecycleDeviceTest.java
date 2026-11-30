package com.socialpilot.app.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;

import android.content.Intent;
import android.view.ViewGroup;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.ai.pipeline.ChannelPipeline;
import com.socialpilot.app.domain.agent.ChannelBranch;
import com.socialpilot.app.domain.agent.ChannelPlatform;
import com.socialpilot.app.domain.agent.ChannelTarget;
import com.socialpilot.app.domain.agent.PipelineInput;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import com.socialpilot.app.domain.contract.ai.AiRequest;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public final class AgentRunLifecycleDeviceTest {
    @Test public void recreationKeepsPendingRunAndRetryOnlyChangesSelectedBranch() {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        Intent intent = new Intent(instrumentation.getTargetContext(), AgentRunActivity.class)
                .putExtra(AgentRunActivity.BRIEF_ID, "brief-fixture");
        PipelineInput input = new PipelineInput("brief-fixture", "Topic", "Goal", "Audience", "Tone",
                "vi", Collections.emptyList(), Arrays.asList(
                new ChannelTarget("fb", ChannelPlatform.FACEBOOK, 1),
                new ChannelTarget("ig", ChannelPlatform.INSTAGRAM, 1)));
        ArrayDeque<Runnable> work = new ArrayDeque<>();
        AiGateway gateway = new AiGateway(task -> null, new EnumMap<>(
                AiRequest.Provider.class), provider -> false, null, work::addLast,
                System::currentTimeMillis);
        ChannelPipeline pipeline = new ChannelPipeline(gateway, work::addLast, System::currentTimeMillis);
        AgentRunViewModel[] original = new AgentRunViewModel[1];
        PipelineSnapshot[] before = new PipelineSnapshot[1];
        ChannelBranch[] instagram = new ChannelBranch[1];
        int[] pending = new int[1];

        try (ActivityScenario<AgentRunActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> {
                original[0] = new ViewModelProvider(activity).get(AgentRunViewModel.class);
                original[0].start(Runnable::run, () -> input, pipeline);
            });
            instrumentation.waitForIdleSync();
            scenario.onActivity(activity -> {
                before[0] = original[0].snapshots().getValue();
                assertEquals(ChannelBranch.Status.RUNNING, before[0].branch("fb").status);
                assertEquals(ChannelBranch.Status.RUNNING, before[0].branch("ig").status);
                pending[0] = work.size();
            });

            scenario.recreate();
            scenario.onActivity(activity -> {
                AgentRunViewModel model = new ViewModelProvider(activity).get(AgentRunViewModel.class);
                assertSame(original[0], model);
                assertEquals(before[0].sessionId, model.snapshots().getValue().sessionId);
                assertEquals(pending[0], work.size());
                assertFalse(activity.findViewById(R.id.agentStart).isEnabled());
                assertEquals(2, ((ViewGroup) activity.findViewById(R.id.agentBranches)).getChildCount());
                model.cancelBranch("fb");
                drain(work);
            });
            instrumentation.waitForIdleSync();
            scenario.onActivity(activity -> {
                PipelineSnapshot snapshot = original[0].snapshots().getValue();
                assertEquals(ChannelBranch.Status.CANCELLED, snapshot.branch("fb").status);
                instagram[0] = snapshot.branch("ig");
                assertEquals(ChannelBranch.Status.FAILED, instagram[0].status);
                original[0].retryBranch("fb");
                drain(work);
            });
            instrumentation.waitForIdleSync();
            scenario.onActivity(activity -> {
                PipelineSnapshot snapshot = original[0].snapshots().getValue();
                assertEquals(before[0].sessionId, snapshot.sessionId);
                assertEquals(ChannelBranch.Status.FAILED, snapshot.branch("fb").status);
                assertSame(instagram[0], snapshot.branch("ig"));
            });
        }
    }

    private static void drain(ArrayDeque<Runnable> work) {
        while (!work.isEmpty()) work.removeFirst().run();
    }
}
