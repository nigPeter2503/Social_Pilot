package com.socialpilot.app.data.ai.pipeline;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.content.Context;
import android.database.sqlite.SQLiteException;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Process;
import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.ai.image.BitmapTemplateRenderer;
import com.socialpilot.app.data.ai.image.ImageService;
import com.socialpilot.app.data.ai.image.ImageStore;
import com.socialpilot.app.data.ai.ledger.BudgetLedger;
import com.socialpilot.app.data.ai.ledger.LedgerDatabase;
import com.socialpilot.app.domain.agent.ChannelBranch;
import com.socialpilot.app.domain.agent.ChannelPackage;
import com.socialpilot.app.domain.agent.ChannelPlatform;
import com.socialpilot.app.domain.agent.ChannelTarget;
import com.socialpilot.app.domain.agent.CheckpointPolicy.Write;
import com.socialpilot.app.domain.agent.ImageAsset;
import com.socialpilot.app.domain.agent.ImageSpec;
import com.socialpilot.app.domain.agent.PipelineInput;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import com.socialpilot.app.domain.agent.PipelineStage;
import com.socialpilot.app.domain.agent.RuleCheck;
import com.socialpilot.app.domain.agent.StageResult;
import com.socialpilot.app.domain.contract.AiProvider;
import com.socialpilot.app.domain.contract.BudgetManager.Admission;
import com.socialpilot.app.domain.contract.ai.AiCostEstimate;
import com.socialpilot.app.domain.contract.ai.AiError;
import com.socialpilot.app.domain.contract.ai.AiEvent;
import com.socialpilot.app.domain.contract.ai.AiRequest;
import com.socialpilot.app.domain.contract.ai.AiTaskType;
import com.socialpilot.app.domain.contract.ai.AttemptLedger;
import com.socialpilot.app.domain.contract.ai.ModelCapabilities;
import com.socialpilot.app.domain.contract.ai.ModelEntry;
import com.socialpilot.app.domain.contract.ai.PriceSheet;
import com.socialpilot.app.domain.contract.ai.UsageRecord;
import java.io.File;
import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collections;
import java.util.Currency;
import java.util.Deque;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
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

    @Test public void pipelineStreamPersistsPartialBeforeTerminalAndRestoresWithoutAnotherCall() {
        PipelineInput input = input("Weekend book swap", FB);
        AtomicInteger dispatches = new AtomicInteger();
        PriceSheet price = new PriceSheet(Currency.getInstance("USD"), BigDecimal.ONE,
                BigDecimal.ONE, BigDecimal.ONE, "fixture-price", "fixture", "2026-12-11");
        ModelCapabilities.Support yes = ModelCapabilities.Support.SUPPORTED;
        ModelCapabilities.Support no = ModelCapabilities.Support.UNSUPPORTED;
        ModelEntry model = new ModelEntry(new ModelCapabilities(AiRequest.Provider.OPENAI,
                "fixture-model", yes, yes, no, yes, 4096), EnumSet.of(AiTaskType.CONTENT_TEXT),
                ModelEntry.Verification.VERIFIED, price, "fixture");
        EnumMap<AiRequest.Provider, AiProvider> providers = new EnumMap<>(AiRequest.Provider.class);
        providers.put(AiRequest.Provider.OPENAI, (request, listener) -> new AiProvider.Attempt() {
            @Override public void cancel() {}

            @Override public void run() {
                assertTrue(listener.mayDispatch());
                dispatches.incrementAndGet();
                listener.onEvent(AiEvent.started(request, 1));
                listener.onEvent(AiEvent.text(request, 2, "Dàn ý"));
                listener.onEvent(AiEvent.text(request, 3, " đang viết"));
                // Leave the fixture before terminal delivery to inspect what a restart can read.
            }
        });
        String ledgerName = "sp033-stream-checkpoint-" + UUID.randomUUID() + ".db";
        LedgerDatabase ledgerDb = LedgerDatabase.open(context, ledgerName);
        try {
            BudgetLedger ledger = new BudgetLedger(ledgerDb.store(), () -> 20);
            ledger.setLimits(new AttemptLedger.Limits("USD", 1_000_000, 1_000_000, "UTC"));
            AiGateway gateway = new AiGateway(task -> model, providers, provider -> true, ledger,
                    Runnable::run, () -> 20);
            ChannelPipeline pipeline = new ChannelPipeline(gateway, Runnable::run, () -> 20, store);
            PipelineSnapshot running = pipeline.start(input, ignored -> {}).snapshot();
            assertEquals(1, dispatches.get());
            StageResult live = running.branch(FB.channelId).stage(PipelineStage.OUTLINE);
            assertEquals("Dàn ý đang viết", live.text);
            assertNotNull(live.requestId);
            reopen();

            PipelineSnapshot stored = store.load(running.sessionId);
            assertTrue(stored.revision < running.revision);
            assertEquals("Dàn ý", stored.branch(FB.channelId).stage(PipelineStage.OUTLINE).text);
            // A fresh ledger owner simulates startup after the previous owner stopped.
            BudgetLedger recoveredLedger = new BudgetLedger(ledgerDb.store(), () -> 50);
            assertEquals(1, recoveredLedger.recoverInterrupted());
            AtomicInteger recoverySelections = new AtomicInteger();
            AiGateway recoveryGateway = new AiGateway(task -> {
                recoverySelections.incrementAndGet();
                return model;
            }, providers, provider -> true, recoveredLedger, Runnable::run, () -> 50);
            ChannelPipeline reopened = new ChannelPipeline(recoveryGateway, Runnable::run, () -> 50, store);
            PipelineSnapshot restored = reopened.restore(input, stored, ignored -> {}).snapshot();
            StageResult interrupted = restored.branch(FB.channelId).stage(PipelineStage.OUTLINE);
            assertEquals(StageResult.Status.INTERRUPTED, interrupted.status);
            assertEquals("Dàn ý", interrupted.text);
            assertEquals(live.requestId, interrupted.requestId);
            assertEquals(1, dispatches.get());
            assertEquals(0, recoverySelections.get());
            assertEquals(1, recoveredLedger.forMonth("1970-01").size());
            assertEquals(UsageRecord.Settlement.UNCERTAIN,
                    recoveredLedger.forMonth("1970-01").get(0).settlement);
        } finally {
            ledgerDb.close();
            context.deleteDatabase(ledgerName);
        }
    }

    @Test public void restorePackageAndUncertainAttemptAcrossProcesses() {
        Bundle args = InstrumentationRegistry.getArguments();
        String phase = args.getString("sp033Phase");
        assumeTrue("Run with separate seed and recover instrumentation commands", phase != null);
        assertTrue("Expected seed or recover", "seed".equals(phase) || "recover".equals(phase));
        String fixture = "sp033-restart-" + UUID.fromString(args.getString("sp033Fixture"));
        String checkpointName = fixture + ".db";
        String ledgerName = fixture + "-ledger.db";
        File directory = new File(context.getFilesDir(), fixture);
        CheckpointTestDatabase checkpointDb = Room.databaseBuilder(context, CheckpointTestDatabase.class,
                checkpointName).build();
        LedgerDatabase ledgerDb = LedgerDatabase.open(context, ledgerName);
        boolean preserve = true;
        try {
            RoomFixtureCheckpointStore checkpoint = new RoomFixtureCheckpointStore(checkpointDb);
            BudgetLedger ledger = new BudgetLedger(ledgerDb.store(), () -> 50);
            PipelineInput input = input("Weekend book swap", FB, IG);
            AiRequest request = new AiRequest(fixture, FB.channelId, FB.connectionRevision,
                    PipelineStage.DRAFT.stepId, "fixture-attempt", AiRequest.Provider.OPENAI,
                    "fixture-model", AiRequest.Task.TEXT, "fixture prompt", 50);
            ImageStore images = new ImageStore(directory);
            AtomicInteger selections = new AtomicInteger();
            AiGateway.Selections locked = task -> {
                selections.incrementAndGet();
                return null;
            };
            ImageService templates = new ImageService(locked, Collections.emptyMap(), provider -> false, null,
                    images, new BitmapTemplateRenderer(), ImageService.CALLER_REVISION, Runnable::run, () -> 50);
            if ("seed".equals(phase)) {
                assertNull(checkpoint.load(fixture));
                preserve = false;
                seedProcessCheckpoint(checkpoint, ledger, input, request, templates);
                preserve = true;
            } else {
                int previousPid = Integer.parseInt(args.getString("sp033SeedPid"));
                assertTrue(previousPid > 0);
                assertNotEquals(previousPid, Process.myPid());
                PipelineSnapshot stored = checkpoint.load(fixture);
                assertNotNull(stored);
                preserve = false;
                assertEquals(ChannelBranch.Status.RUNNING, stored.branch(FB.channelId).status);
                assertEquals(1, ledger.recoverInterrupted());
                Deque<Runnable> tasks = new ArrayDeque<>();
                AtomicReference<PipelineSnapshot> observed = new AtomicReference<>();
                AiGateway gateway = new AiGateway(locked, new EnumMap<>(AiRequest.Provider.class),
                        provider -> false, ledger, Runnable::run, () -> 50);
                ChannelPipeline runtime = new ChannelPipeline(gateway, tasks::addLast, () -> 50, checkpoint, templates);
                PipelineSnapshot recovered = runtime.restore(input, stored, observed::set).snapshot();
                assertEquals("Only snapshot delivery may be scheduled on restore", 1, tasks.size());
                tasks.removeFirst().run();
                assertNotNull(observed.get());
                assertEquals(recovered.revision, observed.get().revision);
                assertTrue(tasks.isEmpty());
                assertEquals(0, selections.get());
                assertEquals(4, recovered.revision);
                assertEquals(4, checkpoint.load(fixture).revision);
                assertEquals(Write.STALE, checkpoint.save(stored));
                verifyRecoveredPackage(recovered, input, request, ledger, images);
            }
            Bundle evidence = new Bundle();
            evidence.putInt("sp033Pid", Process.myPid());
            InstrumentationRegistry.getInstrumentation().sendStatus(2, evidence);
        } finally {
            ledgerDb.close();
            checkpointDb.close();
            if (!preserve) {
                context.deleteDatabase(ledgerName);
                context.deleteDatabase(checkpointName);
                new ImageStore(directory).cleanup(Collections.emptySet());
                directory.delete();
            }
        }
    }

    private static void seedProcessCheckpoint(RoomFixtureCheckpointStore checkpoint, BudgetLedger ledger,
                                              PipelineInput input, AiRequest request, ImageService templates) {
        ledger.setLimits(new AttemptLedger.Limits("USD", 100, 1_000, "UTC"));
        AiCostEstimate cost = AiCostEstimate.text(25, 0, 0, BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.ONE, Currency.getInstance("USD"), "fixture-price");
        assertEquals(Admission.RESERVED, ledger.reserve(request, AiTaskType.CONTENT_TEXT, cost));
        assertTrue(ledger.claimDispatch(request.requestId));
        ChannelBranch active = ChannelBranch.initial(FB, true)
                .withStage(completed(PipelineStage.OUTLINE, "fb-outline", "Facebook outline"));
        active = active.withStage(active.stage(PipelineStage.DRAFT).running(2, 31)
                .accepted(request.requestId).streaming("Facebook partial"));

        AtomicReference<ImageService.Result> rendered = new AtomicReference<>();
        templates.template(new ImageService.Request(request.sessionId, IG, PipelineStage.IMAGE.stepId,
                ImageSpec.defaults(IG.platform), "Book swap poster", "Book swap", "Saturday"), rendered::set);
        ImageService.Result image = rendered.get();
        assertNotNull(image);
        assertEquals(ImageService.Result.Status.READY, image.status);
        StageResult draft = completed(PipelineStage.DRAFT, "ig-draft", "Instagram caption");
        String review = "VERDICT: PASS";
        ChannelBranch sibling = ChannelBranch.initial(IG, true)
                .withStage(completed(PipelineStage.OUTLINE, "ig-outline", "Instagram outline"))
                .withStage(draft)
                .withRuleCheck(completed(PipelineStage.RULE_CHECK, "ig-rule", review),
                        RuleCheck.of(review, draft.text, Collections.emptyList()))
                .withStage(completed(PipelineStage.IMAGE_PROMPT, "ig-prompt", "Book swap poster"))
                .withStage(StageResult.initial(PipelineStage.IMAGE).running(1, 12)
                        .imageFinished(StageResult.Status.COMPLETED, null, image.asset, image.reason,
                                null, null, null, false, false, 20))
                .withStatus(completed(PipelineStage.PACKAGE, null, ""), ChannelBranch.Status.COMPLETE, null);
        PipelineSnapshot snapshot = snapshot(request.sessionId, input, 3, active, sibling);
        assertNotNull(ChannelPackage.of(snapshot, IG.channelId));
        assertEquals(Write.ACCEPTED, checkpoint.save(snapshot));
    }

    private static void verifyRecoveredPackage(PipelineSnapshot recovered, PipelineInput input, AiRequest request,
                                               BudgetLedger ledger, ImageStore images) {
        assertEquals(request.sessionId, recovered.sessionId);
        ChannelBranch interrupted = recovered.branch(FB.channelId);
        assertEquals(ChannelBranch.Status.INTERRUPTED, interrupted.status);
        assertEquals(PipelineStage.DRAFT, interrupted.resumeStage());
        StageResult draft = interrupted.stage(PipelineStage.DRAFT);
        assertEquals(StageResult.Status.INTERRUPTED, draft.status);
        assertEquals(2, draft.attempt);
        assertEquals("Facebook partial", draft.text);
        assertEquals(request.requestId, draft.requestId);
        assertNull(ChannelPackage.of(recovered, FB.channelId));
        assertEquals(1, ledger.forMonth("1970-01").size());
        UsageRecord usage = ledger.forMonth("1970-01").get(0);
        assertEquals(request.sessionId, usage.sessionId);
        assertEquals(draft.requestId, usage.requestId);
        assertEquals(UsageRecord.Settlement.UNCERTAIN, usage.settlement);
        assertEquals(25, ledger.currentSpend().dayMicros);

        ChannelPackage sibling = ChannelPackage.of(recovered, IG.channelId);
        assertNotNull(sibling);
        assertTrue(sibling.matchesCurrentInput(input));
        assertEquals("Instagram caption", sibling.draft);
        assertEquals("Book swap poster", sibling.imagePrompt);
        assertEquals(ImageAsset.Kind.TEMPLATE, sibling.image.kind);
        assertEquals("image/png", sibling.image.mimeType);
        assertNotNull(sibling.image.templateId);
        File png = images.file(sibling.image.ref);
        assertNotNull(png);
        assertEquals(sibling.image.byteSize, png.length());
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(png.getAbsolutePath(), bounds);
        assertEquals(1080, bounds.outWidth);
        assertEquals(1350, bounds.outHeight);
        assertEquals(bounds.outWidth, sibling.image.widthPx);
        assertEquals(bounds.outHeight, sibling.image.heightPx);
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
