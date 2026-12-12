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
    private AnalyticsDashboardViewModel model;
    private Spinner selector;
    private TextView status, details;
    private boolean active;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state); setContentView(R.layout.activity_analytics_dashboard);
        PrototypeChrome.applyInsets(getWindow(), findViewById(android.R.id.content));
        model = new ViewModelProvider(this).get(AnalyticsDashboardViewModel.class);
        selector = findViewById(R.id.analyticsSelector);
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
                if (active) model.select(position);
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
    @Override protected void onStop() { active = false; model.stop(); super.onStop(); }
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
        details.setText("");
        ((AnalyticsGrowthView) findViewById(R.id.analyticsChart)).setPoints(
                data == null ? Collections.emptyList() : data.growthPoints());
        findViewById(R.id.analyticsChart).setVisibility(data == null || data.growthPoints().isEmpty() ? View.GONE : View.VISIBLE);
        if (data == null) return;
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
        text.append("\n").append(getString(R.string.analytics_goals)).append("\n");
        for (var goal : data.goals()) text.append(getString(goal.kind() == DashboardData.GoalKind.FOLLOWER_LEVEL ? R.string.analytics_goal_followers : R.string.analytics_goal_engagement)).append(": ").append(goal.targetValue()).append("\n")
                .append(goal.progress() == null ? "—" : calculated(goal.progress().rawProgress())).append("\n");
        if (data.goals().isEmpty()) text.append(getString(R.string.analytics_no_goals));
        if (!data.errors().isEmpty()) text.append("\n\n").append(getString(R.string.analytics_cached_error));
        details.setText(text.toString());
    }
}
