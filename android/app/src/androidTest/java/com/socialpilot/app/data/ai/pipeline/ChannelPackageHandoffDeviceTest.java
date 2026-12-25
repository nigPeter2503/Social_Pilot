package com.socialpilot.app.data.ai.pipeline;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.room.Room;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.ai.image.BitmapTemplateRenderer;
import com.socialpilot.app.data.ai.image.ImageService;
import com.socialpilot.app.data.ai.image.ImageStore;
import com.socialpilot.app.data.ai.ledger.BudgetLedger;
import com.socialpilot.app.data.ai.ledger.LedgerDatabase;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.BriefEntity;
import com.socialpilot.app.data.local.BriefTargetEntity;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.data.local.ContentVersionEntity;
import com.socialpilot.app.data.local.EditorDao;
import com.socialpilot.app.domain.agent.ChannelPackage;
import com.socialpilot.app.domain.agent.ChannelPlatform;
import com.socialpilot.app.domain.agent.ChannelTarget;
import com.socialpilot.app.domain.agent.ImageAsset;
import com.socialpilot.app.domain.agent.PipelineInput;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import com.socialpilot.app.domain.contract.AiProvider;
import com.socialpilot.app.domain.contract.ai.AiEvent;
import com.socialpilot.app.domain.contract.ai.AiRequest;
import com.socialpilot.app.domain.contract.ai.AiTaskType;
import com.socialpilot.app.domain.contract.ai.AiUsage;
import com.socialpilot.app.domain.contract.ai.AttemptLedger;
import com.socialpilot.app.domain.contract.ai.ModelCapabilities;
import com.socialpilot.app.domain.contract.ai.ModelEntry;
import com.socialpilot.app.domain.contract.ai.PriceSheet;
import com.socialpilot.app.domain.editor.ContentVersion;
import com.socialpilot.app.ui.EditorPreviewActivity;
import java.io.File;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.Currency;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.UUID;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Exercises the producer handoff against the existing Room transaction using offline fixtures. */
@RunWith(AndroidJUnit4.class)
public final class ChannelPackageHandoffDeviceTest {
    private static final String BRIEF = "brief-package";
    private static final String TOPIC = "Đổi sách";
    private static final long UPDATED_AT = 100;
    private static final ChannelTarget FB = new ChannelTarget("fb", ChannelPlatform.FACEBOOK, 3);
    private static final ChannelTarget IG = new ChannelTarget("ig", ChannelPlatform.INSTAGRAM, 5);
    private AppDatabase database;
    private LedgerDatabase ledgerDatabase;
    private EditorDao editor;
    private ImageStore images;
    private File directory;
    private PipelineInput current;
    private BudgetLedger ledger;

    @Before public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase.class).build();
        ledgerDatabase = Room.inMemoryDatabaseBuilder(context, LedgerDatabase.class).build();
        editor = database.editor();
        directory = new File(context.getCacheDir(), "sp031-handoff-" + UUID.randomUUID());
        images = new ImageStore(directory);
        ledger = new BudgetLedger(ledgerDatabase.store(), () -> UPDATED_AT);
        ledger.setLimits(new AttemptLedger.Limits("USD", 200_000, 500_000, "UTC"));
        current = input(BRIEF, TOPIC, FB, IG);
        database.briefs().insert(new BriefEntity(BRIEF, null, TOPIC, "Goal", "Audience",
                "Tone", "vi", UPDATED_AT, UPDATED_AT), Collections.emptyList(), Arrays.asList(
                new BriefTargetEntity(BRIEF, FB.channelId, FB.platform.name()),
                new BriefTargetEntity(BRIEF, IG.channelId, IG.platform.name())));
        for (ChannelTarget target : current.targets) {
            saveConnection(target);
            String prior = target.channelId + "-prior";
            editor.saveVersion(new ContentVersion(prior, BRIEF, target.channelId, null,
                    "Prior", null, 110), null, UPDATED_AT);
            editor.approve(BRIEF, target.channelId, prior, 111);
        }
    }

    @After public void tearDown() {
        if (database != null) database.close();
        if (ledgerDatabase != null) ledgerDatabase.close();
        if (directory != null) {
            File[] files = directory.listFiles();
            if (files != null) for (File file : files) file.delete();
            directory.delete();
        }
    }

    @Test public void sixStagesHandOffTwoDistinctRealTemplatesAsUnapprovedRoomVersions() {
        PipelineSnapshot done = runPipeline();
        ChannelPackage facebook = ChannelPackage.of(done, FB.channelId);
        ChannelPackage instagram = ChannelPackage.of(done, IG.channelId);
        assertNotNull(facebook);
        assertNotNull(instagram);
        assertEquals(facebook.sessionId, instagram.sessionId);
        assertNotEquals(facebook.image.ref, instagram.image.ref);
        assertNotEquals(facebook.image.sha256, instagram.image.sha256);

        verifyPackage(facebook, 1080, 1080);
        verifyPackage(instagram, 1080, 1350);
        persist(facebook, "fb-generated", "fb-prior", UPDATED_AT);
        assertGenerated(facebook, "fb-generated");
        assertEquals("ig-prior", editor.requireEnqueueable(BRIEF, "ig", "ig-prior").versionId);
        persist(instagram, "ig-generated", "ig-prior", UPDATED_AT);
        assertGenerated(instagram, "ig-generated");
        assertEquals(8, ledger.forMonth("1970-01").size());
        for (var row : ledger.forMonth("1970-01")) {
            assertEquals(AiTaskType.CONTENT_TEXT, row.taskType);
        }
    }

    @Test public void aSecondGenerationAdvancesOnlyTheSelectedParentAndKeepsTheOldImagesReadable() {
        PipelineSnapshot first = runPipeline();
        ChannelPackage fb = ChannelPackage.of(first, "fb");
        ChannelPackage ig = ChannelPackage.of(first, "ig");
        persist(fb, "fb-v1", "fb-prior", UPDATED_AT);
        persist(ig, "ig-v1", "ig-prior", UPDATED_AT);
        editor.approve(BRIEF, "fb", "fb-v1", 140);
        editor.approve(BRIEF, "ig", "ig-v1", 140);
        ChannelPackage again = ChannelPackage.of(runPipeline(), "fb");
        assertNotEquals(fb.sessionId, again.sessionId);
        persist(again, "fb-v2", "fb-v1", UPDATED_AT);
        assertGenerated(again, "fb-v2");
        assertThrows(IllegalStateException.class, () -> persist(fb, "fb-replay", "fb-prior", UPDATED_AT));
        assertNull(editor.version("fb-replay"));
        assertEquals(3, editor.history(BRIEF, "fb").size());
        assertEquals(2, editor.history(BRIEF, "ig").size());
        assertEquals(fb.image.ref, editor.version("fb-v1").imageReference);
        assertEquals(ig.image.ref, editor.requireEnqueueable(BRIEF, "ig", "ig-v1").imageReference);
        verifyPackage(fb, 1080, 1080);
        verifyPackage(ig, 1080, 1350);
        verifyPackage(again, 1080, 1080);
    }

    @Test public void taggedPackagesRefuseChangedInputAndRoomRejectsStaleWrites() {
        PipelineSnapshot done = runPipeline();
        ChannelPackage facebook = ChannelPackage.of(done, FB.channelId);
        ChannelPackage instagram = ChannelPackage.of(done, IG.channelId);
        assertNotNull(facebook);
        assertNotNull(instagram);
        assertFalse(facebook.matchesCurrentInput(input("different", TOPIC, FB, IG)));
        assertFalse(facebook.matchesCurrentInput(input(BRIEF, "Edited topic", FB, IG)));
        assertFalse(facebook.matchesCurrentInput(input(BRIEF, TOPIC, IG)));
        assertFalse(facebook.matchesCurrentInput(input(BRIEF, TOPIC,
                new ChannelTarget("fb", ChannelPlatform.INSTAGRAM, 3))));
        ChannelTarget reconnected = new ChannelTarget("ig", ChannelPlatform.INSTAGRAM, 6);
        PipelineInput withReconnect = input(BRIEF, TOPIC, FB, reconnected);
        assertTrue(facebook.matchesCurrentInput(withReconnect));
        assertFalse(instagram.matchesCurrentInput(withReconnect));

        assertThrows(IllegalStateException.class, () -> persist(facebook, "fb-late-brief", "fb-prior", UPDATED_AT - 1));
        assertNull(editor.version("fb-late-brief"));
        editor.saveVersion(new ContentVersion("fb-new", BRIEF, "fb", "fb-prior",
                "Newer manual edit", null, 120), "fb-prior", UPDATED_AT);
        editor.approve(BRIEF, "fb", "fb-new", 121);
        saveConnection(reconnected);
        assertThrows(IllegalStateException.class, () -> persist(facebook, "fb-late", "fb-prior", UPDATED_AT));
        assertThrows(IllegalStateException.class, () -> persist(instagram, "ig-late", "ig-prior", UPDATED_AT));
        assertNull(editor.version("fb-late"));
        assertNull(editor.version("ig-late"));
        assertEquals("fb-new", editor.requireEnqueueable(BRIEF, "fb", "fb-new").versionId);
        assertEquals("ig-prior", editor.requireEnqueueable(BRIEF, "ig", "ig-prior").versionId);
    }

    @Test public void bothGeneratedVersionsOpenWithTheMatchingImageAndCaptionInEditor() throws Exception {
        SocialPilotApplication app = ApplicationProvider.getApplicationContext();
        AppDatabase db = app.container().database;
        ImageStore assets = app.container().imageStore;
        String id = UUID.randomUUID().toString();
        ChannelTarget fb = new ChannelTarget("fb-" + id, ChannelPlatform.FACEBOOK, 3);
        ChannelTarget ig = new ChannelTarget("ig-" + id, ChannelPlatform.INSTAGRAM, 5);
        PipelineInput sample = input(id, TOPIC, fb, ig);
        PipelineSnapshot snapshot = runPipeline(sample, assets);
        try {
            db.briefs().insert(new BriefEntity(id, null, TOPIC, "Goal", "Audience", "Tone", "vi",
                    UPDATED_AT, UPDATED_AT), Collections.emptyList(), Arrays.asList(
                    new BriefTargetEntity(id, fb.channelId, fb.platform.name()),
                    new BriefTargetEntity(id, ig.channelId, ig.platform.name())));
            for (ChannelTarget target : sample.targets) {
                String channel = target.channelId;
                db.channels().save(connection(target));
                assertNotNull(app.container().channels.find(channel));
                ChannelPackage output = ChannelPackage.of(snapshot, channel);
                assertNotNull(output);
                assertTrue(output.matchesCurrentInput(sample));
                String version = versionId(snapshot.sessionId, channel);
                db.editor().saveGeneratedVersion(new ContentVersion(version, id, channel, null,
                        output.draft, output.image.ref, 130), null, UPDATED_AT, target.connectionRevision);
                assertEquals(output.image.ref, db.editor().version(version).imageReference);
            }
            for (ChannelTarget target : sample.targets) {
                ChannelPackage output = ChannelPackage.of(snapshot, target.channelId);
                openPreview(app, output);
                var link = db.editor().link(id, target.channelId);
                assertEquals(versionId(snapshot.sessionId, target.channelId), link.currentVersionId);
                assertNull(link.approvedVersionId);
                assertEquals(1, db.editor().history(id, target.channelId).size());
            }
        } finally {
            var sql = db.getOpenHelper().getWritableDatabase();
            sql.execSQL("DELETE FROM briefs WHERE briefId = ?", new Object[] {id});
            for (ChannelTarget target : sample.targets) {
                sql.execSQL("DELETE FROM channels WHERE channelId = ?", new Object[] {target.channelId});
                ChannelPackage output = ChannelPackage.of(snapshot, target.channelId);
                if (output != null) assets.delete(output.image.ref);
            }
        }
    }

    // Match the deterministic ID used by AgentRunViewModel on main.
    private static String versionId(String sessionId, String channelId) {
        return UUID.nameUUIDFromBytes((sessionId + "\n" + channelId)
                .getBytes(StandardCharsets.UTF_8)).toString();
    }

    private void openPreview(Context context, ChannelPackage output) throws InterruptedException {
        Intent intent = new Intent(context, EditorPreviewActivity.class)
                .putExtra(EditorPreviewActivity.BRIEF_ID, output.briefId)
                .putExtra(EditorPreviewActivity.CHANNEL_ID, output.target.channelId);
        try (ActivityScenario<EditorPreviewActivity> scenario = ActivityScenario.launch(intent)) {
            boolean[] ready = new boolean[1];
            for (int i = 0; i < 150 && !ready[0]; i++) {
                scenario.onActivity(screen -> ready[0] = screen.findViewById(R.id.editorText).isEnabled());
                if (!ready[0]) Thread.sleep(30);
            }
            assertTrue(ready[0]);
            scenario.onActivity(screen -> assertTrue(screen.findViewById(R.id.editorPreviewMode).performClick()));
            scenario.onActivity(screen -> {
                ImageView preview = screen.findViewById(R.id.editorImage);
                assertTrue(preview.isShown());
                assertNotNull(preview.getDrawable());
                assertEquals(output.image.widthPx * preview.getDrawable().getIntrinsicHeight(),
                        output.image.heightPx * preview.getDrawable().getIntrinsicWidth());
                TextView caption = screen.findViewById(R.id.editorPreview);
                assertTrue(caption.isShown());
                assertEquals(output.draft, caption.getText().toString());
                assertTrue(screen.findViewById(R.id.approveVersion).isEnabled());
            });
        }
    }

    private PipelineSnapshot runPipeline() {
        return runPipeline(current, images);
    }

    private PipelineSnapshot runPipeline(PipelineInput sample, ImageStore outputStore) {
        Map<AiRequest.Provider, AiProvider> providers = new EnumMap<>(AiRequest.Provider.class);
        providers.put(AiRequest.Provider.OPENAI, (request, listener) -> new AiProvider.Attempt() {
            @Override public void cancel() {}
            @Override public void run() {
                assertTrue(listener.mayDispatch());
                String text = "rule-check".equals(request.stepId)
                        ? "VERDICT: PASS" : request.stepId + " for " + request.channelId;
                if ("draft".equals(request.stepId) && request.channelId.startsWith("fb-")) {
                    text = "Đổi sách cuối tuần · Mang theo một cuốn bạn yêu thích để chia sẻ với bạn đọc khác.";
                } else if ("draft".equals(request.stepId) && request.channelId.startsWith("ig-")) {
                    text = "Một cuốn sách cũ, một người bạn mới. #DoiSach #BookSwap";
                }
                listener.onEvent(AiEvent.text(request, 1, text));
                listener.onEvent(AiEvent.terminal(request, 2, AiEvent.Type.COMPLETED, null,
                        new AiUsage(12L, 3L, 15L, 0L, null), false, true));
            }
        });
        AiGateway gateway = new AiGateway(task -> fixtureModel(), providers, provider -> true,
                ledger, Runnable::run, () -> UPDATED_AT);
        ImageService templates = new ImageService(task -> null, Collections.emptyMap(), provider -> false,
                ledger, outputStore, new BitmapTemplateRenderer(), ImageService.CALLER_REVISION,
                Runnable::run, () -> UPDATED_AT);
        ChannelPipeline pipeline = new ChannelPipeline(gateway, Runnable::run, () -> UPDATED_AT,
                CheckpointStore.NONE, templates);
        return pipeline.start(sample, snapshot -> {}).snapshot();
    }

    private void verifyPackage(ChannelPackage output, int width, int height) {
        assertTrue(output.matchesCurrentInput(current));
        assertEquals(ImageAsset.Kind.TEMPLATE, output.image.kind);
        assertEquals("NO_MODEL_SELECTED", output.image.fallbackReason);
        assertFalse(output.image.specVerified);
        assertNull(output.image.requestId);
        assertEquals("image/png", output.image.mimeType);
        File file = images.file(output.image.ref);
        assertNotNull(file);
        assertEquals(output.image.byteSize, file.length());
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
        assertEquals(width, bounds.outWidth);
        assertEquals(height, bounds.outHeight);
        assertEquals(width, output.image.widthPx);
        assertEquals(height, output.image.heightPx);
    }

    private void persist(ChannelPackage output, String currentId, String priorId, long briefUpdatedAt) {
        editor.saveGeneratedVersion(new ContentVersion(currentId, output.briefId, output.target.channelId,
                        priorId, output.draft, output.image.ref, 130),
                priorId, briefUpdatedAt, output.target.connectionRevision);
    }

    private void assertGenerated(ChannelPackage output, String id) {
        String channel = output.target.channelId;
        ContentVersionEntity saved = editor.version(id);
        assertEquals("draft for " + channel, saved.text);
        assertEquals(output.image.ref, saved.imageReference);
        assertNotNull(images.file(saved.imageReference));
        assertEquals(id, editor.link(BRIEF, channel).currentVersionId);
        assertNull(editor.link(BRIEF, channel).approvedVersionId);
        assertThrows(IllegalStateException.class, () -> editor.requireEnqueueable(BRIEF, channel, id));
    }

    private void saveConnection(ChannelTarget target) {
        database.channels().save(connection(target));
    }

    private static ChannelEntity connection(ChannelTarget target) {
        ChannelEntity channel = new ChannelEntity();
        channel.channelId = target.channelId;
        channel.platform = target.platform.name();
        channel.accountType = target.platform == ChannelPlatform.FACEBOOK ? "PAGE" : "PROFESSIONAL";
        channel.externalAccountId = target.channelId;
        channel.displayName = "Book swap · " + target.platform.name();
        // Only an opaque, absent reference. The editor stays offline with no usable grant.
        channel.credentialRef = "secret://social/" + UUID.randomUUID();
        channel.status = "CONNECTED";
        channel.connectionRevision = target.connectionRevision;
        return channel;
    }

    private static PipelineInput input(String brief, String topic, ChannelTarget... targets) {
        return new PipelineInput(brief, topic, "Goal", "Audience", "Tone", "vi",
                Collections.emptyList(), Arrays.asList(targets));
    }

    private static ModelEntry fixtureModel() {
        ModelCapabilities.Support yes = ModelCapabilities.Support.SUPPORTED;
        ModelCapabilities capabilities = new ModelCapabilities(AiRequest.Provider.OPENAI, "fixture-text",
                yes, yes, ModelCapabilities.Support.UNSUPPORTED, yes, 4096);
        PriceSheet price = new PriceSheet(Currency.getInstance("USD"), BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.ONE, "fixture-price", "fixture", "2026-12-01T00:00:00Z");
        return new ModelEntry(capabilities, EnumSet.of(AiTaskType.CONTENT_TEXT),
                ModelEntry.Verification.VERIFIED, price, "fixture");
    }
}
