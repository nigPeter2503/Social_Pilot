package com.socialpilot.app.ui;

import static org.junit.Assert.*;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.widget.EditText;
import android.widget.TextView;
import androidx.lifecycle.ViewModelProvider;
import androidx.room.Room;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.core.AppContainer;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.ai.ledger.BudgetLedger;
import com.socialpilot.app.data.ai.ledger.LedgerDatabase;
import com.socialpilot.app.data.local.BriefEntity;
import com.socialpilot.app.data.local.BriefTargetEntity;
import com.socialpilot.app.data.repository.EditorHistoryRepository;
import com.socialpilot.app.domain.contract.AiProvider;
import com.socialpilot.app.domain.contract.ai.*;
import com.socialpilot.app.domain.contract.oauth.OAuthContract;
import com.socialpilot.app.domain.editor.ContentVersion;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import org.junit.Test;

/** App/Room UI with private synthetic inputs and an explicitly injected text provider. */
public final class AltTextDeviceTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final AppContainer app = ((SocialPilotApplication) context.getApplicationContext()).container();

    @Test public void descriptionCreatesUnapprovedVersionAndSurvivesTextEditAndRestore() throws Exception {
        try (Fixture fixture = new Fixture(); var screen = open(fixture)) {
            enterAndSave(screen, "Bìa sách màu xanh.");
            capture();
            var described = app.database.editor().link(fixture.brief, fixture.channel);
            String describedId = described.currentVersionId;
            assertNull(described.approvedVersionId);
            assertNotEquals(fixture.version, describedId);
            assertEquals("Caption giữ nguyên", app.database.editor().version(describedId).text);
            assertEquals("Bìa sách màu xanh.", app.database.versionMedia().find(describedId).altText);
            assertNull(app.database.versionMedia().find(fixture.version));
            screen.recreate();
            screen.onActivity(activity -> assertEquals("Bìa sách màu xanh.",
                    ((EditText) activity.findViewById(R.id.altDescription)).getText().toString()));
            try (var editor = ActivityScenario.<EditorPreviewActivity>launch(new Intent(context, EditorPreviewActivity.class)
                    .putExtra(EditorPreviewActivity.BRIEF_ID, fixture.brief)
                    .putExtra(EditorPreviewActivity.CHANNEL_ID, fixture.channel))) {
                awaitEditor(editor);
                editor.onActivity(activity -> {
                    ((EditText) activity.findViewById(R.id.editorText)).setText("Caption sửa tay");
                    activity.findViewById(R.id.saveVersion).performClick();
                });
                for (int i = 0; i < 200 && describedId.equals(app.database.editor()
                        .link(fixture.brief, fixture.channel).currentVersionId); i++) Thread.sleep(25);
            }
            var edited = app.database.editor().link(fixture.brief, fixture.channel);
            assertNotEquals(describedId, edited.currentVersionId);
            assertEquals("Bìa sách màu xanh.", app.database.versionMedia().find(edited.currentVersionId).altText);
            var result = new EditorHistoryRepository(app.database, app.imageStore).restore(
                    fixture.brief, fixture.channel, describedId, edited.currentVersionId, fixture.revision);
            assertEquals(EditorHistoryRepository.RestoreResult.RESTORED, result);
            var restored = app.database.editor().link(fixture.brief, fixture.channel);
            assertNull(restored.approvedVersionId);
            assertEquals("Bìa sách màu xanh.", app.database.versionMedia().find(restored.currentVersionId).altText);
            assertEquals(4, app.database.editor().history(fixture.brief, fixture.channel).size());
        }
    }

    @Test public void editorOpensDescriptionAndShowsUnconfirmedChannelDelivery() throws Exception {
        try (Fixture fixture = new Fixture();
                var editor = ActivityScenario.<EditorPreviewActivity>launch(new Intent(context, EditorPreviewActivity.class)
                        .putExtra(EditorPreviewActivity.BRIEF_ID, fixture.brief)
                        .putExtra(EditorPreviewActivity.CHANNEL_ID, fixture.channel))) {
            awaitEditor(editor);
            var instrumentation = InstrumentationRegistry.getInstrumentation();
            var monitor = instrumentation.addMonitor(AltTextActivity.class.getName(), null, false);
            try {
                editor.onActivity(activity -> activity.findViewById(R.id.editAltText).performClick());
                var opened = instrumentation.waitForMonitorWithTimeout(monitor, 5_000);
                assertNotNull(opened);
                instrumentation.runOnMainSync(() -> {
                    assertNotNull(opened.findViewById(R.id.altDescription));
                    assertEquals(context.getString(R.string.alt_channel_notice),
                            ((TextView) opened.findViewById(R.id.altChannelNotice)).getText().toString());
                    opened.finish();
                });
            } finally {
                instrumentation.removeMonitor(monitor);
            }
            assertEquals(1, app.database.editor().history(fixture.brief, fixture.channel).size());
        }
    }

    @Test public void changedCurrentVersionDoesNotAcceptSuggestedDescription() throws Exception {
        exerciseSuggestion(true, false);
    }

    @Test public void typedDraftSurvivesActivityRecreationWithoutCreatingVersion() throws Exception {
        try (Fixture fixture = new Fixture(); var screen = open(fixture)) {
            screen.onActivity(activity -> ((EditText) activity.findViewById(R.id.altDescription))
                    .setText("Mô tả vẫn đang gõ"));
            screen.recreate();
            await(screen, activity -> activity.findViewById(R.id.altSave).isEnabled());
            screen.onActivity(activity -> assertEquals("Mô tả vẫn đang gõ",
                    ((EditText) activity.findViewById(R.id.altDescription)).getText().toString()));
            assertEquals(1, app.database.editor().history(fixture.brief, fixture.channel).size());
            assertEquals(fixture.version, app.database.editor().link(fixture.brief, fixture.channel).approvedVersionId);
        }
    }

    @Test public void typedDraftSurvivesSavedStateBundleAndNewViewModel() throws Exception {
        savedDraftRoundTrip(false, false);
    }

    @Test public void savedDraftForOldVersionIsNotAppliedToNewVersion() throws Exception {
        savedDraftRoundTrip(true, false);
    }

    @Test public void clearingDescriptionDraftSurvivesSavedStateBundle() throws Exception {
        savedDraftRoundTrip(false, true);
    }

    /** Recreates the handle and ViewModel from the framework's saved-state Bundle, not a DB draft. */
    private void savedDraftRoundTrip(boolean changeVersion, boolean clear) throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        try (Fixture fixture = new Fixture()) {
            if (clear) {
                var repository = new com.socialpilot.app.data.repository.AltTextRepository(app.database, app.imageStore);
                var loaded = repository.load(fixture.brief, fixture.channel);
                repository.save(loaded, "Mô tả trước đó");
                loaded.preview().recycle();
            }
            var handle = new androidx.lifecycle.SavedStateHandle();
            AltTextViewModel[] first = {null}, restored = {null};
            instrumentation.runOnMainSync(() -> {
                first[0] = new AltTextViewModel((android.app.Application) context.getApplicationContext(), handle);
                first[0].load(fixture.brief, fixture.channel);
            });
            awaitModel(first[0]);
            android.os.Bundle[] bundle = {null};
            String text = clear ? "" : "Mô tả chưa lưu";
            instrumentation.runOnMainSync(() -> {
                first[0].edit(text);
                bundle[0] = handle.savedStateProvider().saveState();
            });
            String current = app.database.editor().link(fixture.brief, fixture.channel).currentVersionId;
            if (changeVersion) {
                app.database.editor().saveVersion(new ContentVersion(UUID.randomUUID().toString(),
                        fixture.brief, fixture.channel, current, "Caption mới", fixture.image,
                        System.currentTimeMillis()), current, fixture.revision);
            }
            int versions = app.database.editor().history(fixture.brief, fixture.channel).size();
            var parcel = android.os.Parcel.obtain();
            try {
                parcel.writeBundle(bundle[0]);
                parcel.setDataPosition(0);
                var recovered = parcel.readBundle(getClass().getClassLoader());
                instrumentation.runOnMainSync(() -> {
                    restored[0] = new AltTextViewModel((android.app.Application) context.getApplicationContext(),
                            androidx.lifecycle.SavedStateHandle.createHandle(recovered, null));
                    restored[0].load(fixture.brief, fixture.channel);
                });
                awaitModel(restored[0]);
                instrumentation.runOnMainSync(() -> {
                    var state = restored[0].state().getValue();
                    assertEquals(changeVersion ? "" : text, state.text());
                    assertEquals(!changeVersion, state.dirty());
                    assertNull(state.suggestion());
                    assertFalse(state.generating());
                });
                assertEquals(versions, app.database.editor().history(fixture.brief, fixture.channel).size());
            } finally {
                parcel.recycle();
                instrumentation.runOnMainSync(() -> {
                    first[0].onCleared();
                    first[0].state().getValue().image().preview().recycle();
                    if (restored[0] != null && restored[0].state().getValue().image() != null) {
                        restored[0].onCleared();
                        restored[0].state().getValue().image().preview().recycle();
                    }
                });
            }
        }
    }

    private void awaitModel(AltTextViewModel model) throws Exception {
        for (int i = 0; i < 200; i++) {
            boolean[] ready = {false};
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                var state = model.state().getValue();
                ready[0] = !state.loading() && state.image() != null;
            });
            if (ready[0]) return;
            Thread.sleep(25);
        }
        fail("ViewModel image did not load");
    }

    @Test public void changedImageBytesDoNotRestoreAnOldDescriptionOrRemoveApproval() throws Exception {
        try (Fixture fixture = new Fixture(); var screen = open(fixture)) {
            enterAndSave(screen, "Bìa sách màu xanh.");
            String source = app.database.editor().link(fixture.brief, fixture.channel).currentVersionId;
            String current = UUID.randomUUID().toString();
            new com.socialpilot.app.data.repository.VersionMediaStore(app.database).saveVersion(
                    new ContentVersion(current, fixture.brief, fixture.channel, source,
                            "Caption mới", fixture.image, System.currentTimeMillis()),
                    null, source, fixture.revision);
            app.database.editor().approve(fixture.brief, fixture.channel, current, System.currentTimeMillis());
            Bitmap changed = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
            try (var output = new java.io.FileOutputStream(app.imageStore.file(fixture.image))) {
                changed.eraseColor(android.graphics.Color.RED);
                assertTrue(changed.compress(Bitmap.CompressFormat.PNG, 100, output));
            } finally {
                changed.recycle();
            }
            assertEquals(EditorHistoryRepository.RestoreResult.IMAGE_UNREADABLE,
                    new EditorHistoryRepository(app.database, app.imageStore).restore(
                            fixture.brief, fixture.channel, source, current, fixture.revision));
            assertEquals(current, app.database.editor().link(fixture.brief, fixture.channel).currentVersionId);
            assertEquals(current, app.database.editor().link(fixture.brief, fixture.channel).approvedVersionId);
            assertEquals(3, app.database.editor().history(fixture.brief, fixture.channel).size());
        }
    }

    @Test public void suggestionRequiresAcceptanceAndSaveBeforeChangingRoom() throws Exception {
        exerciseSuggestion(false, false);
    }

    @Test public void cancelledSuggestionKeepsTheTypedDraftAndApproval() throws Exception {
        exerciseSuggestion(false, true);
    }

    @Test public void cancelWhileProviderPreparesDoesNotDispatchBeforeHandleReturns() throws Exception {
        cancelBeforeSubmitReturns(false);
    }

    @Test public void leavingWhileModelResolvesDoesNotDispatchBeforeHandleReturns() throws Exception {
        cancelBeforeSubmitReturns(true);
    }

    private void cancelBeforeSubmitReturns(boolean leave) throws Exception {
        var original = app.ai;
        var field = app.getClass().getField("ai");
        field.setAccessible(true);
        var db = Room.inMemoryDatabaseBuilder(context, LedgerDatabase.class).build();
        var ledger = new BudgetLedger(db.store(), System::currentTimeMillis);
        ledger.setLimits(new AttemptLedger.Limits("USD", 1_000_000, 2_000_000, "UTC"));
        var preparing = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var sends = new AtomicInteger();
        Runnable hold = () -> {
            preparing.countDown();
            try {
                if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Preparation not released");
            }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
        };
        Map<AiRequest.Provider, AiProvider> providers = new EnumMap<>(AiRequest.Provider.class);
        providers.put(AiRequest.Provider.OPENAI, (request, listener) -> {
            if (!leave) hold.run();
            return new AiProvider.Attempt() {
                public void cancel() { }
                public void run() {
                    if (listener.mayDispatch()) {
                        sends.incrementAndGet();
                        listener.onEvent(AiEvent.text(request, 1, "Late description"));
                        listener.onEvent(AiEvent.terminal(request, 2, AiEvent.Type.COMPLETED,
                                null, new AiUsage(5L, 5L, 10L, 0L, null), false, true));
                    } else listener.onEvent(AiEvent.terminal(request, 1, AiEvent.Type.CANCELLED,
                            null, AiUsage.MISSING, false, false));
                }
            };
        });
        // Inline provider execution deliberately runs before submit can return its handle.
        field.set(app, new AiGateway(task -> { if (leave) hold.run(); return model(); }, providers,
                provider -> true, ledger, Runnable::run, System::currentTimeMillis));
        try (Fixture fixture = new Fixture(); var screen = open(fixture)) {
            AltTextActivity[] active = {null};
            AltTextViewModel[] model = {null};
            screen.onActivity(activity -> {
                active[0] = activity;
                model[0] = new ViewModelProvider(activity).get(AltTextViewModel.class);
                ((EditText) activity.findViewById(R.id.altDescription)).setText("Mô tả đang giữ");
                activity.findViewById(R.id.altSuggest).performClick();
            });
            assertTrue(preparing.await(5, TimeUnit.SECONDS));
            if (leave) {
                // Do not wait for Espresso idle while the loading animation is deliberately held.
                var instrumentation = InstrumentationRegistry.getInstrumentation();
                instrumentation.runOnMainSync(active[0]::finish);
                boolean[] stopped = {false};
                for (int i = 0; i < 200 && !stopped[0]; i++) {
                    instrumentation.runOnMainSync(() -> stopped[0] = !model[0].state().getValue().generating());
                    if (!stopped[0]) Thread.sleep(25);
                }
                assertTrue("Leaving cancels the pending consumer", stopped[0]);
            } else InstrumentationRegistry.getInstrumentation().runOnMainSync(
                    () -> active[0].findViewById(R.id.altCancel).performClick());
            release.countDown();
            String month = java.time.YearMonth.now(java.time.ZoneOffset.UTC).toString();
            for (int i = 0; i < 200 && ledger.forMonth(month).isEmpty(); i++) Thread.sleep(25);
            assertEquals(1, ledger.forMonth(month).size());
            assertEquals(UsageRecord.Settlement.RELEASED, ledger.forMonth(month).get(0).settlement);
            assertEquals(0, ledger.currentSpend().monthMicros);
            assertEquals(0, sends.get());
            assertEquals(1, app.database.editor().history(fixture.brief, fixture.channel).size());
            assertEquals(fixture.version, app.database.editor().link(fixture.brief, fixture.channel).approvedVersionId);
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                assertFalse(model[0].state().getValue().generating());
                assertNull(model[0].state().getValue().suggestion());
                assertEquals("Mô tả đang giữ", model[0].state().getValue().text());
            });
        } finally {
            release.countDown();
            field.set(app, original);
            db.close();
        }
    }

    @Test public void descriptionInputIsBoundedAndHugeEditsDoNotEnterSavedState() throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        try (Fixture fixture = new Fixture(); var screen = open(fixture)) {
            String huge = "x".repeat(100_000);
            screen.onActivity(activity -> {
                var input = (EditText) activity.findViewById(R.id.altDescription);
                input.setText(huge);
                assertEquals(AltTextViewModel.MAX_DESCRIPTION_LENGTH, input.length());
            });
            var saved = new androidx.lifecycle.SavedStateHandle();
            AltTextViewModel[] model = {null};
            instrumentation.runOnMainSync(() -> {
                model[0] = new AltTextViewModel((android.app.Application) context.getApplicationContext(), saved);
                model[0].load(fixture.brief, fixture.channel);
            });
            awaitModel(model[0]);
            instrumentation.runOnMainSync(() -> {
                String bound = "v".repeat(AltTextViewModel.MAX_DESCRIPTION_LENGTH);
                model[0].edit(bound);
                model[0].edit(huge);
                assertEquals(bound, model[0].state().getValue().text());
                var parcel = android.os.Parcel.obtain();
                try {
                    parcel.writeBundle(saved.savedStateProvider().saveState());
                    assertTrue("Bounded draft Bundle", parcel.dataSize() < 16_384);
                } finally { parcel.recycle(); }
                model[0].onCleared();
                model[0].state().getValue().image().preview().recycle();
            });
            assertEquals(1, app.database.editor().history(fixture.brief, fixture.channel).size());
        }
    }

    @Test public void oversizedSuggestionCannotBeAcceptedOrStored() throws Exception {
        exerciseSuggestion(false, false, "x".repeat(AltTextViewModel.MAX_DESCRIPTION_LENGTH + 1));
    }

    @Test public void clearingDescriptionKeepsTheOldVersionAndRequiresApprovalAgain() throws Exception {
        try (Fixture fixture = new Fixture(); var screen = open(fixture)) {
            enterAndSave(screen, "Bìa sách màu xanh.");
            String described = app.database.editor().link(fixture.brief, fixture.channel).currentVersionId;
            enterAndSave(screen, "");
            String cleared = app.database.editor().link(fixture.brief, fixture.channel).currentVersionId;
            assertNull(app.database.versionMedia().find(cleared).altText);
            assertEquals("Bìa sách màu xanh.", app.database.versionMedia().find(described).altText);
            assertNull(app.database.editor().link(fixture.brief, fixture.channel).approvedVersionId);
            assertEquals(3, app.database.editor().history(fixture.brief, fixture.channel).size());
        }
    }

    private void exerciseSuggestion(boolean stale, boolean cancel) throws Exception {
        exerciseSuggestion(stale, cancel, "Bìa sách màu xanh.");
    }

    private void exerciseSuggestion(boolean stale, boolean cancel, String output) throws Exception {
        var original = app.ai;
        var field = app.getClass().getField("ai");
        var ledgerDb = Room.inMemoryDatabaseBuilder(context, LedgerDatabase.class).build();
        var ledger = new BudgetLedger(ledgerDb.store(), System::currentTimeMillis);
        ledger.setLimits(new AttemptLedger.Limits("USD", 1_000_000, 2_000_000, "UTC"));
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var dispatches = new AtomicInteger();
        Map<AiRequest.Provider, AiProvider> providers = new EnumMap<>(AiRequest.Provider.class);
        providers.put(AiRequest.Provider.OPENAI, (request, listener) -> new AiProvider.Attempt() {
            public void cancel() { release.countDown(); }
            public void run() {
                assertTrue(listener.mayDispatch());
                dispatches.incrementAndGet();
                entered.countDown();
                try {
                    if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Fixture release timed out");
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Fixture interrupted", interrupted);
                }
                listener.onEvent(AiEvent.text(request, 1, output));
                listener.onEvent(AiEvent.terminal(request, 2, AiEvent.Type.COMPLETED, null,
                        new AiUsage(5L, 5L, 10L, 0L, null), false, true));
            }
        });
        field.setAccessible(true);
        field.set(app, new AiGateway(task -> model(), providers, provider -> true, ledger,
                app.io, System::currentTimeMillis));
        try (Fixture fixture = new Fixture(); var screen = open(fixture)) {
            AltTextActivity[] active = {null};
            screen.onActivity(activity -> {
                active[0] = activity;
                ((EditText) activity.findViewById(R.id.altDescription)).setText("Một bìa sách màu xanh");
                activity.findViewById(R.id.altSuggest).performClick();
            });
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            if (cancel) InstrumentationRegistry.getInstrumentation().runOnMainSync(
                    () -> active[0].findViewById(R.id.altCancel).performClick());
            if (stale) app.database.editor().saveVersion(new ContentVersion(
                    UUID.randomUUID().toString(), fixture.brief, fixture.channel, fixture.version,
                    "Bản mới hơn", fixture.image, System.currentTimeMillis()), fixture.version, fixture.revision);
            release.countDown();
            await(screen, activity -> !new ViewModelProvider(activity).get(AltTextViewModel.class)
                    .state().getValue().generating());
            assertEquals(1, dispatches.get());
            if (cancel) {
                assertEquals(1, app.database.editor().history(fixture.brief, fixture.channel).size());
                assertEquals(fixture.version, app.database.editor().link(fixture.brief, fixture.channel).approvedVersionId);
                screen.onActivity(activity -> assertEquals("Một bìa sách màu xanh",
                        ((EditText) activity.findViewById(R.id.altDescription)).getText().toString()));
            } else if (stale) {
                screen.onActivity(activity -> {
                    assertEquals(context.getString(R.string.alt_stale),
                            ((TextView) activity.findViewById(R.id.altStatus)).getText().toString());
                    assertEquals(android.view.View.GONE, activity.findViewById(R.id.altUseSuggestion).getVisibility());
                });
                assertEquals(2, app.database.editor().history(fixture.brief, fixture.channel).size());
            } else if (output.length() > AltTextViewModel.MAX_DESCRIPTION_LENGTH) {
                screen.onActivity(activity -> {
                    var state = new ViewModelProvider(activity).get(AltTextViewModel.class).state().getValue();
                    assertNull(state.suggestion());
                    assertEquals(R.string.alt_too_long, state.message());
                    assertEquals("Một bìa sách màu xanh", state.text());
                });
                assertEquals(1, app.database.editor().history(fixture.brief, fixture.channel).size());
                assertEquals(fixture.version, app.database.editor().link(fixture.brief, fixture.channel).approvedVersionId);
            } else {
                assertEquals(1, app.database.editor().history(fixture.brief, fixture.channel).size());
                screen.onActivity(activity -> activity.findViewById(R.id.altUseSuggestion).performClick());
                assertEquals(1, app.database.editor().history(fixture.brief, fixture.channel).size());
                enterAndSave(screen, "Bìa sách màu xanh.");
                String current = app.database.editor().link(fixture.brief, fixture.channel).currentVersionId;
                assertEquals("Bìa sách màu xanh.", app.database.versionMedia().find(current).altText);
                assertNull(app.database.editor().link(fixture.brief, fixture.channel).approvedVersionId);
            }
            String month = java.time.YearMonth.now(java.time.ZoneOffset.UTC).toString();
            for (int i = 0; i < 200 && ledger.forMonth(month).isEmpty(); i++) Thread.sleep(25);
            assertEquals(1, ledger.forMonth(month).size());
        } finally {
            release.countDown();
            field.set(app, original);
            ledgerDb.close();
        }
    }

    @Test public void savedDescriptionSurvivesProcessRestart() throws Exception {
        var phase = InstrumentationRegistry.getArguments().getString("altPhase");
        org.junit.Assume.assumeTrue("Explicit phase required", phase != null);
        assertEquals("com.socialpilot.app.sp047qa", context.getPackageName());
        var preferences = context.getSharedPreferences("alt-restart-qa", Context.MODE_PRIVATE);
        if ("seed".equals(phase)) {
            var fixture = new Fixture();
            try (var screen = open(fixture)) {
                enterAndSave(screen, "Bìa sách màu xanh.");
            }
            assertTrue(preferences.edit().putString("brief", fixture.brief).putString("channel", fixture.channel)
                    .putString("image", fixture.image).commit());
        } else {
            String brief = preferences.getString("brief", null);
            String channel = preferences.getString("channel", null);
            assertNotNull(brief);
            try (var screen = ActivityScenario.<AltTextActivity>launch(new Intent(context, AltTextActivity.class)
                    .putExtra(EditorPreviewActivity.BRIEF_ID, brief)
                    .putExtra(EditorPreviewActivity.CHANNEL_ID, channel))) {
                await(screen, activity -> activity.findViewById(R.id.altDescription).isEnabled());
                screen.onActivity(activity -> assertEquals("Bìa sách màu xanh.",
                        ((EditText) activity.findViewById(R.id.altDescription)).getText().toString()));
                assertEquals(2, app.database.editor().history(brief, channel).size());
            } finally {
                app.database.getOpenHelper().getWritableDatabase().execSQL(
                        "DELETE FROM briefs WHERE briefId=?", new Object[]{brief});
                app.database.getOpenHelper().getWritableDatabase().execSQL(
                        "DELETE FROM channels WHERE channelId=?", new Object[]{channel});
                app.imageStore.delete(preferences.getString("image", null));
                preferences.edit().clear().commit();
            }
        }
    }

    private ActivityScenario<AltTextActivity> open(Fixture fixture) throws Exception {
        var screen = ActivityScenario.<AltTextActivity>launch(new Intent(context, AltTextActivity.class)
                .putExtra(EditorPreviewActivity.BRIEF_ID, fixture.brief)
                .putExtra(EditorPreviewActivity.CHANNEL_ID, fixture.channel));
        await(screen, activity -> activity.findViewById(R.id.altDescription).isEnabled());
        return screen;
    }

    private void capture() throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        instrumentation.waitForIdleSync();
        Bitmap screenshot = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull(screenshot);
        try (var output = new java.io.FileOutputStream(
                new java.io.File(context.getExternalFilesDir(null), "sp039-alt-ui.png"))) {
            assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output));
        } finally {
            screenshot.recycle();
        }
    }

    private void enterAndSave(ActivityScenario<AltTextActivity> screen, String description) throws Exception {
        screen.onActivity(activity -> {
            ((EditText) activity.findViewById(R.id.altDescription)).setText(description);
            assertTrue(activity.findViewById(R.id.altSave).isEnabled());
            activity.findViewById(R.id.altSave).performClick();
        });
        await(screen, activity -> activity.findViewById(R.id.altDescription).isEnabled()
                && context.getString(R.string.alt_saved).contentEquals(
                        ((TextView) activity.findViewById(R.id.altStatus)).getText()));
    }

    private void await(ActivityScenario<AltTextActivity> screen, Predicate<AltTextActivity> ready) throws Exception {
        for (int i = 0; i < 200; i++) {
            boolean[] done = {false};
            screen.onActivity(activity -> done[0] = ready.test(activity));
            if (done[0]) return;
            Thread.sleep(25);
        }
        fail("Alt text screen did not reach the expected state");
    }

    private void awaitEditor(ActivityScenario<EditorPreviewActivity> screen) throws Exception {
        for (int i = 0; i < 200; i++) {
            boolean[] done = {false};
            screen.onActivity(activity -> done[0] = activity.findViewById(R.id.editorText).isEnabled());
            if (done[0]) return;
            Thread.sleep(25);
        }
        fail("Editor did not load");
    }

    private static ModelEntry model() {
        return new ModelEntry(new ModelCapabilities(AiRequest.Provider.OPENAI, "fixture",
                ModelCapabilities.Support.SUPPORTED, ModelCapabilities.Support.SUPPORTED,
                ModelCapabilities.Support.UNSUPPORTED, ModelCapabilities.Support.SUPPORTED, 4096),
                EnumSet.of(AiTaskType.CONTENT_TEXT), ModelEntry.Verification.VERIFIED,
                new PriceSheet(Currency.getInstance("USD"), BigDecimal.ONE, BigDecimal.ONE,
                        BigDecimal.ONE, "fixture", "fixture", "2026-12-01T00:00:00Z"), "fixture");
    }

    private final class Fixture implements AutoCloseable {
        final String brief = UUID.randomUUID().toString();
        final String version = UUID.randomUUID().toString();
        final long revision = System.currentTimeMillis();
        final String channel;
        final String image;
        Fixture() throws Exception {
            var connection = app.channels.save(new OAuthContract.OAuthExchangeResponse(
                    UUID.randomUUID().toString(), "FACEBOOK", UUID.randomUUID().toString(), "PAGE", "Fixture",
                    "fixture-token", null, "bearer", null));
            channel = connection.scope.channelId;
            var bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
            var output = new ByteArrayOutputStream();
            try {
                bitmap.eraseColor(android.graphics.Color.BLUE);
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output));
            } finally {
                bitmap.recycle();
            }
            image = app.imageStore.save(output.toByteArray()).ref;
            app.database.briefs().insert(new BriefEntity(brief, null, "Topic", "Goal", "Audience", "Tone",
                    "vi", revision, revision), Collections.emptyList(),
                    Collections.singletonList(new BriefTargetEntity(brief, channel, "FACEBOOK")));
            app.database.editor().saveVersion(new ContentVersion(version, brief, channel, null,
                    "Caption giữ nguyên", image, revision), null, revision);
            app.database.editor().approve(brief, channel, version, revision);
        }
        @Override public void close() {
            app.database.getOpenHelper().getWritableDatabase().execSQL(
                    "DELETE FROM briefs WHERE briefId=?", new Object[]{brief});
            app.database.getOpenHelper().getWritableDatabase().execSQL(
                    "DELETE FROM channels WHERE channelId=?", new Object[]{channel});
            app.imageStore.delete(image);
        }
    }
}
