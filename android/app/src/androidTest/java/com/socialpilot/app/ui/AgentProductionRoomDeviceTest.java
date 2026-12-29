package com.socialpilot.app.ui;

import static com.socialpilot.app.domain.contract.ai.ModelCapabilities.Support.SUPPORTED;
import static com.socialpilot.app.domain.contract.ai.ModelCapabilities.Support.UNSUPPORTED;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Process;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.lifecycle.ViewModelProvider;
import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.core.AppContainer;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.ai.pipeline.ChannelPipeline;
import com.socialpilot.app.data.ai.pipeline.CheckpointStore;
import com.socialpilot.app.data.ai.pipeline.RoomAgentStore;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.BriefEntity;
import com.socialpilot.app.data.local.BriefTargetEntity;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.data.repository.BriefRepository;
import com.socialpilot.app.domain.agent.ChannelBranch;
import com.socialpilot.app.domain.agent.ChannelPlatform;
import com.socialpilot.app.domain.agent.ChannelTarget;
import com.socialpilot.app.domain.agent.PipelineInput;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import com.socialpilot.app.domain.agent.PipelineStage;
import com.socialpilot.app.domain.agent.StageResult;
import com.socialpilot.app.domain.contract.AiProvider;
import com.socialpilot.app.domain.contract.ai.AiEvent;
import com.socialpilot.app.domain.contract.ai.AiRequest;
import com.socialpilot.app.domain.contract.ai.AiTaskType;
import com.socialpilot.app.domain.contract.ai.AiUsage;
import com.socialpilot.app.domain.contract.ai.AttemptLedger;
import com.socialpilot.app.domain.contract.ai.ModelCapabilities;
import com.socialpilot.app.domain.contract.ai.ModelEntry;
import com.socialpilot.app.domain.contract.ai.PriceSheet;
import com.socialpilot.app.domain.contract.ai.UsageRecord;
import com.socialpilot.app.domain.contract.secret.SecretNamespace;
import com.socialpilot.app.domain.contract.secret.SecretRef;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Currency;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Agent persistence on the production AppDatabase. Providers and prices are labelled fixtures. */
@RunWith(AndroidJUnit4.class)
public final class AgentProductionRoomDeviceTest {
    private static final String BRIEF = "brief-production-agent";
    private static final long UPDATED_AT = 100;
    private static final Instant FIRST = Instant.parse("2026-12-01T00:00:00Z");
    private static final String PARTIAL = new String(new char[80]).replace("\0", "Nội dung đang viết dở. ");
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    @Rule public final MigrationTestHelper helper = new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(), AppDatabase.class);

    @Test public void upgradeFrom9KeepsRelatedDataAndBindsTheAgentStore() throws Exception {
        String name = "agent-v9-" + UUID.randomUUID() + ".db";
        try {
            try (SupportSQLiteDatabase old = helper.createDatabase(name, 9)) {
                old.execSQL("INSERT INTO drafts(id,topic,createdAt) VALUES(42,'keep draft',1)");
                old.execSQL("INSERT INTO metric_definitions VALUES('definition','snapshot fixture')");
                old.execSQL("INSERT INTO analytics_projection_executions VALUES('commit','query','projection')");
                old.execSQL("INSERT INTO publish_jobs(jobId,channelId,briefId,approvedVersionId,connectionRevision,"
                        + "createdAt,state,preparedInstagramContainerId,instagramStepAttempts,instagramRetryAtMillis) "
                        + "VALUES('job','ig','brief','version',2,1,'QUEUED','123456',3,99)");
                old.execSQL("INSERT INTO publish_request_keys VALUES('request','job',2)");
            }
            AppDatabase db = AppDatabase.open(context, name);
            try {
                SupportSQLiteDatabase sql = db.getOpenHelper().getWritableDatabase();
                assertEquals(AppDatabase.VERSION, sql.getVersion());
                assertEquals("123456", db.publishJobs().job("job").preparedInstagramContainerId);
                assertEquals(3, db.publishJobs().job("job").instagramStepAttempts);
                assertEquals(99, db.publishJobs().job("job").instagramRetryAtMillis);
                assertEquals("keep draft", text(sql, "SELECT topic FROM drafts WHERE id=42"));
                assertEquals("snapshot fixture", text(sql, "SELECT payload FROM metric_definitions"));
                assertEquals("projection", text(sql, "SELECT payload FROM analytics_projection_executions"));
                assertEquals("job", text(sql, "SELECT jobId FROM publish_request_keys"));
                try (var broken = sql.query("PRAGMA foreign_key_check")) { assertFalse(broken.moveToFirst()); }
                assertNotNull(RoomAgentStore.bind(db, null));
            } finally {
                db.close();
            }
        } finally {
            context.deleteDatabase(name);
        }
    }

    @Test public void lateCallbackStaysRejectedAfterTheMarkerExpires() throws Exception {
        String name = "agent-ttl-" + UUID.randomUUID() + ".db";
        AppDatabase db = AppDatabase.open(context, name);
        try {
            connect(db, "fb", "FACEBOOK", 3, "CONNECTED");
            RoomAgentStore store = store(db);
            save(db, store, "before", 3);
            assertNotNull(store.load("before"));

            connect(db, "fb", "FACEBOOK", 3, "DISCONNECTED");
            store.forgetChannel("fb", 3, FIRST);
            save(db, store, "marked", 3);
            assertNull(store.load("before"));
            assertNull(store.load("marked"));

            // Reconnecting and disconnecting again keeps the first timestamp.
            connect(db, "fb", "FACEBOOK", 4, "CONNECTED");
            save(db, store, "reconnected", 4);
            assertNotNull(store.load("reconnected"));
            connect(db, "fb", "FACEBOOK", 4, "DISCONNECTED");
            store.forgetChannel("fb", 4, FIRST.plusSeconds(20 * 86_400));
            assertEquals(4, db.agentDao().retired("fb").throughRevision);
            assertEquals(Long.valueOf(FIRST.toEpochMilli()), db.agentDao().retired("fb").firstDisconnectUtcMs);
            assertEquals(0, store.pruneRetired(FIRST.plusSeconds(30 * 86_400).minusMillis(1)));
            assertEquals(1, store.pruneRetired(FIRST.plusSeconds(30 * 86_400)));
            assertNull(db.agentDao().retired("fb"));

            save(db, store, "expired-3", 3);
            save(db, store, "expired-4", 4);
            connect(db, "fb", "FACEBOOK", 5, "CONNECTED");
            save(db, store, "older-than-live", 4);
            assertNull(store.load("expired-3"));
            assertNull(store.load("expired-4"));
            assertNull(store.load("older-than-live"));
            save(db, store, "live", 5);
            assertNotNull(store.load("live"));
        } finally {
            db.close();
            context.deleteDatabase(name);
        }
    }

    @Test public void untimedDisconnectIsRetiredAtOnceAndNeverPruned() throws Exception {
        String name = "agent-untimed-" + UUID.randomUUID() + ".db";
        AppDatabase db = AppDatabase.open(context, name);
        try {
            connect(db, "fb", "FACEBOOK", 3, "CONNECTED");
            RoomAgentStore store = store(db);
            save(db, store, "one", 3);
            connect(db, "fb", "FACEBOOK", 3, "DISCONNECTED");
            store.forgetChannel("fb", 3);
            assertNull(store.load("one"));
            assertTrue(db.agentDao().steps("one").isEmpty());
            store.forgetChannel("fb", 4, FIRST);
            assertNull(db.agentDao().retired("fb").firstDisconnectUtcMs);
            assertEquals(0, store.pruneRetired(FIRST.plusSeconds(3650L * 86_400)));
            assertNotNull(db.agentDao().retired("fb"));
        } finally {
            db.close();
            context.deleteDatabase(name);
        }
    }

    /**
     * Phase "stream" keeps both provider streams open until the host force-stops the app. Then use
     * "recover" or "retry", each after its own "stream" on a fresh install: leaving the restored
     * screen ends that run.
     */
    @Test public void forceStoppedStreamIsRestoredByTheOrdinaryScreen() throws Exception {
        Bundle args = InstrumentationRegistry.getArguments();
        String phase = args.getString("agentPhase");
        Assume.assumeTrue("Explicit two-process phase required", phase != null);
        AppContainer app = ((SocialPilotApplication) context.getApplicationContext()).container();
        assertEquals(AppDatabase.VERSION, app.database.getOpenHelper().getWritableDatabase().getVersion());
        assertNotNull(app.agentHistory);
        if ("stream".equals(phase)) stream(app);
        else if ("retry".equals(phase)) retry(app, Integer.parseInt(args.getString("streamPid")));
        else recover(app, Integer.parseInt(args.getString("streamPid")));
    }

    private void stream(AppContainer app) throws Exception {
        connect(app.database, "fb", "FACEBOOK", 3, "CONNECTED");
        connect(app.database, "ig", "INSTAGRAM", 2, "CONNECTED");
        authorize(app, "fb");
        authorize(app, "ig");
        app.database.briefs().insert(new BriefEntity(BRIEF, null, "Đổi sách", "Goal", "Audience", "Tone", "vi",
                UPDATED_AT, UPDATED_AT), Collections.emptyList(), Arrays.asList(
                new BriefTargetEntity(BRIEF, "fb", "FACEBOOK"), new BriefTargetEntity(BRIEF, "ig", "INSTAGRAM")));
        app.ledger.setLimits(new AttemptLedger.Limits("USD", 1_000_000, 1_000_000, "UTC"));
        ModelEntry model = fixtureModel();
        CountDownLatch never = new CountDownLatch(1);
        Map<AiRequest.Provider, AiProvider> providers = new EnumMap<>(AiRequest.Provider.class);
        providers.put(AiRequest.Provider.OPENAI, (request, listener) -> new AiProvider.Attempt() {
            @Override public void run() {
                listener.onEvent(AiEvent.started(request, 1));
                listener.onEvent(AiEvent.text(request, 2, PARTIAL));
                try { never.await(); } catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
            }
            @Override public void cancel() { }
        });
        ExecutorService workers = Executors.newFixedThreadPool(4);
        AiGateway gateway = new AiGateway(task -> model, providers, provider -> true, app.ledger, workers,
                System::currentTimeMillis);
        Map<String, String> parents = new HashMap<>();
        parents.put("fb", null);
        parents.put("ig", null);
        Map<String, Long> revisions = new HashMap<>();
        revisions.put("fb", 3L);
        revisions.put("ig", 2L);
        PipelineInput input = PipelineInput.from(BriefRepository.validated(
                app.database.briefs().snapshot(BRIEF)), revisions).input;
        ChannelPipeline.Session session = new ChannelPipeline(gateway, workers, System::currentTimeMillis,
                app.agentHistory.forInput(UPDATED_AT, parents, input), app.images).start(input, snapshot -> { });
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (!partialStored(app, session.sessionId) && System.nanoTime() < deadline) Thread.sleep(50);
        assertTrue("Both partial texts must be on disk before the kill", partialStored(app, session.sessionId));
        Bundle ready = new Bundle();
        ready.putInt("streamPid", Process.myPid());
        ready.putString("agentReady", session.sessionId);
        InstrumentationRegistry.getInstrumentation().sendStatus(2, ready);
        never.await(120, TimeUnit.SECONDS);
        throw new AssertionError("The host must force-stop the app while the streams are open");
    }

    private static boolean partialStored(AppContainer app, String sessionId) {
        PipelineSnapshot stored = app.agentHistory.load(sessionId);
        if (stored == null) return false;
        for (String id : Arrays.asList("fb", "ig")) {
            StageResult outline = stored.branch(id).stage(PipelineStage.OUTLINE);
            if (outline.status != StageResult.Status.RUNNING || !PARTIAL.equals(outline.text)) return false;
        }
        return true;
    }

    private void recover(AppContainer app, int streamPid) throws Exception {
        assertNotEquals(streamPid, Process.myPid());
        List<String> sessions = app.agentHistory.sessions(BRIEF);
        assertEquals(1, sessions.size());
        int attempts = app.agentHistory.history(sessions.get(0)).steps.size();
        assertEquals(2, attempts);
        Intent intent = new Intent(context, AgentRunActivity.class).putExtra(AgentRunActivity.BRIEF_ID, BRIEF);
        try (ActivityScenario<AgentRunActivity> screen = ActivityScenario.launch(intent)) {
            screen.onActivity(activity -> activity.findViewById(R.id.agentStart).performClick());
            PipelineSnapshot[] shown = new PipelineSnapshot[1];
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
            while (shown[0] == null && System.nanoTime() < deadline) {
                Thread.sleep(50);
                screen.onActivity(activity -> shown[0] = new ViewModelProvider(activity)
                        .get(AgentRunViewModel.class).snapshots().getValue());
            }
            assertNotNull("The screen must reopen the interrupted run", shown[0]);
            assertEquals(sessions.get(0), shown[0].sessionId);
            for (ChannelBranch branch : shown[0].branches) {
                assertEquals(ChannelBranch.Status.INTERRUPTED, branch.status);
                assertEquals(PARTIAL, branch.stage(PipelineStage.OUTLINE).text);
            }
            screen.onActivity(activity -> {
                ViewGroup branches = activity.findViewById(R.id.agentBranches);
                assertEquals(2, branches.getChildCount());
                TextView status = branches.getChildAt(0).findViewById(R.id.agentBranchStatus);
                assertEquals(activity.getString(R.string.agent_stage_status,
                        activity.getString(R.string.agent_interrupted),
                        activity.getString(R.string.agent_step_outline)), status.getText().toString());
            });
            // Give any wrongly scheduled automatic retry time to appear.
            Thread.sleep(1_000);
        }
        RoomAgentStore.History after = app.agentHistory.history(sessions.get(0));
        assertEquals("No new attempt may start without a user retry", attempts, after.steps.size());
        assertEquals(attempts, after.charges.size());
        for (UsageRecord charge : after.charges.values()) {
            assertEquals(UsageRecord.Settlement.UNCERTAIN, charge.settlement);
        }
    }

    /** Uses the real retry buttons, store, ledger, editor and template images. Only the text provider is a fixture. */
    private void retry(AppContainer app, int streamPid) throws Exception {
        assertNotEquals(streamPid, Process.myPid());
        List<String> sessions = app.agentHistory.sessions(BRIEF);
        assertEquals(1, sessions.size());
        String sessionId = sessions.get(0);
        // The ledger marks calls of the dead process on the shared executor at startup.
        long limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (!uncertain(app.agentHistory.history(sessionId)) && System.nanoTime() < limit) {
            Thread.sleep(50);
        }
        assertTrue(uncertain(app.agentHistory.history(sessionId)));
        List<String> sent = Collections.synchronizedList(new ArrayList<>());
        Map<AiRequest.Provider, AiProvider> providers = new EnumMap<>(AiRequest.Provider.class);
        providers.put(AiRequest.Provider.OPENAI, (request, listener) -> new AiProvider.Attempt() {
            @Override public void run() {
                if (!listener.mayDispatch()) return;
                sent.add(request.channelId);
                listener.onEvent(AiEvent.text(request, 1, "rule-check".equals(request.stepId)
                        ? "VERDICT: PASS" : "Bản mới " + request.stepId + " " + request.channelId));
                listener.onEvent(AiEvent.terminal(request, 2, AiEvent.Type.COMPLETED, null,
                        new AiUsage(12L, 3L, 15L, 0L, null), false, true));
            }
            @Override public void cancel() { }
        });
        ModelEntry model = fixtureModel();
        ChannelPipeline pipeline = new ChannelPipeline(new AiGateway(task -> model, providers, provider -> true,
                app.ledger, app.io, System::currentTimeMillis), app.io, System::currentTimeMillis,
                CheckpointStore.NONE, app.images, app.channels::wasRetired);
        Intent intent = new Intent(context, AgentRunActivity.class).putExtra(AgentRunActivity.BRIEF_ID, BRIEF);
        try (ActivityScenario<AgentRunActivity> screen = ActivityScenario.launch(intent)) {
            screen.onActivity(activity -> new ViewModelProvider(activity).get(AgentRunViewModel.class)
                    .startForBrief(app, BRIEF, pipeline));
            await(screen, view -> view.snapshots().getValue() != null);
            screen.onActivity(activity -> {
                PipelineSnapshot shown = new ViewModelProvider(activity).get(AgentRunViewModel.class).snapshots().getValue();
                assertEquals(sessionId, shown.sessionId);
                for (String id : Arrays.asList("fb", "ig")) {
                    assertEquals(ChannelBranch.Status.INTERRUPTED, shown.branch(id).status);
                    assertEquals(PARTIAL, shown.branch(id).stage(PipelineStage.OUTLINE).text);
                }
            });
            assertEquals("Reopening must not send anything", Collections.emptyList(), sent);
            flush(app.database);
            RoomAgentStore.History before = app.agentHistory.history(sessionId);
            assertEquals(2, before.steps.size());

            pressRetry(screen, R.string.agent_facebook);
            await(screen, view -> view.packageState("fb") == AgentRunViewModel.PackageState.SAVED);
            assertEquals(Arrays.asList("fb", "fb", "fb", "fb"), new ArrayList<>(sent));
            flush(app.database);
            RoomAgentStore.History one = app.agentHistory.history(sessionId);
            assertUntouched(before, one, "ig");
            assertNull(app.database.editor().link(BRIEF, "ig").currentVersionId);

            pressRetry(screen, R.string.agent_instagram);
            await(screen, view -> view.packageState("ig") == AgentRunViewModel.PackageState.SAVED);
            assertEquals(Arrays.asList("fb", "fb", "fb", "fb", "ig", "ig", "ig", "ig"), new ArrayList<>(sent));
            flush(app.database);
            RoomAgentStore.History two = app.agentHistory.history(sessionId);
            assertEquals("Retrying Instagram must not add a Facebook attempt", steps(one, "fb"), steps(two, "fb"));
            screen.onActivity(activity -> assertNull("Nothing is left to retry",
                    retryButton(activity, R.string.agent_facebook)));

            for (String id : Arrays.asList("fb", "ig")) {
                assertEquals(ChannelBranch.Status.COMPLETE, two.snapshot.branch(id).status);
                var link = app.database.editor().link(BRIEF, id);
                assertNotNull(link.currentVersionId);
                assertNull("A generated version is never approved", link.approvedVersionId);
                assertEquals("Bản mới draft " + id, app.database.editor().version(link.currentVersionId).text);
                // The interrupted call keeps its uncertain charge next to the settled retry.
                String interrupted = requestOf(before, id);
                assertEquals(UsageRecord.Settlement.UNCERTAIN, two.charges.get(interrupted).settlement);
                int settled = 0;
                for (var step : two.steps) {
                    if (!id.equals(step.channelId) || step.requestId == null || step.requestId.equals(interrupted)) continue;
                    assertEquals(UsageRecord.Settlement.SETTLED, two.charges.get(step.requestId).settlement);
                    settled++;
                }
                assertEquals(4, settled);
            }
        }
        Bundle result = new Bundle();
        result.putString("retryRequests", sent.toString());
        InstrumentationRegistry.getInstrumentation().sendStatus(2, result);
    }

    private static boolean uncertain(RoomAgentStore.History history) {
        if (history.charges.size() != 2) return false;
        for (UsageRecord charge : history.charges.values()) {
            if (charge.settlement != UsageRecord.Settlement.UNCERTAIN) return false;
        }
        return true;
    }

    private static void assertUntouched(RoomAgentStore.History before, RoomAgentStore.History after, String id) {
        assertEquals(ChannelBranch.Status.INTERRUPTED, after.snapshot.branch(id).status);
        assertEquals(PARTIAL, after.snapshot.branch(id).stage(PipelineStage.OUTLINE).text);
        assertEquals(steps(before, id), steps(after, id));
        String request = requestOf(before, id);
        assertEquals(UsageRecord.Settlement.UNCERTAIN, after.charges.get(request).settlement);
        assertEquals(before.charges.get(request).estimateMicros, after.charges.get(request).estimateMicros);
    }

    private static List<String> steps(RoomAgentStore.History history, String channelId) {
        List<String> rows = new ArrayList<>();
        for (var step : history.steps) {
            if (channelId.equals(step.channelId)) {
                rows.add(step.stepId + "#" + step.attempt + " " + step.status + " " + step.requestId);
            }
        }
        return rows;
    }

    private static String requestOf(RoomAgentStore.History history, String channelId) {
        for (var step : history.steps) if (channelId.equals(step.channelId)) return step.requestId;
        throw new AssertionError("No attempt for " + channelId);
    }

    private static void await(ActivityScenario<AgentRunActivity> screen,
                              java.util.function.Predicate<AgentRunViewModel> ready) throws Exception {
        boolean[] done = new boolean[1];
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (!done[0] && System.nanoTime() < deadline) {
            screen.onActivity(activity -> done[0] = ready.test(
                    new ViewModelProvider(activity).get(AgentRunViewModel.class)));
            if (!done[0]) Thread.sleep(50);
        }
        screen.onActivity(activity -> assertTrue("Timed out: "
                + describe(activity.findViewById(R.id.agentBranches)), done[0]));
    }

    private static void pressRetry(ActivityScenario<AgentRunActivity> screen, int channel) {
        screen.onActivity(activity -> {
            View button = retryButton(activity, channel);
            assertNotNull(describe(activity.findViewById(R.id.agentBranches)), button);
            assertTrue(button.isEnabled());
            assertTrue(button.performClick());
        });
    }

    private static String describe(View view) {
        if (view instanceof ViewGroup) {
            StringBuilder rows = new StringBuilder();
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) rows.append(describe(((ViewGroup) view).getChildAt(i)));
            return rows.toString();
        }
        return view instanceof TextView ? "[" + ((TextView) view).getText() + (view.isShown() ? "" : ", hidden") + "]" : "";
    }

    private static View retryButton(AgentRunActivity activity, int channel) {
        ArrayList<View> found = new ArrayList<>();
        activity.findViewById(R.id.agentBranches).findViewsWithText(found,
                activity.getString(R.string.agent_retry_named, activity.getString(channel)), View.FIND_VIEWS_WITH_TEXT);
        for (View view : found) if (view.isShown()) return view;
        return null;
    }

    private static ModelEntry fixtureModel() {
        return new ModelEntry(new ModelCapabilities(AiRequest.Provider.OPENAI, "fixture",
                SUPPORTED, SUPPORTED, UNSUPPORTED, SUPPORTED, 4096), EnumSet.of(AiTaskType.CONTENT_TEXT),
                ModelEntry.Verification.VERIFIED, new PriceSheet(Currency.getInstance("USD"), BigDecimal.ONE,
                BigDecimal.ONE, BigDecimal.ONE, "fixture", "fixture", "2026-12-01T00:00:00Z"), "fixture");
    }

    private RoomAgentStore store(AppDatabase db) {
        return RoomAgentStore.bind(db, null).forBrief(1, Collections.singletonMap("fb", null), "topic");
    }

    private static void save(AppDatabase db, RoomAgentStore store, String id, long revision) throws Exception {
        ChannelBranch branch = ChannelBranch.initial(new ChannelTarget("fb", ChannelPlatform.FACEBOOK, revision));
        StageResult outline = branch.stage(PipelineStage.OUTLINE).running(1, 1)
                .finished(StageResult.Status.COMPLETED, id, "outline", null, null, false, 2);
        store.save(new PipelineSnapshot(id, "brief", "digest", 1,
                Collections.singletonList(branch.withStage(outline))));
        flush(db);
    }

    /** Checkpoints are written in order on this executor, after the screen may already show them. */
    private static void flush(AppDatabase db) throws Exception {
        CountDownLatch written = new CountDownLatch(1);
        db.getTransactionExecutor().execute(written::countDown);
        assertTrue(written.await(10, TimeUnit.SECONDS));
    }

    /** The screen only reopens a run for channels with a readable credential. This one is synthetic. */
    private static void authorize(AppContainer app, String id) throws Exception {
        SecretRef ref = new SecretRef(SecretNamespace.SOCIAL_TOKEN, "fixture-" + id);
        ChannelEntity row = app.database.channels().find(id);
        row.credentialRevision = app.socialSecrets.write(ref, "{\"accessToken\":\"fixture\"}");
        row.credentialRef = ref.opaque();
        app.database.channels().save(row);
        assertTrue(app.channels.find(id).connected());
    }

    private static void connect(AppDatabase db, String id, String platform, long revision, String status) {
        ChannelEntity row = new ChannelEntity();
        row.channelId = id;
        row.platform = platform;
        row.accountType = "FACEBOOK".equals(platform) ? "PAGE" : "PROFESSIONAL";
        row.externalAccountId = "fixture-" + id;
        row.displayName = "Fixture " + id;
        row.status = status;
        row.connectionRevision = revision;
        db.channels().save(row);
    }

    private static String text(SupportSQLiteDatabase db, String query) {
        try (var row = db.query(query)) {
            assertTrue(row.moveToFirst());
            return row.getString(0);
        }
    }
}
