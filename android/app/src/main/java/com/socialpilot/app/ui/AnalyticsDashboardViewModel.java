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
import java.util.concurrent.atomic.AtomicLong;

/** Cached production consumer. Opening, rotating and reloading never invoke refresh/transport. */
public final class AnalyticsDashboardViewModel extends AndroidViewModel {
    public record Selection(String label, DashboardQuery query, String unit, String metricKey) { @Override public String toString() { return label; } }
    private final AppContainer app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final MutableLiveData<List<Selection>> choices = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<DashboardData> data = new MutableLiveData<>();
    private final MutableLiveData<Boolean> failed = new MutableLiveData<>(false);
    private Cancelable observer;
    private long generation;
    private int selection;
    private Selection preferredSelection;
    private DashboardQuery.Grouping grouping = DashboardQuery.Grouping.TOPIC;
    private volatile boolean cleared;
    private long choicesGeneration;
    private final AtomicLong scopeEpoch = new AtomicLong();
    private final androidx.room.InvalidationTracker.Observer channelChanges;

    public AnalyticsDashboardViewModel(Application application) {
        super(application);
        app = ((SocialPilotApplication) application).container();
        channelChanges = new androidx.room.InvalidationTracker.Observer("channels") {
            @Override public void onInvalidated(Set<String> tables) {
                long epoch = scopeEpoch.incrementAndGet();
                main.post(() -> { if (!cleared && epoch == scopeEpoch.get()) reloadChoices(); });
            }
        };
        app.database.getInvalidationTracker().addObserver(channelChanges);
        loadChoices(null);
    }
    public LiveData<List<Selection>> choices() { return choices; }
    public LiveData<DashboardData> data() { return data; }
    public LiveData<Boolean> failed() { return failed; }
    public int selection() { return selection; }
    /** Invalidates an in-flight selection even before its UI clear runnable executes. */
    public long scopeVersion() { return scopeEpoch.get(); }
    public void reloadChoices() {
        var values = choices.getValue();
        if (values != null && selection >= 0 && selection < values.size()) preferredSelection = values.get(selection);
        stop(); data.setValue(null); choices.setValue(Collections.emptyList()); failed.setValue(false);
        loadChoices(preferredSelection);
    }
    private void loadChoices(Selection preferred) {
        long catalogTicket = ++choicesGeneration;
        long epoch = scopeEpoch.get();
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
                            result.add(new Selection(channel.displayName,
                                    new DashboardQuery(List.of(scope), definition.definitionId(), start.getTimeInMillis(), end,
                                            "Asia/Ho_Chi_Minh", new DashboardQuery.Cohort(cohort), DashboardQuery.Grouping.TOPIC, 10), definition.unit(), definition.metricKey()));
                        }
                        for (var definition : registry.derived()) {
                            result.add(new Selection(channel.displayName,
                                    new DashboardQuery(List.of(scope), definition.id(), start.getTimeInMillis(), end,
                                            "Asia/Ho_Chi_Minh", new DashboardQuery.Cohort(cohort), DashboardQuery.Grouping.TOPIC, 10), definition.unit(), definition.key().name()));
                        }
                    } catch (RuntimeException unavailableChannel) {
                        // A revoked/expired channel cannot publish cached values into another scope.
                    }
                }
                main.post(() -> {
                    if (cleared || catalogTicket != choicesGeneration || epoch != scopeEpoch.get()) return;
                    selection = 0;
                    if (preferred != null) for (int i = 0; i < result.size(); i++) {
                        var candidate = result.get(i).query();
                        if (candidate.scopes().equals(preferred.query().scopes())
                                && candidate.metricDefinitionId().equals(preferred.query().metricDefinitionId())) { selection = i; break; }
                    }
                    if (!result.isEmpty()) preferredSelection = result.get(selection);
                    choices.setValue(Collections.unmodifiableList(result));
                });
            } catch (RuntimeException unavailable) { main.post(() -> { if (!cleared && catalogTicket == choicesGeneration && epoch == scopeEpoch.get()) failed.setValue(true); }); }
        });
    }
    public void refreshSelected() {
        var values=choices.getValue();
        if(values==null||selection<0||selection>=values.size()) {reloadChoices();return;}
        var selected=values.get(selection).query();
        long epoch=scopeEpoch.get();
        app.io.execute(()->{
            try {
                int queued=0;
                for(var queryScope:selected.scopes()){
                    var channel=app.channels.find(queryScope.channelId());
                    if(channel==null||channel.scope.connectionRevision!=queryScope.connectionRevision())continue;
                    var scope=com.socialpilot.app.core.MetricCollectionEntryPoints.scopeOf(channel);
                    var posts=new ArrayList<String>();
                    try(Cursor rows=app.database.getOpenHelper().getReadableDatabase().query(
                            "SELECT payload FROM published_posts WHERE channelId=?",
                            new Object[]{scope.channelId()})){
                        var gson=new com.google.gson.Gson();
                        while(rows.moveToNext()){
                            var post=gson.fromJson(rows.getString(0),com.socialpilot.app.data.local.publishedpost.PublishedPost.class);
                            if(post.scope.connectionRevision==scope.connectionRevision())posts.add(post.externalPostId);
                        }
                    }
                    queued+=app.metricCollection.refreshChannel(scope,posts);
                }
                final boolean unavailable=queued==0;
                main.post(()->{if(!cleared&&epoch==scopeEpoch.get()){reloadChoices();failed.setValue(unavailable);}});
            } catch(RuntimeException unavailable){main.post(()->{if(!cleared&&epoch==scopeEpoch.get())failed.setValue(true);});}
        });
    }

    public void select(int position) {
        stop(); selection = position; failed.setValue(false); data.setValue(null);
        List<Selection> current = choices.getValue();
        if (current == null || position < 0 || position >= current.size()) return;
        preferredSelection = current.get(position);
        long ticket = generation;
        long epoch = scopeEpoch.get();
        try {
            DashboardQuery base = current.get(position).query();
            DashboardQuery query = new DashboardQuery(base.scopes(), base.metricDefinitionId(), base.requestedStart(),
                    base.requestedEnd(), base.zoneId(), base.cohort(), grouping, base.topLimit());
            observer = app.analytics.repository().observeCachedDashboard(query, value -> publish(ticket, epoch, value));
        } catch (RuntimeException error) { failed.setValue(true); }
    }
    private void publish(long ticket, long epoch, DashboardData value) {
        main.post(() -> { if (!cleared && ticket == generation && epoch == scopeEpoch.get()) data.setValue(value); });
    }
    public int grouping() { return grouping.ordinal(); }
    public void group(int position) {
        DashboardQuery.Grouping next = DashboardQuery.Grouping.values()[position];
        if (grouping != next) { grouping = next; select(selection); }
    }
    public String unit(String definitionId) {
        Selection value = choice(definitionId);
        return value == null ? "" : value.unit();
    }
    public Selection choice(String definitionId) {
        List<Selection> values = choices.getValue();
        if (values == null || selection < 0 || selection >= values.size()) return null;
        var scopes = values.get(selection).query().scopes();
        for (Selection value : values)
            if (value.query().scopes().equals(scopes)
                    && value.query().metricDefinitionId().equals(definitionId)) return value;
        return null;
    }
    public void stop() { generation++; if (observer != null) observer.cancel(); observer = null; }
    @Override protected void onCleared() {
        cleared = true; scopeEpoch.incrementAndGet();
        app.database.getInvalidationTracker().removeObserver(channelChanges);
        stop(); main.removeCallbacksAndMessages(null);
    }
}
