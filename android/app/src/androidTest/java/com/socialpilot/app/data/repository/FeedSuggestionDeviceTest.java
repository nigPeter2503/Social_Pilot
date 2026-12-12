package com.socialpilot.app.data.repository;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;

import android.content.Context;
import android.widget.EditText;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.ui.MainActivity;
import java.util.Collections;
import java.util.UUID;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public final class FeedSuggestionDeviceTest {
    @Test public void explicitlySelectedPublicFeedCanBeReadWithoutCreatingBrief() {
        String feed = InstrumentationRegistry.getArguments().getString("sp038LiveFeed");
        org.junit.Assume.assumeTrue("Explicit public feed required for this live smoke test", feed != null);
        long now = System.currentTimeMillis();
        FeedSuggestionRepository.Result result = new FeedSuggestionRepository().fetch(feed, now);
        org.junit.Assert.assertTrue("Feed result: " + result.failure, result.isSuccess());
        org.junit.Assert.assertFalse(result.items.isEmpty());
        org.junit.Assert.assertTrue(result.items.size() <= 20);
        for (FeedSuggestionRepository.Item item : result.items) {
            org.junit.Assert.assertFalse(item.title.trim().isEmpty());
            assertEquals(now, item.fetchedAtMillis);
            assertEquals(result.feedUrl, item.feedUrl);
            org.junit.Assert.assertTrue(item.url.startsWith("https://") || item.url.startsWith("http://"));
        }
        android.os.Bundle evidence = new android.os.Bundle();
        evidence.putString("publicFeed", result.feedUrl);
        evidence.putInt("itemCount", result.items.size());
        evidence.putLong("fetchedAtMillis", now);
        InstrumentationRegistry.getInstrumentation().sendStatus(2, evidence);
    }
    @Test public void recreatedCacheSurvivesAndEditingFeedRemovesOldChoices() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String feed = "https://news.example.com/cache-test.xml";
        android.content.SharedPreferences preferences = context.getSharedPreferences("sp038_public_feed_v1", Context.MODE_PRIVATE);
        preferences.edit().clear().commit();
        new FeedSuggestionCache(context).save(new FeedSuggestionRepository.Result(feed,
                Collections.singletonList(new FeedSuggestionRepository.Item("Cached", "https://news.example.com/a",
                        feed, 0, 100)), null));
        try (ActivityScenario<com.socialpilot.app.ui.TopicSuggestionsActivity> activity =
                     ActivityScenario.launch(com.socialpilot.app.ui.TopicSuggestionsActivity.class)) {
            activity.onActivity(screen -> assertEquals(1, ((android.widget.LinearLayout) screen.findViewById(R.id.suggestionList)).getChildCount()));
            activity.recreate();
            activity.onActivity(screen -> {
                android.widget.LinearLayout list = screen.findViewById(R.id.suggestionList);
                assertEquals(1, list.getChildCount());
                ((EditText) screen.findViewById(R.id.feedUrlInput)).setText("https://other.example.com/feed.xml");
                assertEquals(0, list.getChildCount());
                ((EditText) screen.findViewById(R.id.feedUrlInput)).setText(feed);
                assertEquals(1, list.getChildCount());
            });
        } finally { preferences.edit().clear().commit(); }
    }

    @Test public void strictParserWorksOnAndroidAndFailedRefreshKeepsCache() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String feed = "https://news.example.com/parser-test.xml";
        android.content.SharedPreferences preferences = context.getSharedPreferences("sp038_public_feed_v1", Context.MODE_PRIVATE);
        preferences.edit().clear().commit();
        try {
            org.junit.Assert.assertNull(FeedSuggestionRepository.parse(feed, "<rss><channel>", 200));
            java.util.List<FeedSuggestionRepository.Item> good = FeedSuggestionRepository.parse(feed,
                    "<a:feed xmlns:a='http://www.w3.org/2005/Atom' xml:base='https://publisher.example.org/'>"
                            + "<a:entry><a:title>Café</a:title><a:link rel='self' href='x.xml'/>"
                            + "<a:link href='article' rel='alternate'/><a:updated>2026-11-30T08:00:00+05:30</a:updated>"
                            + "</a:entry></a:feed>", 100);
            assertEquals(1, good.size());
            assertEquals("https://publisher.example.org/article", good.get(0).url);
            org.junit.Assert.assertTrue(good.get(0).publishedAtMillis > 0);
            FeedSuggestionCache cache = new FeedSuggestionCache(context);
            cache.save(new FeedSuggestionRepository.Result(feed, good, null));
            cache.save(new FeedSuggestionRepository.Result(feed, Collections.emptyList(), FeedSuggestionRepository.Failure.NON_FEED));
            assertEquals("Café", cache.load(feed).get(0).title);
            assertEquals(100, cache.load(feed).get(0).fetchedAtMillis);
        } finally { preferences.edit().clear().commit(); }
    }
    @Test public void cachedFeedItemFillsBriefWithoutSaving() {
        SocialPilotApplication app = (SocialPilotApplication) InstrumentationRegistry
                .getInstrumentation().getTargetContext().getApplicationContext();
        String topic = "Release <beta> notes " + UUID.randomUUID();
        String url = "https://news.example.com/one";
        String feed = "https://news.example.com/rss.xml";
        Context context = app.getApplicationContext();
        context.getSharedPreferences("sp038_public_feed_v1", Context.MODE_PRIVATE)
                .edit().clear().commit();
        FeedSuggestionCache cache = new FeedSuggestionCache(context);
        cache.save(new FeedSuggestionRepository.Result(feed,
                FeedSuggestionRepository.parse(feed,
                        "<feed xmlns='http://www.w3.org/2005/Atom'><entry><title type='text'>"
                                + topic.replace("<", "&lt;").replace(">", "&gt;")
                                + "</title><link href='" + url + "'/></entry></feed>",
                        System.currentTimeMillis()), null));
        try (ActivityScenario<MainActivity> activity = ActivityScenario.launch(MainActivity.class)) {
            activity.onActivity(screen -> screen.findViewById(R.id.openSuggestionsButton)
                    .performClick());
            onView(withContentDescription(containsString(topic))).perform(click());
            activity.onActivity(screen -> {
                assertEquals(topic, ((EditText) screen.findViewById(R.id.topicInput))
                        .getText().toString());
                assertEquals(url, ((EditText) screen.findViewById(R.id.sourceInput))
                        .getText().toString());
            });
            assertEquals(0, app.container().database.briefs().countByTopic(topic));
        } finally {
            context.getSharedPreferences("sp038_public_feed_v1", Context.MODE_PRIVATE)
                    .edit().clear().commit();
        }
    }
}
