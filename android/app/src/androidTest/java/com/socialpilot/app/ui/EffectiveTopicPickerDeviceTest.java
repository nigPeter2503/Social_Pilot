package com.socialpilot.app.ui;

import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import android.app.Activity;
import android.widget.*;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.publishedpost.*;
import com.socialpilot.app.domain.contract.analytics.*;
import com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.*;
import com.socialpilot.app.domain.contract.social.Platform;
import java.util.*;
import org.junit.Test;

/** Ranking DTO is synthetic; scoped source URL resolves through the real Room repository. */
public final class EffectiveTopicPickerDeviceTest {
    @Test public void choosingOwnedCachedTopPostFillsBriefWithoutSaving() throws Exception { pick(true); }
    @Test public void missingPermalinkKeepsPickerOpenWithoutCreatingBrief() throws Exception { pick(false); }

    private void pick(boolean hasLink) throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var context = instrumentation.getTargetContext();
        org.junit.Assume.assumeTrue("Private QA required", context.getPackageName().equals("com.socialpilot.app.sp047qa"));
        var app = ((SocialPilotApplication) context.getApplicationContext()).container();
        var channel = app.channels.save(new com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse(
                UUID.randomUUID().toString(), "FACEBOOK", "QA-" + UUID.randomUUID(), "PAGE", "MO_PHONG source picker",
                "QA-fixture-not-real-token", null, "bearer", null));
        var row = app.database.channels().find(channel.info.channelId); row.graphApiVersion = "v27.0"; app.database.channels().save(row);
        var scope = PublishedPostScope.from(channel.info);
        String external = "QA-post-" + UUID.randomUUID(), topic = "MO_PHONG topic " + UUID.randomUUID();
        String url = "https://www.facebook.com/qa-post";
        long now = System.currentTimeMillis();
        var posts = PublishedPostRepository.forProduction(new CommentRoomStore(app.database).posts);
        var written = posts.upsert(new PublishedPostInput(scope, external,
                new PublishedPostInput.Ownership(scope, external, "QA-ownership"), topic, hasLink ? url : null,
                now - 1000, now - 500, now, PublishedPostInput.Source.API_THAT, "QA-synthetic-metadata"));
        assertEquals(PublishedPostRepository.Status.COMMITTED, written.status);
        String postId = written.entries.get(0).post.id;
        var queryScope = new DashboardQuery.ChannelScope(Platform.FACEBOOK, channel.info.channelId, channel.scope.connectionRevision);
        String metricId = reactionDefinition(app.analytics.registryProvider().forScopes(List.of(queryScope)).definitions());
        try (ActivityScenario<MainActivity> main = ActivityScenario.launch(MainActivity.class)) {
            main.onActivity(screen -> screen.findViewById(R.id.openSuggestionsButton).performClick());
            onView(withId(R.id.effectiveSuggestions)).perform(scrollTo(), click());
            AnalyticsDashboardActivity[] picker = {null}; DashboardData[] current = {null};
            for (int i = 0; i < 300 && current[0] == null; i++) {
                instrumentation.runOnMainSync(() -> {
                    picker[0] = resumed(AnalyticsDashboardActivity.class);
                    if (picker[0] == null) return;
                    var model = new ViewModelProvider(picker[0]).get(AnalyticsDashboardViewModel.class);
                    var choices = model.choices().getValue();
                    if (choices != null) for (int index = 0; index < choices.size(); index++) {
                        if (metricId.equals(choices.get(index).query().metricDefinitionId())
                                && ((Spinner) picker[0].findViewById(R.id.analyticsSelector)).getSelectedItemPosition() != index) {
                            ((Spinner) picker[0].findViewById(R.id.analyticsSelector)).setSelection(index); return;
                        }
                    }
                    var data = model.data().getValue();
                    if (data != null && metricId.equals(data.query().metricDefinitionId()) && data.contentState() != DashboardData.ContentState.UNAVAILABLE
                            && data.query().cohort().cohortPostIds().contains(postId)) current[0] = data;
                });
                if (current[0] == null) Thread.sleep(20);
            }
            assertNotNull("Expected real scoped cached query", current[0]);
            instrumentation.runOnMainSync(() -> {
                DashboardData data = current[0];
                var metric = new CalculatedValue(data.query().metricDefinitionId(), 1L, null, List.of(),
                        new Bounds(data.query().requestedStart(), data.query().requestedEnd(), null, null),
                        data.coverage(), new Freshness(false, now), List.of());
                var metadata = new DashboardData.PostMetadata(data.query().scopes().get(0), postId, topic, now - 1000, "QA-topic", "PHOTO");
                var fixture = new DashboardData(data.query(), EvidenceSource.API_THAT, DashboardData.ContentState.CONTENT,
                        data.channelCards(), data.postMetrics(), data.growthPoints(), data.weeklyEngagement(),
                        List.of(new DashboardData.TopPost(metadata, metric, 1)), List.of(), data.groupedMetrics(), data.goals(),
                        data.coverage(), data.lastSuccessAt(), data.lastAttemptAt(), data.syncState(), true, data.errors());
                var model = new ViewModelProvider(picker[0]).get(AnalyticsDashboardViewModel.class);
                model.stop(); // Freeze the ranking fixture; source URL lookup below remains the real Room path.
                ((MutableLiveData<DashboardData>) model.data()).setValue(fixture);
                LinearLayout choices = picker[0].findViewById(R.id.analyticsTopChoices);
                assertEquals(1, choices.getChildCount()); choices.getChildAt(0).performClick();
            });
            boolean[] completed = {false};
            for (int i = 0; i < 300 && !completed[0]; i++) {
                instrumentation.runOnMainSync(() -> {
                    if (hasLink) {
                        MainActivity screen = resumed(MainActivity.class);
                        completed[0] = screen != null && topic.equals(((EditText) screen.findViewById(R.id.topicInput)).getText().toString());
                        if (completed[0]) assertEquals(url, ((EditText) screen.findViewById(R.id.sourceInput)).getText().toString());
                    } else {
                        AnalyticsDashboardActivity screen = resumed(AnalyticsDashboardActivity.class);
                        completed[0] = screen != null && screen.getString(R.string.suggestions_effective_unavailable)
                                .contentEquals(((TextView) screen.findViewById(R.id.analyticsStatus)).getText());
                    }
                });
                if (!completed[0]) Thread.sleep(20);
            }
            assertTrue(completed[0]); assertEquals(0, app.database.briefs().countByTopic(topic));
            if (!hasLink) {
                instrumentation.runOnMainSync(() -> resumed(AnalyticsDashboardActivity.class).finish());
                instrumentation.waitForIdleSync();
                instrumentation.runOnMainSync(() -> { var screen = resumed(TopicSuggestionsActivity.class); if (screen != null) screen.finish(); });
            }
        } finally {
            app.channels.disconnect(channel.scope);
            app.database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM published_posts WHERE id=?", new Object[]{postId});
            app.database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM channels WHERE channelId=?", new Object[]{channel.info.channelId});
        }
    }
    private static String reactionDefinition(List<com.socialpilot.app.data.local.snapshot.MetricDefinition> definitions) {
        for (var definition : definitions) if (definition.metricKey().equals("REACTION_COUNT")) return definition.definitionId();
        throw new AssertionError("REACTION_COUNT definition required");
    }
    private static <T extends Activity> T resumed(Class<T> type) {
        for (Activity activity : ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))
            if (type.isInstance(activity)) return type.cast(activity);
        return null;
    }
}
