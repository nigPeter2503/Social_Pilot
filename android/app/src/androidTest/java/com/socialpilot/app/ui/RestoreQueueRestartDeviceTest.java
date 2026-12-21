package com.socialpilot.app.ui;

import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import android.content.Intent;
import android.content.Context;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.EditText;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.local.*;
import com.socialpilot.app.domain.editor.ContentVersion;
import com.socialpilot.app.domain.contract.social.PublishRequest;
import java.util.*;
import org.junit.Test;

/** Two explicit phases on an offline private QA installation, with a real process stop between them. */
public final class RestoreQueueRestartDeviceTest {
    private Context context() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        org.junit.Assume.assumeTrue("Private QA only", context.getPackageName().equals("com.socialpilot.app.sp040qa")
                || context.getPackageName().equals("com.socialpilot.app.sp047qa"));
        assertFalse("Disable AVD Wi-Fi and mobile data before either phase", com.socialpilot.app.core.NetworkStatus.of(context).isOnline());
        return context;
    }
    @Test public void restoreRequiresNewApprovalBeforeQueueAdmission() throws Exception {
        org.junit.Assume.assumeTrue("Seed phase required", "seed".equals(InstrumentationRegistry.getArguments().getString("sp040Phase")));
        Context context = context(); var app = ((SocialPilotApplication) context.getApplicationContext()).container();
        var channel = app.channels.save(new com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse(
                UUID.randomUUID().toString(), "FACEBOOK", "QA-" + UUID.randomUUID(), "PAGE", "MO_PHONG restore",
                "QA-fixture-not-real-token", null, "bearer", null));
        String brief = UUID.randomUUID().toString(), first = UUID.randomUUID().toString(), second = UUID.randomUUID().toString();
        android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(2, 2, android.graphics.Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(android.graphics.Color.BLUE); java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bytes)); bitmap.recycle();
        String image = app.imageStore.save(bytes.toByteArray()).ref;
        long now = System.currentTimeMillis();
        app.database.briefs().insert(new BriefEntity(brief, null, "SP040 offline queue", "Goal", "Audience", "Tone", "vi", now, now),
                Collections.emptyList(), Collections.singletonList(new BriefTargetEntity(brief, channel.info.channelId, "FACEBOOK")));
        app.database.editor().saveVersion(new ContentVersion(first, brief, channel.info.channelId, null, "Original", image, now), null, now);
        app.database.editor().saveVersion(new ContentVersion(second, brief, channel.info.channelId, first, "Current", image, now + 1), first, now);
        app.database.editor().approve(brief, channel.info.channelId, second, now + 2);
        try (ActivityScenario<EditorHistoryActivity> screen = ActivityScenario.launch(new Intent(context, EditorHistoryActivity.class)
                .putExtra(EditorHistoryActivity.BRIEF_ID, brief).putExtra(EditorHistoryActivity.CHANNEL_ID, channel.info.channelId))) {
            Button[] restore = {null};
            for (int i = 0; i < 200 && restore[0] == null; i++) {
                screen.onActivity(activity -> {
                    LinearLayout entries = activity.findViewById(R.id.historyEntries);
                    for (int index = 0; index < entries.getChildCount(); index++) {
                        var view = entries.getChildAt(index);
                        if (view instanceof Button && view.getContentDescription() != null
                                && view.getContentDescription().toString().contains(first)
                                && activity.getString(R.string.history_restore).contentEquals(((Button) view).getText())) restore[0] = (Button) view;
                    }
                });
                if (restore[0] == null) Thread.sleep(20);
            }
            assertNotNull(restore[0]);
            onView(androidx.test.espresso.matcher.ViewMatchers.withContentDescription(
                    context.getString(R.string.history_view_image) + " " + first)).perform(click());
            onView(withText(android.R.string.ok)).inRoot(isDialog()).perform(click());
            screen.onActivity(activity -> restore[0].performClick());
            if ("true".equals(InstrumentationRegistry.getArguments().getString("sp040Capture"))) {
                var instrumentation = InstrumentationRegistry.getInstrumentation();
                instrumentation.waitForIdleSync();
                var screenshot = instrumentation.getUiAutomation().takeScreenshot();
                assertNotNull(screenshot);
                try (var output = new java.io.FileOutputStream(
                        new java.io.File(context.getExternalFilesDir(null), "sp040-restore.png"))) {
                    assertTrue(screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output));
                } finally {
                    screenshot.recycle();
                }
            }
            onView(withText(R.string.history_restore)).inRoot(isDialog()).perform(click());
            for (int i = 0; i < 200 && app.database.editor().history(brief, channel.info.channelId).size() != 3; i++) Thread.sleep(20);
        }
        var restored = app.database.editor().link(brief, channel.info.channelId);
        assertEquals(3, app.database.editor().history(brief, channel.info.channelId).size());
        assertNotEquals(second, restored.currentVersionId); assertNull(restored.approvedVersionId);
        assertNotNull(app.imageStore.file(image));
        var rejected = app.database.publishJobs().admit(new PublishRequest(UUID.randomUUID().toString(), channel.info.channelId,
                channel.scope.connectionRevision, restored.currentVersionId), System.currentTimeMillis());
        assertEquals(PublishJobDao.Decision.APPROVAL_REQUIRED, rejected.decision); assertNull(rejected.jobId);
        try (ActivityScenario<EditorPreviewActivity> screen = ActivityScenario.launch(new Intent(context, EditorPreviewActivity.class)
                .putExtra(EditorPreviewActivity.BRIEF_ID, brief).putExtra(EditorPreviewActivity.CHANNEL_ID, channel.info.channelId))) {
            boolean[] ready = {false};
            for (int i = 0; i < 200 && !ready[0]; i++) {
                screen.onActivity(activity -> ready[0] = activity.findViewById(R.id.approveVersion).isEnabled()
                        && "Original".equals(((EditText) activity.findViewById(R.id.editorText)).getText().toString()));
                if (!ready[0]) Thread.sleep(20);
            }
            assertTrue(ready[0]); screen.onActivity(activity -> activity.findViewById(R.id.approveVersion).performClick());
            onView(withText(R.string.editor_approve_button)).inRoot(isDialog()).perform(click());
            for (int i = 0; i < 200 && app.database.editor().link(brief, channel.info.channelId).approvedVersionId == null; i++) Thread.sleep(20);
        }
        assertEquals(restored.currentVersionId, app.database.editor().link(brief, channel.info.channelId).approvedVersionId);
        PublishRequest request = new PublishRequest(UUID.randomUUID().toString(), channel.info.channelId,
                channel.scope.connectionRevision, restored.currentVersionId);
        var admitted = app.database.publishJobs().admit(request, System.currentTimeMillis());
        assertEquals(PublishJobDao.Decision.CREATED, admitted.decision);
        assertEquals(admitted.jobId, app.database.publishJobs().admit(request, System.currentTimeMillis()).jobId);
        assertEquals(restored.currentVersionId, app.database.publishJobs().job(admitted.jobId).approvedVersionId);
        assertTrue(context.getSharedPreferences("sp040-restart-qa", 0).edit().putString("brief", brief)
                .putString("channel", channel.info.channelId).putString("image", image)
                .putString("version", restored.currentVersionId).putString("job", admitted.jobId).commit());
    }
    @Test public void offlineRestartPreservesHistoryApprovalImageAndQueuedVersion() {
        org.junit.Assume.assumeTrue("Verify phase required", "verify".equals(InstrumentationRegistry.getArguments().getString("sp040Phase")));
        Context context = context(); var app = ((SocialPilotApplication) context.getApplicationContext()).container();
        var preferences = context.getSharedPreferences("sp040-restart-qa", 0);
        String brief = preferences.getString("brief", null), channel = preferences.getString("channel", null);
        String version = preferences.getString("version", null), image = preferences.getString("image", null), job = preferences.getString("job", null);
        assertNotNull(brief); assertNotNull(job);
        try {
            assertEquals(3, app.database.editor().history(brief, channel).size());
            assertEquals(version, app.database.editor().link(brief, channel).currentVersionId);
            assertEquals(version, app.database.editor().link(brief, channel).approvedVersionId);
            assertEquals("vi", app.database.briefs().snapshot(brief).brief.contentLanguage);
            assertEquals("Original", app.database.editor().version(version).text); assertNotNull(app.imageStore.file(image));
            var queued = app.database.publishJobs().job(job);
            assertEquals(version, queued.approvedVersionId); assertEquals("QUEUED", queued.state); assertNull(queued.dispatchId);
        } finally {
            try { androidx.work.WorkManager.getInstance(context).cancelUniqueWork("sp026-publish-" + job).getResult().get(); }
            catch (Exception error) { throw new AssertionError(error); }
            app.database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM publish_jobs WHERE jobId=?", new Object[]{job});
            var connection = app.channels.find(channel); if (connection != null) app.channels.disconnect(connection.scope);
            app.database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM briefs WHERE briefId=?", new Object[]{brief});
            app.imageStore.delete(image); preferences.edit().clear().commit();
        }
    }
}
