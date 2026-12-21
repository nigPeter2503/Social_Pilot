package com.socialpilot.app.ui;

import static org.junit.Assert.*;

import android.content.Intent;
import android.database.Cursor;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.local.BriefEntity;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.repository.PublicArticleRepository;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.secret.SecretRef;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public final class SharedUrlSessionDeviceTest {
    private static final String URL = "https://example.com/article?q=!#ACTION_SEND";

    @Test public void backInvalidatesDelayedMetadataEvenWhenSameUrlIsReopened() throws Exception {
        delayedMetadata(1);
    }

    @Test public void disablingUrlModeInvalidatesDelayedMetadata() throws Exception {
        delayedMetadata(2);
    }

    @Test public void currentRequestStillFillsMetadataAndPreservesCitation() throws Exception {
        delayedMetadata(0);
    }

    private void delayedMetadata(int action) throws Exception {
        CountDownLatch started = new CountDownLatch(1), release = new CountDownLatch(1);
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            started.countDown();
            try {
                if (!release.await(10, TimeUnit.SECONDS)) throw new java.io.IOException("Fixture timeout");
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt(); throw new java.io.IOException(interrupted);
            }
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").body(ResponseBody.create(MediaType.get("text/html"),
                            "<html><title>Delayed fixture title</title></html>")).build();
        }).build();
        Constructor<PublicArticleRepository> constructor = PublicArticleRepository.class
                .getDeclaredConstructor(OkHttpClient.class);
        constructor.setAccessible(true);
        PublicArticleRepository repository = constructor.newInstance(client);
        MainViewModel[] model = {null};
        try (ActivityScenario<MainActivity> activity = ActivityScenario.launch(MainActivity.class)) {
            activity.onActivity(screen -> {
                model[0] = new ViewModelProvider(screen).get(MainViewModel.class);
                setField(model[0], "articleRepository", repository);
                screen.findViewById(R.id.homeCreateBrief).performClick();
                ((CompoundButton) screen.findViewById(R.id.sourceUrlSwitch)).setChecked(true);
                ((EditText) screen.findViewById(R.id.sourceInput)).setText(URL);
                screen.findViewById(R.id.inspectSourceButton).performClick();
            });
            assertTrue("Reader must start", started.await(5, TimeUnit.SECONDS));
            activity.onActivity(screen -> {
                if (action == 1) screen.getOnBackPressedDispatcher().onBackPressed();
                if (action == 2) ((CompoundButton) screen.findViewById(R.id.sourceUrlSwitch)).setChecked(false);
            });
            release.countDown();
            ((ExecutorService) field(model[0], "importExecutor")).submit(() -> {}).get(5, TimeUnit.SECONDS);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            activity.onActivity(screen -> {
                if (action == 1) screen.findViewById(R.id.homeCreateBrief).performClick();
                assertEquals(URL, ((EditText) screen.findViewById(R.id.sourceInput)).getText().toString());
                assertEquals(action == 0 ? "Delayed fixture title" : "",
                        ((EditText) screen.findViewById(R.id.topicInput)).getText().toString());
                if (action != 0) {
                    assertEquals(MainViewModel.ImportStatus.IDLE, model[0].importState().getValue().status);
                    assertEquals("", ((TextView) screen.findViewById(R.id.sourceImportStatus)).getText().toString());
                }
            });
        } finally { release.countDown(); client.dispatcher().executorService().shutdownNow(); }
    }

    @Test public void savingShareCreatesNewBriefAndResumesOldAssignmentAfterRotation() throws Exception {
        interruptedAssignment(true);
    }

    @Test public void cancellingShareRestoresOldAssignmentAndDoesNotCreateJobs() throws Exception {
        interruptedAssignment(false);
    }

    private void interruptedAssignment(boolean save) throws Exception {
        SocialPilotApplication app = (SocialPilotApplication) InstrumentationRegistry
                .getInstrumentation().getTargetContext().getApplicationContext();
        String id = UUID.randomUUID().toString(), account = "sp037-" + UUID.randomUUID();
        String topic = "Shared new " + UUID.randomUUID();
        ChannelRepository.Snapshot channel = app.container().channels.save(new OAuthExchangeResponse(
                UUID.randomUUID().toString(), "FACEBOOK", account, "PAGE", account,
                "fixture-token", null, "bearer", null));
        long now = System.currentTimeMillis();
        app.container().database.briefs().insert(new BriefEntity(id, null, "Original " + id,
                "Original goal", "Original audience", "Original tone", "vi", now, now),
                Collections.emptyList(), Collections.emptyList());
        int briefs = count(app, "briefs"), jobs = count(app, "publish_jobs");
        try (ActivityScenario<MainActivity> activity = ActivityScenario.launch(MainActivity.class)) {
            activity.onActivity(screen -> invoke(screen, "chooseBriefChannels", id));
            boolean[] ready = {false};
            for (int i = 0; i < 200 && !ready[0]; i++) {
                activity.onActivity(screen -> ready[0] = ("Original " + id).equals(
                        ((EditText) screen.findViewById(R.id.topicInput)).getText().toString())
                        && target(screen, account) != null);
                if (!ready[0]) Thread.sleep(20);
            }
            assertTrue(ready[0]);
            activity.onActivity(screen -> {
                target(screen, account).performClick();
                assertTrue(target(screen, account).isChecked());
                screen.onNewIntent(new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, URL));
                assertNull(field(screen, "choosingBriefId"));
                assertEquals("", ((EditText) screen.findViewById(R.id.topicInput)).getText().toString());
            });
            activity.recreate();
            activity.onActivity(screen -> {
                assertEquals(URL, ((EditText) screen.findViewById(R.id.sourceInput)).getText().toString());
                if (save) {
                    ((EditText) screen.findViewById(R.id.topicInput)).setText(topic);
                    ((EditText) screen.findViewById(R.id.goalInput)).setText("New goal");
                    ((EditText) screen.findViewById(R.id.audienceInput)).setText("New audience");
                    ((EditText) screen.findViewById(R.id.toneInput)).setText("New tone");
                    screen.findViewById(R.id.saveButton).performClick();
                } else screen.getOnBackPressedDispatcher().onBackPressed();
            });
            boolean[] resumed = {false};
            for (int i = 0; i < 200 && !resumed[0]; i++) {
                activity.onActivity(screen -> resumed[0] = id.equals(field(screen, "choosingBriefId"))
                        && target(screen, account) != null && target(screen, account).isChecked());
                if (!resumed[0]) Thread.sleep(20);
            }
            assertTrue("Original assignment and selection must resume", resumed[0]);
            assertEquals(briefs + (save ? 1 : 0), count(app, "briefs"));
            assertEquals(jobs, count(app, "publish_jobs"));
            assertEquals(now, app.container().database.briefs().snapshot(id).brief.updatedAt);
            assertTrue(app.container().database.briefs().snapshot(id).targets.isEmpty());
            assertTrue(app.container().database.briefs().snapshot(id).sources.isEmpty());
            assertEquals(save ? 1 : 0, app.container().database.briefs().countByTopic(topic));
            if (save) try (Cursor row = app.container().database.getOpenHelper().getReadableDatabase()
                    .query("SELECT s.value FROM brief_sources s JOIN briefs b ON b.briefId=s.briefId WHERE b.topic=?",
                            new Object[]{topic})) {
                assertTrue(row.moveToFirst()); assertEquals(URL, row.getString(0)); assertFalse(row.moveToNext());
            }
        } finally {
            app.container().database.getOpenHelper().getWritableDatabase().execSQL(
                    "DELETE FROM briefs WHERE briefId=? OR topic=?", new Object[]{id, topic});
            app.container().database.getOpenHelper().getWritableDatabase().execSQL(
                    "DELETE FROM channels WHERE channelId=?", new Object[]{channel.info.channelId});
            app.container().socialSecrets.delete(SecretRef.parse(channel.info.tokenReference));
            app.container().channels.restore();
        }
    }

    private static int count(SocialPilotApplication app, String table) {
        try (Cursor rows = app.container().database.getOpenHelper().getReadableDatabase()
                .query("SELECT COUNT(*) FROM " + table)) { assertTrue(rows.moveToFirst()); return rows.getInt(0); }
    }

    private static CheckBox target(MainActivity screen, String account) {
        LinearLayout list = screen.findViewById(R.id.targetList);
        for (int i = 0; i < list.getChildCount(); i++) {
            CheckBox box = (CheckBox) list.getChildAt(i);
            if (box.getText().toString().contains(account)) return box;
        }
        return null;
    }

    private static Object field(Object object, String name) {
        try { Field f = object.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(object); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static void setField(Object object, String name, Object value) {
        try { Field f = object.getClass().getDeclaredField(name); f.setAccessible(true); f.set(object, value); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static void invoke(MainActivity screen, String name, String id) {
        try { Method m = MainActivity.class.getDeclaredMethod(name, String.class); m.setAccessible(true); m.invoke(screen, id); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
}
