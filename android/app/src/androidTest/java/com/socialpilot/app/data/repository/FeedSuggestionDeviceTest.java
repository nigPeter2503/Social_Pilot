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
    @Test public void cachedFeedItemFillsBriefWithoutSaving() {
        SocialPilotApplication app = (SocialPilotApplication) InstrumentationRegistry
                .getInstrumentation().getTargetContext().getApplicationContext();
        String topic = "SP038 feed " + UUID.randomUUID();
        String url = "https://news.example.com/one";
        String feed = "https://news.example.com/rss.xml";
        Context context = app.getApplicationContext();
        context.getSharedPreferences("sp038_public_feed_v1", Context.MODE_PRIVATE)
                .edit().clear().commit();
        FeedSuggestionCache cache = new FeedSuggestionCache(context);
        cache.save(new FeedSuggestionRepository.Result(feed,
                Collections.singletonList(new FeedSuggestionRepository.Item(topic, url,
                        feed, 1796000400000L, System.currentTimeMillis())), null));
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
