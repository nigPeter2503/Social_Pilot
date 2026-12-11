package com.socialpilot.app.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.ai.ledger.BudgetLedger;
import com.socialpilot.app.data.ai.ledger.LedgerDatabase;
import com.socialpilot.app.data.ai.pipeline.ChannelPipeline;
import com.socialpilot.app.domain.agent.ChannelBranch;
import com.socialpilot.app.domain.agent.ChannelPlatform;
import com.socialpilot.app.domain.agent.ChannelTarget;
import com.socialpilot.app.domain.agent.PipelineInput;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import com.socialpilot.app.domain.contract.AiProvider;
import com.socialpilot.app.domain.contract.ai.AiError;
import com.socialpilot.app.domain.contract.ai.AiEvent;
import com.socialpilot.app.domain.contract.ai.AiRequest;
import com.socialpilot.app.domain.contract.ai.AiTaskType;
import com.socialpilot.app.domain.contract.ai.AiUsage;
import com.socialpilot.app.domain.contract.ai.AttemptLedger;
import com.socialpilot.app.domain.contract.ai.ModelCapabilities;
import com.socialpilot.app.domain.contract.ai.ModelEntry;
import com.socialpilot.app.domain.contract.ai.PriceSheet;
import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Currency;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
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
            // Deliver the initial snapshot while leaving both branch workers pending.
            work.removeFirst().run();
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
                ViewGroup branches = activity.findViewById(R.id.agentBranches);
                assertEquals(2, branches.getChildCount());
                ArrayList<View> cancelButtons = new ArrayList<>();
                branches.getChildAt(0).findViewsWithText(cancelButtons,
                        activity.getString(R.string.sp_agent_stop_channel, activity.getString(R.string.agent_facebook)), View.FIND_VIEWS_WITH_TEXT);
                assertEquals(1, cancelButtons.size());
                assertTrue(cancelButtons.get(0).performClick());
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

    @Test public void renderedStreamSurvivesRecreationAndQueuedTerminalDoesNotSkipRunningText() throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var context = instrumentation.getTargetContext();
        Intent intent = new Intent(context, AgentRunActivity.class)
                .putExtra(AgentRunActivity.BRIEF_ID, "brief-fixture");
        PipelineInput input = new PipelineInput("brief-fixture", "Topic", "Goal", "Audience", "Tone",
                "vi", Collections.emptyList(),
                Collections.singletonList(new ChannelTarget("fb", ChannelPlatform.FACEBOOK, 1)));
        Queue<Runnable> pipelineWork = new ConcurrentLinkedQueue<>();
        Queue<Runnable> gatewayWork = new ConcurrentLinkedQueue<>();
        CountDownLatch firstChunk = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);
        AtomicInteger dispatches = new AtomicInteger();
        Map<AiRequest.Provider, AiProvider> providers = new EnumMap<>(AiRequest.Provider.class);
        providers.put(AiRequest.Provider.OPENAI, (request, listener) -> new AiProvider.Attempt() {
            @Override public void cancel() { finish.countDown(); }

            @Override public void run() {
                assertTrue(listener.mayDispatch());
                dispatches.incrementAndGet();
                listener.onEvent(AiEvent.started(request, 1));
                listener.onEvent(AiEvent.text(request, 2, "Đoạn một"));
                firstChunk.countDown();
                await(finish);
                listener.onEvent(AiEvent.text(request, 3, " và đoạn hai"));
                listener.onEvent(AiEvent.terminal(request, 4, AiEvent.Type.FAILED,
                        new AiError(AiError.Code.CONNECTION_FAILED, null), AiUsage.MISSING, true, true));
            }
        });
        String dbName = "sp033-stream-" + UUID.randomUUID() + ".db";
        LedgerDatabase database = LedgerDatabase.open(context, dbName);
        ExecutorService worker = Executors.newSingleThreadExecutor();
        try {
            BudgetLedger ledger = new BudgetLedger(database.store(), System::currentTimeMillis);
            ledger.setLimits(new AttemptLedger.Limits("USD", 10_000, 20_000, "UTC"));
            AiGateway gateway = new AiGateway(task -> fixtureModel(), providers, provider -> true,
                    ledger, gatewayWork::add, System::currentTimeMillis);
            ChannelPipeline pipeline = new ChannelPipeline(gateway, pipelineWork::add, System::currentTimeMillis);
            try (ActivityScenario<AgentRunActivity> scenario = ActivityScenario.launch(intent)) {
                String[] sessionId = new String[1];
                List<String> runningText = new ArrayList<>();
                scenario.onActivity(activity -> {
                    AgentRunViewModel model = new ViewModelProvider(activity).get(AgentRunViewModel.class);
                    model.start(Runnable::run, () -> input, pipeline);
                });
                instrumentation.waitForIdleSync();
                drain(pipelineWork);
                Runnable run = gatewayWork.poll();
                assertNotNull(run);
                Future<?> attempt = worker.submit(run);
                assertTrue(firstChunk.await(8, TimeUnit.SECONDS));
                drain(pipelineWork);
                instrumentation.waitForIdleSync();
                scenario.onActivity(activity -> {
                    PipelineSnapshot snapshot = new ViewModelProvider(activity).get(AgentRunViewModel.class)
                            .snapshots().getValue();
                    sessionId[0] = snapshot.sessionId;
                    assertEquals(ChannelBranch.Status.RUNNING, snapshot.branch("fb").status);
                    assertEquals("Đoạn một", branchText(activity));
                    assertEquals(activity.getString(R.string.agent_stage_status,
                            activity.getString(R.string.agent_running), activity.getString(R.string.agent_step_outline)),
                            branchLabel(activity, R.id.agentBranchStatus));
                });
                scenario.recreate();
                scenario.onActivity(activity -> {
                    AgentRunViewModel model = new ViewModelProvider(activity).get(AgentRunViewModel.class);
                    assertEquals(sessionId[0], model.snapshots().getValue().sessionId);
                    assertEquals("Đoạn một", branchText(activity));
                    assertEquals(1, dispatches.get());
                    model.snapshots().observe(activity, snapshot -> {
                        if (snapshot.branch("fb").status == ChannelBranch.Status.RUNNING) {
                            runningText.add(branchText(activity));
                        }
                    });
                    // Wait for the worker with the main thread occupied, then post both revisions.
                    finish.countDown();
                    try {
                        attempt.get(8, TimeUnit.SECONDS);
                    } catch (Exception failed) {
                        throw new AssertionError(failed);
                    }
                    drain(pipelineWork);
                });
                instrumentation.waitForIdleSync();
                scenario.onActivity(activity -> {
                    PipelineSnapshot snapshot = new ViewModelProvider(activity).get(AgentRunViewModel.class)
                            .snapshots().getValue();
                    assertEquals(Arrays.asList("Đoạn một", "Đoạn một và đoạn hai"), runningText);
                    assertEquals(ChannelBranch.Status.FAILED, snapshot.branch("fb").status);
                    assertEquals("Đoạn một và đoạn hai", branchText(activity));
                    assertEquals(1, dispatches.get());
                    assertTrue(gatewayWork.isEmpty());
                });
            }
        } finally {
            finish.countDown();
            worker.shutdownNow();
            database.close();
            context.deleteDatabase(dbName);
        }
    }

    private static ModelEntry fixtureModel() {
        ModelCapabilities.Support yes = ModelCapabilities.Support.SUPPORTED;
        ModelCapabilities capabilities = new ModelCapabilities(AiRequest.Provider.OPENAI, "fixture-stream",
                yes, yes, ModelCapabilities.Support.UNSUPPORTED, yes, 4096);
        PriceSheet price = new PriceSheet(Currency.getInstance("USD"), BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.ONE, "fixture-price", "fixture", "2026-12-01T00:00:00Z");
        return new ModelEntry(capabilities, EnumSet.of(AiTaskType.CONTENT_TEXT),
                ModelEntry.Verification.VERIFIED, price, "fixture");
    }

    private static String branchText(AgentRunActivity activity) {
        return branchLabel(activity, R.id.agentBranchContent);
    }

    private static String branchLabel(AgentRunActivity activity, int id) {
        ViewGroup branches = activity.findViewById(R.id.agentBranches);
        ViewGroup branch = (ViewGroup) branches.getChildAt(0);
        return ((TextView) branch.findViewById(id)).getText().toString();
    }

    private static void await(CountDownLatch gate) {
        try {
            assertTrue(gate.await(20, TimeUnit.SECONDS));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError(interrupted);
        }
    }

    private static void drain(Queue<Runnable> work) {
        Runnable next;
        while ((next = work.poll()) != null) next.run();
    }
}
