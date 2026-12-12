package com.socialpilot.app.ui;

import static org.junit.Assert.*;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.local.AppDatabase;
import java.util.UUID;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Cross-process test APK → Android chooser → real app. No keys or provider calls. */
@RunWith(AndroidJUnit4.class)
public final class ExternalShareDeviceTest {
    private static final String PUBLIC = "https://en.wikipedia.org/wiki/Java_(programming_language)";

    @Test public void externalChooserSavesExactPublicSource() throws Exception { exercise(false, null); }
    @Test public void cancellingExternalShareCreatesNoBriefOrPublishJob() throws Exception { exercise(true, null); }
    @Test public void blockedPublicPageStillAllowsManualBrief() throws Exception {
        String url = InstrumentationRegistry.getArguments().getString("sp037LiveUrl");
        org.junit.Assume.assumeTrue("Explicit public URL required for live metadata test", url != null);
        exercise(false, url);
    }

    private void exercise(boolean cancel, String liveUrl) throws Exception {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Context context = instrumentation.getTargetContext();
        AppDatabase db = ((SocialPilotApplication) context.getApplicationContext()).container().database;
        String topic = "External share " + UUID.randomUUID();
        String url = liveUrl == null ? PUBLIC : liveUrl;
        long briefs = count(db, "briefs"), jobs = count(db, "publish_jobs");
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(MainActivity.class.getName(), null, false);
        MainActivity screen = null;
        try {
            Context source = instrumentation.getContext();
            source.startActivity(new Intent().setClassName(source.getPackageName(), "com.socialpilot.fixtures.ShareSourceActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    .putExtra("publicUrl", url));
            boolean selected = false;
            for (int i = 0; i < 100 && !selected; i++) {
                AccessibilityNodeInfo root = instrumentation.getUiAutomation().getRootInActiveWindow();
                if (root != null) for (AccessibilityNodeInfo label : root.findAccessibilityNodeInfosByText("SocialPilot")) {
                    AccessibilityNodeInfo action = label;
                    while (action != null && !action.isClickable()) action = action.getParent();
                    if (action != null && action.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { selected = true; break; }
                }
                if (!selected) Thread.sleep(100);
            }
            assertTrue("SocialPilot must be discoverable in Android Sharesheet", selected);
            screen = (MainActivity) monitor.waitForActivityWithTimeout(10_000);
            assertNotNull(screen);
            MainActivity current = screen;
            instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(() -> {
                assertEquals(url, ((EditText) current.findViewById(R.id.sourceInput)).getText().toString());
                assertEquals(android.view.View.VISIBLE, current.findViewById(R.id.briefPanel).getVisibility());
            });
            Thread.sleep(1_000); // Give the evidence clip a readable frame.
            assertEquals(briefs, count(db, "briefs"));
            assertEquals(jobs, count(db, "publish_jobs"));
            if (cancel) {
                instrumentation.runOnMainSync(current::finish);
                assertEquals(briefs, count(db, "briefs"));
                assertEquals(jobs, count(db, "publish_jobs"));
                return;
            }
            if (liveUrl != null) {
                instrumentation.runOnMainSync(() -> current.findViewById(R.id.inspectSourceButton).performClick());
                boolean[] blocked = {false};
                for (int i = 0; i < 160 && !blocked[0]; i++) {
                    instrumentation.runOnMainSync(() -> blocked[0] = ((TextView) current.findViewById(R.id.sourceImportStatus))
                            .getText().toString().contains(current.getString(R.string.source_reason_login)));
                    if (!blocked[0]) Thread.sleep(100);
                }
                assertTrue("Live page must report login/access restriction", blocked[0]);
                Thread.sleep(1_000);
            }
            instrumentation.runOnMainSync(() -> {
                ((EditText) current.findViewById(R.id.topicInput)).setText(topic);
                ((EditText) current.findViewById(R.id.goalInput)).setText("Goal");
                ((EditText) current.findViewById(R.id.audienceInput)).setText("Audience");
                ((EditText) current.findViewById(R.id.toneInput)).setText("Tone");
            });
            Thread.sleep(1_000);
            instrumentation.runOnMainSync(() -> current.findViewById(R.id.saveButton).performClick());
            for (int i = 0; i < 100 && db.briefs().countByTopic(topic) == 0; i++) Thread.sleep(50);
            assertEquals(1, db.briefs().countByTopic(topic));
            try (Cursor saved = db.getOpenHelper().getReadableDatabase().query(
                    "SELECT s.value FROM brief_sources s JOIN briefs b ON b.briefId=s.briefId WHERE b.topic=?", new Object[]{topic})) {
                assertTrue(saved.moveToFirst()); assertEquals(url, saved.getString(0)); assertFalse(saved.moveToNext());
            }
            assertEquals(jobs, count(db, "publish_jobs"));
        } finally {
            MainActivity current = screen;
            if (current != null) instrumentation.runOnMainSync(current::finish);
            instrumentation.removeMonitor(monitor);
            db.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM briefs WHERE topic=?", new Object[]{topic});
        }
    }

    private static long count(AppDatabase db, String table) {
        try (Cursor row = db.getOpenHelper().getReadableDatabase().query("SELECT COUNT(*) FROM " + table)) {
            row.moveToFirst(); return row.getLong(0);
        }
    }
}
