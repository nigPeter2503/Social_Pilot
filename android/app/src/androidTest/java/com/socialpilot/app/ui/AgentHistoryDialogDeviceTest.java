package com.socialpilot.app.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.DialogInterface;
import android.content.Intent;
import android.view.WindowManager;
import android.widget.TextView;
import androidx.room.Room;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import com.socialpilot.app.data.ai.pipeline.AgentTestDatabase;
import com.socialpilot.app.data.ai.pipeline.RoomAgentStore;
import com.socialpilot.app.domain.agent.ChannelBranch;
import com.socialpilot.app.domain.agent.ChannelPlatform;
import com.socialpilot.app.domain.agent.ChannelTarget;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import com.socialpilot.app.domain.agent.PipelineStage;
import com.socialpilot.app.domain.agent.RuleCheck;
import com.socialpilot.app.domain.agent.StageResult;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Runs the real dialog against an isolated schema. Does not register new entities on AppDatabase. */
@RunWith(AndroidJUnit4.class)
public final class AgentHistoryDialogDeviceTest {
    @Test public void displaysOnlyTheCurrentBriefAndConfirmsDeletionWithoutRemovingAnotherSession()
            throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var context = instrumentation.getTargetContext();
        Intent intent = new Intent(context, AgentRunActivity.class)
                .putExtra(AgentRunActivity.BRIEF_ID, "brief-history");
        AgentTestDatabase db = Room.inMemoryDatabaseBuilder(context, AgentTestDatabase.class).build();
        try (ActivityScenario<AgentRunActivity> scenario = ActivityScenario.launch(intent)) {
            RoomAgentStore store = RoomAgentStore.bind(db, null)
                    .forBrief(1, Collections.singletonMap("fb", null), "Book swap");
            ChannelBranch fb = ChannelBranch.initial(new ChannelTarget("fb", ChannelPlatform.FACEBOOK, 1));
            StageResult outline = fb.stage(PipelineStage.OUTLINE).running(1, 1)
                    .finished(StageResult.Status.COMPLETED, "request", "Visible outline", null, null, false, 2);
            StageResult review = fb.stage(PipelineStage.RULE_CHECK).running(1, 1)
                    .finished(StageResult.Status.COMPLETED, "review", "VERDICT: REVISE", null, null, false, 2);
            RuleCheck check = RuleCheck.of("VERDICT: REVISE", "https://example.org/unknown", Collections.emptyList());
            store.save(new PipelineSnapshot("visible-run", "brief-history", "digest", 1, Collections.singletonList(
                    new ChannelBranch(fb.target, fb.status, fb.withStage(outline).withStage(review).stages,
                            null, check))));
            store.save(new PipelineSnapshot("other-run", "other-brief", "other", 1,
                    Collections.singletonList(fb)));
            CountDownLatch saved = new CountDownLatch(1);
            db.getTransactionExecutor().execute(saved::countDown);
            assertTrue(saved.await(10, TimeUnit.SECONDS));
            LinkedBlockingQueue<Runnable> jobs = new LinkedBlockingQueue<>();
            AtomicReference<AgentHistoryDialog> view = new AtomicReference<>();
            scenario.onActivity(activity -> {
                view.set(new AgentHistoryDialog(activity, store, jobs::add,
                        "brief-history", (channel, revision) -> false));
                view.get().open();
            });
            jobs.remove().run();
            instrumentation.waitForIdleSync();
            scenario.onActivity(activity -> {
                var dialog = view.get().currentDialog();
                assertTrue(dialog.isShowing());
                var list = dialog.getListView();
                assertEquals(1, list.getCount());
                assertEquals("visible-run", list.getItemAtPosition(0));
                assertTrue(list.performItemClick(list.getChildAt(0), 0, list.getItemIdAtPosition(0)));
            });
            jobs.remove().run();
            instrumentation.waitForIdleSync();
            scenario.onActivity(activity -> {
                var dialog = view.get().currentDialog();
                assertTrue(dialog.isShowing());
                assertTrue((dialog.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0);
                TextView message = dialog.findViewById(android.R.id.message);
                assertTrue(message.getText().toString().contains("Visible outline"));
                assertTrue(message.getText().toString().contains("Book swap"));
                assertTrue(message.getText().toString().contains(activity.getString(R.string.agent_check_revise)));
                assertTrue(message.getText().toString().contains(activity.getString(
                        R.string.agent_check_links, "https://example.org/unknown")));
                assertFalse(message.getText().toString().contains("VERDICT"));
                assertTrue(dialog.getButton(DialogInterface.BUTTON_NEUTRAL).performClick());
            });
            instrumentation.waitForIdleSync();
            assertEquals(1, store.sessions("brief-history").size());
            scenario.onActivity(activity -> assertTrue(view.get().currentDialog()
                    .getButton(DialogInterface.BUTTON_POSITIVE).performClick()));
            instrumentation.waitForIdleSync();
            jobs.remove().run();
            instrumentation.waitForIdleSync();
            assertNull(store.load("visible-run"));
            assertEquals(Collections.singletonList("other-run"), store.sessions("other-brief"));
        } finally {
            db.close();
        }
    }
}
