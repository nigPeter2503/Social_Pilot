package com.socialpilot.app.ui;

import android.app.Application;
import android.database.Cursor;
import android.os.Handler;
import android.os.Looper;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.core.AppContainer;
import com.socialpilot.app.domain.contract.Cancelable;
import com.socialpilot.app.domain.contract.analytics.*;
import com.socialpilot.app.domain.contract.social.Platform;
import java.util.*;

/** Cached production consumer. Opening, rotating and reloading never invoke refresh/transport. */
public final class AnalyticsDashboardViewModel extends AndroidViewModel {
    public record Selection(String label, DashboardQuery query, String unit) { @Override public String toString() { return label; } }
    private final AppContainer app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final MutableLiveData<List<Selection>> choices = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<DashboardData> data = new MutableLiveData<>();
    private final MutableLiveData<Boolean> failed = new MutableLiveData<>(false);
    private Cancelable observer;
    private long generation;
    private int selection;
    private DashboardQuery.Grouping grouping = DashboardQuery.Grouping.TOPIC;
    private volatile boolean cleared;
    private long choicesGeneration;

    public AnalyticsDashboardViewModel(Application application) {
        super(application);
        app = ((SocialPilotApplication) application).container();
        loadChoices();
    }
    public LiveData<List<Selection>> choices() { return choices; }
    public LiveData<DashboardData> data() { return data; }
    public LiveData<Boolean> failed() { return failed; }
    public int selection() { return selection; }
    public void reloadChoices() { stop(); data.setValue(null); loadChoices(); }
    private void loadChoices() {
        long catalogTicket = ++choicesGeneration;
        app.io.execute(() -> {
            try {
                if (app.analytics.repository() == null || app.analytics.registryProvider() == null)
                    throw new IllegalStateException("Binding unavailable");
                List<Selection> result = new ArrayList<>();
                long end = System.currentTimeMillis() + 1;
                Calendar start = Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
                start.setTimeInMillis(end); start.add(Calendar.DAY_OF_YEAR, -28);
                start.set(Calendar.HOUR_OF_DAY, 0); start.set(Calendar.MINUTE, 0);
                start.set(Calendar.SECOND, 0); start.set(Calendar.MILLISECOND, 0);
                for (var channel : app.database.channels().list()) {
                    if (!"CONNECTED".equals(channel.status)) continue;
                    var scope = new DashboardQuery.ChannelScope(Platform.valueOf(channel.platform),
                            channel.channelId, channel.connectionRevision);
                    try {
                        var registry = app.analytics.registryProvider().forScopes(List.of(scope));
                        List<String> cohort = new ArrayList<>();
                        try (Cursor rows = app.database.getOpenHelper().getReadableDatabase().query(
                                "SELECT id FROM published_posts WHERE channelId=? ORDER BY id",
                                new Object[]{channel.channelId})) {
                            while (rows.moveToNext()) cohort.add(rows.getString(0));
                        }
                        for (var definition : registry.definitions()) {
                            result.add(new Selection(channel.displayName + " · " + metricName(definition.metricKey()),
                                    new DashboardQuery(List.of(scope), definition.definitionId(), start.getTimeInMillis(), end,
                                            "Asia/Ho_Chi_Minh", new DashboardQuery.Cohort(cohort), DashboardQuery.Grouping.TOPIC, 10), definition.unit()));
                        }
                        for (var definition : registry.derived()) {
                            result.add(new Selection(channel.displayName + " · " + metricName(definition.key().name()),
                                    new DashboardQuery(List.of(scope), definition.id(), start.getTimeInMillis(), end,
                                            "Asia/Ho_Chi_Minh", new DashboardQuery.Cohort(cohort), DashboardQuery.Grouping.TOPIC, 10), definition.unit()));
                        }
                    } catch (RuntimeException unavailableChannel) {
                        // A revoked/expired channel cannot publish cached values into another scope.
                    }
                }
                main.post(() -> { if (!cleared && catalogTicket == choicesGeneration) choices.setValue(Collections.unmodifiableList(result)); });
            } catch (RuntimeException unavailable) { main.post(() -> { if (!cleared && catalogTicket == choicesGeneration) failed.setValue(true); }); }
        });
    }
    public void select(int position) {
        stop(); selection = position; failed.setValue(false); data.setValue(null);
        List<Selection> current = choices.getValue();
        if (current == null || position < 0 || position >= current.size()) return;
        long ticket = generation;
        try {
            DashboardQuery base = current.get(position).query();
            DashboardQuery query = new DashboardQuery(base.scopes(), base.metricDefinitionId(), base.requestedStart(),
                    base.requestedEnd(), base.zoneId(), base.cohort(), grouping, base.topLimit());
            observer = app.analytics.repository().observeCachedDashboard(query, value ->
                    main.post(() -> { if (ticket == generation) data.setValue(value); }));
        } catch (RuntimeException error) { failed.setValue(true); }
    }
    public int grouping() { return grouping.ordinal(); }
    public void group(int position) {
        DashboardQuery.Grouping next = DashboardQuery.Grouping.values()[position];
        if (grouping != next) { grouping = next; select(selection); }
    }
    public String unit(String definitionId) {
        List<Selection> values = choices.getValue();
        if (values != null) for (Selection value : values) if (value.query().metricDefinitionId().equals(definitionId)) return value.unit();
        return "";
    }
    public String label(String definitionId) {
        List<Selection> values = choices.getValue();
        if (values != null) for (Selection value : values) if (value.query().metricDefinitionId().equals(definitionId)) return value.label();
        return getApplication().getString(com.socialpilot.app.R.string.analytics_selector);
    }
    private String metricName(String key) {
        String name = "analytics_metric_" + key.toLowerCase(java.util.Locale.ROOT);
        int id = getApplication().getResources().getIdentifier(name, "string", getApplication().getPackageName());
        return id == 0 ? getApplication().getString(com.socialpilot.app.R.string.analytics_selector) : getApplication().getString(id);
    }
    public void stop() { generation++; if (observer != null) observer.cancel(); observer = null; }
    @Override protected void onCleared() { cleared = true; stop(); main.removeCallbacksAndMessages(null); }
}
