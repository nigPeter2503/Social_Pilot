package com.socialpilot.app.data.ai.pipeline;

import static com.socialpilot.app.domain.contract.ai.ModelCapabilities.Support.*;
import static org.junit.Assert.*;

import androidx.core.util.Supplier;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.ai.ModelSelectionStore;
import com.socialpilot.app.data.ai.image.ImageService;
import com.socialpilot.app.data.ai.image.ImageStore;
import com.socialpilot.app.data.ai.image.TemplateRenderer;
import com.socialpilot.app.domain.agent.ChannelBranch;
import com.socialpilot.app.domain.agent.ChannelPackage;
import com.socialpilot.app.domain.agent.CheckpointPolicy;
import com.socialpilot.app.domain.agent.ChannelPlatform;
import com.socialpilot.app.domain.agent.ChannelTarget;
import com.socialpilot.app.domain.agent.ImageAsset;
import com.socialpilot.app.domain.agent.PipelineInput;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import com.socialpilot.app.domain.agent.PipelineStage;
import com.socialpilot.app.domain.agent.RuleCheck;
import com.socialpilot.app.domain.agent.StageResult;
import com.socialpilot.app.domain.agent.TextStageOutput;
import com.socialpilot.app.domain.contract.AiProvider;
import com.socialpilot.app.domain.contract.BudgetManager;
import com.socialpilot.app.domain.contract.ai.AiError;
import com.socialpilot.app.domain.contract.ai.AiEvent;
import com.socialpilot.app.domain.contract.ai.AiRequest;
import com.socialpilot.app.domain.contract.ai.AiTaskType;
import com.socialpilot.app.domain.contract.ai.AiUsage;
import com.socialpilot.app.domain.contract.ai.ModelCapabilities;
import com.socialpilot.app.domain.contract.ai.ModelEntry;
import com.socialpilot.app.domain.contract.ai.ModelRegistry;
import com.socialpilot.app.domain.contract.ai.PriceSheet;
import com.socialpilot.app.domain.contract.ai.UsageRecord;
import com.socialpilot.app.domain.editor.Brief;
import com.socialpilot.app.domain.editor.ContentVersion;
import com.socialpilot.app.domain.editor.VersionApprovalState;
import com.socialpilot.app.testing.MemoryPreferences;
import com.socialpilot.app.testing.RecordingBudget;
import java.io.File;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Currency;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Fake providers (labelled fixtures) through the real gateway and a recording budget. */
public final class ChannelPipelineTest {
    private static final PriceSheet PRICE = new PriceSheet(Currency.getInstance("USD"), new BigDecimal("1.00"),
            new BigDecimal("0.25"), new BigDecimal("4.00"), "fixture-2026-11-23", "fixture", "2026-11-23T00:00:00Z");
    private static final ChannelTarget FACEBOOK = new ChannelTarget("page-1", ChannelPlatform.FACEBOOK, 3);
    private static final ChannelTarget INSTAGRAM = new ChannelTarget("ig-1", ChannelPlatform.INSTAGRAM, 5);
    private final Executor inline = Runnable::run;
    private final AtomicLong clock = new AtomicLong(1_000);
    private final List<ExecutorService> pools = new ArrayList<>();
    @Rule public final TemporaryFolder folder = new TemporaryFolder();
    private RecordingBudget budget;
    private Scripted provider;
    private ModelSelectionStore selections;

    @Before public void setUp() {
        ModelEntry entry = new ModelEntry(new ModelCapabilities(AiRequest.Provider.OPENAI, "fixture-open",
                SUPPORTED, SUPPORTED, UNSUPPORTED, SUPPORTED, 4096), EnumSet.of(AiTaskType.CONTENT_TEXT),
                ModelEntry.Verification.VERIFIED, PRICE, "fixture");
        selections = new ModelSelectionStore(new MemoryPreferences(), new ModelRegistry("fixture", Arrays.asList(entry)));
        selections.select(AiTaskType.CONTENT_TEXT, entry);
        budget = new RecordingBudget();
        provider = new Scripted();
    }

    private final Scripted secondary = new Scripted();
    private ModelEntry alternate;
    /** Replaces the scripted backup when a test needs the real HTTP adapter. */
    private AiProvider backupAdapter;

    private ChannelPipeline withBackup(Executor worker, AiGateway.KeyGate keys) {
        ModelEntry primary = selections.selected(AiTaskType.CONTENT_TEXT);
        alternate = new ModelEntry(new ModelCapabilities(AiRequest.Provider.GEMINI, "fixture-backup",
                SUPPORTED, SUPPORTED, UNSUPPORTED, SUPPORTED, 4096), EnumSet.of(AiTaskType.CONTENT_TEXT),
                ModelEntry.Verification.VERIFIED, PRICE, "fixture");
        selections = new ModelSelectionStore(new MemoryPreferences(),
                new ModelRegistry("fixture", Arrays.asList(primary, alternate)));
        assertTrue(selections.select(AiTaskType.CONTENT_TEXT, primary));
        assertNull(selections.fallbackFor(primary.provider(), primary.model()));
        assertFalse(selections.selectFallback(primary, primary));
        assertTrue(selections.selectFallback(primary, alternate));
        Map<AiRequest.Provider, AiProvider> providers = new EnumMap<>(AiRequest.Provider.class);
        providers.put(primary.provider(), provider);
        providers.put(alternate.provider(), backupAdapter == null ? secondary : backupAdapter);
        return new ChannelPipeline(new AiGateway(selections, providers, keys, budget, worker, clock::get),
                worker, clock::incrementAndGet);
    }

    @Test public void contentFallbackReplacesOnlyTheUnsentStageAcrossTwoBranches() {
        provider.unsentStep = "page-1/draft";
        ChannelPipeline.Session session = withBackup(inline, p -> true)
                .start(input(FACEBOOK, INSTAGRAM), new Recorder());
        assertEquals(ChannelBranch.Status.TEXT_READY, session.snapshot().branch("page-1").status);
        assertEquals(ChannelBranch.Status.TEXT_READY, session.snapshot().branch("ig-1").status);
        assertEquals(1, secondary.prepared.size());
        AiRequest replacement = secondary.prepared.get(0);
        AiRequest first = provider.prepared.get(1);
        assertNotEquals(first.requestId, replacement.requestId);
        assertEquals(first.sessionId, replacement.sessionId);
        assertEquals(first.prompt, replacement.prompt);
        assertEquals("page-1", replacement.channelId);
        assertEquals("draft", replacement.stepId);
        StageResult result = session.snapshot().branch("page-1").stage(PipelineStage.DRAFT);
        assertEquals(2, result.attempt);
        assertEquals(replacement.requestId, result.requestId);
        assertEquals("post for page-1", result.text);
        assertEquals(7, budget.count("reserve:"));
        assertEquals(1, budget.count("release:"));
        assertEquals(6, budget.count("settle:"));
        assertEquals(AiRequest.Provider.OPENAI, selections.selected(AiTaskType.CONTENT_TEXT).provider());
        assertFalse(session.retry("page-1"));
    }

    @Test public void secondaryFailureCannotBounceBackToTheFirstProvider() {
        provider.unsentStep = secondary.unsentStep = "*/outline";
        ChannelPipeline.Session session = withBackup(inline, p -> true).start(input(FACEBOOK), new Recorder());
        assertEquals(ChannelBranch.Status.FAILED, session.snapshot().branch("page-1").status);
        assertEquals(2, budget.count("reserve:"));
        assertEquals(2, budget.count("release:"));
        assertEquals(1, secondary.prepared.size());
    }

    @Test public void missingSecondaryKeyStopsAtTheGateway() {
        provider.unsentStep = "*/outline";
        ChannelPipeline.Session session = withBackup(inline, p -> p == AiRequest.Provider.OPENAI)
                .start(input(FACEBOOK), new Recorder());
        StageResult result = session.snapshot().branch("page-1").stage(PipelineStage.OUTLINE);
        assertEquals("KEY_NOT_USABLE", result.rejection);
        assertEquals(1, budget.count("reserve:"));
        assertTrue(secondary.prepared.isEmpty());
    }

    @Test public void cancellationInTheHandoffWindowPreventsTheSecondReservation() {
        ArrayDeque<Runnable> jobs = new ArrayDeque<>();
        provider.unsentStep = "*/outline";
        ChannelPipeline.Session session = withBackup(jobs::addLast, p -> true)
                .start(input(FACEBOOK), new Recorder());
        while (budget.count("release:") == 0) jobs.removeFirst().run();
        assertTrue(session.cancelBranch("page-1"));
        while (!jobs.isEmpty()) jobs.removeFirst().run();
        assertEquals(ChannelBranch.Status.CANCELLED, session.snapshot().branch("page-1").status);
        assertEquals(1, budget.count("reserve:"));
        assertTrue(secondary.prepared.isEmpty());
    }

    @Test public void changingThePrimaryInvalidatesConsentForPendingFallback() {
        ArrayDeque<Runnable> jobs = new ArrayDeque<>();
        provider.unsentStep = "*/outline";
        ChannelPipeline.Session session = withBackup(jobs::addLast, p -> true)
                .start(input(FACEBOOK), new Recorder());
        while (budget.count("release:") == 0) jobs.removeFirst().run();
        ModelEntry primary = selections.selected(AiTaskType.CONTENT_TEXT);
        assertTrue(selections.select(AiTaskType.CONTENT_TEXT, alternate));
        assertTrue(selections.select(AiTaskType.CONTENT_TEXT, primary));
        assertNull(selections.fallbackFor(primary.provider(), primary.model()));
        while (!jobs.isEmpty()) jobs.removeFirst().run();
        assertEquals(ChannelBranch.Status.FAILED, session.snapshot().branch("page-1").status);
        assertTrue(secondary.prepared.isEmpty());
        assertEquals(1, budget.count("reserve:"));
    }

    @Test public void revokedThenRestoredConsentCannotDispatchAnAlreadyReservedBackup() {
        ArrayDeque<Runnable> jobs = new ArrayDeque<>();
        provider.unsentStep = "*/outline";
        ChannelPipeline.Session session = withBackup(jobs::addLast, p -> true)
                .start(input(FACEBOOK), new Recorder());
        while (secondary.prepared.isEmpty()) jobs.removeFirst().run();
        ModelEntry primary = selections.selected(AiTaskType.CONTENT_TEXT);
        assertTrue(selections.selectFallback(primary, null));
        assertTrue(selections.selectFallback(primary, alternate));
        while (!jobs.isEmpty()) jobs.removeFirst().run();
        assertEquals(StageResult.Status.CANCELLED,
                session.snapshot().branch("page-1").stage(PipelineStage.OUTLINE).status);
        assertEquals(2, budget.count("reserve:"));
        assertEquals(2, budget.count("release:"));
        assertEquals(0, budget.count("settle:"));
    }

    /** Holds the real HTTP adapter inside connection setup, after its call has been attached. */
    private void whileBackupConnects(java.util.function.Consumer<ChannelPipeline.Session> change,
                                     int expectedRequests) throws Exception {
        provider.unsentStep = "*/outline";
        CountDownLatch connecting = new CountDownLatch(1);
        CountDownLatch proceed = new CountDownLatch(1);
        java.net.ProxySelector original = java.net.ProxySelector.getDefault();
        okhttp3.mockwebserver.MockWebServer server = new okhttp3.mockwebserver.MockWebServer();
        server.start();
        // A request that does leave gets a 500, so the branch ends in every case.
        server.enqueue(new okhttp3.mockwebserver.MockResponse().setResponseCode(500));
        java.net.ProxySelector.setDefault(new java.net.ProxySelector() {
            @Override public List<java.net.Proxy> select(java.net.URI uri) {
                connecting.countDown();
                try {
                    proceed.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
                return Collections.singletonList(java.net.Proxy.NO_PROXY);
            }

            @Override public void connectFailed(java.net.URI uri, java.net.SocketAddress address,
                                                java.io.IOException failure) { }
        });
        try {
            backupAdapter = com.socialpilot.app.data.ai.HttpFixtures.gemini(
                    server.url("/v1beta/models/"), "fixture-backup");
            ChannelPipeline.Session session = withBackup(pool(), p -> true)
                    .start(input(FACEBOOK), new Recorder());
            assertTrue(connecting.await(10, TimeUnit.SECONDS));
            change.accept(session);
            proceed.countDown();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (session.snapshot().branch("page-1").status == ChannelBranch.Status.RUNNING
                    && System.nanoTime() < deadline) Thread.sleep(5);
            assertEquals(expectedRequests, server.getRequestCount());
            assertEquals(2, budget.count("reserve:"));
            // The primary is always released. The backup is released only when nothing was sent.
            assertEquals(2 - expectedRequests, budget.count("release:"));
            assertEquals(expectedRequests, budget.count("uncertain:"));
            assertEquals(expectedRequests == 0 ? StageResult.Status.CANCELLED : StageResult.Status.FAILED,
                    session.snapshot().branch("page-1").stage(PipelineStage.OUTLINE).status);
        } finally {
            proceed.countDown();
            java.net.ProxySelector.setDefault(original);
            server.shutdown();
        }
    }

    @Test public void consentWithdrawnWhileTheBackupConnectsSendsNothingAndReleases() throws Exception {
        whileBackupConnects(session -> assertTrue(selections.selectFallback(
                selections.selected(AiTaskType.CONTENT_TEXT), null)), 0);
    }

    @Test public void consentRestoredWhileTheBackupConnectsStillSendsNothing() throws Exception {
        whileBackupConnects(session -> {
            ModelEntry primary = selections.selected(AiTaskType.CONTENT_TEXT);
            assertTrue(selections.selectFallback(primary, null));
            assertTrue(selections.selectFallback(primary, alternate));
        }, 0);
    }

    @Test public void unchangedConsentLetsTheConnectedBackupSendOnce() throws Exception {
        whileBackupConnects(session -> { }, 1);
    }

    @Test public void budgetCapStopsTheReplacementBeforeItIsPrepared() {
        provider.unsentStep = "*/outline";
        budget.afterReserve = () -> budget.next = com.socialpilot.app.domain.contract.BudgetManager.Admission.LIMIT_REACHED;
        ChannelPipeline.Session session = withBackup(inline, p -> true).start(input(FACEBOOK), new Recorder());
        StageResult result = session.snapshot().branch("page-1").stage(PipelineStage.OUTLINE);
        assertEquals("BUDGET_LIMIT_REACHED", result.rejection);
        assertTrue(secondary.prepared.isEmpty());
        assertEquals(2, budget.count("reserve:"));
        assertEquals(1, budget.count("release:"));
    }

    @Test public void ambiguousPrimaryWithPartialTextNeverCallsBackup() {
        provider.throwStep = "*/outline";
        ChannelPipeline.Session session = withBackup(inline, p -> true).start(input(FACEBOOK), new Recorder());
        StageResult result = session.snapshot().branch("page-1").stage(PipelineStage.OUTLINE);
        assertEquals("partial before exception", result.text);
        assertTrue(secondary.prepared.isEmpty());
        assertEquals(1, budget.count("reserve:"));
        assertEquals(0, budget.count("release:"));
    }

    @Test public void failedDispatchClaimReleasesPrimaryWithoutPreparingBackup() {
        budget.failNextClaim = true;
        ChannelPipeline.Session session = withBackup(inline, p -> true).start(input(FACEBOOK), new Recorder());
        ChannelBranch branch = session.snapshot().branch("page-1");
        StageResult stage = branch.stage(PipelineStage.OUTLINE);
        assertEquals(ChannelBranch.Status.FAILED, branch.status);
        assertEquals(StageResult.Status.FAILED, stage.status);
        assertEquals(1, stage.attempt);
        assertEquals(1, provider.prepared.size());
        assertEquals(provider.prepared.get(0).requestId, stage.requestId);
        assertEquals(UsageRecord.Settlement.RELEASED, stage.settlement);
        assertEquals(1, budget.count("reserve:"));
        assertEquals(1, budget.count("release:"));
        assertTrue(secondary.prepared.isEmpty());
    }

    @Test public void ledgerFailurePreventsFallbackEvenForAnAvailabilityError() {
        provider.unsentStep = "*/outline";
        budget.failNextComplete = true;
        ChannelPipeline.Session session = withBackup(inline, p -> true).start(input(FACEBOOK), new Recorder());
        assertEquals(ChannelBranch.Status.FAILED, session.snapshot().branch("page-1").status);
        assertTrue(secondary.prepared.isEmpty());
        assertEquals(1, budget.count("reserve:"));
    }

    @After public void tearDown() {
        for (ExecutorService pool : pools) pool.shutdownNow();
    }

    private ExecutorService pool() {
        ExecutorService pool = Executors.newFixedThreadPool(4);
        pools.add(pool);
        return pool;
    }

    private ChannelPipeline pipeline(Executor workers) {
        return pipeline(workers, p -> true, CheckpointStore.NONE);
    }

    private ChannelPipeline pipeline(Executor workers, CheckpointStore store) {
        return pipeline(workers, p -> true, store);
    }

    private ChannelPipeline pipeline(Executor workers, AiGateway.KeyGate keys) {
        return pipeline(workers, keys, CheckpointStore.NONE);
    }

    private ChannelPipeline pipeline(Executor workers, AiGateway.KeyGate keys, CheckpointStore store) {
        return pipeline(workers, keys, store, null);
    }

    private ChannelPipeline pipeline(Executor workers, AiGateway.KeyGate keys, CheckpointStore store,
                                     ImageService images) {
        Map<AiRequest.Provider, AiProvider> providers = new EnumMap<>(AiRequest.Provider.class);
        providers.put(AiRequest.Provider.OPENAI, provider);
        AiGateway gateway = new AiGateway(selections, providers, keys, budget, workers, clock::get);
        return new ChannelPipeline(gateway, workers, clock::incrementAndGet, store, images);
    }

    private ImageService images(Executor workers, ImageStore store, TemplateRenderer renderer,
                                ImageService.RevisionCheck revisions) {
        return new ImageService(selections, Collections.emptyMap(), p -> true, budget, store, renderer,
                revisions, workers, clock::get);
    }

    /** Header-only image fixture. Android instrumented tests exercise real PNG rendering and decoding. */
    private static byte[] pngHeader(int width, int height) {
        return ByteBuffer.allocate(24).putInt(0x89504e47).putInt(0x0d0a1a0a).putInt(13)
                .putInt(0x49484452).putInt(width).putInt(height).array();
    }

    private static PipelineInput input(ChannelTarget... targets) {
        return new PipelineInput("brief-1", "Ra mắt quán cà phê", "Tăng lượt ghé", "Sinh viên", "Thân thiện", "vi",
                Collections.singletonList(new PipelineInput.Source(true, "https://example.com/menu")),
                Arrays.asList(targets));
    }

    private static final class Recorder implements ChannelPipeline.Observer {
        final List<PipelineSnapshot> snapshots = new CopyOnWriteArrayList<>();
        final CountDownLatch settled = new CountDownLatch(1);

        @Override public void onSnapshot(PipelineSnapshot snapshot) {
            if (!snapshots.isEmpty() && snapshot.revision <= snapshots.get(snapshots.size() - 1).revision) {
                throw new AssertionError("revision went backwards");
            }
            snapshots.add(snapshot);
            if (snapshot.settled()) settled.countDown();
        }

        PipelineSnapshot last() {
            return snapshots.get(snapshots.size() - 1);
        }
    }

    @Test public void selectedChannelCompletesAllSixStages() throws Exception {
        ImageStore store = new ImageStore(folder.newFolder());
        ImageService images = images(inline, store, (spec, title, footer) -> pngHeader(spec.widthPx, spec.heightPx),
                ImageService.CALLER_REVISION);
        ChannelPipeline full = pipeline(inline, p -> true, CheckpointStore.NONE, images);
        for (ChannelTarget target : Arrays.asList(FACEBOOK, INSTAGRAM)) {
            provider.prepared.clear();
            PipelineInput input = input(target);
            PipelineSnapshot snapshot = full.start(input, current -> {}).snapshot();
            assertEquals(1, snapshot.branches.size());
            ChannelBranch branch = snapshot.branch(target.channelId);
            long previousFinishedAt = 0L;
            for (PipelineStage stage : PipelineStage.values()) {
                StageResult result = branch.stage(stage);
                assertEquals(stage.stepId, StageResult.Status.COMPLETED, result.status);
                assertTrue(result.startedAtMillis > previousFinishedAt);
                previousFinishedAt = result.finishedAtMillis;
            }
            ChannelPackage output = ChannelPackage.of(snapshot, target.channelId);
            assertNotNull(output);
            assertEquals(snapshot.sessionId, output.sessionId);
            assertEquals(input.briefFingerprint, output.briefFingerprint);
            assertEquals("post for " + target.channelId, output.draft);
            assertEquals("image for " + target.channelId, output.imagePrompt);
            assertEquals(target.channelId, output.image.channelId);
            assertEquals(target.connectionRevision, output.image.connectionRevision);
            assertEquals(ImageAsset.Kind.TEMPLATE, output.image.kind);
            assertEquals("NO_MODEL_SELECTED", output.image.fallbackReason);
            assertFalse(output.image.specVerified);
            assertNull(output.image.requestId);
            assertNotNull(store.file(output.image.ref));
            assertEquals(4, provider.prepared.size());
            for (AiRequest request : provider.prepared) assertEquals(target.channelId, request.channelId);
            assertEquals("image-prompt", provider.prepared.get(3).stepId);
            assertTrue(provider.prepared.get(3).prompt.contains("post for " + target.channelId));
        }
        assertEquals(8, budget.count("reserve:"));
    }

    @Test public void imageFailureKeepsDraftAndDoesNotAffectTheOtherPackage() throws Exception {
        ExecutorService workers = pool();
        ImageStore store = new ImageStore(folder.newFolder());
        provider.barrier = new CyclicBarrier(2);
        ImageService images = images(workers, store,
                (spec, title, footer) -> spec.platform == ChannelPlatform.INSTAGRAM
                        ? new byte[0] : pngHeader(spec.widthPx, spec.heightPx),
                ImageService.CALLER_REVISION);
        Recorder recorder = new Recorder();
        pipeline(workers, p -> true, CheckpointStore.NONE, images).start(input(FACEBOOK, INSTAGRAM), recorder);
        assertTrue(recorder.settled.await(5, TimeUnit.SECONDS));
        PipelineSnapshot done = recorder.last();
        ChannelBranch facebook = done.branch(FACEBOOK.channelId);
        ChannelBranch instagram = done.branch(INSTAGRAM.channelId);
        assertTrue(Math.max(facebook.stage(PipelineStage.OUTLINE).startedAtMillis,
                instagram.stage(PipelineStage.OUTLINE).startedAtMillis)
                < Math.min(facebook.stage(PipelineStage.OUTLINE).finishedAtMillis,
                        instagram.stage(PipelineStage.OUTLINE).finishedAtMillis));
        assertEquals(PipelineStage.IMAGE, instagram.failedStage);
        assertEquals("INVALID_IMAGE", instagram.stage(PipelineStage.IMAGE).imageReason);
        assertEquals("post for ig-1", TextStageOutput.of(done, INSTAGRAM.channelId, "vi").draft);
        assertNull(ChannelPackage.of(done, INSTAGRAM.channelId));
        ChannelPackage other = ChannelPackage.of(done, FACEBOOK.channelId);
        assertEquals("post for page-1", other.draft);
        assertNotNull(store.file(other.image.ref));
    }

    @Test public void twentyBriefFixtureChecksDispatchOverlapAndHandoff() throws Exception {
        ExecutorService workers = pool();
        ImageStore store = new ImageStore(folder.newFolder());
        int vietnamese = 0;
        int english = 0;
        Set<String> briefs = new HashSet<>();
        try (BufferedReader csv = new BufferedReader(new InputStreamReader(
                getClass().getResourceAsStream("/sp031/briefs.tsv"), StandardCharsets.UTF_8))) {
            assertEquals("id\tlang\ttargets\tinjectedError\ttopic\tgoal\taudience\ttone", csv.readLine());
            String line;
            while ((line = csv.readLine()) != null) {
                String[] values = line.split("\t", -1);
                assertEquals(8, values.length);
                String id = values[0];
                String lang = values[1];
                assertTrue(id, briefs.add(id));
                if ("vi".equals(lang)) vietnamese++;
                if ("en".equals(lang)) english++;
                assertTrue(id, Arrays.asList("FB", "IG", "BOTH").contains(values[2]));
                assertTrue(id, Arrays.asList("-", "IG_IMAGE").contains(values[3]));
                boolean both = "BOTH".equals(values[2]);
                boolean failImage = "IG_IMAGE".equals(values[3]);
                assertFalse(id, failImage && !both);
                List<ChannelTarget> targets = both ? Arrays.asList(FACEBOOK, INSTAGRAM)
                        : Collections.singletonList("FB".equals(values[2]) ? FACEBOOK : INSTAGRAM);
                PipelineInput sample = new PipelineInput(id, values[4], values[5], values[6],
                        values[7], lang, Collections.emptyList(), targets);
                ImageService images = images(workers, store, (spec, title, footer) ->
                        failImage && spec.platform == ChannelPlatform.INSTAGRAM
                                ? new byte[0] : pngHeader(spec.widthPx, spec.heightPx),
                        ImageService.CALLER_REVISION);
                provider.prepared.clear();
                provider.barrier = both ? new CyclicBarrier(2) : null;
                Recorder recorder = new Recorder();
                pipeline(workers, p -> true, CheckpointStore.NONE, images).start(sample, recorder);
                assertTrue(id, recorder.settled.await(10, TimeUnit.SECONDS));
                PipelineSnapshot done = recorder.last();
                assertEquals(id, targets.size(), done.branches.size());
                assertEquals(id, 4 * targets.size(), provider.prepared.size());
                for (AiRequest request : provider.prepared) {
                    assertNotNull(id, done.branch(request.channelId));
                    assertTrue(id, request.prompt.contains("vi".equals(lang)
                            ? "Write in Vietnamese." : "Write in English."));
                    assertTrue(id, request.prompt.contains(sample.topic));
                }
                Set<String> imageRefs = new HashSet<>();
                for (ChannelTarget target : targets) {
                    ChannelBranch branch = done.branch(target.channelId);
                    ChannelPackage output = ChannelPackage.of(done, target.channelId);
                    int completed = 0;
                    StringBuilder trace = new StringBuilder();
                    for (PipelineStage step : PipelineStage.values()) {
                        StageResult result = branch.stage(step);
                        if (result.status == StageResult.Status.COMPLETED) completed++;
                        if (trace.length() > 0) trace.append(',');
                        trace.append(step.stepId).append('=').append(result.startedAtMillis)
                                .append('-').append(result.finishedAtMillis);
                    }
                    if (failImage && target == INSTAGRAM) {
                        assertNull(id, output);
                        assertEquals(id, PipelineStage.IMAGE, branch.failedStage);
                        assertEquals(id, "INVALID_IMAGE", branch.stage(PipelineStage.IMAGE).imageReason);
                        assertEquals(id, "post for ig-1", branch.stage(PipelineStage.DRAFT).text);
                        assertEquals(id, 4, completed);
                    } else {
                        assertNotNull(id, output);
                        assertEquals(id, 6, completed);
                        assertEquals(id, done.sessionId, output.sessionId);
                        assertEquals(id, sample.briefFingerprint, output.briefFingerprint);
                        assertEquals(id, target.channelId, output.image.channelId);
                        assertEquals(id, target.connectionRevision, output.image.connectionRevision);
                        assertEquals(id, "post for " + target.channelId, output.draft);
                        assertTrue(id, imageRefs.add(output.image.ref));
                    }
                    System.out.printf("SP031 %s %s %s %s %d/6 %s%n", id, done.sessionId,
                            target.channelId, branch.status, completed, trace);
                }
                if (both) {
                    StageResult fb = done.branch(FACEBOOK.channelId).stage(PipelineStage.OUTLINE);
                    StageResult ig = done.branch(INSTAGRAM.channelId).stage(PipelineStage.OUTLINE);
                    assertTrue(id, Math.max(fb.startedAtMillis, ig.startedAtMillis)
                            < Math.min(fb.finishedAtMillis, ig.finishedAtMillis));
                }
            }
        }
        assertEquals(10, vietnamese);
        assertEquals(10, english);
    }

    @Test public void twoPackagesMapToDistinctUnapprovedVersions() throws Exception {
        ImageStore store = new ImageStore(folder.newFolder());
        ImageService images = images(inline, store, (spec, title, footer) -> pngHeader(spec.widthPx, spec.heightPx),
                ImageService.CALLER_REVISION);
        PipelineInput input = input(FACEBOOK, INSTAGRAM);
        PipelineSnapshot done = pipeline(inline, p -> true, CheckpointStore.NONE, images)
                .start(input, snapshot -> {}).snapshot();
        Brief brief = new Brief(input.briefId, input.topic, input.goal, input.audience, input.tone, input.language,
                Arrays.asList(new Brief.Target(FACEBOOK.channelId, "FACEBOOK"),
                        new Brief.Target(INSTAGRAM.channelId, "INSTAGRAM")), Collections.emptyList());
        VersionApprovalState editor = new VersionApprovalState(brief);
        for (ChannelTarget target : input.targets) {
            String id = target.channelId;
            ContentVersion prior = new ContentVersion(id + "-v1", input.briefId, id, null, "Manually approved", null, 1);
            editor.saveVersion(prior, null);
            editor.approve(id, prior.versionId());
        }
        ChannelPackage facebook = ChannelPackage.of(done, FACEBOOK.channelId);
        ChannelPackage instagram = ChannelPackage.of(done, INSTAGRAM.channelId);
        assertNotNull(facebook);
        assertNotNull(instagram);
        assertNotEquals(facebook.image.ref, instagram.image.ref);
        for (ChannelPackage output : Arrays.asList(facebook, instagram)) {
            String id = output.target.channelId;
            ContentVersion version = new ContentVersion(id + "-v2", output.briefId, id, id + "-v1",
                    output.draft, output.image.ref, 2);
            editor.saveVersion(version, id + "-v1");
            assertEquals(id + "-v2", editor.currentVersionId(id));
            assertNull(editor.approvedVersionId(id));
            assertThrows(IllegalStateException.class, () -> editor.requireEnqueueable(id, version.versionId()));
            if (id.equals(FACEBOOK.channelId)) assertEquals("ig-1-v1", editor.approvedVersionId(INSTAGRAM.channelId));
        }
    }

    @Test public void cancelImageAndRetryOnlyThatImageWhileKeepingCompletedSibling() throws Exception {
        ExecutorService workers = pool();
        File directory = folder.newFolder();
        ImageStore store = new ImageStore(directory);
        CountDownLatch rendering = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean first = new AtomicBoolean(true);
        ImageService images = images(workers, store, (spec, title, footer) -> {
            if (spec.platform == ChannelPlatform.INSTAGRAM && first.getAndSet(false)) {
                rendering.countDown();
                Scripted.await(release);
            }
            return pngHeader(spec.widthPx, spec.heightPx);
        }, ImageService.CALLER_REVISION);
        CountDownLatch facebookDone = new CountDownLatch(1);
        CountDownLatch cancelled = new CountDownLatch(1);
        CountDownLatch retried = new CountDownLatch(1);
        ChannelPipeline.Session session = pipeline(workers, p -> true, CheckpointStore.NONE, images)
                .start(input(FACEBOOK, INSTAGRAM), snapshot -> {
                    if (ChannelPackage.of(snapshot, FACEBOOK.channelId) != null) facebookDone.countDown();
                    ChannelBranch branch = snapshot.branch(INSTAGRAM.channelId);
                    if (branch.status == ChannelBranch.Status.CANCELLED) cancelled.countDown();
                    if (branch.status == ChannelBranch.Status.COMPLETE) retried.countDown();
                });
        try {
            assertTrue(rendering.await(5, TimeUnit.SECONDS));
            assertTrue(facebookDone.await(5, TimeUnit.SECONDS));
            assertTrue(session.cancelBranch(INSTAGRAM.channelId));
        } finally {
            release.countDown();
        }
        assertTrue(cancelled.await(5, TimeUnit.SECONDS));
        PipelineSnapshot stopped = session.snapshot();
        ChannelBranch unaffected = stopped.branch(FACEBOOK.channelId);
        ChannelBranch interrupted = stopped.branch(INSTAGRAM.channelId);
        assertNull(interrupted.stage(PipelineStage.IMAGE).image);
        assertEquals(PipelineStage.IMAGE, interrupted.resumeStage());
        assertEquals(1, directory.list().length);
        assertTrue(session.retry(INSTAGRAM.channelId));
        assertTrue(retried.await(5, TimeUnit.SECONDS));
        PipelineSnapshot complete = session.snapshot();
        assertSame(unaffected, complete.branch(FACEBOOK.channelId));
        assertEquals(2, complete.branch(INSTAGRAM.channelId).stage(PipelineStage.IMAGE).attempt);
        assertEquals(8, budget.count("reserve:"));
    }

    @Test public void staleImageCannotReachPackaging() throws Exception {
        ImageStore store = new ImageStore(folder.newFolder());
        AtomicBoolean current = new AtomicBoolean(true);
        ImageService images = images(inline, store, (spec, title, footer) -> {
            current.set(false);
            return pngHeader(spec.widthPx, spec.heightPx);
        }, (id, revision) -> current.get());
        PipelineSnapshot stopped = pipeline(inline, p -> true, CheckpointStore.NONE, images)
                .start(input(FACEBOOK), snapshot -> {}).snapshot();
        ChannelBranch branch = stopped.branch(FACEBOOK.channelId);
        assertEquals(PipelineStage.IMAGE, branch.failedStage);
        assertEquals("STALE_CHANNEL", branch.stage(PipelineStage.IMAGE).imageReason);
        assertEquals(StageResult.Status.NOT_STARTED, branch.stage(PipelineStage.PACKAGE).status);
        assertNull(ChannelPackage.of(stopped, FACEBOOK.channelId));
    }

    @Test public void retiredConnectionAtImageHandoffDiscardsOnlyItsUnsharedFile() throws Exception {
        File directory = folder.newFolder();
        ImageStore store = new ImageStore(directory);
        AtomicBoolean retired = new AtomicBoolean();
        AiGateway.ConnectionCheck isRetired = (id, revision) ->
                FACEBOOK.channelId.equals(id) && FACEBOOK.connectionRevision == revision && retired.get();
        ImageService images = images(inline, store,
                (spec, title, footer) -> pngHeader(spec.widthPx, spec.heightPx),
                new ImageService.RevisionCheck() {
                    @Override public boolean current(String id, long revision) {
                        return !isRetired.matches(id, revision);
                    }

                    @Override public ImageService.Result claimIfCurrent(String id, long revision,
                            Supplier<ImageService.Result> claim) {
                        ImageService.Result ready = ImageService.RevisionCheck.super.claimIfCurrent(id, revision, claim);
                        if (FACEBOOK.channelId.equals(id)) {
                            assertNotNull(ready);
                            assertTrue(store.file(ready.asset.ref).isFile());
                            // Disconnect after the service claims delivery and before the pipeline receives it.
                            retired.set(true);
                        }
                        return ready;
                    }
                });
        Map<AiRequest.Provider, AiProvider> providers = new EnumMap<>(AiRequest.Provider.class);
        providers.put(AiRequest.Provider.OPENAI, provider);
        AiGateway gateway = new AiGateway(selections, providers, p -> true, budget, inline, clock::get,
                (id, revision) -> !isRetired.matches(id, revision));
        ChannelPipeline full = new ChannelPipeline(gateway, inline, clock::incrementAndGet,
                CheckpointStore.NONE, images, isRetired);
        PipelineSnapshot snapshot = full.start(input(FACEBOOK, INSTAGRAM), value -> {}).snapshot();
        assertNull(snapshot.branch(FACEBOOK.channelId));
        assertNull(ChannelPackage.of(snapshot, FACEBOOK.channelId));
        ChannelPackage other = ChannelPackage.of(snapshot, INSTAGRAM.channelId);
        assertNotNull(other);
        assertTrue(store.file(other.image.ref).isFile());
        assertEquals(1, directory.list().length);
    }

    @Test public void retryAfterCheckpointBetweenImageAndPackagingReusesTheImage() throws Exception {
        ImageStore store = new ImageStore(folder.newFolder());
        ImageService images = images(inline, store, (spec, title, footer) -> pngHeader(spec.widthPx, spec.heightPx),
                ImageService.CALLER_REVISION);
        PipelineInput input = input(FACEBOOK);
        AtomicReference<PipelineSnapshot> boundary = new AtomicReference<>();
        pipeline(inline, p -> true, CheckpointStore.NONE, images).start(input, snapshot -> {
            ChannelBranch branch = snapshot.branch(FACEBOOK.channelId);
            if (branch.stage(PipelineStage.IMAGE).status == StageResult.Status.COMPLETED
                    && branch.stage(PipelineStage.PACKAGE).status == StageResult.Status.NOT_STARTED) {
                boundary.set(snapshot);
            }
        });
        PipelineSnapshot checkpoint = boundary.get();
        assertNotNull(checkpoint);
        ImageAsset saved = checkpoint.branch(FACEBOOK.channelId).stage(PipelineStage.IMAGE).image;
        MemoryCheckpointStore recovery = new MemoryCheckpointStore();
        recovery.save(checkpoint);
        assertThrows(IllegalArgumentException.class,
                () -> pipeline(inline, recovery).restore(input, checkpoint, snapshot -> {}));
        ChannelPipeline.Session restored = pipeline(inline, p -> true, recovery, images)
                .restore(input, checkpoint, snapshot -> {});
        assertEquals(PipelineStage.PACKAGE, restored.snapshot().branch(FACEBOOK.channelId).resumeStage());
        assertNull(ChannelPackage.of(restored.snapshot(), FACEBOOK.channelId));
        assertTrue(restored.retry(FACEBOOK.channelId));
        assertSame(saved, ChannelPackage.of(restored.snapshot(), FACEBOOK.channelId).image);
        assertEquals(4, budget.count("reserve:"));
    }

    @Test public void retiredChannelDropsLateContentBeforeCancellationAndKeepsOtherBranch() throws Exception {
        java.util.concurrent.atomic.AtomicBoolean retired = new java.util.concurrent.atomic.AtomicBoolean();
        Map<AiRequest.Provider, AiProvider> providers = new EnumMap<>(AiRequest.Provider.class);
        providers.put(AiRequest.Provider.OPENAI, provider);
        ExecutorService workers = pool();
        AiGateway gateway = new AiGateway(selections, providers, p -> true, budget, workers, clock::get,
                (id, revision) -> !"page-1".equals(id) || !retired.get());
        ChannelPipeline pipeline = new ChannelPipeline(gateway, workers, clock::incrementAndGet,
                CheckpointStore.NONE, (id, revision) -> "page-1".equals(id) && retired.get());
        provider.hangStep = "page-1/outline";
        provider.completeAfterCancel = true;
        Recorder recorder = new Recorder();
        ChannelPipeline.Session session = pipeline.start(input(FACEBOOK, INSTAGRAM), recorder);
        assertTrue(provider.hanging.await(5, TimeUnit.SECONDS));
        retired.set(true);
        assertNull(session.snapshot().branch("page-1"));
        provider.releaseHang.run();
        // The observer can report a settled snapshot while the hidden branch is still finishing.
        assertTrue("Retired provider attempt did not finish", provider.hungAttemptFinished.await(5, TimeUnit.SECONDS));
        assertTrue(recorder.settled.await(5, TimeUnit.SECONDS));
        assertNull(recorder.last().branch("page-1"));
        assertEquals(ChannelBranch.Status.TEXT_READY, recorder.last().branch("ig-1").status);
        assertEquals(1, provider.prepared.stream().filter(request -> "page-1".equals(request.channelId)).count());
        assertEquals(1, budget.count("settle:" + provider.prepared.stream()
                .filter(request -> "page-1".equals(request.channelId)).findFirst().get().requestId));
    }

    @Test public void singleTargetRunsOneBranchWithOneAttemptPerTextStage() {
        Recorder recorder = new Recorder();
        ChannelPipeline.Session session = pipeline(inline).start(input(FACEBOOK), recorder);
        PipelineSnapshot done = session.snapshot();
        assertEquals(1, done.branches.size());
        ChannelBranch branch = done.branch("page-1");
        assertEquals(ChannelBranch.Status.TEXT_READY, branch.status);
        assertEquals(3, provider.prepared.size());
        assertEquals(3, budget.count("reserve:"));
        Set<String> ids = new HashSet<>();
        List<String> steps = new ArrayList<>();
        for (AiRequest request : provider.prepared) {
            assertEquals("page-1", request.channelId);
            assertEquals(Long.valueOf(3), request.connectionRevision);
            assertEquals(session.sessionId, request.sessionId);
            ids.add(request.requestId);
            steps.add(request.stepId);
        }
        assertEquals(3, ids.size());
        assertEquals(Arrays.asList("outline", "draft", "rule-check"), steps);
        assertTrue(provider.prepared.get(1).prompt.contains("outline for page-1"));
        assertTrue(provider.prepared.get(2).prompt.contains("post for page-1"));
        for (PipelineStage stage : PipelineStage.values()) {
            StageResult result = branch.stage(stage);
            assertEquals(stage.textStage ? StageResult.Status.COMPLETED : StageResult.Status.NOT_IMPLEMENTED, result.status);
        }
        assertEquals(RuleCheck.Verdict.PASS, branch.ruleCheck.verdict);
        assertEquals(UsageRecord.Settlement.SETTLED, branch.stage(PipelineStage.DRAFT).settlement);
        TextStageOutput output = TextStageOutput.of(done, "page-1", "vi");
        assertNotNull(output);
        assertFalse(output.fullChainComplete);
        assertEquals("post for page-1", output.draft);
        assertEquals(provider.prepared.get(1).requestId, output.requestIds.get(PipelineStage.DRAFT));
        assertNull(TextStageOutput.of(done, "ig-1", "vi")); // No second channel was dispatched.
    }

    @Test public void observerFailureDuringOutlineDoesNotPreventSubmission() {
        Recorder recorder = new Recorder();
        ChannelPipeline.Session session = pipeline(inline).start(input(FACEBOOK), snapshot -> {
            if (snapshot.branch("page-1").stage(PipelineStage.OUTLINE).status == StageResult.Status.RUNNING) {
                throw new IllegalStateException("observer failed");
            }
            recorder.onSnapshot(snapshot);
        });
        assertEquals(ChannelBranch.Status.TEXT_READY, session.snapshot().branch("page-1").status);
        assertEquals(3, provider.prepared.size());
        assertTrue(recorder.last().settled());
    }

    @Test public void submissionFailureLeavesTheBranchRetryable() {
        AtomicBoolean fail = new AtomicBoolean(true);
        ChannelPipeline pipeline = pipeline(inline, ignored -> {
            if (fail.getAndSet(false)) throw new IllegalStateException("admission store unavailable");
            return true;
        });
        ChannelPipeline.Session session = pipeline.start(input(FACEBOOK), new Recorder());
        ChannelBranch failed = session.snapshot().branch("page-1");
        assertEquals(ChannelBranch.Status.FAILED, failed.status);
        assertEquals("SUBMISSION_FAILED", failed.stage(PipelineStage.OUTLINE).rejection);
        assertEquals(0, provider.prepared.size());

        assertTrue(session.retry("page-1"));
        assertEquals(ChannelBranch.Status.TEXT_READY, session.snapshot().branch("page-1").status);
        assertEquals(3, provider.prepared.size());
    }

    @Test public void adapterPrepareFailureReleasesTheReservationAndCanRetry() {
        provider.failPrepareStep = "page-1/outline";
        ChannelPipeline.Session session = pipeline(inline).start(input(FACEBOOK), new Recorder());
        ChannelBranch failed = session.snapshot().branch("page-1");
        assertEquals(ChannelBranch.Status.FAILED, failed.status);
        StageResult outline = failed.stage(PipelineStage.OUTLINE);
        assertEquals("PROVIDER_PREPARE_FAILED", outline.rejection);
        assertEquals(1, budget.count("release:"));
        assertNotNull(outline.requestId);

        provider.failPrepareStep = null;
        assertTrue(session.retry("page-1"));
        assertEquals(ChannelBranch.Status.TEXT_READY, session.snapshot().branch("page-1").status);
        assertNotEquals(outline.requestId, session.snapshot().branch("page-1").stage(PipelineStage.OUTLINE).requestId);
    }

    @Test public void adapterRunFailureKeepsPartialAndUncertainUsage() {
        provider.throwStep = "page-1/outline";
        ChannelPipeline.Session session = pipeline(inline).start(input(FACEBOOK), new Recorder());
        ChannelBranch failed = session.snapshot().branch("page-1");
        assertEquals(ChannelBranch.Status.FAILED, failed.status);
        StageResult outline = failed.stage(PipelineStage.OUTLINE);
        assertEquals("partial before exception", outline.text);
        assertEquals(UsageRecord.Settlement.UNCERTAIN, outline.settlement);
        assertEquals(0, budget.count("release:"));
        assertEquals(1, provider.prepared.size());
    }

    @Test public void slowObserverDoesNotHoldSessionLockOrStopBothBranches() throws Exception {
        ExecutorService workers = pool();
        CountDownLatch sessionReturned = new CountDownLatch(1);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Recorder recorder = new Recorder();
        AtomicBoolean blocked = new AtomicBoolean();
        try {
            ChannelPipeline.Session session = pipeline(workers).start(input(FACEBOOK, INSTAGRAM), snapshot -> {
                if (snapshot.revision > 1 && blocked.compareAndSet(false, true)) {
                    entered.countDown();
                    try {
                        if (!sessionReturned.await(5, TimeUnit.SECONDS) || !release.await(10, TimeUnit.SECONDS)) {
                            throw new AssertionError("observer did not get released");
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
                recorder.onSnapshot(snapshot);
            });
            sessionReturned.countDown();
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            ExecutorService reader = Executors.newSingleThreadExecutor();
            pools.add(reader);
            assertNotNull(reader.submit(session::snapshot).get(2, TimeUnit.SECONDS));

            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (!session.snapshot().settled() && System.nanoTime() < deadline) Thread.yield();
            assertTrue("both branches can settle while delivery is paused", session.snapshot().settled());
            assertEquals(6, provider.prepared.size());
            release.countDown();
            assertTrue(recorder.settled.await(5, TimeUnit.SECONDS));
            assertEquals(session.snapshot().revision, recorder.last().revision);
        } finally {
            release.countDown();
        }
    }

    @Test public void twoTargetsOverlapAndOneFailureDoesNotTouchTheOther() throws Exception {
        provider.barrier = new CyclicBarrier(2); // Both outlines must be in flight at once.
        provider.failStep = "ig-1/draft";
        Recorder recorder = new Recorder();
        pipeline(pool()).start(input(FACEBOOK, INSTAGRAM), recorder);
        assertTrue(recorder.settled.await(10, TimeUnit.SECONDS));
        PipelineSnapshot done = recorder.last();
        ChannelBranch facebook = done.branch("page-1");
        ChannelBranch instagram = done.branch("ig-1");
        assertEquals(ChannelBranch.Status.TEXT_READY, facebook.status);
        assertEquals(ChannelBranch.Status.FAILED, instagram.status);
        assertEquals(PipelineStage.DRAFT, instagram.failedStage);
        assertEquals(AiError.Code.PROVIDER_UNAVAILABLE, instagram.stage(PipelineStage.DRAFT).error.code);
        assertEquals("outline for ig-1", instagram.stage(PipelineStage.OUTLINE).text); // Earlier result kept.
        assertEquals(StageResult.Status.NOT_STARTED, instagram.stage(PipelineStage.RULE_CHECK).status);
        // Timestamps prove the outlines overlapped.
        StageResult a = facebook.stage(PipelineStage.OUTLINE);
        StageResult b = instagram.stage(PipelineStage.OUTLINE);
        assertTrue(a.startedAtMillis < b.finishedAtMillis && b.startedAtMillis < a.finishedAtMillis);
        // Text never crosses channels.
        assertTrue(facebook.stage(PipelineStage.DRAFT).text.contains("page-1"));
        assertEquals(5, provider.prepared.size()); // 3 Facebook + outline and draft for Instagram, no retry.
        for (AiRequest request : provider.prepared) {
            assertEquals(request.channelId.equals("ig-1") ? Long.valueOf(5) : Long.valueOf(3), request.connectionRevision);
            assertTrue(request.prompt.contains(request.channelId.equals("ig-1") ? "Instagram" : "Facebook"));
        }
    }

    @Test public void budgetRejectionStopsTheBranchBeforeAnythingIsSent() {
        budget.next = BudgetManager.Admission.LIMIT_REACHED;
        ChannelPipeline.Session session = pipeline(inline).start(input(FACEBOOK), new Recorder());
        ChannelBranch branch = session.snapshot().branch("page-1");
        assertEquals(ChannelBranch.Status.FAILED, branch.status);
        assertEquals(PipelineStage.OUTLINE, branch.failedStage);
        assertEquals(StageResult.Status.REJECTED, branch.stage(PipelineStage.OUTLINE).status);
        assertEquals("BUDGET_LIMIT_REACHED", branch.stage(PipelineStage.OUTLINE).rejection);
        assertTrue(provider.prepared.isEmpty());
        assertEquals(1, budget.count("reserve:")); // No automatic second attempt.
    }

    @Test public void noModelSelectedIsReportedOnTheOutlineStage() {
        selections.select(AiTaskType.CONTENT_TEXT, null);
        ChannelBranch branch = pipeline(inline).start(input(FACEBOOK), new Recorder()).snapshot().branch("page-1");
        assertEquals("NO_MODEL_SELECTED", branch.stage(PipelineStage.OUTLINE).rejection);
        assertEquals(0, budget.count("reserve:"));
    }

    @Test public void cancellingOneBranchMidStreamKeepsPartialTextAndTheOtherBranch() throws Exception {
        provider.hangStep = "ig-1/outline";
        Recorder recorder = new Recorder();
        ChannelPipeline.Session session = pipeline(pool()).start(input(FACEBOOK, INSTAGRAM), recorder);
        assertTrue(provider.hanging.await(5, TimeUnit.SECONDS));
        assertTrue(session.cancelBranch("ig-1"));
        assertFalse(session.cancelBranch("ig-1"));
        assertTrue(recorder.settled.await(10, TimeUnit.SECONDS));
        PipelineSnapshot done = recorder.last();
        ChannelBranch instagram = done.branch("ig-1");
        assertEquals(ChannelBranch.Status.CANCELLED, instagram.status);
        StageResult outline = instagram.stage(PipelineStage.OUTLINE);
        assertEquals(StageResult.Status.CANCELLED, outline.status);
        assertEquals("partial ig-1", outline.text);
        assertEquals(UsageRecord.Settlement.UNCERTAIN, outline.settlement); // May have been charged.
        assertEquals(ChannelBranch.Status.TEXT_READY, done.branch("page-1").status);
        assertFalse(session.cancelBranch("page-1")); // Finished branches cannot be cancelled.
    }

    @Test public void retryResumesFromTheFailedStageWithANewRequestAndKeepsEarlierStages() {
        provider.failStep = "page-1/draft";
        ChannelPipeline.Session session = pipeline(inline).start(input(FACEBOOK), new Recorder());
        ChannelBranch failed = session.snapshot().branch("page-1");
        assertEquals(PipelineStage.DRAFT, failed.failedStage);
        String outlineRequest = failed.stage(PipelineStage.OUTLINE).requestId;
        String failedDraft = failed.stage(PipelineStage.DRAFT).requestId;
        assertFalse(session.retry("unknown"));
        provider.failStep = null;
        assertTrue(session.retry("page-1"));
        ChannelBranch retried = session.snapshot().branch("page-1");
        assertEquals(ChannelBranch.Status.TEXT_READY, retried.status);
        assertEquals(outlineRequest, retried.stage(PipelineStage.OUTLINE).requestId); // Not re-run.
        assertEquals(2, retried.stage(PipelineStage.DRAFT).attempt);
        assertNotEquals(failedDraft, retried.stage(PipelineStage.DRAFT).requestId);
        assertEquals(4, budget.count("reserve:")); // outline + failed draft + draft + rule check.
        assertFalse(session.retry("page-1")); // Nothing left to retry.
    }

    @Test public void completedRuleCheckAfterCancellationKeepsTheCancelledBranchAndPartial() throws Exception {
        provider.hangStep = "page-1/rule-check";
        provider.completeAfterCancel = true;
        Recorder recorder = new Recorder();
        ChannelPipeline.Session session = pipeline(pool()).start(input(FACEBOOK), recorder);
        assertTrue(provider.hanging.await(5, TimeUnit.SECONDS));
        assertTrue(session.cancelBranch("page-1"));
        assertTrue(recorder.settled.await(5, TimeUnit.SECONDS));

        ChannelBranch branch = recorder.last().branch("page-1");
        StageResult ruleCheck = branch.stage(PipelineStage.RULE_CHECK);
        assertEquals(ChannelBranch.Status.CANCELLED, branch.status);
        assertEquals(StageResult.Status.CANCELLED, ruleCheck.status);
        assertEquals("partial page-1", ruleCheck.text);
        assertEquals(UsageRecord.Settlement.SETTLED, ruleCheck.settlement);
        assertNull(branch.ruleCheck);
        assertEquals(PipelineStage.RULE_CHECK, branch.resumeStage());
    }

    @Test public void staleTerminalFromAnOlderAttemptNeverOverwritesTheRetry() throws Exception {
        provider.hangStep = "page-1/outline";
        Recorder recorder = new Recorder();
        ChannelPipeline.Session session = pipeline(pool()).start(input(FACEBOOK), recorder);
        assertTrue(provider.hanging.await(5, TimeUnit.SECONDS));
        session.cancelBranch("page-1");
        assertTrue(recorder.settled.await(10, TimeUnit.SECONDS));
        provider.hangStep = null;
        // Replay a late terminal of the cancelled attempt after the retry has started.
        AiProvider.Listener late = provider.listeners.get(0);
        AiRequest old = provider.prepared.get(0);
        assertTrue(session.retry("page-1"));
        late.onEvent(AiEvent.terminal(old, 50, AiEvent.Type.COMPLETED, null, AiUsage.MISSING, false, true));
        long deadline = System.currentTimeMillis() + 10_000;
        while (session.snapshot().branch("page-1").status == ChannelBranch.Status.RUNNING
                && System.currentTimeMillis() < deadline) {
            Thread.yield();
        }
        ChannelBranch branch = session.snapshot().branch("page-1");
        assertEquals(ChannelBranch.Status.TEXT_READY, branch.status);
        assertNotEquals(old.requestId, branch.stage(PipelineStage.OUTLINE).requestId);
        assertEquals(2, branch.stage(PipelineStage.OUTLINE).attempt);
    }

    @Test public void sessionCancelStopsAllBranches() throws Exception {
        provider.hangStep = "*/outline";
        Recorder recorder = new Recorder();
        ChannelPipeline.Session session = pipeline(pool()).start(input(FACEBOOK, INSTAGRAM), recorder);
        assertTrue(provider.hanging.await(5, TimeUnit.SECONDS));
        session.cancel();
        assertTrue(recorder.settled.await(10, TimeUnit.SECONDS));
        for (ChannelBranch branch : recorder.last().branches) {
            assertEquals(ChannelBranch.Status.CANCELLED, branch.status);
            assertEquals(StageResult.Status.NOT_STARTED, branch.stage(PipelineStage.DRAFT).status);
        }
        assertTrue(provider.prepared.size() <= 2); // Never more than the two outlines.
    }

    @Test public void budgetExhaustionMidStreamFailsTheBranchWithItsPartial() throws Exception {
        provider.hangStep = "page-1/outline";
        Recorder recorder = new Recorder();
        pipeline(pool()).start(input(FACEBOOK), recorder);
        assertTrue(provider.hanging.await(5, TimeUnit.SECONDS));
        budget.exhaust();
        assertTrue(recorder.settled.await(10, TimeUnit.SECONDS));
        ChannelBranch branch = recorder.last().branch("page-1");
        assertEquals(ChannelBranch.Status.FAILED, branch.status);
        assertTrue(branch.stage(PipelineStage.OUTLINE).budgetStopped);
        assertEquals("partial page-1", branch.stage(PipelineStage.OUTLINE).text);
    }

    @Test public void completedWithoutTextIsAFailureNotAnEmptyStage() {
        provider.emptyStep = "page-1/outline";
        ChannelBranch branch = pipeline(inline).start(input(FACEBOOK), new Recorder()).snapshot().branch("page-1");
        assertEquals(ChannelBranch.Status.FAILED, branch.status);
        assertEquals(AiError.Code.INCOMPLETE, branch.stage(PipelineStage.OUTLINE).error.code);
        assertEquals(1, provider.prepared.size());
    }

    /** Counts writes so tests can see which publishes were checkpointed. */
    private static class CountingStore implements CheckpointStore {
        final MemoryCheckpointStore delegate = new MemoryCheckpointStore();
        final List<PipelineSnapshot> saved = new CopyOnWriteArrayList<>();

        @Override public CheckpointPolicy.Write save(PipelineSnapshot snapshot) {
            saved.add(snapshot);
            return delegate.save(snapshot);
        }
        @Override public PipelineSnapshot claimRecovery(PipelineInput input, PipelineSnapshot expected, long now) {
            return delegate.claimRecovery(input, expected, now);
        }
        @Override public PipelineSnapshot load(String sessionId) { return delegate.load(sessionId); }
        @Override public List<PipelineSnapshot> all() { return delegate.all(); }
        @Override public void forgetChannel(String channelId, long retiredConnectionRevision) {
            delegate.forgetChannel(channelId, retiredConnectionRevision);
        }
        @Override public void delete(String sessionId) { delegate.delete(sessionId); }
    }

    @Test public void checkpointsFirstPartialAndBatchesLaterChunksWithoutSkippingUiUpdates() {
        String largeDelta = "x".repeat(512);
        provider.outlineDeltas = Arrays.asList("Đầu", " tiên", largeDelta, " cuối");
        CountingStore store = new CountingStore();
        Recorder recorder = new Recorder();
        ChannelPipeline.Session session = pipeline(inline, store).start(input(FACEBOOK), recorder);
        List<String> partials = new ArrayList<>();
        String requestId = provider.prepared.get(0).requestId;
        for (PipelineSnapshot saved : store.saved) {
            StageResult outline = saved.branch(FACEBOOK.channelId).stage(PipelineStage.OUTLINE);
            if (outline.status == StageResult.Status.RUNNING && !outline.text.isEmpty()) {
                assertEquals(requestId, outline.requestId);
                partials.add(outline.text);
            }
        }
        assertEquals(Arrays.asList("Đầu", "Đầu tiên" + largeDelta), partials);
        List<String> displayed = new ArrayList<>();
        for (PipelineSnapshot update : recorder.snapshots) {
            StageResult outline = update.branch(FACEBOOK.channelId).stage(PipelineStage.OUTLINE);
            if (outline.status == StageResult.Status.RUNNING && !outline.text.isEmpty()) displayed.add(outline.text);
        }
        assertEquals(Arrays.asList("Đầu", "Đầu tiên", "Đầu tiên" + largeDelta,
                "Đầu tiên" + largeDelta + " cuối"), displayed);
        assertEquals(recorder.snapshots.size() - 2, store.saved.size());
        for (int i = 1; i < store.saved.size(); i++) {
            assertTrue(store.saved.get(i).revision > store.saved.get(i - 1).revision);
        }
        PipelineSnapshot last = store.load(session.sessionId);
        assertEquals(recorder.last().revision, last.revision);
        assertEquals(ChannelBranch.Status.TEXT_READY, last.branch("page-1").status);
        assertEquals("Đầu tiên" + largeDelta + " cuối",
                last.branch(FACEBOOK.channelId).stage(PipelineStage.OUTLINE).text);
    }

    @Test public void restoreAfterProcessDeathSendsNothingAndRetryUsesANewRequest() throws Exception {
        provider.hangStep = "page-1/draft";
        MemoryCheckpointStore store = new MemoryCheckpointStore();
        ChannelPipeline.Session dead = pipeline(pool(), store).start(input(FACEBOOK), new Recorder());
        assertTrue(provider.hanging.await(5, TimeUnit.SECONDS));
        long deadline = System.currentTimeMillis() + 5_000;
        while (store.load(dead.sessionId).branch("page-1").stage(PipelineStage.DRAFT).requestId == null
                && System.currentTimeMillis() < deadline) {
            Thread.yield();
        }
        PipelineSnapshot checkpoint = store.load(dead.sessionId);
        String interruptedRequest = checkpoint.branch("page-1").stage(PipelineStage.DRAFT).requestId;
        assertNotNull(interruptedRequest);
        dead.cancel(); // Frees the fake's worker; the checkpoint above is what a dead process left.
        provider.hangStep = null;
        int sentBefore = provider.prepared.size();
        long reservedBefore = budget.count("reserve:");

        Recorder recorder = new Recorder();
        MemoryCheckpointStore recoveredStore = new MemoryCheckpointStore();
        recoveredStore.save(checkpoint);
        ChannelPipeline.Session restored = pipeline(inline, recoveredStore).restore(input(FACEBOOK), checkpoint, recorder);
        assertEquals(dead.sessionId, restored.sessionId);
        assertSame(restored.snapshot(), recorder.last());
        assertSame(restored.snapshot(), recoveredStore.load(dead.sessionId));
        Recorder rejected = new Recorder();
        assertThrows(IllegalArgumentException.class,
                () -> pipeline(inline, recoveredStore).restore(input(FACEBOOK), checkpoint, rejected));
        assertTrue(rejected.snapshots.isEmpty());
        assertEquals(sentBefore, provider.prepared.size());
        assertEquals(reservedBefore, budget.count("reserve:"));
        ChannelBranch branch = restored.snapshot().branch("page-1");
        assertEquals(ChannelBranch.Status.INTERRUPTED, branch.status);
        assertEquals(StageResult.Status.INTERRUPTED, branch.stage(PipelineStage.DRAFT).status);
        assertEquals(interruptedRequest, branch.stage(PipelineStage.DRAFT).requestId);
        assertEquals("outline for page-1", branch.stage(PipelineStage.OUTLINE).text);
        assertTrue(restored.snapshot().revision > checkpoint.revision);
        assertFalse(restored.cancelBranch("page-1"));

        assertTrue(restored.retry("page-1"));
        branch = restored.snapshot().branch("page-1");
        assertEquals(ChannelBranch.Status.TEXT_READY, branch.status);
        StageResult draft = branch.stage(PipelineStage.DRAFT);
        assertEquals(2, draft.attempt);
        assertNotEquals(interruptedRequest, draft.requestId);
        // Outline was not sent again: only draft and rule check after the restore.
        assertEquals(sentBefore + 2, provider.prepared.size());
        assertEquals("draft", provider.prepared.get(sentBefore).stepId);
        assertTrue(provider.prepared.get(sentBefore).prompt.contains("outline for page-1"));
    }

    @Test public void restoreRefusesACheckpointBoundToAnOldConnection() {
        MemoryCheckpointStore store = new MemoryCheckpointStore();
        ChannelPipeline.Session session = pipeline(inline, store).start(input(FACEBOOK), new Recorder());
        int sent = provider.prepared.size();
        ChannelTarget reconnected = new ChannelTarget("page-1", ChannelPlatform.FACEBOOK, 4);
        try {
            pipeline(inline).restore(input(reconnected), store.load(session.sessionId), new Recorder());
            fail("restored against a new connection revision");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("CONNECTION_CHANGED"));
        }
        assertEquals(sent, provider.prepared.size());
    }

    @Test public void restoreRejectsEditedBriefWithTheSameIdBeforeChangingTheCheckpoint() {
        List<Brief.Target> targets = Collections.singletonList(new Brief.Target("page-1", "FACEBOOK"));
        Map<String, Long> revisions = Collections.singletonMap("page-1", 3L);
        Brief original = new Brief("brief-1", "Old topic", "Goal", "Audience", "Tone", "vi",
                targets, Collections.emptyList());
        Brief edited = new Brief("brief-1", "New topic", "Goal", "Audience", "Tone", "vi",
                targets, Collections.emptyList());
        MemoryCheckpointStore store = new MemoryCheckpointStore();
        ChannelPipeline pipeline = pipeline(inline, store);
        ChannelPipeline.Session session = pipeline.start(PipelineInput.from(original, revisions).input, new Recorder());
        PipelineSnapshot checkpoint = store.load(session.sessionId);
        int sent = provider.prepared.size();
        long reserved = budget.count("reserve:");
        Recorder restored = new Recorder();

        IllegalArgumentException rejection = assertThrows(IllegalArgumentException.class,
                () -> pipeline.restore(PipelineInput.from(edited, revisions).input, checkpoint, restored));

        assertTrue(rejection.getMessage().contains("BRIEF_CHANGED"));
        assertSame(checkpoint, store.load(session.sessionId));
        assertTrue(restored.snapshots.isEmpty());
        assertEquals(sent, provider.prepared.size());
        assertEquals(reserved, budget.count("reserve:"));
    }

    @Test public void cancellationCallbackCannotRestoreADisconnectedCheckpoint() throws Exception {
        provider.hangStep = "page-1/outline";
        MemoryCheckpointStore store = new MemoryCheckpointStore();
        Recorder recorder = new Recorder();
        ChannelPipeline.Session session = pipeline(pool(), store).start(input(FACEBOOK), recorder);
        assertTrue(provider.hanging.await(5, TimeUnit.SECONDS));
        store.forgetChannel("page-1", FACEBOOK.connectionRevision);
        assertNull(store.load(session.sessionId));

        assertTrue(session.cancelBranch("page-1"));
        assertTrue(recorder.settled.await(5, TimeUnit.SECONDS));
        assertNull(store.load(session.sessionId));
    }

    @Test public void staleCheckpointCannotRestoreCompletedStagesForRetry() {
        CountingStore store = new CountingStore();
        ChannelPipeline pipeline = pipeline(inline, store);
        ChannelPipeline.Session original = pipeline.start(input(FACEBOOK), new Recorder());
        assertEquals(ChannelBranch.Status.TEXT_READY, store.load(original.sessionId).branch("page-1").status);
        PipelineSnapshot outdated = store.saved.get(0);
        long reserved = budget.count("reserve:");

        assertThrows(IllegalArgumentException.class,
                () -> pipeline.restore(input(FACEBOOK), outdated, new Recorder()));
        assertEquals(reserved, budget.count("reserve:"));
        assertEquals(3, provider.prepared.size());
    }

    @Test public void concurrentRecoveryClaimsFromTheSameRevisionHaveOneWinner() throws Exception {
        MemoryCheckpointStore store = new MemoryCheckpointStore();
        PipelineSnapshot checkpoint = new PipelineSnapshot("recovery", "brief-1", input(FACEBOOK).briefFingerprint, 1,
                Collections.singletonList(ChannelBranch.initial(FACEBOOK)));
        assertEquals(CheckpointPolicy.Write.ACCEPTED, store.save(checkpoint));
        ChannelPipeline pipeline = pipeline(inline, store);
        CyclicBarrier ready = new CyclicBarrier(2);
        Callable<ChannelPipeline.Session> recover = () -> {
            ready.await(5, TimeUnit.SECONDS);
            try {
                return pipeline.restore(input(FACEBOOK), checkpoint, new Recorder());
            } catch (IllegalArgumentException stale) {
                return null;
            }
        };
        ExecutorService callers = pool();
        Future<ChannelPipeline.Session> first = callers.submit(recover);
        Future<ChannelPipeline.Session> second = callers.submit(recover);
        ChannelPipeline.Session a = first.get(5, TimeUnit.SECONDS);
        ChannelPipeline.Session b = second.get(5, TimeUnit.SECONDS);

        assertTrue((a == null) != (b == null));
        PipelineSnapshot recovered = store.load(checkpoint.sessionId);
        assertEquals(checkpoint.revision + 1, recovered.revision);
        assertEquals(ChannelBranch.Status.INTERRUPTED, recovered.branch("page-1").status);
        assertSame(recovered, (a == null ? b : a).snapshot());
        assertEquals(0, budget.count("reserve:"));
        assertTrue(provider.prepared.isEmpty());
    }

    @Test public void checkpointWriterFailureDoesNotLeaveAnAsyncStageRunning() {
        ArrayDeque<Runnable> workers = new ArrayDeque<>();
        CountingStore store = new CountingStore() {
            @Override public CheckpointPolicy.Write save(PipelineSnapshot snapshot) {
                if (snapshot.branch("page-1").stage(PipelineStage.OUTLINE).status == StageResult.Status.RUNNING) {
                    throw new RejectedExecutionException("fixture checkpoint writer rejection");
                }
                return super.save(snapshot);
            }
        };
        Recorder recorder = new Recorder();
        ChannelPipeline.Session session = pipeline(workers::addLast, store).start(input(FACEBOOK), recorder);
        while (!workers.isEmpty()) workers.removeFirst().run();

        assertEquals(ChannelBranch.Status.TEXT_READY, session.snapshot().branch("page-1").status);
        assertSame(session.snapshot(), recorder.last());
        assertSame(session.snapshot(), store.load(session.sessionId));
        assertEquals(3, budget.count("reserve:"));
    }

    @Test public void storeDropsLateWritesAndForgetsDisconnectedChannels() {
        MemoryCheckpointStore store = new MemoryCheckpointStore();
        ChannelPipeline.Session session = pipeline(inline, store).start(input(FACEBOOK, INSTAGRAM), new Recorder());
        PipelineSnapshot latest = store.load(session.sessionId);
        PipelineSnapshot late = new PipelineSnapshot(latest.sessionId, latest.briefId, latest.briefFingerprint,
                latest.revision - 1,
                latest.branches);
        assertEquals(CheckpointPolicy.Write.STALE, store.save(late));
        assertSame(latest, store.load(session.sessionId));
        store.forgetChannel("ig-1", INSTAGRAM.connectionRevision);
        assertNull(store.load(session.sessionId).branch("ig-1"));
        assertNotNull(store.load(session.sessionId).branch("page-1"));
        store.forgetChannel("page-1", FACEBOOK.connectionRevision);
        assertNull(store.load(session.sessionId));
        assertTrue(store.all().isEmpty());
        PipelineSnapshot lateAfterDeletion = new PipelineSnapshot(latest.sessionId, latest.briefId, latest.briefFingerprint,
                latest.revision + 1, latest.branches);
        assertEquals(CheckpointPolicy.Write.INVALIDATED, store.save(lateAfterDeletion));
    }

    @Test public void disconnectKeepsTheOtherBranchNextRevisionAndAllowsReconnect() {
        MemoryCheckpointStore store = new MemoryCheckpointStore();
        ChannelPipeline pipeline = pipeline(inline, store);
        ChannelPipeline.Session original = pipeline.start(input(FACEBOOK, INSTAGRAM), new Recorder());
        PipelineSnapshot both = store.load(original.sessionId);
        store.forgetChannel("ig-1", INSTAGRAM.connectionRevision);
        assertEquals(both.revision, store.load(original.sessionId).revision);
        assertThrows(IllegalArgumentException.class,
                () -> pipeline.restore(input(FACEBOOK, INSTAGRAM), both, new Recorder()));

        PipelineSnapshot next = new PipelineSnapshot(both.sessionId, both.briefId, both.briefFingerprint,
                both.revision + 1, both.branches);
        assertEquals(CheckpointPolicy.Write.ACCEPTED, store.save(next));
        PipelineSnapshot kept = store.load(original.sessionId);
        assertEquals(next.revision, kept.revision);
        assertSame(both.branch("page-1"), kept.branch("page-1"));
        assertNull(kept.branch("ig-1"));

        ChannelTarget reconnected = new ChannelTarget("ig-1", ChannelPlatform.INSTAGRAM,
                INSTAGRAM.connectionRevision + 1);
        ChannelPipeline.Session newSession = pipeline.start(input(reconnected), new Recorder());
        store.forgetChannel("ig-1", INSTAGRAM.connectionRevision);
        assertEquals(reconnected.connectionRevision,
                store.load(newSession.sessionId).branch("ig-1").target.connectionRevision);
    }

    /**
     * Labelled fake: answers by "channel/step". It can fail, hang until cancelled, wait on a barrier
     * so two branches must overlap, or complete without text.
     */
    private static final class Scripted implements AiProvider {
        final List<AiRequest> prepared = new CopyOnWriteArrayList<>();
        final List<Listener> listeners = new CopyOnWriteArrayList<>();
        final CountDownLatch hanging = new CountDownLatch(1);
        final CountDownLatch hungAttemptFinished = new CountDownLatch(1);
        volatile CyclicBarrier barrier;
        volatile String failStep;
        volatile String unsentStep;
        volatile String failPrepareStep;
        volatile String throwStep;
        volatile String hangStep;
        volatile Runnable releaseHang;
        volatile boolean completeAfterCancel;
        volatile String emptyStep;
        List<String> outlineDeltas;

        private boolean matches(String rule, AiRequest request) {
            if (rule == null) return false;
            String[] parts = rule.split("/");
            return (parts[0].equals("*") || parts[0].equals(request.channelId)) && parts[1].equals(request.stepId);
        }

        @Override public Attempt prepare(AiRequest request, Listener listener) {
            if (matches(failPrepareStep, request)) throw new IllegalStateException("fixture prepare failure");
            prepared.add(request);
            listeners.add(listener);
            CountDownLatch cancelled = new CountDownLatch(1);
            return new Attempt() {
                @Override public void cancel() { cancelled.countDown(); }
                @Override public void run() {
                    listener.onEvent(AiEvent.started(request, 1));
                    if (matches(throwStep, request)) {
                        listener.onEvent(AiEvent.text(request, 2, "partial before exception"));
                        throw new IllegalStateException("fixture run failure");
                    }
                    if (matches(hangStep, request)) {
                        listener.onEvent(AiEvent.text(request, 2, "partial " + request.channelId));
                        releaseHang = cancelled::countDown;
                        hanging.countDown();
                        await(cancelled);
                        try {
                            if (completeAfterCancel) {
                                listener.onEvent(AiEvent.text(request, 3, " late result"));
                                listener.onEvent(AiEvent.terminal(request, 4, AiEvent.Type.COMPLETED, null,
                                        new AiUsage(10L, 5L, 15L, 0L, null), false, true));
                            } else {
                                listener.onEvent(AiEvent.terminal(request, 3, AiEvent.Type.CANCELLED, null,
                                        AiUsage.MISSING, false, true));
                            }
                        } finally {
                            hungAttemptFinished.countDown();
                        }
                        return;
                    }
                    CyclicBarrier both = barrier;
                    if (both != null && "outline".equals(request.stepId)) {
                        try {
                            both.await(5, TimeUnit.SECONDS);
                        } catch (Exception broken) {
                            throw new AssertionError("branches did not overlap", broken);
                        }
                    }
                    if (matches(unsentStep, request)) {
                        listener.onEvent(AiEvent.terminal(request, 2, AiEvent.Type.FAILED,
                                new AiError(AiError.Code.CONNECTION_FAILED, null), AiUsage.MISSING, false, false));
                        return;
                    }
                    if (matches(failStep, request)) {
                        listener.onEvent(AiEvent.terminal(request, 2, AiEvent.Type.FAILED,
                                new AiError(AiError.Code.PROVIDER_UNAVAILABLE, null), AiUsage.MISSING, true, false));
                        return;
                    }
                    if (outlineDeltas != null && request.stepId.equals("outline")) {
                        long sequence = 2;
                        for (String delta : outlineDeltas) listener.onEvent(AiEvent.text(request, sequence++, delta));
                        listener.onEvent(AiEvent.terminal(request, sequence, AiEvent.Type.COMPLETED, null,
                                new AiUsage(10L, 5L, 15L, 0L, null), false, true));
                        return;
                    }
                    String text = matches(emptyStep, request) ? "" : answer(request);
                    if (!text.isEmpty()) listener.onEvent(AiEvent.text(request, 2, text));
                    listener.onEvent(AiEvent.terminal(request, 3, AiEvent.Type.COMPLETED, null,
                            new AiUsage(10L, 5L, 15L, 0L, null), false, true));
                }
            };
        }

        private static String answer(AiRequest request) {
            switch (request.stepId) {
                case "outline": return "outline for " + request.channelId;
                case "draft": return "post for " + request.channelId;
                case "image-prompt": return "image for " + request.channelId;
                default: return "VERDICT: PASS";
            }
        }

        private static void await(CountDownLatch latch) {
            try {
                latch.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
