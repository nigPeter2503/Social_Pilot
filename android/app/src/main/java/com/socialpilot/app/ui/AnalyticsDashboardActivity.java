package com.socialpilot.app.ui;

import android.os.Bundle;
import android.widget.*;
import android.view.View;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.socialpilot.app.R;
import com.socialpilot.app.databinding.ActivityAnalyticsDashboardBinding;
import com.socialpilot.app.domain.contract.analytics.*;
import com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.*;
import java.text.DateFormat;
import java.text.NumberFormat;
import java.util.*;

/** SP-047/SP-049 read-side UI: displays repository values without recomputing metrics. */
public final class AnalyticsDashboardActivity extends AppCompatActivity {
    public static final String PICK_TOPIC = "pickEffectiveTopic";
    private AnalyticsDashboardViewModel model;
    private Spinner selector;
    private TextView status;
    private LinearLayout details;
    private ActivityAnalyticsDashboardBinding binding;
    private boolean active;
    private long sourceGeneration;
    private long goalListGeneration;
    private long goalPickerGeneration;
    private androidx.appcompat.app.AlertDialog goalDialog;
    private boolean picking;
    private DashboardQuery displayedQuery;
    private List<DashboardData.TopPost> displayedTopPosts = Collections.emptyList();
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        binding = ActivityAnalyticsDashboardBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        PrototypeChrome.applyHeroInsets(getWindow(), binding.getRoot(), binding.analyticsHero);
        PrototypeChrome.stackAtLargeText(binding.analyticsPickers);
        model = new ViewModelProvider(this).get(AnalyticsDashboardViewModel.class);
        selector = binding.analyticsSelector;
        status = binding.analyticsStatus; details = binding.analyticsDetails;
        binding.analyticsBack.setOnClickListener(v -> finish());
        binding.analyticsReload.setOnClickListener(v -> model.refreshSelected());
        binding.analyticsOpenChannels.setOnClickListener(v -> startActivity(
                new android.content.Intent(this, com.socialpilot.app.ui.channels.MyChannelsActivity.class)));
        binding.analyticsGoalForm.setOnClickListener(v -> loadGoals(true));
        model.choices().observe(this, options -> {
            List<String> labels = new ArrayList<>();
            for (var option : options) labels.add(choiceLabel(option));
            ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                    R.layout.item_select_hero, labels);
            adapter.setDropDownViewResource(R.layout.item_select_option);
            selector.setAdapter(adapter);
            selector.setSelection(Math.min(model.selection(), Math.max(0, options.size() - 1)));
            binding.analyticsEmpty.setVisibility(options.isEmpty() ? View.VISIBLE : View.GONE);
            binding.analyticsSummary.setVisibility(options.isEmpty() ? View.GONE : View.VISIBLE);
            status.setText(options.isEmpty() ? "" : getString(R.string.analytics_loading));
        });
        selector.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (active) { goalPickerGeneration++; model.select(position); loadGoals(false); }
            }
            public void onNothingSelected(AdapterView<?> parent) { }
        });
        Spinner grouping = binding.analyticsGrouping;
        ArrayAdapter<CharSequence> groups = ArrayAdapter.createFromResource(this, R.array.analytics_groups,
                R.layout.item_select_hero);
        groups.setDropDownViewResource(R.layout.item_select_option);
        grouping.setAdapter(groups); grouping.setSelection(model.grouping());
        grouping.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) { model.group(position); }
            public void onNothingSelected(AdapterView<?> parent) { }
        });
        model.failed().observe(this, failed -> { if (Boolean.TRUE.equals(failed)) status.setText(R.string.analytics_unavailable); });
        model.refresh().observe(this,value->{
            TextView message=findViewById(R.id.analyticsRefreshStatus);
            int text=switch(value){
                case CHECKING -> R.string.analytics_refresh_checking;
                case VERIFICATION_REQUESTED -> R.string.analytics_refresh_verification;
                case QUEUED -> R.string.analytics_refresh_queued;
                case UNAVAILABLE -> R.string.analytics_refresh_unavailable;
                case OFFLINE -> R.string.analytics_refresh_offline;
                default -> 0;
            };
            UiKit.setMessage(message,value==AnalyticsDashboardViewModel.RefreshState.OFFLINE
                    ||value==AnalyticsDashboardViewModel.RefreshState.UNAVAILABLE?UiKit.Tone.WARN:UiKit.Tone.INFO,
                    text==0?"":getString(text));
            message.setVisibility(text==0?View.GONE:View.VISIBLE);
        });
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
                if (result == null || !result.available()) {
                    summary.setText(R.string.goal_form_unavailable);
                    if (showPicker) {
                        if (goalDialog != null) goalDialog.dismiss();
                        goalDialog = new androidx.appcompat.app.AlertDialog.Builder(this)
                                .setTitle(R.string.goal_form_title).setMessage(R.string.goal_form_unavailable)
                                .setPositiveButton(android.R.string.ok, null).create();
                        goalDialog.show();
                    }
                    return;
                }
                var goals = result.goals();
                String[] labels = new String[goals.size() + 1]; labels[0] = getString(R.string.goal_form_create);
                for (int i = 0; i < goals.size(); i++) labels[i+1] =
                        getString(goals.get(i).kind() == com.socialpilot.app.domain.goal.GoalDefinition.Kind.FOLLOWER_LEVEL
                                ? R.string.analytics_goal_followers : R.string.analytics_goal_engagement)
                                + " · " + goals.get(i).target().toPlainString();
                summary.setText(goals.isEmpty() ? getString(R.string.analytics_no_goals)
                        : android.text.TextUtils.join("\n", java.util.Arrays.copyOfRange(labels, 1, labels.length)));
                if (result.unavailableCount() > 0) summary.append("\n"
                        + getString(R.string.goal_form_missing_sources, result.unavailableCount()));
                if (!showPicker) return;
                if (goalDialog != null) goalDialog.dismiss();
                goalDialog = new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.goal_form_title)
                        .setItems(labels, (dialog, index) -> {
                            if (!active || request != goalPickerGeneration || epoch != model.scopeVersion()
                                    || access != app.goalForms || !scope.equals(goalScope())) return;
                            var intent = new android.content.Intent(this, com.socialpilot.app.ui.goal.GoalFormActivity.class)
                                    .putExtra("channelId", scope.channelId()).putExtra("connectionRevision", scope.connectionRevision());
                            if (index > 0) {
                                intent.putExtra("goalId", goals.get(index-1).goalId());
                                startActivity(intent);
                            } else {
                                // Resolve create inputs only after an explicit Create choice, off the UI thread.
                                app.io.execute(() -> {
                                    boolean ready;
                                    try { ready = access.prepare(new com.socialpilot.app.data.repository.goal.GoalFormAccess.Selection(
                                            scope.channelId(), scope.connectionRevision(), null)) != null; }
                                    catch (RuntimeException unavailable) { ready = false; }
                                    boolean canCreate = ready;
                                    runOnUiThread(() -> {
                                        if (!active || request != goalPickerGeneration || epoch != model.scopeVersion()
                                                || access != app.goalForms || !scope.equals(goalScope())) return;
                                        if (canCreate) startActivity(intent);
                                        else Toast.makeText(this, R.string.goal_form_unavailable, Toast.LENGTH_LONG).show();
                                    });
                                });
                            }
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
        return getString(R.string.analytics_choice, selection.label(), getString(id == 0 ? R.string.analytics_selector : id));
    }
    private String metricLabel(String definitionId) { return choiceLabel(model.choice(definitionId)); }
    private String reading(MetricReading reading) {
        if (reading == null) return "—";
        return value(reading.value(), reading.missingReason(), reading.freshness(), model.unit(reading.definitionId()));
    }
    private String calculated(CalculatedValue value) {
        if (value == null) return "—";
        return value(value.value(), value.reason(), value.freshness(), model.unit(value.definitionId()));
    }
    private String value(Number number, Object reason, Freshness freshness, String unit) {
        List<String> parts = new ArrayList<>();
        parts.add(number == null ? "—" : number(number) + ("PERCENT".equals(unit) ? "%" : ""));
        if (number == null || reason != null) parts.add(missing(reason).toLowerCase(getResources().getConfiguration().locale));
        if (freshness != null && Boolean.TRUE.equals(freshness.isStale())) {
            parts.add(getString(R.string.analytics_stale).toLowerCase(getResources().getConfiguration().locale));
        }
        return String.join(", ", parts);
    }
    private String number(Number number) {
        NumberFormat format = NumberFormat.getInstance(getResources().getConfiguration().locale);
        format.setMaximumFractionDigits(2);
        return format.format(number);
    }
    private String day(long value) {
        java.text.SimpleDateFormat format = new java.text.SimpleDateFormat("dd/MM", Locale.ROOT);
        format.setTimeZone(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        return format.format(new Date(value));
    }
    private void renderFollowers(DashboardData data) {
        MetricReading follower = data == null || data.channelCards().isEmpty() ? null : data.channelCards().get(0).follower();
        binding.analyticsFollowers.setText(follower == null || follower.value() == null ? "—" : number(follower.value()));
        boolean shown = data != null && !data.channelCards().isEmpty();
        binding.analyticsFollowers.setVisibility(shown ? View.VISIBLE : View.GONE);
        binding.analyticsFollowersLabel.setVisibility(shown ? View.VISIBLE : View.GONE);
    }
    private void renderChart(List<DashboardData.GrowthPoint> points) {
        List<DashboardData.GrowthPoint> known = new ArrayList<>();
        MetricReading gap = null;
        for (var point : points) {
            if (point.isGap() || point.reading().value() == null) gap = gap == null ? point.reading() : gap;
            else known.add(point);
        }
        known.sort((a, b) -> Long.compare(a.observedAt(), b.observedAt()));
        binding.analyticsChartCard.setVisibility(points.isEmpty() ? View.GONE : View.VISIBLE);
        binding.analyticsChart.setPoints(points);
        binding.analyticsChart.setVisibility(known.isEmpty() ? View.GONE : View.VISIBLE);
        binding.analyticsChartTitle.setText(getString(R.string.analytics_points, known.size()));
        int gaps = points.size() - known.size();
        binding.analyticsGaps.setVisibility(gaps == 0 ? View.GONE : View.VISIBLE);
        if (gaps != 0) binding.analyticsGaps.setText(getString(R.string.analytics_gaps, gaps,
                missing(gap.missingReason()).toLowerCase(getResources().getConfiguration().locale)));
        if (known.isEmpty()) return;
        var first = known.get(0); var last = known.get(known.size() - 1);
        binding.analyticsChart.setContentDescription(getString(R.string.analytics_chart_summary,
                number(first.reading().value()), day(first.observedAt()),
                number(last.reading().value()), day(last.observedAt())));
        LinearLayout table = section(R.string.analytics_growth);
        List<View> older = new ArrayList<>();
        for (int i = known.size() - 1; i >= 0; i--) {
            View row = pair(table, day(known.get(i).observedAt()), number(known.get(i).reading().value()));
            if (known.size() - i > 7) { row.setVisibility(View.GONE); older.add(row); }
        }
        if (!older.isEmpty()) {
            var more = UiKit.textButton(table, getString(R.string.analytics_show_all, known.size()), 0, null);
            more.setOnClickListener(view -> {
                for (View row : older) row.setVisibility(View.VISIBLE);
                more.setVisibility(View.GONE);
            });
        }
    }
    private LinearLayout section(int title) {
        LinearLayout card = UiKit.card(details);
        UiKit.gap(card, 8);
        UiKit.text(card, R.style.TextAppearance_SocialPilot_Section, getString(title));
        return card;
    }
    private View pair(LinearLayout parent, CharSequence label, CharSequence value) {
        LinearLayout row = UiKit.row(parent, 12);
        UiKit.grow(UiKit.text(row, R.style.TextAppearance_SocialPilot_Body, label));
        TextView end = UiKit.text(row, R.style.TextAppearance_SocialPilot_Label, value);
        end.setTextSize(15);
        end.setFontFeatureSettings("tnum");
        end.setGravity(android.view.Gravity.END);
        end.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        end.setMaxWidth(UiKit.dp(this, 190));
        androidx.core.view.ViewCompat.setScreenReaderFocusable(row, true);
        return row;
    }
    private static String title(DashboardData.PostMetadata post) { return post.title() == null ? post.postId() : post.title(); }
    private void render(DashboardData data) {
        loadGoals(false);
        if (data == null || !Objects.equals(displayedQuery, data.query()) || !displayedTopPosts.equals(data.topPosts())) {
            sourceGeneration++; picking = false;
        }
        displayedQuery = data == null ? null : data.query();
        displayedTopPosts = data == null ? Collections.emptyList() : data.topPosts();
        LinearLayout topChoices = binding.analyticsTopChoices;
        topChoices.removeAllViews();
        boolean picker = getIntent().getBooleanExtra(PICK_TOPIC, false);
        topChoices.setVisibility(picker ? View.VISIBLE : View.GONE);
        details.removeAllViews();
        renderFollowers(data);
        renderChart(data == null ? Collections.emptyList() : data.growthPoints());
        if (data == null) return;
        if (picker && data.source() == EvidenceSource.API_THAT) {
            for (var post : data.topPosts()) {
                if (post.selectedMetric() == null || post.selectedMetric().value() == null) continue;
                UiKit.linkRow(topChoices, R.drawable.sp_nav_drafts,
                        post.post().title() == null ? getString(R.string.analytics_posts) : post.post().title(),
                        calculated(post.selectedMetric()), view -> chooseTopic(data.query(), post));
            }
            if (topChoices.getChildCount() == 0) {
                UiKit.text(topChoices, R.style.TextAppearance_SocialPilot_Lead, getString(R.string.suggestions_effective_empty));
            }
        }
        if (data.contentState() == DashboardData.ContentState.UNAVAILABLE) {
            status.setText(R.string.analytics_unavailable);
        } else status.setText(getString(R.string.analytics_cache_status,
                getString(data.source() == EvidenceSource.API_THAT ? R.string.analytics_source_api : R.string.dashboard_fixture), time(data.lastSuccessAt()),
                data.coverage().includedCount(), data.coverage().totalCount()));
        for (var card : data.channelCards()) {
            LinearLayout latest = section(R.string.analytics_latest);
            pair(latest, card.displayName(), reading(card.follower()));
            if (card.follower() != null && !card.follower().provenance().isEmpty()) {
                MetricSource source = card.follower().provenance().get(0);
                UiKit.text(latest, R.style.TextAppearance_SocialPilot_Support, getString(R.string.analytics_observed,
                        time(source.observedAt()), time(source.collectedAt())));
            }
        }
        if (!data.weeklyEngagement().isEmpty()) {
            LinearLayout weekly = section(R.string.analytics_weekly);
            for (var metric : data.weeklyEngagement()) UiKit.text(weekly, R.style.TextAppearance_SocialPilot_Headline,
                    calculated(metric.metric()));
        }
        if (!data.topPosts().isEmpty()) {
            LinearLayout top = section(R.string.analytics_top);
            for (var post : data.topPosts()) pair(top, post.rank() + ". " + title(post.post()), calculated(post.selectedMetric()));
        }
        if (!data.postMetrics().isEmpty()) {
            LinearLayout posts = section(R.string.analytics_posts);
            for (var post : data.postMetrics()) {
                LinearLayout one = UiKit.column(posts, 4);
                UiKit.text(one, R.style.TextAppearance_SocialPilot_Label, title(post.post())).setTextSize(15);
                for (var metric : post.readings()) pair(one, metricLabel(metric.definitionId()), reading(metric));
                for (var metric : post.calculated()) pair(one, metricLabel(metric.definitionId()), calculated(metric));
            }
        }
        if (!data.groupedMetrics().isEmpty()) {
            LinearLayout groups = section(R.string.analytics_groups);
            for (var group : data.groupedMetrics()) pair(groups, group.label(), calculated(group.metric()));
        }
        if (!data.errors().isEmpty()) UiKit.message(details, UiKit.Tone.WARN, getString(R.string.analytics_cached_error));
        List<String> absent = new ArrayList<>();
        if (data.postMetrics().isEmpty()) absent.add(getString(R.string.analytics_no_posts));
        if (!absent.isEmpty()) UiKit.message(details, UiKit.Tone.INFO, String.join(" ", absent));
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
