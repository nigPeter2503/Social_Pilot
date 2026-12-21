package com.socialpilot.app.ui;

import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import android.content.Intent;
import android.widget.EditText;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.local.BriefEntity;
import com.socialpilot.app.data.local.BriefTargetEntity;
import com.socialpilot.app.data.repository.PreviewImageInspector;
import com.socialpilot.app.domain.editor.ContentVersion;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Collections;
import java.util.UUID;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public final class EditorPublicationProfileDeviceTest {
    @Test public void instagramSp032PngCanBeApprovedAndPreviouslyApprovedPngStillOpensUrlForm() throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        byte[] png;
        try (var input = instrumentation.getContext().getAssets().open("sp036/instagram-draft.png");
                var output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096]; int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer,0,read);
            png = output.toByteArray();
        }
        for (boolean previouslyApproved : new boolean[]{false,true}) {
            try (Fixture f = new Fixture("INSTAGRAM", "Instagram draft", png)) {
                if (previouslyApproved) f.app.container().database.editor().approve(f.brief,f.channel,f.version,System.currentTimeMillis());
                var monitor = instrumentation.addMonitor(MainActivity.class.getName(),null,false);
                try (var activity = f.open()) {
                    awaitLoaded(activity,"Instagram draft");
                    if (!previouslyApproved) {
                        activity.onActivity(screen -> {
                            assertTrue(screen.findViewById(R.id.approveVersion).isEnabled());
                            screen.findViewById(R.id.approveVersion).performClick();
                        });
                        onView(withText(R.string.editor_approve_button)).inRoot(isDialog()).perform(click());
                    }
                    boolean[] ready = {false};
                    for (int i=0;i<200&&!ready[0];i++) {
                        activity.onActivity(screen -> ready[0] = screen.findViewById(R.id.publishVersion).isShown()
                                && screen.findViewById(R.id.publishVersion).isEnabled());
                        if (!ready[0]) Thread.sleep(25);
                    }
                    assertTrue("Local PNG must not block the separate URL form",ready[0]);
                    assertEquals(f.version,f.app.container().database.editor().link(f.brief,f.channel).approvedVersionId);
                    activity.onActivity(screen -> screen.findViewById(R.id.publishVersion).performClick());
                    MainActivity form = (MainActivity)monitor.waitForActivityWithTimeout(5000);
                    assertNotNull(form);
                    instrumentation.runOnMainSync(() -> {
                        try {
                            assertEquals("",((EditText)form.findViewById(R.id.instagramImageUrl)).getText().toString());
                            assertFalse(form.findViewById(R.id.instagramApprove).isEnabled());
                            assertFalse(form.findViewById(R.id.instagramPublish).isEnabled());
                        } finally { form.finish(); }
                    });
                } finally { instrumentation.removeMonitor(monitor); }
            }
        }
    }
    @Test public void overlongFacebookDraftIsSavedExactlyButCannotBeApproved() throws Exception {
        try (Fixture f = new Fixture("FACEBOOK", "Original", null);
                ActivityScenario<EditorPreviewActivity> activity = f.open()) {
            awaitLoaded(activity, "Original");
            String overlong = "📸".repeat(2201);
            activity.onActivity(screen -> {
                ((EditText) screen.findViewById(R.id.editorText)).setText(overlong);
                assertTrue(screen.findViewById(R.id.saveVersion).isEnabled());
                screen.findViewById(R.id.saveVersion).performClick();
            });
            awaitVersion(f, overlong);
            awaitLoaded(activity, overlong);
            activity.onActivity(screen -> {
                assertFalse(screen.findViewById(R.id.approveVersion).isEnabled());
                assertFalse(screen.findViewById(R.id.publishVersion).isEnabled());
                assertTrue(((TextView) screen.findViewById(R.id.editorCount)).getText().toString().contains("2201"));
            });
            assertNull(f.app.container().database.editor().link(f.brief, f.channel).approvedVersionId);
        }
    }

    @Test public void facebookSavedDraftKeepsOuterWhitespace() throws Exception {
        try (Fixture f = new Fixture("FACEBOOK", "Original", null);
                ActivityScenario<EditorPreviewActivity> activity = f.open()) {
            awaitLoaded(activity, "Original");
            String caption = "  Caption 📸\nLine 2  ";
            activity.onActivity(screen -> {
                ((EditText) screen.findViewById(R.id.editorText)).setText(caption);
                screen.findViewById(R.id.saveVersion).performClick();
            });
            awaitVersion(f, caption);
        }
    }

    @Test public void instagramPreviewAndSavedCaptionUseTrimmedPayload() throws Exception {
        try (Fixture f = new Fixture("INSTAGRAM", "  Hello 📸\nLine 2  ", null);
                ActivityScenario<EditorPreviewActivity> activity = f.open()) {
            awaitLoaded(activity, "  Hello 📸\nLine 2  ");
            activity.onActivity(screen -> {
                assertEquals("Hello 📸\nLine 2", ((TextView) screen.findViewById(R.id.editorPreview)).getText().toString());
                assertFalse(screen.findViewById(R.id.approveVersion).isEnabled());
                screen.findViewById(R.id.saveVersion).performClick();
            });
            awaitVersion(f, "Hello 📸\nLine 2");
        }
    }

    @Test public void facebookKeepsWhitespaceAndApprovedJpegFixtureMatchesHandoff() throws Exception {
        imageFixture("jpg", 5050, "image/jpeg", "af29d1b6271ce443646b47ca9bb00894c3c19dc992def9d8fe65d325d2e2aa6a");
    }

    @Test public void approvedPngFixtureMatchesHandoff() throws Exception {
        imageFixture("png", 3156, "image/png", "f0bf94e598b8941b9461ed8438aae8709932cde903f6c5573ee660cf1a23a15f");
    }

    private void imageFixture(String ext, long bytes, String mime, String hash) throws Exception {
        String caption = "Ảnh đã duyệt 📸\nDòng 2 & dấu +";
        byte[] image = asset(ext);
        try (Fixture f = new Fixture("FACEBOOK", caption, image);
                ActivityScenario<EditorPreviewActivity> activity = f.open()) {
            PreviewImageInspector.Image inspected = PreviewImageInspector.inspect(f.app.container().imageStore.file(f.image));
            assertNotNull(inspected); assertEquals(bytes, inspected.bytes); assertEquals(mime, inspected.mime);
            assertEquals(hash, inspected.sha256); assertEquals(512, inspected.width); assertEquals(512, inspected.height);
            inspected.bitmap.recycle();
            awaitLoaded(activity, caption);
            activity.onActivity(screen -> screen.findViewById(R.id.editorPreviewMode).performClick());
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            android.graphics.Bitmap screenshot = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
            java.io.File evidenceFile = new java.io.File(f.app.getExternalFilesDir(null), "sp036-preview-" + ext + ".png");
            try (java.io.FileOutputStream output = new java.io.FileOutputStream(evidenceFile)) {
                assertTrue(screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output));
            }
            screenshot.recycle();
            activity.onActivity(screen -> {
                assertEquals(caption, ((TextView) screen.findViewById(R.id.editorPreview)).getText().toString());
                assertTrue(screen.findViewById(R.id.approveVersion).isEnabled());
                screen.findViewById(R.id.approveVersion).performClick();
            });
            onView(withText(R.string.editor_approve_button)).inRoot(isDialog()).perform(click());
            for (int i = 0; i < 200 && f.app.container().database.editor().link(f.brief, f.channel).approvedVersionId == null; i++) Thread.sleep(20);
            assertEquals(f.version, f.app.container().database.editor().link(f.brief, f.channel).approvedVersionId);
            assertEquals(caption, f.app.container().database.editor().version(f.version).text);
            android.os.Bundle evidence = new android.os.Bundle();
            evidence.putString("approvedVersionId", f.version); evidence.putString("briefId", f.brief);
            evidence.putString("channelId", f.channel); evidence.putString("mime", mime); evidence.putString("sha256", hash);
            evidence.putLong("bytes", bytes);
            evidence.putString("locale", f.app.getResources().getConfiguration().locale.toLanguageTag());
            evidence.putString("previewScreenshot", evidenceFile.getAbsolutePath());
            InstrumentationRegistry.getInstrumentation().sendStatus(2, evidence);
        }
    }

    @Test public void changedBytesDuringApprovalDialogDoNotApproveOldPreview() throws Exception {
        try (Fixture f = new Fixture("FACEBOOK", "Caption", asset("jpg"));
                ActivityScenario<EditorPreviewActivity> activity = f.open()) {
            awaitLoaded(activity, "Caption");
            activity.onActivity(screen -> screen.findViewById(R.id.approveVersion).performClick());
            try (java.io.FileOutputStream output = new java.io.FileOutputStream(f.app.container().imageStore.file(f.image))) {
                output.write(asset("png"));
            }
            onView(withText(R.string.editor_approve_button)).inRoot(isDialog()).perform(click());
            boolean[] rejected = {false};
            for (int i = 0; i < 200 && !rejected[0]; i++) {
                activity.onActivity(screen -> rejected[0] = screen.findViewById(R.id.editorImage).getVisibility() == android.view.View.GONE
                        && !screen.findViewById(R.id.approveVersion).isEnabled());
                if (!rejected[0]) Thread.sleep(20);
            }
            assertTrue(rejected[0]);
            assertNull(f.app.container().database.editor().link(f.brief, f.channel).approvedVersionId);
        }
    }

    private static byte[] asset(String extension) throws Exception {
        try (InputStream input = InstrumentationRegistry.getInstrumentation().getContext().getAssets()
                .open("sp036/approved." + extension); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192]; int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            return output.toByteArray();
        }
    }

    private static void awaitVersion(Fixture f, String text) throws Exception {
        for (int i = 0; i < 200; i++) {
            String id = f.app.container().database.editor().link(f.brief, f.channel).currentVersionId;
            if (!f.version.equals(id) && text.equals(f.app.container().database.editor().version(id).text)) return;
            Thread.sleep(20);
        }
        fail("New caption version was not saved");
    }

    private static void awaitLoaded(ActivityScenario<EditorPreviewActivity> activity, String text) throws Exception {
        boolean[] ready = {false};
        for (int i = 0; i < 200 && !ready[0]; i++) {
            activity.onActivity(screen -> ready[0] = text.equals(((EditText) screen.findViewById(R.id.editorText)).getText().toString())
                    && screen.findViewById(R.id.editorText).isEnabled());
            if (!ready[0]) Thread.sleep(20);
        }
        assertTrue(ready[0]);
    }

    private static final class Fixture implements AutoCloseable {
        final SocialPilotApplication app = (SocialPilotApplication) InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getApplicationContext();
        final String brief = UUID.randomUUID().toString(), channel = UUID.randomUUID().toString(), version = UUID.randomUUID().toString();
        final String image;
        Fixture(String platform, String text, byte[] bytes) throws Exception {
            image = bytes == null ? null : app.container().imageStore.save(bytes).ref;
            long now = System.currentTimeMillis();
            app.container().database.briefs().insert(new BriefEntity(brief, null, "SP036 profile", "Goal", "Audience", "Tone", "vi", now, now),
                    Collections.emptyList(), Collections.singletonList(new BriefTargetEntity(brief, channel, platform)));
            app.container().database.editor().saveVersion(new ContentVersion(version, brief, channel, null, text, image, now), null, now);
        }
        ActivityScenario<EditorPreviewActivity> open() {
            return ActivityScenario.launch(new Intent(app, EditorPreviewActivity.class)
                    .putExtra(EditorPreviewActivity.BRIEF_ID, brief).putExtra(EditorPreviewActivity.CHANNEL_ID, channel));
        }
        public void close() {
            app.container().database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM briefs WHERE briefId=?", new Object[]{brief});
            if (image != null) app.container().imageStore.delete(image);
        }
    }
}
