package com.socialpilot.app.data.ai.pipeline;

import static org.junit.Assert.*;

import android.content.Context;
import android.os.Bundle;
import android.os.Process;
import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.ai.ledger.BudgetLedger;
import com.socialpilot.app.data.ai.ledger.LedgerDatabase;
import com.socialpilot.app.domain.agent.ChannelBranch;
import com.socialpilot.app.domain.agent.ChannelPlatform;
import com.socialpilot.app.domain.agent.ChannelTarget;
import com.socialpilot.app.domain.agent.PipelineInput;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import com.socialpilot.app.domain.agent.PipelineStage;
import com.socialpilot.app.domain.agent.StageResult;
import com.socialpilot.app.domain.contract.BudgetManager.Admission;
import com.socialpilot.app.domain.contract.ai.AiCostEstimate;
import com.socialpilot.app.domain.contract.ai.AiRequest;
import com.socialpilot.app.domain.contract.ai.AiTaskType;
import com.socialpilot.app.domain.contract.ai.AiUsage;
import com.socialpilot.app.domain.contract.ai.AttemptLedger;
import com.socialpilot.app.domain.contract.ai.UsageRecord;
import com.socialpilot.app.ui.AgentRecoveryUi;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.Currency;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public final class RoomAgentStoreDeviceTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static final ChannelTarget FB = new ChannelTarget("fb", ChannelPlatform.FACEBOOK, 3);
    private static final ChannelTarget IG = new ChannelTarget("ig", ChannelPlatform.INSTAGRAM, 2);
    private final PipelineInput input = new PipelineInput("brief", "Book swap", "Goal", "Audience",
            "Tone", "vi", Collections.emptyList(), Arrays.asList(FB, IG));
    private final Map<String, String> parents = new HashMap<>();
    private AgentTestDatabase db;
    private LedgerDatabase ledgerDb;
    private BudgetLedger ledger;
    private RoomAgentStore store;
    private String file;
    private boolean preserve;

    @Before public void setup() {
        Bundle args = InstrumentationRegistry.getArguments();
        String key = args.getString("agentFixture");
        file = "m2-history-" + (key == null ? UUID.randomUUID() : UUID.fromString(key));
        parents.put("fb", "parent");
        parents.put("ig", null);
        open();
    }

    private void open() {
        db = Room.databaseBuilder(context, AgentTestDatabase.class, file + ".db").build();
        ledgerDb = LedgerDatabase.open(context, file + "-ledger.db");
        ledger = new BudgetLedger(ledgerDb.store(), () -> 50);
        ledger.setLimits(new AttemptLedger.Limits("USD", 100, 1000, "UTC"));
        store = RoomAgentStore.bind(db, ledger).forInput(42, parents, input);
    }

    private void flush() throws Exception {
        CountDownLatch barrier = new CountDownLatch(1);
        db.getTransactionExecutor().execute(barrier::countDown);
        assertTrue(barrier.await(10, TimeUnit.SECONDS));
    }

    private void restart() throws Exception {
        flush();
        db.close();
        ledgerDb.close();
        open();
    }

    @After public void close() throws Exception {
        flush();
        db.close();
        ledgerDb.close();
        if (!preserve) {
            context.deleteDatabase(file + ".db");
            context.deleteDatabase(file + "-ledger.db");
        }
    }

    private PipelineSnapshot snapshot(String id, long revision, String text, ChannelTarget facebook) {
        ChannelBranch a = ChannelBranch.initial(facebook);
        ChannelBranch b = ChannelBranch.initial(IG);
        StageResult running = a.stage(PipelineStage.OUTLINE).running(1, 1)
                .accepted(id + "-a").streaming(text);
        StageResult ready = b.stage(PipelineStage.OUTLINE).running(1, 1)
                .finished(StageResult.Status.COMPLETED, id + "-b", "outline", null, null, false, 2);
        return new PipelineSnapshot(id, input.briefId, input.briefFingerprint, revision,
                Arrays.asList(a.withStage(running), b.withStage(ready)));
    }

    private AiCostEstimate cost(long value) {
        return AiCostEstimate.text(value, 0, 0, BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.ONE, Currency.getInstance("USD"), "test");
    }

    private void reserve(String id, ChannelTarget target) {
        AiRequest request = new AiRequest("one", target.channelId, target.connectionRevision,
                "outline", id, AiRequest.Provider.OPENAI, "fixture", AiRequest.Task.TEXT, "test", 10);
        assertEquals(Admission.RESERVED, ledger.reserve(request, AiTaskType.CONTENT_TEXT, cost(25)));
        assertTrue(ledger.claimDispatch(id));
    }

    @Test public void guardedClaimAndScopedCleanupSurviveRestart() throws Exception {
        PipelineSnapshot original = snapshot("one", 5, "keep this prefix", FB);
        store.save(original);
        store.save(snapshot("one", 4, "older", FB));
        store.save(snapshot("other", 1, "preserve me", FB));
        restart();
        assertEquals("keep this prefix", store.load("one").branch("fb").stage(PipelineStage.OUTLINE).text);
        Map<String, String> changed = new HashMap<>(parents);
        changed.put("fb", "different");
        assertThrows(IllegalArgumentException.class,
                () -> store.forBrief(42, changed, "topic").claimRecovery(input, original, 20));
        assertThrows(IllegalArgumentException.class,
                () -> store.forBrief(43, parents, "topic").claimRecovery(input, original, 20));
        assertEquals(6, store.claimRecovery(input, original, 20).revision);
        assertThrows(IllegalArgumentException.class, () -> store.claimRecovery(input, original, 22));
        store.delete("other");
        store.save(snapshot("other", 10, "late", FB));
        store.forgetChannel("fb", 3);
        store.save(snapshot("one", 7, "late", FB));
        store.save(snapshot("reconnected", 1, "new", new ChannelTarget("fb", ChannelPlatform.FACEBOOK, 4)));
        restart();
        assertNull(store.history("other"));
        assertTrue(db.agentDao().steps("other").isEmpty());
        assertNull(store.load("one").branch("fb"));
        assertEquals("ig", store.history("one").steps.get(0).channelId);
        assertEquals(1, store.history("one").steps.size());
        assertNotNull(store.load("reconnected").branch("fb"));
    }

    @Test public void retryKeepsSeparatePrivateResultsUntilScopedDeletion() throws Exception {
        PipelineSnapshot first = snapshot("retry", 1, "partial", FB);
        ChannelBranch fb = first.branch("fb");
        StageResult interrupted = fb.stage(PipelineStage.OUTLINE)
                .finished(StageResult.Status.CANCELLED, "retry-a", "partial", null, null, false, 3);
        store.save(new PipelineSnapshot("retry", input.briefId, input.briefFingerprint, 2,
                Arrays.asList(fb.withStage(interrupted), first.branch("ig"))));
        StageResult complete = interrupted.running(2, 4)
                .finished(StageResult.Status.COMPLETED, "retry-c", "final", null, null, false, 6);
        store.save(new PipelineSnapshot("retry", input.briefId, input.briefFingerprint, 3,
                Arrays.asList(fb.withStage(complete), first.branch("ig"))));
        restart();
        assertEquals(3, store.history("retry").steps.size());
        AgentDao dao = db.agentDao();
        AgentDao.Content previous = dao.content("retry", "fb", "outline", 1);
        assertEquals("partial", previous.output);
        assertTrue(previous.input.contains("Book swap"));
        assertFalse(previous.input.contains("You are writing"));
        assertEquals("final", dao.content("retry", "fb", "outline", 2).output);
        store.forgetChannel("fb", 3);
        restart();
        assertNull(db.agentDao().content("retry", "fb", "outline", 1));
        assertNull(db.agentDao().content("retry", "fb", "outline", 2));
        assertEquals("outline", db.agentDao().content("retry", "ig", "outline", 1).output);
        store.delete("retry");
        restart();
        assertNull(db.agentDao().content("retry", "ig", "outline", 1));
    }

    @Test public void sensitiveSourceIsNeverCopiedToAttemptContent() throws Exception {
        PipelineInput unsafe = new PipelineInput(input.briefId, input.topic, input.goal, input.audience,
                input.tone, input.language, Collections.singletonList(
                new PipelineInput.Source(true, "https://example.invalid/?sig=test")), input.targets);
        store.forInput(42, parents, unsafe).save(new PipelineSnapshot("redacted", input.briefId,
                unsafe.briefFingerprint, 1, snapshot("redacted", 1, "partial", FB).branches));
        restart();
        AgentDao.Content row = db.agentDao().content("redacted", "ig", "outline", 1);
        assertNotNull(row);
        assertNull(row.input);
        assertEquals("outline", row.output);
    }

    @Test public void deletionDoesNotReleaseMoneyOrRecreateHistory() throws Exception {
        reserve("one-a", FB);
        reserve("one-b", IG);
        ledger.complete("one-a", true, null, AiUsage.MISSING);
        ledger.complete("one-b", true, cost(18), new AiUsage(0L, 5L, 5L, 0L, null));
        store.save(snapshot("one", 1, "partial", FB));
        restart();
        RoomAgentStore.History history = store.history("one");
        assertEquals(2, history.steps.size());
        assertEquals(AiUsage.State.MISSING, history.charges.get("one-a").usage.state);
        assertEquals(UsageRecord.Settlement.UNCERTAIN, history.charges.get("one-a").settlement);
        assertEquals(Long.valueOf(0), history.charges.get("one-b").usage.inputTokens);
        assertEquals(Long.valueOf(18), history.charges.get("one-b").estimateMicros);
        assertNull(ledger.usageForStep("one-b", "one", "ig", 3, "outline"));
        assertNull(ledger.usageForStep("one-a", "one", "fb", 3, "draft"));
        assertNull(ledger.usageForStep("one-a", "other", "fb", 3, "outline"));
        store.delete("one");
        store.save(snapshot("one", 2, "late", FB));
        restart();
        assertNull(store.load("one"));
        assertEquals(43, ledger.currentSpend().dayMicros);
    }

    @Test public void sensitiveTextAndSignedLinksCannotBecomeRecoverable() throws Exception {
        store.save(snapshot("s", 1, "safe", FB));
        store.save(snapshot("s", 2, "Authorization: Bearer test-value", FB));
        store.save(snapshot("s", 3, "late", FB));
        store.save(snapshot("url", 1, "https://example.invalid/a?sig=anything", FB));
        restart();
        assertNull(store.history("s"));
        assertNull(store.history("url"));
        assertNull(AgentText.display("sk-fixture-key"));
        assertNull(AgentText.display("token=synthetic-value"));
        assertNull(AgentText.display("<reasoning>private</reasoning>"));
        assertEquals("A secret garden", AgentText.display("A secret garden"));
        assertTrue(db.agentDao().steps("s").isEmpty());
    }

    @Test public void oversizedCheckpointCannotMakeOtherSessionsUnreadable() throws Exception {
        store.save(snapshot("good", 1, "ok", FB));
        store.save(snapshot("large", 1, new String(new char[530_000]).replace('\0', 'x'), FB));
        restart();
        assertNull(store.history("large"));
        assertEquals(Collections.singletonList("good"), store.sessions(input.briefId));
        assertEquals(1, store.all().size());
    }

    @Test public void restoreNeverDispatchesAfterProcessDeath() throws Exception {
        Bundle args = InstrumentationRegistry.getArguments();
        String phase = args.getString("agentPhase");
        org.junit.Assume.assumeTrue(phase != null);
        if ("seed".equals(phase)) {
            reserve("one-a", FB);
            store.save(snapshot("one", 5, "partial", FB));
            flush();
            assertNotNull(store.load("one"));
            preserve = true;
        } else {
            assertEquals("recover", phase);
            assertNotEquals(Integer.parseInt(args.getString("seedPid")), Process.myPid());
            assertEquals(1, ledger.recoverInterrupted());
            PipelineSnapshot prior = store.interrupted(input, "one");
            assertNotNull(prior);
            AtomicInteger selections = new AtomicInteger();
            AiGateway gateway = new AiGateway(task -> { selections.incrementAndGet(); return null; },
                    new EnumMap<>(AiRequest.Provider.class), p -> false, ledger, Runnable::run, () -> 60);
            ChannelPipeline pipeline = new ChannelPipeline(gateway, Runnable::run, () -> 60, store);
            PipelineSnapshot restored = AgentRecoveryUi.reopen(store, pipeline, input, 42, parents, prior.sessionId);
            assertEquals(0, selections.get());
            assertEquals(ChannelBranch.Status.INTERRUPTED, restored.branch("fb").status);
            assertEquals("partial", restored.branch("fb").stage(PipelineStage.OUTLINE).text);
            assertEquals("outline", restored.branch("ig").stage(PipelineStage.OUTLINE).text);
            assertEquals(25, ledger.currentSpend().dayMicros);
            assertEquals(UsageRecord.Settlement.UNCERTAIN, store.history("one").charges.get("one-a").settlement);
            assertNull(store.interrupted(input, "one"));
        }
        Bundle result = new Bundle();
        result.putInt("agentPid", Process.myPid());
        InstrumentationRegistry.getInstrumentation().sendStatus(2, result);
    }
}
