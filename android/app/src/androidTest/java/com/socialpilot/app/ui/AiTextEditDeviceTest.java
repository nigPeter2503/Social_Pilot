package com.socialpilot.app.ui;

import static org.junit.Assert.*;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.room.Room;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.ai.ledger.BudgetLedger;
import com.socialpilot.app.data.ai.ledger.LedgerDatabase;
import com.socialpilot.app.data.local.BriefEntity;
import com.socialpilot.app.data.local.BriefTargetEntity;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.domain.contract.AiProvider;
import com.socialpilot.app.domain.contract.ai.*;
import com.socialpilot.app.domain.editor.ContentVersion;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Real Activity/Room/ledger with an explicit fake provider; never uses the user's keys. */
@RunWith(AndroidJUnit4.class)
public final class AiTextEditDeviceTest {
    @Test public void threeHooksApplyOnlyOpeningAndRequireApprovalAgain() throws Exception { exercise(false, false, false); }
    @Test public void staleApprovedVersionCannotBeReplacedBySuggestion() throws Exception { exercise(true, false, false); }
    @Test public void insufficientBudgetSendsNoProviderRequestAndKeepsApproval() throws Exception { exercise(false, true, false); }
    @Test public void fallbackImageChangesOnlySelectedChannelsImageAndRequiresApproval() throws Exception { exercise(false, false, true); }
    @Test public void delayedOldSubmitCannotHideNewHandleFromCancel() throws Exception { exercise(false, false, false, 1); }
    @Test public void delayedOldSubmitCannotHideNewHandleFromDestroy() throws Exception { exercise(false, false, false, 2); }
    @Test public void reservationExceptionUnlocksUiWithoutDispatchOrVersionChange() throws Exception { exercise(false, false, false, 3); }
    @Test public void singleLineHookKeepsOfferAndRequiresApprovalAgain() throws Exception { exercise(false, false, false, 4); }
    @Test public void lowerCaseSecondSentenceSurvivesHookWithOtherChannelUnchanged() throws Exception { exercise(false, false, false, 5); }
    @Test public void selectedRewriteKeepsSurroundingTextAfterReload() throws Exception { exercise(false, false, false, 6); }
    @Test public void periodBeforeEmojiKeepsOfferAfterApply() throws Exception { exercise(false, false, false, 7); }
    @Test public void nonBreakingSpaceKeepsOfferAfterApplyAndReload() throws Exception { exercise(false, false, false, 8); }
    @Test public void narrowNonBreakingSpaceKeepsOfferAfterApplyAndReload() throws Exception { exercise(false, false, false, 9); }
    @Test public void figureSpaceKeepsOfferAfterApplyAndReload() throws Exception { exercise(false, false, false, 10); }
    @Test public void hooksUseSelectedModels1024TokenLimit() throws Exception { exercise(false, false, false, 11); }
    @Test public void rewriteUsesSelectedModels1024TokenLimit() throws Exception { exercise(false, false, false, 12); }

    private void exercise(boolean stale, boolean budgetBlocked, boolean imageMode) throws Exception {
        exercise(stale, budgetBlocked, imageMode, 0);
    }

    private void exercise(boolean stale, boolean budgetBlocked, boolean imageMode, int mode) throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SocialPilotApplication app = (SocialPilotApplication) context.getApplicationContext();
        String brief = UUID.randomUUID().toString();
        String v1 = UUID.randomUUID().toString(); long now = System.currentTimeMillis();
        com.socialpilot.app.data.repository.ChannelRepository.Snapshot connection = app.container().channels.save(
                new com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse(
                        UUID.randomUUID().toString(), "FACEBOOK", Long.toString(now), "PAGE", "Fixture",
                        "fixture-token", null, "bearer", null));
        String channel = connection.scope.channelId;
        String sibling = UUID.randomUUID().toString(), siblingVersion = UUID.randomUUID().toString();
        app.container().database.briefs().insert(new BriefEntity(brief, null, "Topic", "Goal", "Audience",
                "Tone", "vi", now, now), Collections.emptyList(),
                Arrays.asList(new BriefTargetEntity(brief, channel, "FACEBOOK"),
                        new BriefTargetEntity(brief, sibling, "INSTAGRAM")));
        app.container().database.editor().saveVersion(new ContentVersion(siblingVersion, brief, sibling,
                null, "Other channel", null, now), null, now);
        app.container().database.editor().approve(brief, sibling, siblingVersion, now);
        String originalText = switch (mode) {
            case 4 -> "New coffee is here. Save 10% until Sunday.";
            case 5 -> "New coffee is here. save 10% until Sunday.";
            case 7 -> "Ca phe moi da ve.🔥 Giam 10% den Chu nhat.";
            case 8 -> "New coffee.\u00a0Save 10% until Sunday.";
            case 9 -> "New coffee.\u202fSave 10% until Sunday.";
            case 10 -> "New coffee.\u2007Save 10% until Sunday.";
            default -> "Old opening\n\nBody 😀 unchanged.";
        };
        app.container().database.editor().saveVersion(new ContentVersion(v1, brief, channel, null,
                originalText, null, now), null, now);
        app.container().database.editor().approve(brief, channel, v1, now);
        Field gatewayField = app.container().getClass().getField("ai");
        gatewayField.setAccessible(true);
        AiGateway original = (AiGateway) gatewayField.get(app.container());
        Field imagesField = app.container().getClass().getField("images"); imagesField.setAccessible(true);
        Object originalImages = imagesField.get(app.container());
        Field modelsField = app.container().getClass().getField("modelSelections"); modelsField.setAccessible(true);
        Object originalModels = modelsField.get(app.container());
        android.content.SharedPreferences fixtureModels = null;
        ModelEntry selected = model(mode >= 11 ? 1024 : 4096);
        if (mode >= 11) {
            fixtureModels = context.getSharedPreferences("sp039-cap-fixture-" + brief, Context.MODE_PRIVATE);
            var store = new com.socialpilot.app.data.ai.ModelSelectionStore(fixtureModels,
                    new ModelRegistry("fixture-cap", List.of(selected)));
            assertTrue(store.select(AiTaskType.CONTENT_TEXT, selected));
            modelsField.set(app.container(), store);
        }
        LedgerDatabase db = Room.inMemoryDatabaseBuilder(context, LedgerDatabase.class).build();
        BudgetLedger ledger = new BudgetLedger(db.store(), System::currentTimeMillis);
        ledger.setLimits(new AttemptLedger.Limits("USD", budgetBlocked ? 1 : 1_000_000,
                budgetBlocked ? 2 : 2_000_000, "UTC"));
        AtomicInteger dispatches = new AtomicInteger();
        AtomicInteger prepares = new AtomicInteger();
        CountDownLatch firstPreparing = new CountDownLatch(1), releaseFirst = new CountDownLatch(1);
        CountDownLatch secondPreparing = new CountDownLatch(1), firstCancelled = new CountDownLatch(1);
        CountDownLatch secondCancelled = new CountDownLatch(1), stopWorkers = new CountDownLatch(1);
        Map<AiRequest.Provider, AiProvider> providers = new EnumMap<>(AiRequest.Provider.class);
        providers.put(AiRequest.Provider.OPENAI, (request, listener) -> new AiProvider.Attempt() {
            public void cancel() { }
            public void run() {
                assertTrue(listener.mayDispatch()); dispatches.incrementAndGet();
                if (mode >= 11) assertEquals(1024, request.maxOutputTokens);
                listener.onEvent(AiEvent.text(request, 1, mode == 6 || mode == 12 ? "Copy" : "[\"Hook A\",\"Hook B\",\"Hook C\"]"));
                listener.onEvent(AiEvent.terminal(request, 2, AiEvent.Type.COMPLETED, null,
                        new AiUsage(5L, 5L, 10L, 0L, null), false, true));
            }
        });
        if (mode == 1 || mode == 2) providers.put(AiRequest.Provider.OPENAI, (request, listener) -> {
            int index = prepares.incrementAndGet();
            if (index == 1) {
                firstPreparing.countDown();
                try { assertTrue(releaseFirst.await(10, TimeUnit.SECONDS)); }
                catch (InterruptedException error) { throw new AssertionError(error); }
            } else secondPreparing.countDown();
            return new AiProvider.Attempt() {
                public void cancel() {
                    if (index == 1) firstCancelled.countDown();
                    else secondCancelled.countDown();
                    if (index == 2) stopWorkers.countDown();
                }
                public void run() {
                    if (!listener.mayDispatch()) return;
                    dispatches.incrementAndGet();
                    try { stopWorkers.await(10, TimeUnit.SECONDS); }
                    catch (InterruptedException error) { Thread.currentThread().interrupt(); }
                }
            };
        });
        AttemptLedger usedLedger = ledger;
        if (mode == 3) usedLedger = (AttemptLedger) java.lang.reflect.Proxy.newProxyInstance(
                AttemptLedger.class.getClassLoader(), new Class<?>[]{AttemptLedger.class},
                (proxy, method, arguments) -> {
                    if (method.getName().equals("reserve")) throw new IllegalStateException("fixture storage failure");
                    try { return method.invoke(ledger, arguments); }
                    catch (java.lang.reflect.InvocationTargetException error) { throw error.getCause(); }
                });
        gatewayField.set(app.container(), new AiGateway(task -> selected, providers, provider -> true,
                usedLedger, app.container().io, System::currentTimeMillis));
        imagesField.set(app.container(), new com.socialpilot.app.data.ai.image.ImageService(
                task -> null, Collections.emptyMap(), provider -> false, ledger, app.container().imageStore,
                new com.socialpilot.app.data.ai.image.BitmapTemplateRenderer(),
                com.socialpilot.app.data.ai.image.ImageService.CALLER_REVISION, app.container().io,
                System::currentTimeMillis));
        try (ActivityScenario<AiTextEditActivity> activity = ActivityScenario.launch(new Intent(context,
                AiTextEditActivity.class).putExtra(EditorPreviewActivity.BRIEF_ID, brief)
                .putExtra(EditorPreviewActivity.CHANNEL_ID, channel))) {
            await(activity, "aiEditHooks", true);
            activity.onActivity(screen -> {
                View root = screen.getWindow().getDecorView();
                if (mode == 6 || mode == 12) {
                    android.widget.EditText input = root.findViewWithTag("aiEditText");
                    int start = originalText.indexOf("Body");
                    input.setSelection(start, start + "Body".length());
                    root.findViewWithTag("aiEditRewrite").performClick();
                } else {
                    root.findViewWithTag(imageMode ? "aiEditImage" : "aiEditHooks").performClick();
                }
            });
            if (mode == 1 || mode == 2) {
                assertTrue(firstPreparing.await(5, TimeUnit.SECONDS));
                activity.onActivity(screen -> screen.getWindow().getDecorView().findViewWithTag("aiEditCancel").performClick());
                activity.onActivity(screen -> screen.getWindow().getDecorView().findViewWithTag("aiEditHooks").performClick());
                assertTrue(secondPreparing.await(5, TimeUnit.SECONDS));
                Field handle = AiTextEditActivity.class.getDeclaredField("pending"); handle.setAccessible(true);
                boolean[] published = {false};
                for (int i = 0; i < 200 && !published[0]; i++) {
                    activity.onActivity(screen -> { try { published[0] = handle.get(screen) != null; }
                        catch (IllegalAccessException error) { throw new AssertionError(error); } });
                    if (!published[0]) Thread.sleep(25);
                }
                assertTrue("New generation must publish its handle", published[0]);
                releaseFirst.countDown();
                assertTrue(firstCancelled.await(5, TimeUnit.SECONDS));
                if (mode == 2) activity.close();
                else activity.onActivity(screen -> screen.getWindow().getDecorView().findViewWithTag("aiEditCancel").performClick());
                assertTrue("Cancel must reach B after A returned late", secondCancelled.await(5, TimeUnit.SECONDS));
                assertEquals(v1, app.container().database.editor().link(brief, channel).approvedVersionId);
                assertEquals(1, app.container().database.editor().history(brief, channel).size());
                return;
            }
            if (mode == 3) {
                await(activity, "aiEditHooks", true);
                activity.onActivity(screen -> assertEquals(screen.getString(com.socialpilot.app.R.string.ai_edit_failed),
                        ((TextView) screen.getWindow().getDecorView().findViewWithTag("aiEditStatus")).getText().toString()));
                assertEquals(0, dispatches.get());
                assertEquals(v1, app.container().database.editor().link(brief, channel).approvedVersionId);
                assertEquals(1, app.container().database.editor().history(brief, channel).size());
                return;
            }
            if (imageMode) {
                await(activity, "aiEditApply", true);
                capture(activity, context, "sp039-image-fixture.png");
                activity.onActivity(screen -> screen.getWindow().getDecorView().findViewWithTag("aiEditApply").performClick());
                for (int i = 0; i < 200 && v1.equals(app.container().database.editor().link(brief, channel).currentVersionId); i++) Thread.sleep(25);
                com.socialpilot.app.data.local.BriefTargetEntity target = app.container().database.editor().link(brief, channel);
                assertNotEquals(v1, target.currentVersionId); assertNull(target.approvedVersionId);
                com.socialpilot.app.data.local.ContentVersionEntity version = app.container().database.editor().version(target.currentVersionId);
                assertEquals("Old opening\n\nBody 😀 unchanged.", version.text);
                assertNotNull(app.container().imageStore.file(version.imageReference));
                assertNull(app.container().database.editor().version(v1).imageReference);
                assertEquals(siblingVersion, app.container().database.editor().link(brief, sibling).currentVersionId);
                assertEquals(siblingVersion, app.container().database.editor().link(brief, sibling).approvedVersionId);
                app.container().imageStore.delete(version.imageReference);
                assertEquals(0, dispatches.get());
                return;
            }
            if (budgetBlocked) {
                for (int i = 0; i < 200; i++) {
                    boolean[] failed = {false};
                    activity.onActivity(screen -> failed[0] = ((TextView) screen.getWindow().getDecorView()
                            .findViewWithTag("aiEditStatus")).getText().toString()
                            .equals(screen.getString(com.socialpilot.app.R.string.ai_edit_failed)));
                    if (failed[0]) break;
                    Thread.sleep(25);
                }
                assertEquals(0, dispatches.get());
                assertEquals(v1, app.container().database.editor().link(brief, channel).approvedVersionId);
                assertEquals(1, app.container().database.editor().history(brief, channel).size());
                return;
            }
            if (mode == 6 || mode == 12) await(activity, "aiEditApply", true);
            else {
                boolean[] ready = {false};
                for (int i = 0; i < 200 && !ready[0]; i++) {
                    activity.onActivity(screen -> ready[0] = ((LinearLayout) screen.getWindow().getDecorView()
                            .findViewWithTag("aiEditChoices")).getChildCount() == 3);
                    if (!ready[0]) Thread.sleep(25);
                }
                assertTrue("Three hooks must appear", ready[0]);
                capture(activity, context, "sp039-hooks-fixture.png");
                activity.onActivity(screen -> ((LinearLayout) screen.getWindow().getDecorView()
                        .findViewWithTag("aiEditChoices")).getChildAt(1).performClick());
            }
            String v2 = UUID.randomUUID().toString();
            if (stale) {
                app.container().database.editor().saveVersion(new ContentVersion(v2, brief, channel, v1,
                        "Newer manual text", null, now + 1), v1, now);
                app.container().database.editor().approve(brief, channel, v2, now + 2);
            }
            activity.onActivity(screen -> screen.getWindow().getDecorView().findViewWithTag("aiEditApply").performClick());
            for (int i = 0; i < 200; i++) {
                if (stale) {
                    boolean[] failed = {false};
                    activity.onActivity(screen -> failed[0] = ((TextView) screen.getWindow().getDecorView()
                            .findViewWithTag("aiEditStatus")).getText().toString()
                            .equals(screen.getString(com.socialpilot.app.R.string.ai_edit_stale)));
                    if (failed[0]) break;
                } else if (!v1.equals(app.container().database.editor().link(brief, channel).currentVersionId)) break;
                Thread.sleep(25);
            }
            com.socialpilot.app.data.local.BriefTargetEntity target = app.container().database.editor().link(brief, channel);
            assertEquals(2, app.container().database.editor().history(brief, channel).size());
            if (stale) { assertEquals(v2, target.currentVersionId); assertEquals(v2, target.approvedVersionId); }
            else {
                String expected = switch (mode) {
                    case 4 -> "Hook B Save 10% until Sunday.";
                    case 5 -> "Hook B save 10% until Sunday.";
                    case 6, 12 -> "Old opening\n\nCopy 😀 unchanged.";
                    case 7 -> "Hook B🔥 Giam 10% den Chu nhat.";
                    case 8 -> "Hook B\u00a0Save 10% until Sunday.";
                    case 9 -> "Hook B\u202fSave 10% until Sunday.";
                    case 10 -> "Hook B\u2007Save 10% until Sunday.";
                    default -> "Hook B\n\nBody 😀 unchanged.";
                };
                assertEquals(expected, app.container().database.editor().version(target.currentVersionId).text);
                assertNull(target.approvedVersionId);
                assertEquals(siblingVersion, app.container().database.editor().link(brief, sibling).currentVersionId);
                assertEquals(siblingVersion, app.container().database.editor().link(brief, sibling).approvedVersionId);
            }
            assertEquals(1, dispatches.get());
        } finally {
            releaseFirst.countDown(); stopWorkers.countDown();
            gatewayField.set(app.container(), original); imagesField.set(app.container(), originalImages); db.close();
            modelsField.set(app.container(), originalModels);
            if (fixtureModels != null) fixtureModels.edit().clear().commit();
            app.container().database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM briefs WHERE briefId = ?", new Object[]{brief});
            app.container().database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM channels WHERE channelId = ?", new Object[]{channel});
        }
    }

    private static void await(ActivityScenario<AiTextEditActivity> activity, String tag, boolean enabled) throws Exception {
        boolean[] ready = {false};
        for (int i = 0; i < 200; i++) {
            activity.onActivity(screen -> ready[0] = screen.getWindow().getDecorView().findViewWithTag(tag).isEnabled() == enabled);
            if (ready[0]) return;
            Thread.sleep(25);
        }
        throw new AssertionError("View not ready: " + tag);
    }

    private static ModelEntry model(int outputCap) {
        ModelCapabilities.Support yes = ModelCapabilities.Support.SUPPORTED;
        return new ModelEntry(new ModelCapabilities(AiRequest.Provider.OPENAI, "fixture-text", yes, yes,
                ModelCapabilities.Support.UNSUPPORTED, yes, outputCap), EnumSet.of(AiTaskType.CONTENT_TEXT),
                ModelEntry.Verification.VERIFIED, new PriceSheet(Currency.getInstance("USD"), BigDecimal.ONE,
                        BigDecimal.ONE, BigDecimal.ONE, "fixture", "fixture", "2026-12-07T00:00:00Z"), "fixture");
    }

    private static void capture(ActivityScenario<AiTextEditActivity> activity, Context context, String name) throws Exception {
        activity.onActivity(screen -> {
            View parent = screen.getWindow().getDecorView().findViewWithTag("aiEditApply");
            while (parent != null && !(parent instanceof android.widget.ScrollView))
                parent = parent.getParent() instanceof View ? (View) parent.getParent() : null;
            if (parent != null) ((android.widget.ScrollView) parent).fullScroll(View.FOCUS_DOWN);
        });
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        Thread.sleep(150);
        android.graphics.Bitmap bitmap = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        if (bitmap != null) {
            try (java.io.FileOutputStream out = context.openFileOutput(name, Context.MODE_PRIVATE)) {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
            } finally { bitmap.recycle(); }
        }
    }
}
