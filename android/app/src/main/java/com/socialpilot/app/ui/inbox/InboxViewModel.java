package com.socialpilot.app.ui.inbox;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import androidx.lifecycle.*;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.core.AppContainer;
import com.socialpilot.app.data.local.comment.CommentStore;
import com.socialpilot.app.data.repository.comment.*;
import com.socialpilot.app.domain.contract.Cancelable;

public final class InboxViewModel extends AndroidViewModel {
    public record State(boolean loading, boolean failed, CommentInbox.Snapshot snapshot,
            CommentInbox.Snapshot options, InboxRepository.Labels labels) {}
    final MutableLiveData<State> state = new MutableLiveData<>();
    final SavedStateHandle saved;
    private final AppContainer container;
    private final InboxRepository inbox;
    private final SharedPreferences preferences;
    private final Handler main = new Handler(Looper.getMainLooper());
    private long generation, refreshGeneration;
    private boolean active;
    private Cancelable refresh, observer;
    private final android.content.BroadcastReceiver connectivity = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context context, android.content.Intent intent) { if (active) reload(); }
    };
    public InboxViewModel(Application app, SavedStateHandle saved) {
        super(app);
        this.saved = saved;
        container = ((SocialPilotApplication) app).container();
        inbox = new InboxRepository(container.database, container::comments);
        preferences = app.getSharedPreferences("inbox_filters_v1", Context.MODE_PRIVATE);
        for (String key : new String[]{"channel", "post", "handled"})
            if (!saved.contains(key)) saved.set(key, preferences.getString(key, null));
    }
    void select(String channel, String post, CommentStore.Handled handled) {
        cancelRefresh();
        saved.set("channel", channel); saved.set("post", post); saved.set("handled", handled.name());
        preferences.edit().putString("channel", channel).putString("post", post).putString("handled", handled.name()).apply();
        State previous = state.getValue();
        state.setValue(new State(true, false, null, previous == null ? null : previous.options(), previous == null ? null : previous.labels()));
        reload();
    }
    CommentStore.Handled handled() {
        String value = saved.get("handled");
        try { return value == null ? CommentStore.Handled.ALL : CommentStore.Handled.valueOf(value); }
        catch (IllegalArgumentException invalid) { return CommentStore.Handled.ALL; }
    }
    private CommentInbox.Filter filter() { return new CommentInbox.Filter(saved.get("channel"), saved.get("post"), handled()); }
    void attach() {
        if (active) return;
        active = true;
        state.setValue(new State(true, false, null, null, null));
        androidx.core.content.ContextCompat.registerReceiver(getApplication(), connectivity,
                new android.content.IntentFilter(android.net.ConnectivityManager.CONNECTIVITY_ACTION),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED);
        observer = inbox.observe(this::cacheChanged);
        reload();
    }
    void cacheChanged(boolean channelChanged) {
        main.post(() -> {
            if (!active) return;
            if (channelChanged) { cancelRefresh(); state.setValue(new State(true, false, null, null, null)); }
            reload();
        });
    }
    void reload() {
        if (!active) return;
        long request = ++generation;
        var selected = filter();
        State previous = state.getValue();
        state.setValue(new State(true, false, previous == null ? null : previous.snapshot(),
                previous == null ? null : previous.options(), previous == null ? null : previous.labels()));
        container.io.execute(() -> {
            try {
                var result = inbox.load(selected);
                main.post(() -> { if (active && request == generation)
                    state.setValue(new State(false, false, result.snapshot(), result.options(), result.labels())); });
            } catch (RuntimeException failure) {
                // Disk cache is retained; a failed ownership read cannot authorize displaying retired rows.
                main.post(() -> { if (active && request == generation)
                    state.setValue(new State(false, true, null, previous == null ? null : previous.options(), previous == null ? null : previous.labels())); });
            }
        });
    }
    synchronized void refreshProvider() {
        if (!active) return;
        cancelRefresh();
        long operation = refreshGeneration;
        var selected = filter();
        container.io.execute(() -> {
            try {
                var queries = inbox.refreshQueries(selected);
                synchronized (InboxViewModel.this) {
                    if (!active || operation != refreshGeneration) return;
                    refresh = inbox.refresh(queries, () -> main.post(() -> {
                        if (active && operation == refreshGeneration) reload();
                    }));
                }
                main.post(() -> { if (active && operation == refreshGeneration) reload(); });
            } catch (RuntimeException failure) {
                main.post(() -> { if (active && operation == refreshGeneration) reload(); });
            }
        });
    }
    public interface SelectionCallback { void accept(InboxRepository.SelectedComment selection); }
    public void selectComment(CommentInbox.Row target, SelectionCallback callback) {
        long request = generation;
        var selectedFilter = filter();
        container.io.execute(() -> {
            InboxRepository.SelectedComment selection;
            try { selection = inbox.select(selectedFilter, target); }
            catch (RuntimeException failure) { selection = null; }
            var result = selection;
            main.post(() -> { if (active && request == generation) callback.accept(result); });
        });
    }
    synchronized void cancelRefresh() { refreshGeneration++; if (refresh != null) { refresh.cancel(); refresh = null; } }
    synchronized void detach() {
        boolean wasActive = active;
        active = false; generation++; cancelRefresh();
        if (wasActive) getApplication().unregisterReceiver(connectivity);
        if (observer != null) { observer.cancel(); observer = null; }
    }
    @Override protected void onCleared() { detach(); }
}
