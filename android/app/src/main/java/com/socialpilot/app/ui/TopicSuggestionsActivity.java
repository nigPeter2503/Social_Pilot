package com.socialpilot.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.core.NetworkStatus;
import com.socialpilot.app.data.repository.FeedSuggestionCache;
import com.socialpilot.app.data.repository.FeedSuggestionRepository;
import com.socialpilot.app.databinding.ActivityTopicSuggestionsBinding;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;

/** Public feed suggestions are user-selected sources, never automatic AI or publishing actions. */
public final class TopicSuggestionsActivity extends AppCompatActivity {
    public static final String TOPIC = "suggestedTopic";
    public static final String SOURCE_URL = "suggestedSourceUrl";
    private final androidx.activity.result.ActivityResultLauncher<Intent> effective = registerForActivityResult(
            new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    setResult(RESULT_OK, result.getData()); finish();
                }
            });

    private EditText feedInput;
    private Button refresh;
    private TextView status;
    private LinearLayout list;
    private FeedSuggestionCache cache;
    private final FeedSuggestionRepository repository = new FeedSuggestionRepository();
    private int generation;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        var binding = ActivityTopicSuggestionsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        PrototypeChrome.applyInsets(getWindow(), binding.getRoot());
        PrototypeChrome.stackAtLargeText(binding.suggestionTabs);
        binding.header.headerTitle.setText(R.string.suggestions_title);
        binding.header.headerBack.setOnClickListener(view -> finish());
        binding.feedSuggestions.setSelected(true);
        feedInput = binding.feedUrlInput;
        refresh = binding.feedRefreshButton;
        status = binding.suggestionStatus;
        list = binding.suggestionList;
        cache = new FeedSuggestionCache(this);
        binding.effectiveSuggestions.setOnClickListener(view -> effective.launch(
                new Intent(this, AnalyticsDashboardActivity.class).putExtra(AnalyticsDashboardActivity.PICK_TOPIC, true)));
        if (savedInstanceState == null) feedInput.setText(cache.lastFeedUrl());
        showCache();
        feedInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable text) {
                generation++;
                refresh.setEnabled(true);
                showCache();
            }
        });
        refresh.setOnClickListener(view -> refresh());
    }

    @Override protected void onRestoreInstanceState(Bundle state) {
        super.onRestoreInstanceState(state);
        showCache();
    }

    @Override protected void onDestroy() {
        generation++;
        super.onDestroy();
    }

    private void showCache() {
        List<FeedSuggestionRepository.Item> items = cache.load(
                String.valueOf(feedInput.getText()).trim());
        render(items);
        if (!items.isEmpty()) {
            status.setText(getString(R.string.suggestions_cached,
                    DateFormat.getDateTimeInstance().format(new Date(items.get(0).fetchedAtMillis))));
        }
    }

    private void refresh() {
        String feedUrl = String.valueOf(feedInput.getText()).trim();
        if (feedUrl.isEmpty()) {
            status.setText(R.string.suggestions_invalid);
            return;
        }
        if (!NetworkStatus.of(this).isOnline()) {
            showCache();
            status.setText(R.string.suggestions_offline);
            return;
        }
        int request = ++generation;
        refresh.setEnabled(false);
        status.setText(R.string.suggestions_loading);
        SocialPilotApplication app = (SocialPilotApplication) getApplication();
        app.container().io.execute(() -> {
            FeedSuggestionRepository.Result result = repository.fetch(feedUrl,
                    System.currentTimeMillis());
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || request != generation) return;
                refresh.setEnabled(true);
                if (!feedUrl.equals(String.valueOf(feedInput.getText()).trim())) return;
                if (result.isSuccess()) {
                    cache.save(result);
                    feedInput.setText(result.feedUrl);
                    render(result.items);
                    status.setText(result.items.isEmpty() ? getString(R.string.suggestions_empty)
                            : getString(R.string.suggestions_ready, result.items.size()));
                } else {
                    showCache();
                    status.setText(result.failure == FeedSuggestionRepository.Failure.INVALID_URL
                            ? getString(R.string.suggestions_invalid)
                            : getString(R.string.suggestions_failed, result.failure.name()));
                }
            });
        });
    }

    private void render(List<FeedSuggestionRepository.Item> items) {
        list.removeAllViews();
        if (items.isEmpty()) {
            status.setText(R.string.suggestions_empty);
            return;
        }
        for (FeedSuggestionRepository.Item item : items) {
            String when = item.publishedAtMillis > 0 ? DateFormat.getDateInstance(DateFormat.SHORT)
                    .format(new Date(item.publishedAtMillis)) : null;
            String host = android.net.Uri.parse(item.url).getHost();
            String source = getString(R.string.suggestions_source, host == null ? item.url : host);
            var option = UiKit.linkRow(list, R.drawable.sp_nav_drafts, item.title,
                    when == null ? source : source + ", " + when, view -> {
                if (!item.feedUrl.equals(String.valueOf(feedInput.getText()).trim())) return;
                setResult(RESULT_OK, new Intent().putExtra(TOPIC, item.title)
                        .putExtra(SOURCE_URL, item.url));
                finish();
            });
            option.getRoot().setContentDescription(getString(R.string.suggestions_use) + " " + item.title);
        }
    }
}
