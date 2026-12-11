package com.socialpilot.app.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.os.Build;
import android.view.View;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleCallback;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.local.BriefEntity;
import com.socialpilot.app.data.local.BriefTargetEntity;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.social.PublishRequest;
import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.io.ByteArrayOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public final class EditorPreviewInstrumentedTest {
    @Test public void approvedPhotoEnqueuesFromEditorAndWorkerRejectsMissingGrantBeforeSend() throws Exception {
        submitApprovedPhotoWithMissingGrant(false);
    }

    @Test public void switchingToFacebookRestoresRetryForItsApprovedVersion() throws Exception {
        submitApprovedPhotoWithMissingGrant(true);
    }

    @Test public void approvedInstagramCaptionOpensManualPublishFormWithoutSending() throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        Context context = instrumentation.getTargetContext();
        SocialPilotApplication app = (SocialPilotApplication) context.getApplicationContext();
        var database = app.container().database;
        String briefId = UUID.randomUUID().toString();
        String channelId = UUID.randomUUID().toString();
        String versionId = UUID.randomUUID().toString();
        String caption = "Approved Instagram caption";
        long now = System.currentTimeMillis();
        database.briefs().insert(new BriefEntity(briefId, null, "Topic", "Goal", "Audience",
                "Tone", "en", now, now), Collections.emptyList(),
                Collections.singletonList(new BriefTargetEntity(briefId, channelId, "INSTAGRAM")));
        var monitor = instrumentation.addMonitor(MainActivity.class.getName(), null, false);
        try {
            database.editor().saveVersion(new com.socialpilot.app.domain.editor.ContentVersion(
                    versionId, briefId, channelId, null, caption, null, now), null, now);
            database.editor().approve(briefId, channelId, versionId, now);
            Intent intent = new Intent(context, EditorPreviewActivity.class)
                    .putExtra(EditorPreviewActivity.BRIEF_ID, briefId)
                    .putExtra(EditorPreviewActivity.CHANNEL_ID, channelId);
            try (ActivityScenario<EditorPreviewActivity> activity = ActivityScenario.launch(intent)) {
                await(activity, true);
                activity.onActivity(screen -> {
                    EditText text = screen.findViewById(R.id.editorText);
                    View publish = screen.findViewById(R.id.publishVersion);
                    text.setText("Unsaved change");
                    assertFalse(publish.isEnabled());
                    text.setText(caption);
                    assertEquals(View.VISIBLE, publish.getVisibility());
                    assertTrue(publish.isEnabled());
                    assertTrue(publish.performClick());
                });
                MainActivity form = (MainActivity) monitor.waitForActivityWithTimeout(5_000);
                assertNotNull("Instagram form did not open", form);
                instrumentation.runOnMainSync(() -> {
                    try {
                        assertEquals(View.VISIBLE, form.findViewById(R.id.settingsPanel).getVisibility());
                        EditText captionInput = form.findViewById(R.id.instagramCaption);
                        EditText imageInput = form.findViewById(R.id.instagramImageUrl);
                        assertEquals(caption, captionInput.getText().toString());
                        assertEquals("", imageInput.getText().toString());
                        assertFalse(form.findViewById(R.id.instagramApprove).isEnabled());
                        assertFalse(form.findViewById(R.id.instagramPublish).isEnabled());
                    } finally {
                        form.finish();
                    }
                });
            }
        } finally {
            instrumentation.removeMonitor(monitor);
            database.getOpenHelper().getWritableDatabase().execSQL(
                    "DELETE FROM briefs WHERE briefId = ?", new Object[] {briefId});
        }
    }

    private void submitApprovedPhotoWithMissingGrant(boolean retry) throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SocialPilotApplication app = (SocialPilotApplication) context.getApplicationContext();
        long now = System.currentTimeMillis();
        ChannelRepository.Snapshot channel = app.container().channels.save(new OAuthExchangeResponse(
                UUID.randomUUID().toString(), "FACEBOOK", Long.toString(now), "PAGE", "Publish fixture",
                "fixture-token", null, "bearer", null));
        String briefId = UUID.randomUUID().toString();
        String channelId = channel.scope.channelId;
        String instagramId = UUID.randomUUID().toString();
        String versionId = UUID.randomUUID().toString();
        Bitmap sample = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        assertTrue(sample.compress(Bitmap.CompressFormat.PNG, 100, png));
        sample.recycle();
        String imageRef = app.container().imageStore.save(png.toByteArray()).ref;
        app.container().database.briefs().insert(new BriefEntity(briefId, null, "Topic", "Goal",
                "Audience", "Tone", "vi", now, now), Collections.emptyList(),
                Arrays.asList(new BriefTargetEntity(briefId, channelId, "FACEBOOK"),
                        new BriefTargetEntity(briefId, instagramId, "INSTAGRAM")));
        app.container().database.editor().saveVersion(new com.socialpilot.app.domain.editor.ContentVersion(
                versionId, briefId, channelId, null, "Approved caption", imageRef, now), null, now);
        app.container().database.editor().approve(briefId, channelId, versionId, now);
        String rejectedJobId = null;
        if (retry) {
            var jobs = app.container().database.publishJobs();
            rejectedJobId = jobs.admit(new PublishRequest(UUID.randomUUID().toString(), channelId,
                    channel.scope.connectionRevision, versionId), now).jobId;
            assertNotNull(rejectedJobId);
            jobs.rejectBeforeSend(rejectedJobId, "NETWORK_ERROR");
        }
        Intent intent = new Intent(context, EditorPreviewActivity.class)
                .putExtra(EditorPreviewActivity.BRIEF_ID, briefId)
                .putExtra(EditorPreviewActivity.CHANNEL_ID, retry ? instagramId : channelId);
        try (ActivityScenario<EditorPreviewActivity> activity = ActivityScenario.launch(intent)) {
            await(activity, true);
            if (retry) {
                activity.onActivity(screen -> {
                    assertEquals(View.GONE, screen.findViewById(R.id.publishVersion).getVisibility());
                    TextView status = screen.findViewById(R.id.publishStatus);
                    assertEquals(screen.getString(R.string.editor_publish_instagram_url),
                            status.getText().toString());
                    assertTrue(screen.findViewById(R.id.editorFacebook).performClick());
                });
                await(activity, true);
            }
            boolean[] actionReady = new boolean[1];
            for (int i = 0; i < 100 && !actionReady[0]; i++) {
                activity.onActivity(screen -> {
                    TextView button = screen.findViewById(R.id.publishVersion);
                    String label = retry ? screen.getString(R.string.editor_publish_retry)
                            : screen.getString(R.string.sp_editor_queue_version, 1);
                    actionReady[0] = button.isEnabled() && label.contentEquals(button.getText());
                });
                if (!actionReady[0]) Thread.sleep(25);
            }
            assertTrue("Expected publish action should be shown", actionReady[0]);
            activity.onActivity(screen -> {
                assertTrue(screen.findViewById(R.id.publishVersion).isEnabled());
                screen.findViewById(R.id.publishVersion).performClick();
            });
            if (Build.VERSION.SDK_INT >= 29) {
                activity.onActivity(screen -> {
                    // Inspect the actual dialog button without requiring Espresso's focused root.
                    for (View root : WindowInspector.getGlobalWindowViews()) {
                        View confirm = root.findViewById(android.R.id.button1);
                        if (confirm != null && confirm.isShown()) {
                            assertTrue(confirm.performClick());
                            return;
                        }
                    }
                    throw new AssertionError("Publish confirmation dialog was not shown");
                });
            } else {
                onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
            }
            boolean rejected = false;
            for (int i = 0; i < 100 && !rejected; i++) {
                try (Cursor rows = app.container().database.getOpenHelper().getReadableDatabase().query(
                        "SELECT state,errorCode,dispatchId,jobId FROM publish_jobs WHERE approvedVersionId = ?",
                        new Object[]{versionId})) {
                    if (rows.moveToFirst() && "REJECTED".equals(rows.getString(0))
                            && !rows.getString(3).equals(rejectedJobId)) {
                        assertEquals("PERMISSION_REQUIRED", rows.getString(1));
                        assertTrue(rows.isNull(2));
                        assertEquals(1, rows.getCount());
                        rejected = true;
                    }
                }
                if (!rejected) Thread.sleep(100);
            }
            assertTrue("Worker should reject the fixture grant without sending", rejected);
        } finally {
            app.container().database.getOpenHelper().getWritableDatabase().execSQL(
                    "DELETE FROM publish_jobs WHERE briefId = ?", new Object[]{briefId});
            app.container().database.getOpenHelper().getWritableDatabase().execSQL(
                    "DELETE FROM briefs WHERE briefId = ?", new Object[]{briefId});
            app.container().channels.disconnect(channel.scope);
            app.container().imageStore.delete(imageRef);
        }
    }

    @Test public void englishCharacterCountUsesSingularAndPlural() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Configuration english = new Configuration(context.getResources().getConfiguration());
        english.setLocale(Locale.ENGLISH);
        Context localized = context.createConfigurationContext(english);
        assertEquals("1 character", localized.getResources().getQuantityString(
                R.plurals.editor_character_count, 1, 1));
        assertEquals("2 characters", localized.getResources().getQuantityString(
                R.plurals.editor_character_count, 2, 2));
    }

    @Test public void deletedImageWhileApprovalDialogOpenCannotBeApproved() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SocialPilotApplication app = (SocialPilotApplication) context.getApplicationContext();
        String briefId = UUID.randomUUID().toString();
        String channelId = UUID.randomUUID().toString();
        long now = System.currentTimeMillis();
        Bitmap sample = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        assertTrue(sample.compress(Bitmap.CompressFormat.PNG, 100, png));
        sample.recycle();
        String imageRef = app.container().imageStore.save(png.toByteArray()).ref;
        app.container().database.briefs().insert(new BriefEntity(briefId, null, "Topic", "Goal",
                "Audience", "Tone", "vi", now, now), Collections.emptyList(),
                Collections.singletonList(new BriefTargetEntity(briefId, channelId, "FACEBOOK")));
        String versionId = UUID.randomUUID().toString();
        app.container().database.editor().saveVersion(
                new com.socialpilot.app.domain.editor.ContentVersion(versionId, briefId, channelId,
                        null, "Image caption", imageRef, now), null, now);
        Intent intent = new Intent(context, EditorPreviewActivity.class)
                .putExtra(EditorPreviewActivity.BRIEF_ID, briefId)
                .putExtra(EditorPreviewActivity.CHANNEL_ID, channelId);
        try (ActivityScenario<EditorPreviewActivity> activity = ActivityScenario.launch(intent)) {
            await(activity, true);
            activity.onActivity(screen -> screen.findViewById(R.id.approveVersion).performClick());
            assertTrue(app.container().imageStore.delete(imageRef));
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
            awaitImageWarning(activity);
            assertNull(app.container().database.editor().link(briefId, channelId).approvedVersionId);
            assertEquals(0, app.container().database.editor().approvalCount(versionId));
            activity.onActivity(screen -> assertFalse(screen.findViewById(R.id.approveVersion).isEnabled()));
        } finally {
            app.container().imageStore.delete(imageRef);
            app.container().database.getOpenHelper().getWritableDatabase().execSQL(
                    "DELETE FROM briefs WHERE briefId = ?", new Object[] {briefId});
        }
    }

    @Test public void repeatedRecreationBeforeRoomReadKeepsPendingDraftAndItsBase() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SocialPilotApplication app = (SocialPilotApplication) context.getApplicationContext();
        String briefId = UUID.randomUUID().toString();
        String channelId = UUID.randomUUID().toString();
        long now = System.currentTimeMillis();
        app.container().database.briefs().insert(new BriefEntity(briefId, null, "Topic", "Goal",
                "Audience", "Tone", "vi", now, now), Collections.emptyList(),
                Collections.singletonList(new BriefTargetEntity(briefId, channelId, "FACEBOOK")));
        String versionId = UUID.randomUUID().toString();
        app.container().database.editor().saveVersion(
                new com.socialpilot.app.domain.editor.ContentVersion(versionId, briefId, channelId,
                        null, "Saved text", null, now), null, now);
        Intent intent = new Intent(context, EditorPreviewActivity.class)
                .putExtra(EditorPreviewActivity.BRIEF_ID, briefId)
                .putExtra(EditorPreviewActivity.CHANNEL_ID, channelId);
        CountDownLatch started = new CountDownLatch(4);
        CountDownLatch release = new CountDownLatch(1);
        List<Future<?>> blockers = new ArrayList<>();
        try (ActivityScenario<EditorPreviewActivity> activity = ActivityScenario.launch(intent)) {
            await(activity, true);
            activity.onActivity(screen -> ((EditText) screen.findViewById(R.id.editorText))
                    .setText("Unsaved edit"));
            for (int i = 0; i < 4; i++) blockers.add(app.container().io.submit(() -> {
                started.countDown();
                try { release.await(10, TimeUnit.SECONDS); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            }));
            assertTrue(started.await(5, TimeUnit.SECONDS));
            activity.recreate();
            activity.recreate();
            release.countDown();
            await(activity, true);
            activity.onActivity(screen -> {
                assertEquals("Unsaved edit", ((EditText) screen.findViewById(R.id.editorText))
                        .getText().toString());
                assertTrue(screen.findViewById(R.id.saveVersion).isEnabled());
            });
            assertEquals(versionId, app.container().database.editor().link(briefId, channelId).currentVersionId);
        } finally {
            release.countDown();
            for (Future<?> blocker : blockers) blocker.get(10, TimeUnit.SECONDS);
            app.container().database.getOpenHelper().getWritableDatabase().execSQL(
                    "DELETE FROM briefs WHERE briefId = ?", new Object[] {briefId});
        }
    }

    @Test public void staleDraftNeedsExplicitChoiceBeforeReplacingApprovedVersion() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SocialPilotApplication app = (SocialPilotApplication) context.getApplicationContext();
        String briefId = UUID.randomUUID().toString();
        String channelId = UUID.randomUUID().toString();
        long now = System.currentTimeMillis();
        app.container().database.briefs().insert(new BriefEntity(briefId, null, "Topic", "Goal",
                "Audience", "Tone", "vi", now, now), Collections.emptyList(),
                Collections.singletonList(new BriefTargetEntity(briefId, channelId, "FACEBOOK")));
        String firstId = UUID.randomUUID().toString();
        app.container().database.editor().saveVersion(
                new com.socialpilot.app.domain.editor.ContentVersion(firstId, briefId, channelId,
                        null, "First text", null, now), null, now);
        Intent intent = new Intent(context, EditorPreviewActivity.class)
                .putExtra(EditorPreviewActivity.BRIEF_ID, briefId)
                .putExtra(EditorPreviewActivity.CHANNEL_ID, channelId);
        try (ActivityScenario<EditorPreviewActivity> activity = ActivityScenario.launch(intent)) {
            await(activity, true);
            activity.onActivity(screen -> ((EditText) screen.findViewById(R.id.editorText))
                    .setText("Unsaved edit of first"));
            String secondId = UUID.randomUUID().toString();
            app.container().database.editor().saveVersion(
                    new com.socialpilot.app.domain.editor.ContentVersion(secondId, briefId, channelId,
                            firstId, "Second text", null, now + 1), firstId, now);
            app.container().database.editor().approve(briefId, channelId, secondId, now + 2);
            activity.recreate();
            await(activity, true);
            activity.onActivity(screen -> {
                assertEquals("Unsaved edit of first", ((EditText) screen.findViewById(R.id.editorText))
                        .getText().toString());
                assertEquals(context.getString(R.string.editor_draft_conflict),
                        ((android.widget.TextView) screen.findViewById(R.id.editorStatus)).getText().toString());
                screen.findViewById(R.id.saveVersion).performClick();
            });
            assertEquals(secondId, app.container().database.editor().link(briefId, channelId).currentVersionId);
            assertEquals(secondId, app.container().database.editor().link(briefId, channelId).approvedVersionId);
            assertEquals(2, app.container().database.editor().history(briefId, channelId).size());
            onView(withId(android.R.id.button2)).inRoot(isDialog()).perform(click()); // Keep editing.
            activity.onActivity(screen -> {
                assertEquals("Unsaved edit of first", ((EditText) screen.findViewById(R.id.editorText))
                        .getText().toString());
                assertTrue(screen.findViewById(R.id.saveVersion).isEnabled());
            });
            onView(withId(R.id.saveVersion)).perform(click());
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click()); // Explicitly apply to v2.
            String thirdId = awaitVersion(app, briefId, channelId, secondId);
            assertEquals(3, app.container().database.editor().history(briefId, channelId).size());
            assertNull(app.container().database.editor().link(briefId, channelId).approvedVersionId);
            assertEquals(secondId, app.container().database.editor().version(thirdId).parentVersionId);
        } finally {
            app.container().database.getOpenHelper().getWritableDatabase().execSQL(
                    "DELETE FROM briefs WHERE briefId = ?", new Object[] {briefId});
        }
    }

    @Test public void repeatedRecreationKeepsIntentionallyEmptyDraft() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SocialPilotApplication app = (SocialPilotApplication) context.getApplicationContext();
        String briefId = UUID.randomUUID().toString();
        String channelId = UUID.randomUUID().toString();
        long now = System.currentTimeMillis();
        app.container().database.briefs().insert(new BriefEntity(briefId, null, "Topic", "Goal",
                "Audience", "Tone", "vi", now, now), Collections.emptyList(),
                Collections.singletonList(new BriefTargetEntity(briefId, channelId, "FACEBOOK")));
        app.container().database.editor().saveVersion(
                new com.socialpilot.app.domain.editor.ContentVersion(UUID.randomUUID().toString(),
                        briefId, channelId, null, "Saved text", null, now), null, now);
        Intent intent = new Intent(context, EditorPreviewActivity.class)
                .putExtra(EditorPreviewActivity.BRIEF_ID, briefId)
                .putExtra(EditorPreviewActivity.CHANNEL_ID, channelId);
        CountDownLatch started = new CountDownLatch(4);
        CountDownLatch release = new CountDownLatch(1);
        List<Future<?>> blockers = new ArrayList<>();
        try (ActivityScenario<EditorPreviewActivity> activity = ActivityScenario.launch(intent)) {
            await(activity, true);
            activity.onActivity(screen -> ((EditText) screen.findViewById(R.id.editorText)).setText(""));
            for (int i = 0; i < 4; i++) blockers.add(app.container().io.submit(() -> {
                started.countDown();
                try { release.await(10, TimeUnit.SECONDS); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            }));
            assertTrue(started.await(5, TimeUnit.SECONDS));
            activity.recreate();
            activity.recreate();
            release.countDown();
            await(activity, true);
            activity.onActivity(screen -> {
                assertEquals("", ((EditText) screen.findViewById(R.id.editorText)).getText().toString());
                assertFalse(screen.findViewById(R.id.saveVersion).isEnabled());
            });
        } finally {
            release.countDown();
            for (Future<?> blocker : blockers) blocker.get(10, TimeUnit.SECONDS);
            app.container().database.getOpenHelper().getWritableDatabase().execSQL(
                    "DELETE FROM briefs WHERE briefId = ?", new Object[] {briefId});
        }
    }

    @Test public void privateImagePreviewBlocksApprovalWhenFileDisappears() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SocialPilotApplication app = (SocialPilotApplication) context.getApplicationContext();
        String briefId = UUID.randomUUID().toString();
        String channelId = UUID.randomUUID().toString();
        long now = System.currentTimeMillis();
        Bitmap sample = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        assertTrue(sample.compress(Bitmap.CompressFormat.PNG, 100, png));
        sample.recycle();
        String imageRef = app.container().imageStore.save(png.toByteArray()).ref;
        app.container().database.briefs().insert(new BriefEntity(briefId, null, "Topic", "Goal",
                "Audience", "Tone", "vi", now, now), Collections.emptyList(),
                Collections.singletonList(new BriefTargetEntity(briefId, channelId, "FACEBOOK")));
        app.container().database.editor().saveVersion(
                new com.socialpilot.app.domain.editor.ContentVersion(UUID.randomUUID().toString(),
                        briefId, channelId, null, "Image caption", imageRef, now), null, now);
        Intent intent = new Intent(context, EditorPreviewActivity.class)
                .putExtra(EditorPreviewActivity.BRIEF_ID, briefId)
                .putExtra(EditorPreviewActivity.CHANNEL_ID, channelId);
        try (ActivityScenario<EditorPreviewActivity> activity = ActivityScenario.launch(intent)) {
            await(activity, true);
            activity.onActivity(screen -> {
                assertEquals(View.VISIBLE, screen.findViewById(R.id.editorImage).getVisibility());
                assertEquals(View.GONE, screen.findViewById(R.id.editorImageStatus).getVisibility());
                assertTrue(screen.findViewById(R.id.approveVersion).isEnabled());
            });
            assertTrue(app.container().imageStore.delete(imageRef));
            activity.recreate();
            await(activity, true);
            activity.onActivity(screen -> {
                assertEquals(View.GONE, screen.findViewById(R.id.editorImage).getVisibility());
                assertEquals(View.VISIBLE, screen.findViewById(R.id.editorImageStatus).getVisibility());
                assertFalse(screen.findViewById(R.id.approveVersion).isEnabled());
            });
        } finally {
            app.container().imageStore.delete(imageRef);
            app.container().database.getOpenHelper().getWritableDatabase().execSQL(
                    "DELETE FROM briefs WHERE briefId = ?", new Object[] {briefId});
        }
    }

    @Test public void rotationBeforeFirstRoomReadShowsPersistedVersion() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SocialPilotApplication app = (SocialPilotApplication) context.getApplicationContext();
        String briefId = UUID.randomUUID().toString();
        String channelId = UUID.randomUUID().toString();
        long now = System.currentTimeMillis();
        app.container().database.briefs().insert(new BriefEntity(briefId, null, "Topic", "Goal",
                "Audience", "Tone", "vi", now, now), Collections.emptyList(),
                Collections.singletonList(new BriefTargetEntity(briefId, channelId, "FACEBOOK")));
        app.container().database.editor().saveVersion(
                new com.socialpilot.app.domain.editor.ContentVersion(UUID.randomUUID().toString(),
                        briefId, channelId, null, "Persisted text", null, now), null, now);
        CountDownLatch started = new CountDownLatch(4);
        CountDownLatch release = new CountDownLatch(1);
        List<Future<?>> blockers = new ArrayList<>();
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var lifecycle = ActivityLifecycleMonitorRegistry.getInstance();
        var initialText = new AtomicReference<String>();
        var initialEnabled = new AtomicReference<Boolean>();
        ActivityLifecycleCallback captureInitialEditor = (screen, stage) -> {
            if (!(screen instanceof EditorPreviewActivity) || stage != Stage.RESUMED
                    || initialEnabled.get() != null) return;
            EditText editor = screen.findViewById(R.id.editorText);
            initialEnabled.set(editor.isEnabled());
            initialText.set(editor.getText().toString());
        };
        instrumentation.runOnMainSync(() -> lifecycle.addLifecycleCallback(captureInitialEditor));
        try {
            for (int i = 0; i < 4; i++) {
                blockers.add(app.container().io.submit(() -> {
                    started.countDown();
                    try { release.await(30, TimeUnit.SECONDS); }
                    catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
                }));
            }
            assertTrue(started.await(5, TimeUnit.SECONDS));
            Intent intent = new Intent(context, EditorPreviewActivity.class)
                    .putExtra(EditorPreviewActivity.BRIEF_ID, briefId)
                    .putExtra(EditorPreviewActivity.CHANNEL_ID, channelId);
            try (ActivityScenario<EditorPreviewActivity> activity = ActivityScenario.launch(intent)) {
                assertEquals(Boolean.FALSE, initialEnabled.get());
                assertEquals("", initialText.get());
                activity.recreate();
                release.countDown();
                await(activity, true);
                activity.onActivity(screen -> {
                    assertEquals("Persisted text", ((EditText) screen.findViewById(R.id.editorText))
                            .getText().toString());
                    assertFalse(screen.findViewById(R.id.saveVersion).isEnabled());
                });
            }
        } finally {
            release.countDown();
            instrumentation.runOnMainSync(() -> lifecycle.removeLifecycleCallback(captureInitialEditor));
            for (Future<?> blocker : blockers) blocker.get(10, TimeUnit.SECONDS);
            app.container().database.getOpenHelper().getWritableDatabase().execSQL(
                    "DELETE FROM briefs WHERE briefId = ?", new Object[] {briefId});
        }
    }

    @Test public void textEditInvalidatesCurrentApprovalAndKeepsHistory() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SocialPilotApplication app = (SocialPilotApplication) context.getApplicationContext();
        String briefId = UUID.randomUUID().toString();
        String channelId = UUID.randomUUID().toString();
        long now = System.currentTimeMillis();
        app.container().database.briefs().insert(new BriefEntity(briefId, null, "Topic", "Goal",
                "Audience", "Tone", "vi", now, now), Collections.emptyList(),
                Collections.singletonList(new BriefTargetEntity(briefId, channelId, "FACEBOOK")));
        Intent intent = new Intent(context, EditorPreviewActivity.class)
                .putExtra(EditorPreviewActivity.BRIEF_ID, briefId)
                .putExtra(EditorPreviewActivity.CHANNEL_ID, channelId);
        try (ActivityScenario<EditorPreviewActivity> activity = ActivityScenario.launch(intent)) {
            await(activity, true);
            activity.onActivity(screen -> {
                ((EditText) screen.findViewById(R.id.editorText)).setText("First text");
                assertTrue(screen.findViewById(R.id.saveVersion).isEnabled());
                assertFalse(screen.findViewById(R.id.approveVersion).isEnabled());
                screen.findViewById(R.id.saveVersion).performClick();
            });
            String firstId = awaitVersion(app, briefId, channelId, null);
            await(activity, true);
            activity.onActivity(screen -> assertTrue(screen.findViewById(R.id.approveVersion).isEnabled()));
            activity.onActivity(screen -> screen.findViewById(R.id.approveVersion).performClick());
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
            awaitApproved(app, briefId, channelId, firstId);
            await(activity, true);
            activity.onActivity(screen -> {
                ((EditText) screen.findViewById(R.id.editorText)).setText("Second text");
                assertFalse(screen.findViewById(R.id.approveVersion).isEnabled());
            });
            activity.recreate();
            await(activity, true);
            activity.onActivity(screen -> {
                assertEquals("Second text", ((EditText) screen.findViewById(R.id.editorText))
                        .getText().toString());
                assertFalse(screen.findViewById(R.id.approveVersion).isEnabled());
                screen.findViewById(R.id.saveVersion).performClick();
            });
            String secondId = awaitVersion(app, briefId, channelId, firstId);
            BriefTargetEntity target = app.container().database.editor().link(briefId, channelId);
            assertNull(target.approvedVersionId);
            assertEquals(secondId, target.currentVersionId);
            assertEquals(1, app.container().database.editor().approvalCount(firstId));
            assertEquals(2, app.container().database.editor().history(briefId, channelId).size());
            assertEquals("Second text", app.container().database.editor().version(secondId).text);
            try {
                app.container().database.editor().requireEnqueueable(briefId, channelId, secondId);
                throw new AssertionError("Unapproved version admitted");
            } catch (IllegalStateException expected) { /* Approval must be repeated for the edit. */ }
        } finally {
            app.container().database.getOpenHelper().getWritableDatabase().execSQL(
                    "DELETE FROM briefs WHERE briefId = ?", new Object[] {briefId});
        }
    }

    private static void await(ActivityScenario<EditorPreviewActivity> activity,
            boolean enabled) throws InterruptedException {
        boolean[] ready = new boolean[1];
        for (int i = 0; i < 100; i++) {
            activity.onActivity(screen -> ready[0] = screen.findViewById(R.id.editorText)
                    .isEnabled() == enabled);
            if (ready[0]) return;
            Thread.sleep(25);
        }
        throw new AssertionError("Editor did not become ready");
    }

    private static void awaitImageWarning(ActivityScenario<EditorPreviewActivity> activity)
            throws InterruptedException {
        boolean[] visible = new boolean[1];
        for (int i = 0; i < 100; i++) {
            activity.onActivity(screen -> visible[0] = screen.findViewById(R.id.editorImageStatus)
                    .getVisibility() == View.VISIBLE);
            if (visible[0]) return;
            Thread.sleep(25);
        }
        throw new AssertionError("Missing image warning did not appear");
    }

    private static String awaitVersion(SocialPilotApplication app, String briefId,
            String channelId, String previous) throws InterruptedException {
        for (int i = 0; i < 100; i++) {
            BriefTargetEntity target = app.container().database.editor().link(briefId, channelId);
            assertNotNull(target);
            if (target.currentVersionId != null && !target.currentVersionId.equals(previous))
                return target.currentVersionId;
            Thread.sleep(25);
        }
        throw new AssertionError("Version was not saved");
    }

    private static void awaitApproved(SocialPilotApplication app, String briefId,
            String channelId, String versionId) throws InterruptedException {
        for (int i = 0; i < 100; i++) {
            if (versionId.equals(app.container().database.editor()
                    .link(briefId, channelId).approvedVersionId)) return;
            Thread.sleep(25);
        }
        throw new AssertionError("Version was not approved");
    }
}
