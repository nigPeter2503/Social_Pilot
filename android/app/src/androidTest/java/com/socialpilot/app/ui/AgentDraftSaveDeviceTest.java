package com.socialpilot.app.ui;

import static com.socialpilot.app.domain.contract.ai.ModelCapabilities.Support.*;
import static org.junit.Assert.*;

import android.content.Intent;
import android.view.View;
import android.widget.TextView;
import androidx.lifecycle.ViewModelProvider;
import androidx.room.Room;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.core.AppContainer;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.ai.ledger.BudgetLedger;
import com.socialpilot.app.data.ai.ledger.LedgerDatabase;
import com.socialpilot.app.data.ai.pipeline.ChannelPipeline;
import com.socialpilot.app.data.ai.pipeline.CheckpointStore;
import com.socialpilot.app.data.local.BriefEntity;
import com.socialpilot.app.data.local.BriefTargetEntity;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.domain.contract.secret.SecretNamespace;
import com.socialpilot.app.domain.contract.secret.SecretRef;
import com.socialpilot.app.domain.contract.AiProvider;
import com.socialpilot.app.domain.contract.ai.*;
import com.socialpilot.app.domain.editor.ContentVersion;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** The run screen on the app database with a scripted text provider: saving again and rule check notices. */
@RunWith(AndroidJUnit4.class)
public final class AgentDraftSaveDeviceTest {
    private static final String LINK = "https://example.org/khong-co-trong-brief";
    private final SocialPilotApplication application = ApplicationProvider.getApplicationContext();
    private final AppContainer app = application.container();
    private final SupportSQLiteDatabase sql = app.database.getOpenHelper().getWritableDatabase();
    private final String id = UUID.randomUUID().toString();
    private final String channel = "fb-" + id;
    private final AtomicInteger calls = new AtomicInteger();
    private LedgerDatabase ledgerDatabase;
    private String draft = "Đổi sách cuối tuần này nhé.";
    private String check = "VERDICT: PASS";

    @Before public void setUp() throws Exception {
        ledgerDatabase = Room.inMemoryDatabaseBuilder(application, LedgerDatabase.class).build();
        SecretRef ref = new SecretRef(SecretNamespace.SOCIAL_TOKEN, "fixture-" + id);
        ChannelEntity row = new ChannelEntity();
        row.channelId = channel;
        row.platform = "FACEBOOK";
        row.accountType = "PAGE";
        row.externalAccountId = "fixture-" + id;
        row.displayName = "Tiệm sách";
        row.status = "CONNECTED";
        row.connectionRevision = 1;
        row.credentialRevision = app.socialSecrets.write(ref, "{\"accessToken\":\"fixture\"}");
        row.credentialRef = ref.opaque();
        app.database.channels().save(row);
        app.database.briefs().insert(new BriefEntity(id, null, "Đổi sách", "Goal", "Audience", "Tone", "vi", 1, 1),
                Collections.emptyList(), Collections.singletonList(new BriefTargetEntity(id, channel, "FACEBOOK")));
    }

    @After public void tearDown() {
        sql.execSQL("DROP TRIGGER IF EXISTS fixture_storage_failure");
        for (String session : app.agentHistory.sessions(id)) app.agentHistory.delete(session);
        sql.execSQL("DELETE FROM briefs WHERE briefId=?", new Object[] {id});
        sql.execSQL("DELETE FROM channels WHERE channelId=?", new Object[] {channel});
        ledgerDatabase.close();
    }

    @Test public void aFailedSaveCanBeRepeatedWithoutCallingAiAgain() throws Exception {
        sql.execSQL("CREATE TRIGGER fixture_storage_failure BEFORE INSERT ON content_versions "
                + "BEGIN SELECT RAISE(ABORT, 'fixture'); END");
        try (ActivityScenario<AgentRunActivity> screen = run()) {
            await(screen, model -> model.packageState(channel) == AgentRunViewModel.PackageState.FAILED);
            int paid = calls.get();
            press(screen, R.string.agent_save_again);
            await(screen, model -> model.packageState(channel) == AgentRunViewModel.PackageState.FAILED);
            assertNull(app.database.editor().link(id, channel).currentVersionId);

            sql.execSQL("DROP TRIGGER fixture_storage_failure");
            press(screen, R.string.agent_save_again);
            await(screen, model -> model.packageState(channel) == AgentRunViewModel.PackageState.SAVED);
            screen.onActivity(activity -> {
                assertNull(button(activity, R.string.agent_save_again));
                assertNotNull(button(activity, R.string.sp_agent_open));
            });
            assertEquals("Saving again must stay free", paid, calls.get());
            assertEquals(1, app.database.editor().history(id, channel).size());
            assertEquals(draft, app.database.editor().history(id, channel).get(0).text);
            assertNull(app.database.editor().link(id, channel).approvedVersionId);
        }
    }

    @Test public void aDraftReplacedByAnotherVersionOffersNoUselessSave() throws Exception {
        // The run was started from an empty editor. A manual version appears before it finishes.
        Runnable edit = () -> app.database.editor().saveVersion(new ContentVersion("manual-" + id, id, channel, null,
                "Bản tự viết", null, 2), null, 1);
        try (ActivityScenario<AgentRunActivity> screen = run(edit)) {
            await(screen, model -> model.packageState(channel) == AgentRunViewModel.PackageState.OUTDATED);
            screen.onActivity(activity -> assertNull(button(activity, R.string.agent_save_again)));
            assertEquals("manual-" + id, app.database.editor().link(id, channel).currentVersionId);
        }
    }

    @Test public void unknownLinksAndSuggestionsAreShownInsteadOfTheRawAnswer() throws Exception {
        draft = "Đăng ký tại " + LINK + " nhé.";
        check = "VERDICT: REVISE\n- The date is not in the sources.";
        try (ActivityScenario<AgentRunActivity> screen = run()) {
            await(screen, model -> model.packageState(channel) == AgentRunViewModel.PackageState.SAVED);
            screen.onActivity(activity -> {
                TextView notice = activity.findViewById(R.id.agentBranchReview);
                assertTrue(notice.isShown());
                assertEquals(activity.getString(R.string.agent_check_links, LINK) + "\n"
                        + activity.getString(R.string.agent_check_open), notice.getText().toString());
                String details = ((TextView) activity.findViewById(R.id.agentBranchContent)).getText().toString();
                assertTrue(details, details.contains(activity.getString(R.string.agent_check_revise)
                        + "\n• The date is not in the sources."));
                assertFalse(details, details.contains("VERDICT"));
            });
        }
    }

    @Test public void aCleanCheckAddsNoNotice() throws Exception {
        try (ActivityScenario<AgentRunActivity> screen = run()) {
            await(screen, model -> model.packageState(channel) == AgentRunViewModel.PackageState.SAVED);
            screen.onActivity(activity -> {
                assertEquals(View.GONE, activity.findViewById(R.id.agentBranchReview).getVisibility());
                String details = ((TextView) activity.findViewById(R.id.agentBranchContent)).getText().toString();
                assertTrue(details, details.contains(activity.getString(R.string.agent_check_ok)));
                assertFalse(details, details.contains("VERDICT"));
            });
        }
    }

    private ActivityScenario<AgentRunActivity> run() {
        return run(() -> { });
    }

    private ActivityScenario<AgentRunActivity> run(Runnable duringDraft) {
        BudgetLedger ledger = new BudgetLedger(ledgerDatabase.store(), System::currentTimeMillis);
        ledger.setLimits(new AttemptLedger.Limits("USD", 1_000_000, 1_000_000, "UTC"));
        Map<AiRequest.Provider, AiProvider> providers = new EnumMap<>(AiRequest.Provider.class);
        providers.put(AiRequest.Provider.OPENAI, (request, listener) -> new AiProvider.Attempt() {
            @Override public void run() {
                if (!listener.mayDispatch()) return;
                calls.incrementAndGet();
                if ("draft".equals(request.stepId)) duringDraft.run();
                listener.onEvent(AiEvent.text(request, 1, "rule-check".equals(request.stepId) ? check
                        : "draft".equals(request.stepId) ? draft : request.stepId));
                listener.onEvent(AiEvent.terminal(request, 2, AiEvent.Type.COMPLETED, null,
                        new AiUsage(12L, 3L, 15L, 0L, null), false, true));
            }
            @Override public void cancel() { }
        });
        ModelEntry fixture = new ModelEntry(new ModelCapabilities(AiRequest.Provider.OPENAI, "fixture",
                SUPPORTED, SUPPORTED, UNSUPPORTED, SUPPORTED, 4096), EnumSet.of(AiTaskType.CONTENT_TEXT),
                ModelEntry.Verification.VERIFIED, new PriceSheet(Currency.getInstance("USD"), BigDecimal.ONE,
                BigDecimal.ONE, BigDecimal.ONE, "fixture", "fixture", "2026-12-01T00:00:00Z"), "fixture");
        ChannelPipeline pipeline = new ChannelPipeline(new AiGateway(task -> fixture, providers, provider -> true,
                ledger, app.io, System::currentTimeMillis), app.io, System::currentTimeMillis,
                CheckpointStore.NONE, app.images, app.channels::wasRetired);
        ActivityScenario<AgentRunActivity> screen = ActivityScenario.launch(
                new Intent(application, AgentRunActivity.class).putExtra(AgentRunActivity.BRIEF_ID, id));
        screen.onActivity(activity -> {
            AgentRunViewModel model = new ViewModelProvider(activity).get(AgentRunViewModel.class);
            model.startForBrief(app, id, pipeline);
        });
        return screen;
    }

    private static void press(ActivityScenario<AgentRunActivity> screen, int label) {
        screen.onActivity(activity -> {
            View button = button(activity, label);
            assertNotNull(button);
            assertTrue(button.performClick());
        });
    }

    private static View button(AgentRunActivity activity, int label) {
        ArrayList<View> found = new ArrayList<>();
        activity.findViewById(R.id.agentBranches).findViewsWithText(found, activity.getString(label,
                activity.getString(R.string.agent_facebook)), View.FIND_VIEWS_WITH_TEXT);
        for (View view : found) if (view.isShown()) return view;
        return null;
    }

    private static void await(ActivityScenario<AgentRunActivity> screen, Predicate<AgentRunViewModel> ready)
            throws Exception {
        boolean[] done = new boolean[1];
        String[] seen = new String[1];
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (!done[0] && System.nanoTime() < deadline) {
            screen.onActivity(activity -> {
                AgentRunViewModel model = new ViewModelProvider(activity).get(AgentRunViewModel.class);
                done[0] = ready.test(model);
                TextView status = activity.findViewById(R.id.agentStatus);
                seen[0] = model.state().getValue() + " · " + status.getText();
            });
            if (!done[0]) Thread.sleep(50);
        }
        assertTrue("Timed out: " + seen[0], done[0]);
        // The result reaches the views on the next main-thread turn.
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().waitForIdleSync();
    }
}
