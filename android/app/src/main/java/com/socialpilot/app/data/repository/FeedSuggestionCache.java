package com.socialpilot.app.data.repository;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

/** A bounded local copy of one public feed, kept for offline reading. */
public final class FeedSuggestionCache {
    private static final Type ITEM_LIST = new TypeToken<List<FeedSuggestionRepository.Item>>() { }.getType();
    private final SharedPreferences preferences;
    private final Gson gson = new Gson();

    public FeedSuggestionCache(Context context) {
        preferences = context.getApplicationContext().getSharedPreferences(
                "sp038_public_feed_v1", Context.MODE_PRIVATE);
    }

    public String lastFeedUrl() { return preferences.getString("feedUrl", ""); }

    public List<FeedSuggestionRepository.Item> load(String feedUrl) {
        if (!feedUrl.equals(lastFeedUrl())) return new ArrayList<>();
        try {
            List<FeedSuggestionRepository.Item> items = gson.fromJson(
                    preferences.getString("items", "[]"), ITEM_LIST);
            return items == null ? new ArrayList<>() : new ArrayList<>(items);
        } catch (RuntimeException badCache) {
            return new ArrayList<>();
        }
    }

    public void save(FeedSuggestionRepository.Result result) {
        if (!result.isSuccess()) return;
        List<FeedSuggestionRepository.Item> bounded = result.items.size() > 20
                ? result.items.subList(0, 20) : result.items;
        preferences.edit().putString("feedUrl", result.feedUrl)
                .putString("items", gson.toJson(bounded, ITEM_LIST)).apply();
    }
}
