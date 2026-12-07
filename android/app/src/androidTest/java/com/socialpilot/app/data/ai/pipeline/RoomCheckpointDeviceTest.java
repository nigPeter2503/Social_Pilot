package com.socialpilot.app.data.ai.pipeline;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.sqlite.SQLiteException;
import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.ai.ledger.BudgetLedger;
import com.socialpilot.app.data.ai.ledger.LedgerDatabase;
import com.socialpilot.app.domain.agent.ChannelBranch;
import com.socialpilot.app.domain.agent.ChannelPlatform;
import com.socialpilot.app.domain.agent.ChannelTarget;
import com.socialpilot.app.domain.agent.CheckpointPolicy.Write;
import com.socialpilot.app.domain.agent.PipelineInput;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import com.socialpilot.app.domain.agent.PipelineStage;
import com.socialpilot.app.domain.agent.RuleCheck;
import com.socialpilot.app.domain.agent.StageResult;
import com.socialpilot.app.domain.contract.BudgetManager.Admission;
import com.socialpilot.app.domain.contract.ai.AiCostEstimate;
import com.socialpilot.app.domain.contract.ai.AiError;
import com.socialpilot.app.domain.contract.ai.AiRequest;
import com.socialpilot.app.domain.contract.ai.AiTaskType;
import com.socialpilot.app.domain.contract.ai.AttemptLedger;
import com.socialpilot.app.domain.contract.ai.UsageRecord;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.Currency;
import java.util.EnumMap;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public final class RoomCheckpointDeviceTest {
    private static final ChannelTarget FB = new ChannelTarget("fb-fixture", ChannelPlatform.FACEBOOK, 3);
    private static final ChannelTarget IG = new ChannelTarget("ig-fixture", ChannelPlatform.INSTAGRAM, 2);
    private static final ChannelTarget FB_NEW = new ChannelTarget("fb-fixture", ChannelPlatform.FACEBOOK, 4);
    private Context context;
    private String databaseName;
    private CheckpointTestDatabase database;
    private RoomFixtureCheckpointStore store;

    @Before public void setup() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        databaseName = "sp033-fixture-" + UUID.randomUUID() + ".db";
        open();
    }

    @After public void cleanup() {
        if (database != null) database.close();
        context.deleteDatabase(databaseName);
    }

    @Test public void reopenAndRestoreKeepsPartialFinishedSiblingAndDispatchesNothing() {
        PipelineInput input = input("Chủ đề", FB, IG);
        ChannelBranch working = ChannelBranch.initial(FB);
        StageResult outline = completed(PipelineStage.OUTLINE, "outline-id", "Dàn ý");
        StageResult partial = working.stage(PipelineStage.DRAFT).running(2, 31)
                .accepted("draft-id").streaming("Bản nháp…");
        working = working.withStage(outline).withStage(partial);
        StageResult draft = completed(PipelineStage.DRAFT, "other-draft", "Nội dung https://example.com/fixture");
        String review = "VERDICT: REVISE\n- Bổ sung lời mở đầu.";
        RuleCheck rule = RuleCheck.of(review, draft.text, Collections.emptyList());
        ChannelBranch finished = ChannelBranch.initial(IG)
                .withStage(completed(PipelineStage.OUTLINE, "other-outline", "Dàn ý IG"))
                .withStage(draft)
                .withRuleCheck(completed(PipelineStage.RULE_CHECK, "other-rule", review), rule);
        PipelineSnapshot before = snapshot("restore", input, 9, working, finished);
        assertEquals(Write.ACCEPTED, store.save(before));
        reopen();

        PipelineSnapshot loaded = store.load("restore");
        assertEquals(before.briefFingerprint, loaded.briefFingerprint);
        assertEquals(9, loaded.revision);
        assertEquals(Write.STALE, store.save(before));
        assertEquals(Write.STALE, store.save(snapshot("restore", input, 8, working, finished)));
        assertEquals("Bản nháp…", loaded.branch(FB.channelId).stage(PipelineStage.DRAFT).text);
        AtomicInteger gatewaySelections = new AtomicInteger();
        AiGateway gateway = new AiGateway(task -> {
            gatewaySelections.incrementAndGet();
            return null;
        }, new EnumMap<>(AiRequest.Provider.class), provider -> false, null, Runnable::run, () -> 50);
        ChannelPipeline runtime = new ChannelPipeline(gateway, Runnable::run, () -> 50, store);
        PipelineSnapshot recovered = runtime.restore(input, loaded, ignored -> {}).snapshot();

        assertEquals(0, gatewaySelections.get());
        assertEquals("restore", recovered.sessionId);
        assertEquals(10, recovered.revision);
        ChannelBranch interrupted = recovered.branch(FB.channelId);
        assertEquals(ChannelBranch.Status.INTERRUPTED, interrupted.status);
        StageResult resumed = interrupted.stage(PipelineStage.DRAFT);
        assertEquals(StageResult.Status.INTERRUPTED, resumed.status);
        assertEquals(PipelineStage.DRAFT, interrupted.resumeStage());
        assertEquals("draft-id", resumed.requestId);
        assertEquals(2, resumed.attempt);
        assertEquals("Bản nháp…", resumed.text);
        assertEquals(31, resumed.startedAtMillis);
        assertEquals(50, resumed.finishedAtMillis);
        assertNull(resumed.settlement);
        assertEquals("Dàn ý", interrupted.stage(PipelineStage.OUTLINE).text);
        ChannelBranch sibling = recovered.branch(IG.channelId);
        assertEquals(ChannelBranch.Status.TEXT_READY, sibling.status);
        assertEquals(draft.text, sibling.stage(PipelineStage.DRAFT).text);
        assertEquals(rule.verdict, sibling.ruleCheck.verdict);
        assertEquals(rule.modelIssues, sibling.ruleCheck.modelIssues);
        assertEquals(rule.localIssues, sibling.ruleCheck.localIssues);
        assertEquals(rule.unknownLinks, sibling.ruleCheck.unknownLinks);
        assertThrows(UnsupportedOperationException.class, () -> sibling.ruleCheck.modelIssues.add("extra"));
        reopen();
        assertEquals(10, store.load("restore").revision);
        assertEquals(Write.STALE, store.save(before));
    }

    @Test public void recoveryRejectsChangedBriefOrConnectionWithoutReplacingStoredState() {
        PipelineInput input = input("Current topic", FB);
        PipelineSnapshot before = save("mismatch", input, FB);
        assertThrows(IllegalArgumentException.class,
                () -> store.claimRecovery(input("Edited topic", FB), before, 50));
        assertThrows(IllegalArgumentException.class,
                () -> store.claimRecovery(input("Current topic", FB_NEW), before, 50));
        assertEquals(before.revision, store.load("mismatch").revision);
        assertEquals(ChannelBranch.Status.RUNNING, store.load("mismatch").branch(FB.channelId).status);
    }

    @Test public void reopenedCheckpointAndLedgerCorrelateTheSameInterruptedAttempt() {
        String ledgerName = "sp033-ledger-" + UUID.randomUUID() + ".db";
        PipelineInput input = input("Current topic", FB);
        AiRequest request = new AiRequest("ledger-fixture", FB.channelId, FB.connectionRevision,
                PipelineStage.OUTLINE.stepId, "scope-attempt", AiRequest.Provider.OPENAI,
                "fixture-model", AiRequest.Task.TEXT, "fixture prompt", 50);
        ChannelBranch branch = ChannelBranch.initial(FB);
        StageResult active = branch.stage(PipelineStage.OUTLINE).running(1, 20).accepted(request.requestId);
        LedgerDatabase ledgerDatabase = LedgerDatabase.open(context, ledgerName);
        try {
            BudgetLedger ledger = new BudgetLedger(ledgerDatabase.store(), () -> 20);
            ledger.setLimits(new AttemptLedger.Limits("USD", 100, 1_000, "UTC"));
            AiCostEstimate cost = AiCostEstimate.text(25, 0, 0, BigDecimal.ONE, BigDecimal.ONE,
                    BigDecimal.ONE, Currency.getInstance("USD"), "fixture-price");
            assertEquals(Admission.RESERVED, ledger.reserve(request, AiTaskType.CONTENT_TEXT, cost));
            assertTrue(ledger.claimDispatch(request.requestId));
            assertEquals(Write.ACCEPTED, store.save(snapshot(request.sessionId, input, 3,
                    branch.withStage(active))));
            ledgerDatabase.close();
            reopen();
            ledgerDatabase = LedgerDatabase.open(context, ledgerName);
            BudgetLedger restored = new BudgetLedger(ledgerDatabase.store(), () -> 50);
            assertEquals(1, restored.recoverInterrupted());
            PipelineSnapshot recovered = store.claimRecovery(input, store.load(request.sessionId), 50);
            StageResult interrupted = recovered.branch(FB.channelId).stage(PipelineStage.OUTLINE);
            assertEquals(StageResult.Status.INTERRUPTED, interrupted.status);
            assertEquals(1, restored.forMonth("1970-01").size());
            UsageRecord usage = restored.forMonth("1970-01").get(0);
            assertEquals(interrupted.requestId, usage.requestId);
            assertEquals(recovered.sessionId, usage.sessionId);
            assertEquals(UsageRecord.Settlement.UNCERTAIN, usage.settlement);
            assertNull(usage.estimateMicros);
            assertEquals(25, restored.currentSpend().dayMicros);
        } finally {
            ledgerDatabase.close();
            context.deleteDatabase(ledgerName);
        }
    }

    @Test public void concurrentClaimsOnTwoDatabaseHandlesHaveOneWinner() throws Exception {
        PipelineInput input = input("Current topic", FB);
        PipelineSnapshot before = save("race", input, FB);
        CheckpointTestDatabase otherDb = Room.databaseBuilder(context, CheckpointTestDatabase.class,
                databaseName).build();
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            RoomFixtureCheckpointStore other = new RoomFixtureCheckpointStore(otherDb);
            assertEquals(before.revision, other.load("race").revision);
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            Future<Boolean> first = workers.submit(claim(store, input, before, ready, start));
            Future<Boolean> second = workers.submit(claim(other, input, before, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertFalse(first.get(15, TimeUnit.SECONDS).equals(second.get(15, TimeUnit.SECONDS)));
            assertEquals(before.revision + 1, store.load("race").revision);
        } finally {
            workers.shutdownNow();
            otherDb.close();
        }
    }

    @Test public void retirementAndDeletionSurviveReopenAndKeepNewerBranch() {
        PipelineInput dual = input("Bilingual fixture", FB, IG);
        PipelineSnapshot before = save("dual", dual, FB, IG);
        PipelineSnapshot one = save("retired", input("FB", FB), FB);
        PipelineSnapshot deleted = save("deleted", input("IG", IG), IG);
        store.forgetChannel(FB.channelId, 3);
        store.forgetChannel(FB.channelId, 2);
        store.delete(deleted.sessionId);
        reopen();

        PipelineSnapshot kept = store.load(before.sessionId);
        assertEquals(before.revision, kept.revision);
        assertNull(kept.branch(FB.channelId));
        assertNotNull(kept.branch(IG.channelId));
        assertNull(store.load(one.sessionId));
        assertNull(store.load(deleted.sessionId));
        assertEquals(Write.INVALIDATED, store.save(later(one)));
        assertEquals(Write.INVALIDATED, store.save(later(deleted)));
        assertEquals(Write.ACCEPTED, store.save(later(before)));
        assertNull(store.load(before.sessionId).branch(FB.channelId));
        save("reconnected", input("FB", FB_NEW), FB_NEW);
        assertEquals(4, store.load("reconnected").branch(FB.channelId).target.connectionRevision);
        assertEquals(2, store.all().size());
    }

    @Test public void pruningFailureRollsBackBothRetirementAndEarlierSessionUpdates() {
        PipelineInput dual = input("Bilingual fixture", FB, IG);
        PipelineSnapshot first = save("a", dual, FB, IG);
        save("b", dual, FB, IG);
        database.getOpenHelper().getWritableDatabase().execSQL(
                "CREATE TRIGGER fixture_abort BEFORE INSERT ON checkpoint_session WHEN NEW.sessionId = 'b' "
                        + "BEGIN SELECT RAISE(ABORT, 'fixture'); END");

        assertThrows(SQLiteException.class, () -> store.forgetChannel(FB.channelId, 3));
        assertNull(database.checkpoints().retired(FB.channelId));
        assertNotNull(store.load("a").branch(FB.channelId));
        assertNotNull(store.load("b").branch(FB.channelId));
        assertEquals(Write.ACCEPTED, store.save(later(first)));
        assertNotNull(store.load("a").branch(FB.channelId));
    }

    @Test public void codecRetainsTypedFailuresAndRejectsUnknownPayloadVersion() {
        PipelineInput input = input("Current topic", FB, IG);
        ChannelBranch rejected = ChannelBranch.initial(FB);
        StageResult rejection = rejected.stage(PipelineStage.OUTLINE).running(1, 5)
                .rejected("budget-id", "MODEL_BLOCKED", "UNVERIFIED", 6);
        ChannelBranch failed = ChannelBranch.initial(IG);
        StageResult failure = failed.stage(PipelineStage.OUTLINE).running(2, 7)
                .finished(StageResult.Status.FAILED, "quota-id", "partial",
                        new AiError(AiError.Code.RATE_LIMITED, 10L), null, true, 8);
        PipelineSnapshot before = snapshot("errors", input, 4,
                rejected.withStatus(rejection, ChannelBranch.Status.FAILED, PipelineStage.OUTLINE),
                failed.withStatus(failure, ChannelBranch.Status.FAILED, PipelineStage.OUTLINE));
        assertEquals(Write.ACCEPTED, store.save(before));
        reopen();
        PipelineSnapshot read = store.load("errors");
        StageResult rejectedRead = read.branch(FB.channelId).stage(PipelineStage.OUTLINE);
        assertEquals(StageResult.Status.REJECTED, rejectedRead.status);
        assertEquals("MODEL_BLOCKED", rejectedRead.rejection);
        assertEquals("UNVERIFIED", rejectedRead.block);
        StageResult failedRead = read.branch(IG.channelId).stage(PipelineStage.OUTLINE);
        assertEquals(AiError.Code.RATE_LIMITED, failedRead.error.code);
        assertEquals(Long.valueOf(10), failedRead.error.retryAfterSeconds);
        assertTrue(failedRead.budgetStopped);
        assertEquals("partial", failedRead.text);
        database.checkpoints().put(new CheckpointTestDatabase.SessionRow("future", "{\"format\":2}"));
        assertThrows(IllegalArgumentException.class, () -> store.load("future"));
    }

    private void open() {
        database = Room.databaseBuilder(context, CheckpointTestDatabase.class, databaseName).build();
        store = new RoomFixtureCheckpointStore(database);
    }

    private void reopen() {
        database.close();
        open();
    }

    private static PipelineInput input(String topic, ChannelTarget... targets) {
        return new PipelineInput("brief-fixture", topic, "Goal", "Audience", "Tone",
                "vi", Collections.emptyList(), Arrays.asList(targets));
    }

    private PipelineSnapshot save(String id, PipelineInput input, ChannelTarget... targets) {
        ChannelBranch[] branches = new ChannelBranch[targets.length];
        for (int i = 0; i < targets.length; i++) branches[i] = ChannelBranch.initial(targets[i]);
        PipelineSnapshot snapshot = snapshot(id, input, 3, branches);
        assertEquals(Write.ACCEPTED, store.save(snapshot));
        return snapshot;
    }

    private static PipelineSnapshot snapshot(String id, PipelineInput input, long revision, ChannelBranch... branches) {
        return new PipelineSnapshot(id, input.briefId, input.briefFingerprint, revision, Arrays.asList(branches));
    }

    private static PipelineSnapshot later(PipelineSnapshot before) {
        return new PipelineSnapshot(before.sessionId, before.briefId, before.briefFingerprint,
                before.revision + 1, before.branches);
    }

    private static StageResult completed(PipelineStage step, String id, String text) {
        return StageResult.initial(step).running(1, 10)
                .finished(StageResult.Status.COMPLETED, id, text, null, null, false, 20);
    }

    private static Callable<Boolean> claim(RoomFixtureCheckpointStore store, PipelineInput input,
                                           PipelineSnapshot before, CountDownLatch ready, CountDownLatch start) {
        return () -> {
            ready.countDown();
            assertTrue(start.await(5, TimeUnit.SECONDS));
            try {
                store.claimRecovery(input, before, 50);
                return true;
            } catch (IllegalArgumentException stale) {
                assertEquals("checkpoint missing or stale", stale.getMessage());
                return false;
            }
        };
    }
}
