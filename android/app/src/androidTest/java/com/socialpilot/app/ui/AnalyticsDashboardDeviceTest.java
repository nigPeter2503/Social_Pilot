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
        var definition = registry.definitions().stream().filter(d -> d.metricKey().equals("FOLLOWER_COUNT")).findFirst().orElseThrow();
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
                            androidx.test.espresso.matcher.ViewMatchers.withText(org.hamcrest.Matchers.containsString("MO_PHONG SP047"))));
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
                String text = ((TextView) screen.findViewById(R.id.analyticsDetails)).getText().toString();
                assertTrue(text.contains("150.0")); assertTrue(text.contains("—"));
                assertFalse(text.contains(": 100"));
            });
        }
    }

    private static void awaitZero(ActivityScenario<AnalyticsDashboardActivity> activity) throws Exception {
        boolean[] ready = {false};
        for (int i = 0; i < 300 && !ready[0]; i++) {
            activity.onActivity(screen -> {
                DashboardData data = new ViewModelProvider(screen).get(AnalyticsDashboardViewModel.class).data().getValue();
                ready[0] = data != null && data.channelCards().stream().anyMatch(card ->
                        card.follower() != null && Long.valueOf(0).equals(card.follower().value()))
                        && ((TextView) screen.findViewById(R.id.analyticsDetails)).getText().toString().contains("MO_PHONG SP047");
            });
            if (!ready[0]) Thread.sleep(20);
        }
        assertTrue("Expected cached zero from default repository", ready[0]);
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
