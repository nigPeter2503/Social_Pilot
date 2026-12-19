package com.socialpilot.app.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
import android.widget.Button;
import android.widget.LinearLayout;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.BriefTargetEntity;
import com.socialpilot.app.data.local.ContentVersionEntity;
import com.socialpilot.app.domain.editor.ContentVersion;
import java.util.List;
import java.util.UUID;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public final class EditorHistoryInstrumentedTest {
    @Test public void missingSourceImageDoesNotReplaceApprovedCurrentVersion() throws Exception {
        missingImage(false, 0);
    }

    @Test public void imageRemovedDuringConfirmationDoesNotInvalidateCurrentApproval() throws Exception {
        missingImage(true, 0);
    }

    @Test public void emptyImageDuringConfirmationKeepsApprovedCurrentVersion() throws Exception {
        missingImage(true, 1);
    }

    @Test public void corruptImageDuringConfirmationKeepsApprovedCurrentVersion() throws Exception {
        missingImage(true, 2);
    }

    private void missingImage(boolean removeWhileDialogOpen, int corruption) throws Exception {
        SocialPilotApplication app = (SocialPilotApplication) InstrumentationRegistry
                .getInstrumentation().getTargetContext().getApplicationContext();
        AppDatabase db = app.container().database;
        String brief = UUID.randomUUID().toString(), channel = UUID.randomUUID().toString();
        String first = UUID.randomUUID().toString(), second = UUID.randomUUID().toString();
        byte[] png = validPng();
        String oldImage = app.container().imageStore.save(png).ref;
        String currentImage = app.container().imageStore.save(png).ref;
        long now = System.currentTimeMillis();
        db.briefs().insert(new com.socialpilot.app.data.local.BriefEntity(brief, null, "Image history",
                "Goal", "Audience", "Tone", "vi", now, now), java.util.Collections.emptyList(),
                java.util.Collections.singletonList(new BriefTargetEntity(brief, channel, "FACEBOOK")));
        try {
            db.editor().saveVersion(new ContentVersion(first, brief, channel, null, "Old", oldImage, now), null, now);
            db.editor().saveVersion(new ContentVersion(second, brief, channel, first, "Current", currentImage, now + 1), first, now);
            db.editor().approve(brief, channel, second, now + 2);
            if (!removeWhileDialogOpen) app.container().imageStore.delete(oldImage);
            try (ActivityScenario<EditorHistoryActivity> activity = ActivityScenario.launch(
                    new Intent(app, EditorHistoryActivity.class).putExtra(EditorHistoryActivity.BRIEF_ID, brief)
                            .putExtra(EditorHistoryActivity.CHANNEL_ID, channel))) {
                Button[] button = {null};
                for (int i = 0; i < 200 && button[0] == null; i++) {
                    activity.onActivity(screen -> button[0] = findRestore(screen, first));
                    if (button[0] == null) Thread.sleep(20);
                }
                assertNotNull(button[0]);
                if (removeWhileDialogOpen) {
                    activity.onActivity(screen -> assertTrue(findRestore(screen, first).performClick()));
                    if (corruption == 0) app.container().imageStore.delete(oldImage);
                    else try (java.io.FileOutputStream output = new java.io.FileOutputStream(
                            app.container().imageStore.file(oldImage))) {
                        if (corruption == 2) output.write(new byte[] { (byte) 137, 80, 78, 71, 13, 10, 26, 10, 1, 2 });
                    }
                    onView(withText(R.string.history_restore)).inRoot(isDialog()).perform(click());
                    java.lang.reflect.Field saving = EditorHistoryActivity.class.getDeclaredField("restoring");
                    saving.setAccessible(true);
                    boolean[] blocked = {false};
                    for (int i = 0; i < 200 && !blocked[0]; i++) {
                        activity.onActivity(screen -> {
                            Button restore = findRestore(screen, first);
                            try { blocked[0] = !saving.getBoolean(screen) && restore != null && (corruption == 0 ? !restore.isEnabled()
                                    : screen.findViewById(R.id.historyEntries).isEnabled()); }
                            catch (IllegalAccessException error) { throw new AssertionError(error); }
                        });
                        if (!blocked[0]) Thread.sleep(20);
                    }
                    assertTrue(blocked[0]);
                } else activity.onActivity(screen -> org.junit.Assert.assertFalse(findRestore(screen, first).isEnabled()));
                assertEquals(2, db.editor().history(brief, channel).size());
                assertEquals(second, db.editor().link(brief, channel).currentVersionId);
                assertEquals(second, db.editor().link(brief, channel).approvedVersionId);
                assertNotNull(app.container().imageStore.file(currentImage));
            }
        } finally {
            db.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM briefs WHERE briefId = ?", new Object[]{brief});
            app.container().imageStore.delete(oldImage); app.container().imageStore.delete(currentImage);
        }
    }
    @Test public void restoreFromHistoryKeepsOldVersionsAndImageWithoutApproval()
            throws Exception {
        restoreSharedImage(false);
    }
    @Test public void restoreFacebookCaptionKeepsOuterWhitespaceAndSharedImage() throws Exception {
        restoreSharedImage(true);
    }
    private void restoreSharedImage(boolean whitespace) throws Exception {
        SocialPilotApplication app = (SocialPilotApplication) InstrumentationRegistry
                .getInstrumentation().getTargetContext().getApplicationContext();
        AppDatabase db = app.container().database;
        String briefId = UUID.randomUUID().toString();
        String channelId = UUID.randomUUID().toString();
        String first = UUID.randomUUID().toString();
        String second = UUID.randomUUID().toString();
        String firstText = whitespace ? "  First text\n  " : "First text";
        byte[] png = validPng();
        String imageRef = app.container().imageStore.save(png).ref;
        long revision = System.currentTimeMillis();
        db.getOpenHelper().getWritableDatabase().execSQL(
                "INSERT INTO briefs (briefId,legacyDraftId,topic,goal,audience,tone,"
                        + "contentLanguage,createdAt,updatedAt) VALUES (?,NULL,?,?,?,?,?,?,?)",
                new Object[] {briefId, "History topic", "Goal", "Audience", "Tone", "vi",
                        revision, revision});
        db.getOpenHelper().getWritableDatabase().execSQL(
                "INSERT INTO brief_targets (briefId,channelId,platform,currentVersionId,"
                        + "approvedVersionId) VALUES (?,?,'FACEBOOK',NULL,NULL)",
                new Object[] {briefId, channelId});
        try {
            db.editor().saveVersion(new ContentVersion(first, briefId, channelId, null,
                    firstText, imageRef, revision + 1), null, revision);
            db.editor().saveVersion(new ContentVersion(second, briefId, channelId, first,
                    "Second text", imageRef, revision + 2), first, revision);
            db.editor().approve(briefId, channelId, second, revision + 3);
            Intent open = new Intent(app, EditorHistoryActivity.class)
                    .putExtra(EditorHistoryActivity.BRIEF_ID, briefId)
                    .putExtra(EditorHistoryActivity.CHANNEL_ID, channelId);
            try (ActivityScenario<EditorHistoryActivity> activity = ActivityScenario.launch(open)) {
                Button[] restore = new Button[1];
                for (int attempt = 0; attempt < 100 && restore[0] == null; attempt++) {
                    activity.onActivity(screen -> restore[0] = findRestore(screen, first));
                    if (restore[0] == null) Thread.sleep(20);
                }
                assertNotNull(restore[0]);
                activity.onActivity(screen -> assertTrue(findRestore(screen, first).performClick()));
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                onView(withText(R.string.history_restore)).inRoot(isDialog()).perform(click());
                for (int attempt = 0; attempt < 100 && db.editor().history(briefId, channelId)
                        .size() < 3; attempt++) Thread.sleep(20);
                List<ContentVersionEntity> versions = db.editor().history(briefId, channelId);
                assertEquals(3, versions.size());
                BriefTargetEntity target = db.editor().link(briefId, channelId);
                assertNotEquals(second, target.currentVersionId);
                assertNull(target.approvedVersionId);
                ContentVersionEntity restored = db.editor().version(target.currentVersionId);
                assertEquals(first, restored.parentVersionId);
                assertEquals(firstText, restored.text);
                assertEquals(imageRef, restored.imageReference);
                assertNotNull(app.container().imageStore.file(restored.imageReference));
                assertEquals(1, db.editor().approvalCount(second));
                assertThrows(IllegalStateException.class, () -> db.editor()
                        .requireEnqueueable(briefId, channelId, target.currentVersionId));
                activity.recreate();
                assertEquals(3, db.editor().history(briefId, channelId).size());
                boolean found = false;
                for (var version : db.editor().history(briefId, channelId)) found |= version.versionId.equals(first);
                assertTrue(found);
            }
        } finally {
            db.getOpenHelper().getWritableDatabase().execSQL(
                    "DELETE FROM briefs WHERE briefId = ?", new Object[] {briefId});
            app.container().imageStore.delete(imageRef);
        }
    }

    private static byte[] validPng() {
        android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(2, 2,
                android.graphics.Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(android.graphics.Color.BLUE);
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output));
        bitmap.recycle();
        return output.toByteArray();
    }

    private static Button findRestore(EditorHistoryActivity screen, String versionId) {
        LinearLayout entries = screen.findViewById(R.id.historyEntries);
        for (int index = 0; index < entries.getChildCount(); index++) {
            if (entries.getChildAt(index) instanceof Button) {
                Button button = (Button) entries.getChildAt(index);
                if (screen.getString(R.string.history_restore).contentEquals(button.getText())
                        && button.getContentDescription() != null
                        && button.getContentDescription().toString().contains(versionId)) return button;
            }
        }
        return null;
    }
}
