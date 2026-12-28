package com.socialpilot.app.ui;

import android.os.Bundle;
import android.widget.*;
import android.view.View;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.socialpilot.app.R;
import com.socialpilot.app.domain.contract.analytics.*;
import com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.*;
import java.text.DateFormat;
import java.util.*;

/** SP-047/SP-049 read-side UI: displays repository values without recomputing metrics. */
public final class AnalyticsDashboardActivity extends AppCompatActivity {
    public static final String PICK_TOPIC = "pickEffectiveTopic";
    private AnalyticsDashboardViewModel model;
    private Spinner selector;
    private TextView status, details;
    private boolean active;
    private long sourceGeneration;
    private long goalListGeneration;
    private long goalPickerGeneration;
    private androidx.appcompat.app.AlertDialog goalDialog;
    private boolean picking;
    private DashboardQuery displayedQuery;
    private List<DashboardData.TopPost> displayedTopPosts = Collections.emptyList();
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state); setContentView(R.layout.activity_analytics_dashboard);
        PrototypeChrome.applyInsets(getWindow(), findViewById(android.R.id.content));
        model = new ViewModelProvider(this).get(AnalyticsDashboardViewModel.class);
        selector = findViewById(R.id.analyticsSelector);
        findViewById(R.id.analyticsGoalForm).setOnClickListener(v -> loadGoals(true));
        status = findViewById(R.id.analyticsStatus); details = findViewById(R.id.analyticsDetails);
        findViewById(R.id.analyticsBack).setOnClickListener(v -> finish());
        findViewById(R.id.analyticsReload).setOnClickListener(v -> model.reloadChoices());
        model.choices().observe(this, options -> {
            List<String> labels = new ArrayList<>();
            for (var option : options) labels.add(choiceLabel(option));
            ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                    android.R.layout.simple_spinner_item, labels);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            selector.setAdapter(adapter);
            selector.setSelection(Math.min(model.selection(), Math.max(0, options.size() - 1)));
            status.setText(options.isEmpty() ? R.string.analytics_no_channels : R.string.analytics_loading);
            findViewById(R.id.analyticsReload).setEnabled(!options.isEmpty());
        });
        selector.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (active) { goalPickerGeneration++; model.select(position); loadGoals(false); }
            }
            public void onNothingSelected(AdapterView<?> parent) { }
        });
        Spinner grouping = findViewById(R.id.analyticsGrouping);
        ArrayAdapter<CharSequence> groups = ArrayAdapter.createFromResource(this, R.array.analytics_groups,
                android.R.layout.simple_spinner_item);
        groups.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        grouping.setAdapter(groups); grouping.setSelection(model.grouping());
        grouping.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) { model.group(position); }
            public void onNothingSelected(AdapterView<?> parent) { }
        });
        model.failed().observe(this, failed -> { if (Boolean.TRUE.equals(failed)) status.setText(R.string.analytics_unavailable); });
        model.data().observe(this, this::render);
    }
    @Override protected void onStart() { super.onStart(); active = true; model.select(model.selection()); }
    @Override protected void onStop() {
        active = false; goalListGeneration++; goalPickerGeneration++; sourceGeneration++; picking = false;
        if (goalDialog != null) goalDialog.dismiss(); goalDialog = null;
        model.stop(); super.onStop();
    }
    private DashboardQuery.ChannelScope goalScope() {
        var choices = model.choices().getValue();
        int selected = model.selection();
        return choices != null && selected >= 0 && selected < choices.size()
                && choices.get(selected).query().scopes().size() == 1
                ? choices.get(selected).query().scopes().get(0) : null;
    }
    private void loadGoals(boolean showPicker) {
        long request = showPicker ? ++goalPickerGeneration : ++goalListGeneration;
        TextView summary = findViewById(R.id.analyticsGoalSummary);
        var scope = goalScope();
        if (!active || scope == null) {
            summary.setText(R.string.goal_form_select_channel);
            if (showPicker) Toast.makeText(this, R.string.goal_form_select_channel, Toast.LENGTH_LONG).show();
            return;
        }
        long epoch = model.scopeVersion();
        var app = ((com.socialpilot.app.SocialPilotApplication)getApplication()).container();
        var access = app.goalForms;
        summary.setText(R.string.goal_form_loading);
        app.io.execute(() -> {
            com.socialpilot.app.data.repository.goal.GoalFormAccess.Listing loaded;
            try { loaded = access.list(new com.socialpilot.app.data.repository.goal.GoalFormAccess.Selection(
                    scope.channelId(), scope.connectionRevision(), null)); }
            catch (RuntimeException unavailable) { loaded = null; }
            var result = loaded;
            runOnUiThread(() -> {
                if (!active || request != (showPicker ? goalPickerGeneration : goalListGeneration) || epoch != model.scopeVersion()
                        || access != app.goalForms || !scope.equals(goalScope())) return;
                if (result == null || !result.available()) { summary.setText(R.string.goal_form_unavailable); return; }
                var goals = result.goals();
                String[] labels = new String[goals.size() + 1]; labels[0] = getString(R.string.goal_form_create);
                for (int i = 0; i < goals.size(); i++) labels[i+1] =
                        getString(goals.get(i).kind() == com.socialpilot.app.domain.goal.GoalDefinition.Kind.FOLLOWER_LEVEL
                                ? R.string.analytics_goal_followers : R.string.analytics_goal_engagement)
                                + " · " + goals.get(i).target().toPlainString();
                summary.setText(goals.isEmpty() ? getString(R.string.analytics_no_goals)
                        : android.text.TextUtils.join("\n", java.util.Arrays.copyOfRange(labels, 1, labels.length)));
                if (!showPicker) return;
                if (goalDialog != null) goalDialog.dismiss();
                goalDialog = new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.goal_form_title)
                        .setItems(labels, (dialog, index) -> {
                            if (!active || request != goalPickerGeneration || epoch != model.scopeVersion()
                                    || access != app.goalForms || !scope.equals(goalScope())) return;
                            var intent = new android.content.Intent(this, com.socialpilot.app.ui.goal.GoalFormActivity.class)
                                    .putExtra("channelId", scope.channelId()).putExtra("connectionRevision", scope.connectionRevision());
                            if (index > 0) intent.putExtra("goalId", goals.get(index-1).goalId());
                            startActivity(intent);
                        }).create();
                goalDialog.show();
            });
        });
    }
    private String time(Long value) {
        if (value == null) return getString(R.string.dashboard_time_unknown);
        DateFormat format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT,
                getResources().getConfiguration().locale);
        format.setTimeZone(TimeZone.getTimeZone("Asia/Ho_Chi_Minh")); return format.format(new Date(value));
    }
    private String missing(Object reason) {
        if (reason == null) return getString(R.string.dashboard_reason_unknown);
        String code = reason.toString();
        int id = getResources().getIdentifier("analytics_reason_" + code.toLowerCase(Locale.ROOT), "string", getPackageName());
        return getString(id == 0 ? R.string.dashboard_reason_unknown : id);
    }
    private String choiceLabel(AnalyticsDashboardViewModel.Selection selection) {
        if (selection == null) return getString(R.string.analytics_selector);
        int id = getResources().getIdentifier("analytics_metric_" + selection.metricKey().toLowerCase(Locale.ROOT),
                "string", getPackageName());
        return selection.label() + " · " + getString(id == 0 ? R.string.analytics_selector : id);
    }
    private String metricLabel(String definitionId) { return choiceLabel(model.choice(definitionId)); }
    private String reading(MetricReading reading) {
        if (reading == null) return "—";
        return value(reading.value(), reading.missingReason(), reading.freshness(), reading.provenance(), model.unit(reading.definitionId()));
    }
    private String calculated(CalculatedValue value) {
        if (value == null) return "—";
        return value(value.value(), value.reason(), value.freshness(), value.provenance(), model.unit(value.definitionId()));
    }
    private String value(Number number, Object reason, Freshness freshness, List<MetricSource> sources, String unit) {
        String result = number == null ? "— · " + missing(reason) : number.toString() + ("PERCENT".equals(unit) ? "%" : "");
        if (number != null && reason != null) result += " · " + missing(reason);
        if (freshness != null && Boolean.TRUE.equals(freshness.isStale())) result += " · " + getString(R.string.analytics_stale);
        if (!sources.isEmpty()) {
            MetricSource source = sources.get(0);
            result += "\n" + getString(R.string.analytics_observed, time(source.observedAt()), time(source.collectedAt()));
        }
        return result;
    }
    private void render(DashboardData data) {
        loadGoals(false);
        if (data == null || !Objects.equals(displayedQuery, data.query()) || !displayedTopPosts.equals(data.topPosts())) {
            sourceGeneration++; picking = false;
        }
        displayedQuery = data == null ? null : data.query();
        displayedTopPosts = data == null ? Collections.emptyList() : data.topPosts();
        LinearLayout topChoices = findViewById(R.id.analyticsTopChoices);
        topChoices.removeAllViews();
        boolean picker = getIntent().getBooleanExtra(PICK_TOPIC, false);
        topChoices.setVisibility(picker ? View.VISIBLE : View.GONE);
        details.setText("");
        ((AnalyticsGrowthView) findViewById(R.id.analyticsChart)).setPoints(
                data == null ? Collections.emptyList() : data.growthPoints());
        findViewById(R.id.analyticsChart).setVisibility(data == null || data.growthPoints().isEmpty() ? View.GONE : View.VISIBLE);
        if (data == null) return;
        if (picker && data.source() == EvidenceSource.API_THAT) {
            for (var post : data.topPosts()) {
                if (post.selectedMetric() == null || post.selectedMetric().value() == null) continue;
                Button use = new Button(this);
                use.setText(getString(R.string.suggestions_effective_use,
                        post.post().title() == null ? getString(R.string.analytics_posts) : post.post().title()));
                use.setOnClickListener(view -> chooseTopic(data.query(), post));
                topChoices.addView(use);
            }
            if (topChoices.getChildCount() == 0) {
                TextView empty = new TextView(this); empty.setText(R.string.suggestions_effective_empty);
                topChoices.addView(empty);
            }
        }
        if (data.contentState() == DashboardData.ContentState.UNAVAILABLE) {
            status.setText(R.string.analytics_unavailable);
        } else status.setText(getString(R.string.analytics_cache_status,
                getString(data.source() == EvidenceSource.API_THAT ? R.string.analytics_source_api : R.string.dashboard_fixture), time(data.lastSuccessAt()),
                data.coverage().includedCount(), data.coverage().totalCount()));
        StringBuilder text = new StringBuilder();
        for (var card : data.channelCards()) text.append(card.displayName()).append("\n")
                .append(getString(R.string.dashboard_followers)).append(": ").append(reading(card.follower())).append("\n\n");
        text.append(getString(R.string.analytics_posts)).append("\n");
        for (var post : data.postMetrics()) {
            text.append(post.post().title() == null ? post.post().postId() : post.post().title()).append("\n");
            for (var metric : post.readings()) text.append(metricLabel(metric.definitionId())).append(": ").append(reading(metric)).append("\n");
            for (var metric : post.calculated()) text.append(metricLabel(metric.definitionId())).append(": ").append(calculated(metric)).append("\n");
        }
        text.append("\n").append(getString(R.string.analytics_growth)).append("\n");
        for (var point : data.growthPoints()) text.append(time(point.observedAt())).append(": ")
                .append(reading(point.reading())).append("\n");
        text.append("\n").append(getString(R.string.analytics_weekly)).append("\n");
        for (var metric : data.weeklyEngagement()) text.append(calculated(metric.metric())).append("\n");
        text.append("\n").append(getString(R.string.analytics_top)).append("\n");
        for (var post : data.topPosts()) text.append(post.rank()).append(". ")
                .append(post.post().title() == null ? post.post().postId() : post.post().title()).append(": ").append(calculated(post.selectedMetric())).append("\n");
        text.append("\n").append(getString(R.string.analytics_groups)).append("\n");
        for (var group : data.groupedMetrics()) text.append(group.label()).append(": ").append(calculated(group.metric())).append("\n");
        if (!data.errors().isEmpty()) text.append("\n\n").append(getString(R.string.analytics_cached_error));
        details.setText(text.toString());
    }

    private void chooseTopic(DashboardQuery query, DashboardData.TopPost top) {
        if (picking || !active || !query.scopes().contains(top.post().scope())
                || !query.cohort().cohortPostIds().contains(top.post().postId())) return;
        picking = true;
        long ticket = sourceGeneration;
        long scopeVersion = model.scopeVersion();
        status.setText(R.string.suggestions_effective_checking);
        var app = ((com.socialpilot.app.SocialPilotApplication) getApplication()).container();
        app.io.execute(() -> {
            String topic = null, url = null;
            try {
                var scope = top.post().scope();
                var row = app.database.channels().find(scope.channelId());
                if (row != null && row.connectionRevision == scope.connectionRevision()
                        && row.platform.equals(scope.platform().name())) {
                    var storedScope = new com.socialpilot.app.data.local.publishedpost.PublishedPostScope(scope.platform(),
                            com.socialpilot.app.domain.contract.social.AccountType.valueOf(row.accountType),
                            row.channelId, row.connectionRevision, row.externalAccountId);
                    var repository = com.socialpilot.app.data.local.publishedpost.PublishedPostRepository.forProduction(
                            new com.socialpilot.app.data.local.commentsync.CommentRoomStore(app.database).posts);
                    var result = repository.lookupByLocalId(storedScope, top.post().postId());
                    if (result.status == com.socialpilot.app.data.local.publishedpost.PublishedPostRepository.Status.FOUND
                            && result.post != null && result.post.permalink != null
                            && result.post.permalink.equals(com.socialpilot.app.domain.editor.SharedUrlParser.firstPublicWebUrl(result.post.permalink))) {
                        url = result.post.permalink;
                        topic = top.post().title();
                        if (topic == null || topic.trim().isEmpty()) topic = result.post.content;
                        if (topic != null && topic.codePointCount(0, topic.length()) > 300)
                            topic = topic.substring(0, topic.offsetByCodePoints(0, 300));
                    }
                }
            } catch (RuntimeException unavailable) { /* Keep the form intact; never substitute a fabricated URL. */ }
            String selectedTopic = topic, selectedUrl = url;
            runOnUiThread(() -> {
                if (!active || ticket != sourceGeneration || scopeVersion != model.scopeVersion()
                        || isFinishing() || isDestroyed()) return;
                picking = false;
                DashboardData current = model.data().getValue();
                if (selectedTopic == null || selectedTopic.trim().isEmpty() || selectedUrl == null
                        || current == null || !query.equals(current.query()) || !current.topPosts().contains(top)) {
                    status.setText(R.string.suggestions_effective_unavailable); return;
                }
                setResult(RESULT_OK, new android.content.Intent().putExtra(TopicSuggestionsActivity.TOPIC, selectedTopic)
                        .putExtra(TopicSuggestionsActivity.SOURCE_URL, selectedUrl));
                finish();
            });
        });
    }
}
