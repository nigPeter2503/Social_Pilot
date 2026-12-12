package com.socialpilot.app.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.Visibility.GONE;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.app.Activity;
import android.app.Application;
import android.app.LocaleManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.os.LocaleList;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.room.Room;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.core.AppContainer;
import com.socialpilot.app.core.FacebookOAuthCoordinator;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.BriefEntity;
import com.socialpilot.app.data.local.BriefTargetEntity;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.repository.ChannelRepository.Snapshot;
import com.socialpilot.app.data.repository.BriefRepository;
import com.socialpilot.app.data.repository.ControlledInstagramPublishRepository;
import com.socialpilot.app.data.repository.DraftRepository;
import com.socialpilot.app.data.repository.InstagramPublishRepository;
import com.socialpilot.app.data.security.EncryptedOAuthStore;
import com.socialpilot.app.data.security.EncryptedSecretStore;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.secret.SecretNamespace;
import com.socialpilot.app.domain.contract.secret.SecretRef;
import com.socialpilot.app.domain.contract.social.Platform;
import com.socialpilot.app.domain.editor.ContentVersion;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public final class MainActivityConnectionDeviceTest {
    private static final String ACCOUNT = "9876543210";

    @Test public void cancelDisconnectLeavesBothChannelsAndConfirmDisconnectKeepsFacebook() throws Exception {
        assumeTrue(Build.VERSION.SDK_INT >= 29);
        SocialPilotApplication app = (SocialPilotApplication) InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getApplicationContext();
        String prefix = "sp024_ui_" + UUID.randomUUID() + "_";
        Context isolated = new ContextWrapper(app) {
            @Override public Context getApplicationContext() { return this; }
            @Override public SharedPreferences getSharedPreferences(String name, int mode) {
                return super.getSharedPreferences(prefix + name, mode);
            }
        };
        AppDatabase database = Room.inMemoryDatabaseBuilder(app, AppDatabase.class).build();
        ExecutorService worker = Executors.newSingleThreadExecutor();
        EncryptedSecretStore secrets = new EncryptedSecretStore(isolated, SecretNamespace.SOCIAL_TOKEN);
        ChannelRepository channels = new ChannelRepository(database, secrets);
        EncryptedOAuthStore store = new EncryptedOAuthStore(isolated, channels);
        InstagramPublishRepository repository = ControlledInstagramPublishRepository.create(isolated, store, chain -> {
            throw new AssertionError("Disconnect must not send a provider request");
        });
        Application.ActivityLifecycleCallbacks installModel = installMainViewModel(() -> {
            MainViewModel model = new MainViewModel(app, new DraftRepository(database.drafts(), worker),
                        new BriefRepository(database.briefs(), worker),
                        new FacebookOAuthCoordinator(store, worker, "https://127.0.0.1/"),
                        store, repository, worker, channels);
            // The isolated fixture preloads its connection registry before launching the Activity.
            ((MutableLiveData<Set<Platform>>) model.restoreFailures()).setValue(Collections.emptySet());
            return model;
        });
        app.registerActivityLifecycleCallbacks(installModel);
        try {
            Snapshot page = channels.save(new OAuthExchangeResponse("fixture-fb", "FACEBOOK", "1234567890", "PAGE",
                    "Fixture Page", "fixture-token-fb", null, "bearer", null));
            Snapshot instagram = channels.save(connection("fixture-ig", null));
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.workspaceIntent(
                    InstrumentationRegistry.getInstrumentation().getTargetContext(), MainActivity.Panel.CONNECT))) {
                openInstagramDisconnectDialog(scenario);
                captureSp024Evidence(app, "sp024-confirm-disconnect.png");
                onView(withId(android.R.id.button2)).inRoot(isDialog()).perform(click());
                assertEquals(2, channels.list().size());
                assertNotNull(channels.credential(page.scope));
                assertNotNull(channels.credential(instagram.scope));

                openInstagramDisconnectDialog(scenario);
                onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
                worker.submit(() -> {}).get(5, TimeUnit.SECONDS);
                onView(withId(R.id.instagramConnectionDetails)).check(matches(withEffectiveVisibility(GONE)));
                onView(withId(R.id.instagramAccountStatus)).check(matches(withText(R.string.instagram_not_connected)));
                assertNull(channels.credential(instagram.scope));
                assertEquals("fixture-token-fb", channels.credential(page.scope).accessToken);
                assertEquals(1, channels.list().size());
                scenario.onActivity(activity -> scrollToChannelControl(activity, R.id.facebookPageStatus));
                captureSp024Evidence(app, "sp024-after-disconnect.png");
            }
            try (ActivityScenario<MainActivity> reopened = ActivityScenario.launch(MainActivity.workspaceIntent(
                    InstrumentationRegistry.getInstrumentation().getTargetContext(), MainActivity.Panel.CONNECT))) {
                onView(withId(R.id.instagramAccountStatus)).check(matches(withText(R.string.instagram_not_connected)));
                onView(withId(R.id.instagramConnectionDetails)).check(matches(withEffectiveVisibility(GONE)));
                reopened.onActivity(activity ->
                        assertEquals(View.VISIBLE, activity.findViewById(R.id.facebookConnectionDetails).getVisibility()));
            }
        } finally {
            app.unregisterActivityLifecycleCallbacks(installModel);
            worker.shutdownNow();
            database.close();
            app.getSharedPreferences(prefix + "secrets_social_v1", Context.MODE_PRIVATE).edit().clear().commit();
            app.getSharedPreferences(prefix + "oauth_secure_v1", Context.MODE_PRIVATE).edit().clear().commit();
            app.getSharedPreferences(prefix + "instagram_feed_spike", Context.MODE_PRIVATE).edit().clear().commit();
        }
    }

    @Test public void openConfirmationCannotAcknowledgeAfterSessionChanges() throws Exception {
        // The fixture installs its ViewModel via ActivityLifecycleCallbacks.onActivityPreCreated.
        assumeTrue(Build.VERSION.SDK_INT >= 29);
        SocialPilotApplication app = (SocialPilotApplication) InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getApplicationContext();
        String prefix = "sp024_ack_" + UUID.randomUUID() + "_";
        Context isolated = new ContextWrapper(app) {
            @Override public Context getApplicationContext() { return this; }
            @Override public SharedPreferences getSharedPreferences(String name, int mode) {
                return super.getSharedPreferences(prefix + name, mode);
            }
        };
        AppDatabase database = Room.inMemoryDatabaseBuilder(app, AppDatabase.class).build();
        ExecutorService worker = Executors.newSingleThreadExecutor();
        ChannelRepository channels = new ChannelRepository(database,
                new EncryptedSecretStore(isolated, SecretNamespace.SOCIAL_TOKEN));
        EncryptedOAuthStore store = new EncryptedOAuthStore(isolated, channels);
        InstagramPublishRepository repository = ControlledInstagramPublishRepository.create(isolated, store, chain -> {
            throw new AssertionError("Manual check must block Graph");
        });
        java.util.concurrent.atomic.AtomicReference<MainViewModel> viewModel = new java.util.concurrent.atomic.AtomicReference<>();
        Application.ActivityLifecycleCallbacks installModel = installMainViewModel(() -> {
            MainViewModel model = new MainViewModel(app, new DraftRepository(database.drafts(), worker),
                    new BriefRepository(database.briefs(), worker),
                    new FacebookOAuthCoordinator(store, worker, "https://127.0.0.1/"),
                    store, repository, worker, channels);
            ((MutableLiveData<Set<Platform>>) model.restoreFailures()).setValue(Collections.emptySet());
            viewModel.set(model);
            return model;
        });
        app.registerActivityLifecycleCallbacks(installModel);
        try {
            Snapshot original = channels.save(connection("fixture-original", null));
            SharedPreferences attempts = isolated.getSharedPreferences("instagram_feed_spike", Context.MODE_PRIVATE);
            String marker = "needs-check:" + original.scope.channelId;
            assertTrue(attempts.edit().putString(marker, "fixture-check").commit());
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.workspaceIntent(
                    InstrumentationRegistry.getInstrumentation().getTargetContext(), MainActivity.Panel.SETTINGS))) {
                scenario.onActivity(activity -> viewModel.get().reconcileInstagram());
                worker.submit(() -> {}).get(5, TimeUnit.SECONDS);
                scenario.onActivity(activity -> {
                    View button = scrollToChannelControl(activity, R.id.instagramConfirmPrior);
                    assertEquals(View.VISIBLE, button.getVisibility());
                    assertTrue(button.performClick());
                });
                Snapshot replacement = channels.save(connection("fixture-reconnected", null));
                assertEquals(original.scope.channelId, replacement.scope.channelId);
                assertEquals(original.scope.connectionRevision + 1, replacement.scope.connectionRevision);
                onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
                worker.submit(() -> {}).get(5, TimeUnit.SECONDS);
                assertEquals("fixture-check", attempts.getString(marker, null));
                InstagramPublishRepository.Result current = repository.reconcile(store.instagramSession());
                assertEquals(InstagramPublishRepository.Status.CONFIRM_PRIOR_POST, current.status);
                assertNull(repository.confirmPriorPostChecked(current));
                assertFalse(attempts.contains(marker));
            }
        } finally {
            app.unregisterActivityLifecycleCallbacks(installModel);
            worker.shutdownNow();
            database.close();
            app.getSharedPreferences(prefix + "secrets_social_v1", Context.MODE_PRIVATE).edit().clear().commit();
            app.getSharedPreferences(prefix + "oauth_secure_v1", Context.MODE_PRIVATE).edit().clear().commit();
            app.getSharedPreferences(prefix + "instagram_feed_spike", Context.MODE_PRIVATE).edit().clear().commit();
        }
    }

    private static void openInstagramDisconnectDialog(ActivityScenario<MainActivity> scenario) {
        scenario.onActivity(activity -> {
            View button = scrollToChannelControl(activity, R.id.instagramConnectionDetails);
            assertEquals(View.VISIBLE, button.getVisibility());
            assertTrue(button.performClick());
        });
        onView(withText(R.string.channel_disconnect)).inRoot(isDialog()).perform(click());
    }

    private static View scrollToChannelControl(MainActivity activity, int viewId) {
        ScrollView root = activity.findViewById(R.id.root);
        View control = activity.findViewById(viewId);
        Rect bounds = new Rect();
        control.getDrawingRect(bounds);
        root.offsetDescendantRectToMyCoords(control, bounds);
        root.scrollTo(0, Math.max(0, bounds.centerY() - root.getHeight() / 2));
        return control;
    }

    private static void captureSp024Evidence(Context context, String name) throws IOException {
        if (!"true".equals(InstrumentationRegistry.getArguments().getString("captureSp024Evidence"))) return;
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        Bitmap screenshot = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        assertNotNull(screenshot);
        try (FileOutputStream output = new FileOutputStream(new File(context.getCacheDir(), name))) {
            assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output));
        } finally {
            screenshot.recycle();
        }
    }

    @Test public void recreatedEditorFormRejectsASupersededSource() throws Exception {
        Application app = (Application) InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getApplicationContext();
        assumeTrue(Build.VERSION.SDK_INT >= 29);
        String prefix = "sp025_recreate_" + UUID.randomUUID() + "_";
        Context isolated = new ContextWrapper(app) {
            @Override public Context getApplicationContext() { return this; }
            @Override public SharedPreferences getSharedPreferences(String name, int mode) {
                return super.getSharedPreferences(prefix + name, mode);
            }
        };
        AppDatabase db = Room.inMemoryDatabaseBuilder(app, AppDatabase.class).build();
        ExecutorService worker = Executors.newSingleThreadExecutor();
        ChannelRepository channels = new ChannelRepository(db,
                new EncryptedSecretStore(isolated, SecretNamespace.SOCIAL_TOKEN));
        EncryptedOAuthStore store = new EncryptedOAuthStore(isolated, channels);
        AtomicInteger calls = new AtomicInteger();
        InstagramPublishRepository publisher = ControlledInstagramPublishRepository.create(isolated, store, db, chain -> {
            calls.incrementAndGet();
            throw new AssertionError("A stale editor version must never reach Graph");
        });
        Application.ActivityLifecycleCallbacks callbacks = installMainViewModel(() -> new MainViewModel(app,
                new DraftRepository(db.drafts(), worker), new BriefRepository(db.briefs(), worker),
                new FacebookOAuthCoordinator(store, worker, "https://127.0.0.1/"), store, publisher, worker, channels));
        app.registerActivityLifecycleCallbacks(callbacks);
        try {
            var scope = channels.save(connection("editor-source", null)).scope;
            long now = System.currentTimeMillis();
            db.briefs().insert(new BriefEntity("brief", null, "Topic", "Goal", "Audience", "Tone", "en", now, now),
                    Collections.emptyList(),
                    Collections.singletonList(new BriefTargetEntity("brief", scope.channelId, "INSTAGRAM")));
            db.editor().saveVersion(new ContentVersion("v1", "brief", scope.channelId, null,
                    "Approved v1", null, now), null, now);
            db.editor().approve("brief", scope.channelId, "v1", now);
            try (ActivityScenario<MainActivity> form = ActivityScenario.launch(MainActivity.instagramPublishIntent(
                    app, scope.channelId, scope.connectionRevision, "brief", "v1", "Approved v1"))) {
                form.onActivity(activity -> ((TextView) activity.findViewById(R.id.instagramImageUrl))
                        .setText("https://example.test/photo.jpg"));
                form.recreate();
                form.onActivity(activity -> {
                    TextView caption = activity.findViewById(R.id.instagramCaption);
                    TextView url = activity.findViewById(R.id.instagramImageUrl);
                    assertEquals("Approved v1", caption.getText().toString());
                    assertEquals("https://example.test/photo.jpg", url.getText().toString());
                });
                db.editor().saveVersion(new ContentVersion("v2", "brief", scope.channelId, "v1",
                        "Unapproved v2", null, now + 1), "v1", now);
                form.onActivity(activity -> {
                    View approve = activity.findViewById(R.id.instagramApprove);
                    assertTrue(approve.isEnabled());
                    assertTrue(approve.performClick());
                });
                worker.submit(() -> {}).get(5, TimeUnit.SECONDS);
                form.onActivity(activity -> {
                    TextView status = activity.findViewById(R.id.instagramPublishStatus);
                    assertEquals(activity.getString(R.string.instagram_editor_version_stale), status.getText().toString());
                    assertFalse(activity.findViewById(R.id.instagramPublish).isEnabled());
                });
                assertEquals(0, calls.get());
            }
        } finally {
            app.unregisterActivityLifecycleCallbacks(callbacks);
            worker.shutdownNow();
            db.close();
            app.getSharedPreferences(prefix + "secrets_social_v1", Context.MODE_PRIVATE).edit().clear().commit();
            app.getSharedPreferences(prefix + "instagram_feed_spike", Context.MODE_PRIVATE).edit().clear().commit();
        }
    }

    @Test public void reconcilePermissionIsShownInVietnameseAndEnglishWithoutClearingApproval() throws Exception {
        SocialPilotApplication app = (SocialPilotApplication) InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getApplicationContext();
        assumeTrue(app.getPackageName().endsWith(".sp022review") && Build.VERSION.SDK_INT >= 33);
        LocaleManager locales = app.getSystemService(LocaleManager.class);
        LocaleList original = locales.getApplicationLocales();
        String prefix = "sp022_review_" + UUID.randomUUID() + "_";
        Context isolated = new ContextWrapper(app) {
            @Override public Context getApplicationContext() { return this; }
            @Override public SharedPreferences getSharedPreferences(String name, int mode) {
                return super.getSharedPreferences(prefix + name, mode);
            }
        };
        AppDatabase database = Room.inMemoryDatabaseBuilder(app, AppDatabase.class).build();
        ExecutorService worker = Executors.newSingleThreadExecutor();
        EncryptedSecretStore secrets = new EncryptedSecretStore(isolated, SecretNamespace.SOCIAL_TOKEN);
        ChannelRepository channels = new ChannelRepository(database, secrets);
        EncryptedOAuthStore store = new EncryptedOAuthStore(isolated, channels);
        AtomicInteger checks = new AtomicInteger();
        InstagramPublishRepository repository = ControlledInstagramPublishRepository.create(isolated, store, chain -> {
            assertEquals("GET", chain.request().method());
            assertEquals("/v27.0/" + ACCOUNT, chain.request().url().encodedPath());
            checks.incrementAndGet();
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(403).message("Fixture")
                    .body(ResponseBody.create("{\"error\":{\"code\":200}}", null)).build();
        });
        ModelFactory createModel = () -> new MainViewModel(app,
                new DraftRepository(database.drafts(), worker),
                new BriefRepository(database.briefs(), worker),
                new FacebookOAuthCoordinator(store, worker, "https://127.0.0.1/"),
                store, repository, worker, channels);
        Application.ActivityLifecycleCallbacks installModel = installMainViewModel(createModel);
        app.registerActivityLifecycleCallbacks(installModel);
        try {
            channels.save(connection("permission", null));
            channels.importLegacy(new OAuthExchangeResponse("expired-page", "FACEBOOK", "1234567890", "PAGE",
                    "Test Page", "expired-fake", null, "bearer", "2020-01-01T00:00:00Z"));
            setTestLocale(app, "vi");
            assertPermissionAfterApproval(worker, "Đã duyệt nội dung hiện tại. Chỉnh sửa sẽ hủy duyệt.",
                    "Thiếu quyền cho thao tác Instagram này. Kiểm tra quyền đã cấp cho ứng dụng.",
                    "Cần kết nối lại Facebook Page Test Page.");
            setTestLocale(app, "en");
            assertPermissionAfterApproval(worker, "Current content approved. Editing it clears the approval.",
                    "Permission is required for this Instagram action. Review the access granted to the app.",
                    "Reconnect Facebook Page Test Page.");
            assertEquals(2, checks.get());
        } finally {
            app.unregisterActivityLifecycleCallbacks(installModel);
            locales.setApplicationLocales(original);
            worker.shutdownNow();
            database.close();
            app.getSharedPreferences(prefix + "secrets_social_v1", Context.MODE_PRIVATE).edit().clear().commit();
        }
    }

    private static void assertPermissionAfterApproval(ExecutorService worker, String approved, String denied,
            String reconnectPage) throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.workspaceIntent(
                InstrumentationRegistry.getInstrumentation().getTargetContext(), MainActivity.Panel.SETTINGS))) {
            scenario.onActivity(activity -> {
                ((TextView) activity.findViewById(R.id.instagramCaption)).setText("Fixture caption");
                ((TextView) activity.findViewById(R.id.instagramImageUrl)).setText("https://example.test/photo.jpg");
                assertTrue(activity.findViewById(R.id.instagramApprove).performClick());
            });
            onView(withId(R.id.facebookPageStatus)).check(matches(withText(reconnectPage)));
            onView(withId(R.id.instagramPublishStatus)).check(matches(withText(approved)));
            scenario.onActivity(activity -> {
                View reconcile = activity.findViewById(R.id.instagramReconcile);
                assertTrue(reconcile.isEnabled());
                assertTrue(reconcile.performClick());
            });
            worker.submit(() -> {}).get(5, TimeUnit.SECONDS);
            onView(withId(R.id.instagramPublishStatus)).check(matches(withText(denied)));
            onView(withId(R.id.instagramPublish)).check(matches(isEnabled()));
        }
    }

    private static void setTestLocale(Application app, String language)
            throws InterruptedException {
        app.getSystemService(LocaleManager.class).setApplicationLocales(LocaleList.forLanguageTags(language));
        for (int i = 0; i < 60; i++) {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            if (language.equals(app.getResources().getConfiguration().getLocales().get(0).getLanguage())) return;
            Thread.sleep(50);
        }
        assertEquals(language, app.getResources().getConfiguration().getLocales().get(0).getLanguage());
    }

    private interface ModelFactory {
        MainViewModel create();
    }

    private static Application.ActivityLifecycleCallbacks installMainViewModel(ModelFactory createModel) {
        return new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityPreCreated(@NonNull Activity activity, Bundle state) {
                if (!(activity instanceof MainActivity)) return;
                MainActivity mainActivity = (MainActivity) activity;
                new ViewModelProvider(mainActivity.getViewModelStore(), new ViewModelProvider.Factory() {
                    @NonNull @Override public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
                        return modelClass.cast(createModel.create());
                    }
                }).get(MainViewModel.class);
            }
            @Override public void onActivityCreated(@NonNull Activity activity, Bundle state) {}
            @Override public void onActivityStarted(@NonNull Activity activity) {}
            @Override public void onActivityResumed(@NonNull Activity activity) {}
            @Override public void onActivityPaused(@NonNull Activity activity) {}
            @Override public void onActivityStopped(@NonNull Activity activity) {}
            @Override public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle state) {}
            @Override public void onActivityDestroyed(@NonNull Activity activity) {}
        };
    }

    @Test public void coldActivityShowsInstagramReconnectInVietnameseAndEnglish() throws Exception {
        SocialPilotApplication app = (SocialPilotApplication) InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getApplicationContext();
        // This test exercises the real AppContainer on the isolated SP-022 QA package only.
        assumeTrue(app.getPackageName().endsWith(".sp022review") && Build.VERSION.SDK_INT >= 33);
        AppContainer container = app.container();
        assertTrue(container.channels.list().isEmpty());
        LocaleManager locales = app.getSystemService(LocaleManager.class);
        LocaleList original = locales.getApplicationLocales();
        try {
            setLocaleFromActivity("vi");
            assertInstagramState("Chưa kết nối Instagram.", false);
            Snapshot expired = container.channels.importLegacy(connection("expired", "2020-01-01T00:00:00Z"));
            assertInstagramState("Cần kết nối lại Instagram fixture.", true);

            Snapshot revoked = container.channels.save(connection("revoked", null));
            assertTrue(container.channels.requireReconnect(revoked.scope));
            setLocaleFromActivity("en");
            assertInstagramState("Reconnect Instagram account fixture.", true);
        } finally {
            Snapshot selected = container.channels.selected(Platform.INSTAGRAM);
            if (selected != null) {
                container.database.getOpenHelper().getWritableDatabase().execSQL(
                        "DELETE FROM channels WHERE channelId = ?", new Object[] {selected.scope.channelId});
                container.socialSecrets.delete(SecretRef.parse(selected.info.tokenReference));
                container.channels.restore();
            }
            locales.setApplicationLocales(original);
        }
    }

    private static void setLocaleFromActivity(String language) throws InterruptedException {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> AppCompatDelegate.setApplicationLocales(
                    LocaleListCompat.forLanguageTags(language)));
            AtomicReference<String> observed = new AtomicReference<>();
            for (int attempt = 0; attempt < 60; attempt++) {
                scenario.onActivity(activity -> observed.set(
                        activity.getResources().getConfiguration().getLocales().get(0).getLanguage()));
                if (language.equals(observed.get())) return;
                Thread.sleep(50);
            }
            assertEquals(language, observed.get());
        }
    }

    private static void assertInstagramState(String expected, boolean hasDetails) throws InterruptedException {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.workspaceIntent(
                InstrumentationRegistry.getInstrumentation().getTargetContext(), MainActivity.Panel.CONNECT))) {
            AtomicReference<String> text = new AtomicReference<>();
            for (int i = 0; i < 30; i++) {
                scenario.onActivity(activity -> text.set(
                        ((TextView) activity.findViewById(R.id.instagramAccountStatus)).getText().toString()));
                if (expected.equals(text.get())) break;
                Thread.sleep(50);
            }
            onView(withId(R.id.instagramAccountStatus)).check(matches(withText(expected)));
            onView(withId(R.id.instagramPublish)).check(matches(not(isEnabled())));
            onView(withId(R.id.connectInstagramButton)).check(matches(isEnabled()));
            if (hasDetails) {
                scenario.onActivity(activity -> {
                    View button = activity.findViewById(R.id.instagramConnectionDetails);
                    assertTrue(button.isShown());
                    assertTrue(button.performClick());
                });
                onView(withText(containsString(ACCOUNT))).inRoot(isDialog())
                        .check(matches(androidx.test.espresso.matcher.ViewMatchers.isDisplayed()));
            }
        }
    }

    private static OAuthExchangeResponse connection(String session, String expiresAt) {
        return new OAuthExchangeResponse(session, "INSTAGRAM", ACCOUNT, "PROFESSIONAL", "fixture",
                "test-token", null, "bearer", expiresAt, "1234567890",
                Collections.singletonList("instagram_basic"), "v27.0");
    }
}
