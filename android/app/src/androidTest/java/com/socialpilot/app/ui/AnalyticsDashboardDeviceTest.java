package com.socialpilot.app.ui;

import static org.junit.Assert.*;
import android.content.Context;
import android.database.Cursor;
import android.widget.TextView;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.remote.social.FollowerRequest;
import com.socialpilot.app.data.remote.social.FollowerResult;
import com.socialpilot.app.domain.contract.analytics.*;
import com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.*;
import com.socialpilot.app.domain.contract.social.Platform;
import java.util.*;
import org.junit.Test;

/** Synthetic inputs on a private QA installation, through the default Room production binding. */
public final class AnalyticsDashboardDeviceTest {
    @Test public void sharedDefinitionKeepsSelectedPageLabelAndPostValue() throws Exception {
        try (var activity = ActivityScenario.launch(AnalyticsDashboardActivity.class)) {
            activity.onActivity(screen -> {
                var model = new ViewModelProvider(screen).get(AnalyticsDashboardViewModel.class);
                long now = System.currentTimeMillis();
                var coverage = new Coverage(CoverageLevel.PARTIAL, CoverageLevel.PARTIAL, 1, 1, List.of());
                List<AnalyticsDashboardViewModel.Selection> options = new ArrayList<>();
                for (String page : List.of("Page B", "Page A")) {
                    var scope = new DashboardQuery.ChannelScope(Platform.FACEBOOK, page, 1);
                    var query = new DashboardQuery(List.of(scope), "shared-reactions", now-1000, now,
                            "Asia/Ho_Chi_Minh", new DashboardQuery.Cohort(List.of(page+"-post")), DashboardQuery.Grouping.TOPIC, 10);
                    options.add(new AnalyticsDashboardViewModel.Selection(page, query, "COUNT", "REACTION_COUNT"));
                }
                try {
                    var field = AnalyticsDashboardViewModel.class.getDeclaredField("choices"); field.setAccessible(true);
                    ((androidx.lifecycle.MutableLiveData<List<AnalyticsDashboardViewModel.Selection>>)field.get(model)).setValue(options);
                    var render = AnalyticsDashboardActivity.class.getDeclaredMethod("render", DashboardData.class); render.setAccessible(true);
                    for (int index : new int[]{1,0}) {
                        ((android.widget.Spinner)screen.findViewById(R.id.analyticsSelector)).setSelection(index);
                        model.select(index); model.stop();
                        var chosen = options.get(index); var scope = chosen.query().scopes().get(0);
                        long count = index == 1 ? 17L : 83L;
                        var post = new DashboardData.PostMetadata(scope, chosen.label()+"-post", chosen.label()+" content", now, null, "PHOTO");
                        var reading = new MetricReading("shared-reactions", count, null, null, new Freshness(false, now), List.of());
                        var data = new DashboardData(chosen.query(), EvidenceSource.MO_PHONG, DashboardData.ContentState.CONTENT,
                                List.of(), List.of(new DashboardData.PostMetrics(post,List.of(reading),List.of())),
                                List.of(),List.of(),List.of(),List.of(),List.of(),List.of(),coverage,now,now,SyncState.IDLE,false,List.of());
                        render.invoke(screen,data);
                        String text = text(screen.findViewById(R.id.analyticsDetails));
                        assertEquals(chosen.label(), model.choice("shared-reactions").label());
                        assertTrue(text.contains(chosen.label()+", ")); assertTrue(text.contains(Long.toString(count)));
                        assertFalse(text.contains(options.get(1-index).label()+", "));
                    }
                } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
            });
        }
    }
    @Test public void vietnameseMetricLabelsFollowActivityLocaleAfterRecreation() throws Exception {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        org.junit.Assume.assumeTrue("Private QA only", context.getPackageName().equals("com.socialpilot.app.sp047qa"));
        var app = ((SocialPilotApplication) context.getApplicationContext()).container();
        var connection = app.channels.save(new com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse(
                UUID.randomUUID().toString(), "FACEBOOK", "QA-" + UUID.randomUUID(), "PAGE", "MO_PHONG locale",
                "QA-fixture-not-real-token", null, "bearer", null));
        var row = app.database.channels().find(connection.info.channelId); row.graphApiVersion = "v27.0";
        app.database.channels().save(row);
        try (ActivityScenario<AnalyticsDashboardActivity> activity = ActivityScenario.launch(AnalyticsDashboardActivity.class)) {
            var previous = androidx.appcompat.app.AppCompatDelegate.getApplicationLocales();
            boolean[] selected = {false};
            try {
                for (int i = 0; i < 300 && !selected[0]; i++) {
                    activity.onActivity(screen -> {
                        var choices = new ViewModelProvider(screen).get(AnalyticsDashboardViewModel.class).choices().getValue();
                        if (choices == null) return;
                        for (int index = 0; index < choices.size(); index++) {
                            if (choices.get(index).metricKey().equals("REACTION_COUNT")) {
                                ((android.widget.Spinner) screen.findViewById(R.id.analyticsSelector)).setSelection(index);
                                selected[0] = true; break;
                            }
                        }
                    });
                    if (!selected[0]) Thread.sleep(25);
                }
                assertTrue(selected[0]);
                activity.onActivity(screen -> androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(
                        androidx.core.os.LocaleListCompat.forLanguageTags("vi")));
                awaitVietnameseReaction(activity);
                activity.recreate(); awaitVietnameseReaction(activity);
            } finally {
                activity.onActivity(screen -> androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(previous));
            }
        } finally {
            app.channels.disconnect(connection.scope);
            app.database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM channels WHERE channelId=?", new Object[]{row.channelId});
        }
    }

    private static void awaitVietnameseReaction(ActivityScenario<AnalyticsDashboardActivity> activity) throws Exception {
        boolean[] ready = {false};
        for (int i = 0; i < 300 && !ready[0]; i++) {
            activity.onActivity(screen -> {
                Object label = ((android.widget.Spinner) screen.findViewById(R.id.analyticsSelector)).getSelectedItem();
                ready[0] = "vi".equals(screen.getResources().getConfiguration().locale.getLanguage())
                        && label != null && label.toString().contains("Cảm xúc");
            });
            if (!ready[0]) Thread.sleep(25);
        }
        assertTrue("Metric label must use Activity locale, not Application resources", ready[0]);
    }

    @Test public void cachedZeroSurvivesRecreationAndReloadWithoutCollection() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        org.junit.Assume.assumeTrue("Private QA package required", context.getPackageName().equals("com.socialpilot.app.sp047qa"));
        var app = ((SocialPilotApplication) context.getApplicationContext()).container();
        var connection = app.channels.save(new com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse(
                UUID.randomUUID().toString(), "FACEBOOK", "QA-" + UUID.randomUUID(), "PAGE", "MO_PHONG SP047",
                "QA-fixture-not-a-real-token", null, "bearer", null));
        ChannelEntity row = app.database.channels().find(connection.info.channelId);
        row.graphApiVersion = "v27.0"; app.database.channels().save(row);
        boolean keepForRestart = "seed".equals(InstrumentationRegistry.getArguments().getString("sp047Phase"));
        long now = System.currentTimeMillis() - 1000;
        var scope = new DashboardQuery.ChannelScope(Platform.FACEBOOK, row.channelId, 1);
        var registry = app.analytics.registryProvider().forScopes(List.of(scope));
        MetricDefinition definition = followerDefinition(registry.definitions());
        String collection = UUID.randomUUID().toString();
        var sample = new MetricSample(definition, 0L, null, now, "COLLECTION", now,
                null, null, null, null, null, "v27.0", FollowerResult.Source.API_THAT, "QA-synthetic-no-network");
        var snapshot = new Snapshot(UUID.randomUUID().toString(),
                new Snapshot.Key(row.channelId, Snapshot.Subject.CHANNEL, row.channelId, collection),
                new Snapshot.Scope(Platform.FACEBOOK, FollowerRequest.Account.FACEBOOK_PAGE, row.channelId, row.externalAccountId, 1),
                FollowerResult.Source.API_THAT, now, now, List.of(sample));
        app.snapshots.transaction(tx -> { tx.register(definition); tx.saveSnapshot(snapshot); return null; });
        int before = attempts(context);
        try (ActivityScenario<AnalyticsDashboardActivity> activity = ActivityScenario.launch(AnalyticsDashboardActivity.class)) {
            awaitZero(activity);
            activity.onActivity(screen -> ((android.widget.Spinner) screen.findViewById(R.id.analyticsGrouping)).setSelection(2));
            awaitZero(activity);
            activity.recreate(); awaitZero(activity);
            activity.onActivity(screen -> assertEquals(2, ((android.widget.Spinner) screen.findViewById(R.id.analyticsGrouping)).getSelectedItemPosition()));
            activity.onActivity(screen -> screen.findViewById(R.id.analyticsReload).performClick());
            awaitZero(activity);
            assertEquals(before, attempts(context));
            if (keepForRestart) context.getSharedPreferences("sp047-restart-qa", 0).edit()
                    .putString("channel", row.channelId).putInt("attempts", before).commit();
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withId(R.id.analyticsDetails))
                    .check(androidx.test.espresso.assertion.ViewAssertions.matches(
                            androidx.test.espresso.matcher.ViewMatchers.hasDescendant(
                                    androidx.test.espresso.matcher.ViewMatchers.withText(org.hamcrest.Matchers.containsString("MO_PHONG SP047")))));
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            var screenshot = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
            try (var output = new java.io.FileOutputStream(new java.io.File(context.getExternalFilesDir(null), "sp047-cached-zero.png"))) {
                assertTrue(screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output));
            }
            screenshot.recycle();
        } finally {
            if (!keepForRestart) {
            app.channels.disconnect(connection.scope);
            row.status = "DISCONNECTED"; app.database.channels().save(row);
            com.socialpilot.app.data.local.analytics.RoomAnalyticsSource.retireShared(app.database, scope,
                    () -> app.snapshots.deleteRetired("FACEBOOK", row.channelId, 1));
            app.database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM channels WHERE channelId=?", new Object[]{row.channelId});
            }
        }
    }

    @Test public void verifyCachedZeroAfterOfflineProcessRestart() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        org.junit.Assume.assumeTrue("Explicit restart verification only", "verify".equals(InstrumentationRegistry.getArguments().getString("sp047Phase")));
        var preferences = context.getSharedPreferences("sp047-restart-qa", 0);
        String channel = preferences.getString("channel", null); assertNotNull(channel);
        var app = ((SocialPilotApplication) context.getApplicationContext()).container();
        try (ActivityScenario<AnalyticsDashboardActivity> activity = ActivityScenario.launch(AnalyticsDashboardActivity.class)) {
            awaitZero(activity);
            assertEquals(preferences.getInt("attempts", -1), attempts(context));
        } finally {
            var connection = app.channels.find(channel);
            if (connection != null) app.channels.disconnect(connection.scope);
            app.database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM channels WHERE channelId=?", new Object[]{channel});
            preferences.edit().clear().commit();
        }
    }

    @Test public void missingAndRateAboveHundredAreRenderedWithoutClamping() throws Exception {
        try (ActivityScenario<AnalyticsDashboardActivity> activity = ActivityScenario.launch(AnalyticsDashboardActivity.class)) {
            activity.onActivity(screen -> {
                var scope = new DashboardQuery.ChannelScope(Platform.FACEBOOK, "QA-render", 1);
                long now = System.currentTimeMillis();
                var query = new DashboardQuery(List.of(scope), "QA-rate", now - 1000, now, "Asia/Ho_Chi_Minh",
                        new DashboardQuery.Cohort(List.of()), DashboardQuery.Grouping.TOPIC, 10);
                var coverage = new Coverage(CoverageLevel.PARTIAL, CoverageLevel.PARTIAL, 0, 1, List.of());
                var missing = new MetricReading("QA-follower", null, MissingReason.NOT_SYNCED, null, new Freshness(null, null), List.of());
                var rate = new CalculatedValue("QA-rate", 150.0, null, List.of(),
                        new Bounds(now - 1000, now, null, null), coverage, new Freshness(true, now - 1000), List.of());
                var data = new DashboardData(query, EvidenceSource.MO_PHONG, DashboardData.ContentState.CONTENT,
                        List.of(new DashboardData.ChannelCard(scope, "MO_PHONG", missing, SyncState.ERROR, List.of())),
                        List.of(), List.of(new DashboardData.GrowthPoint(scope, now, true, missing)),
                        List.of(new DashboardData.WeeklyEngagement(scope, rate)), List.of(), List.of(), List.of(), List.of(),
                        coverage, now - 1000, now, SyncState.ERROR, true, List.of());
                try {
                    var render = AnalyticsDashboardActivity.class.getDeclaredMethod("render", DashboardData.class);
                    render.setAccessible(true); render.invoke(screen, data);
                } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
                String text = text(screen.findViewById(R.id.analyticsDetails));
                assertTrue(text.contains("150")); assertTrue(text.contains("—"));
                assertFalse(text.contains(": 100"));
            });
        }
    }

    static String text(android.view.View view) {
        if (view instanceof TextView label) return label.getText() + "\n";
        StringBuilder all = new StringBuilder();
        if (view instanceof android.view.ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) all.append(text(group.getChildAt(i)));
        }
        return all.toString();
    }

    private static void awaitZero(ActivityScenario<AnalyticsDashboardActivity> activity) throws Exception {
        boolean[] ready = {false};
        for (int i = 0; i < 300 && !ready[0]; i++) {
            activity.onActivity(screen -> {
                DashboardData data = new ViewModelProvider(screen).get(AnalyticsDashboardViewModel.class).data().getValue();
                boolean zero = false;
                if (data != null) for (var card : data.channelCards())
                    zero |= card.follower() != null && Long.valueOf(0).equals(card.follower().value());
                ready[0] = zero && text(screen.findViewById(R.id.analyticsDetails)).contains("MO_PHONG SP047");
            });
            if (!ready[0]) Thread.sleep(20);
        }
        assertTrue("Expected cached zero from default repository", ready[0]);
    }
    private static MetricDefinition followerDefinition(List<MetricDefinition> definitions) {
        for (MetricDefinition definition : definitions) if (definition.metricKey().equals("FOLLOWER_COUNT")) return definition;
        throw new AssertionError("Canonical follower definition required");
    }
    private static int attempts(Context context) {
        try (Cursor rows = ((SocialPilotApplication) context.getApplicationContext()).container().database
                .getOpenHelper().getReadableDatabase().query("SELECT COUNT(*) FROM metric_collection_attempts")) {
            assertTrue(rows.moveToFirst()); return rows.getInt(0);
        }
    }
    private static ChannelEntity channel() {
        ChannelEntity row = new ChannelEntity(); row.channelId = UUID.randomUUID().toString();
        row.platform = "FACEBOOK"; row.accountType = "PAGE"; row.externalAccountId = "QA-" + row.channelId;
        row.displayName = "MO_PHONG SP047"; row.status = "CONNECTED"; row.connectionRevision = 1;
        row.graphApiVersion = "v27.0"; row.credentialRef = "QA-no-credential"; row.credentialRevision = "QA";
        return row;
    }
}
