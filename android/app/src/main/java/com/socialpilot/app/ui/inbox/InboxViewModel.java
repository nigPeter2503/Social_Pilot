package com.socialpilot.app.ui.inbox;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import androidx.lifecycle.*;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.core.AppContainer;
import com.socialpilot.app.data.local.comment.CommentStore;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.repository.comment.CommentInbox;

public final class InboxViewModel extends AndroidViewModel {
    public record State(boolean loading, boolean failed, CommentInbox.Snapshot snapshot, CommentInbox.Snapshot options) {}
    final MutableLiveData<State> state = new MutableLiveData<>();
    final SavedStateHandle saved;
    private final AppContainer container;
    private final Handler main = new Handler(Looper.getMainLooper());
    private long generation;
    public InboxViewModel(Application app, SavedStateHandle saved) {
        super(app);
        this.saved = saved;
        container = ((SocialPilotApplication) app).container();
    }
    void select(String channel, String post, CommentStore.Handled handled) {
        saved.set("channel", channel); saved.set("post", post); saved.set("handled", handled.name());
        reload();
    }
    CommentStore.Handled handled() {
        String value = saved.get("handled");
        return value == null ? CommentStore.Handled.ALL : CommentStore.Handled.valueOf(value);
    }
    void reload() {
        long request = ++generation;
        var filter = new CommentInbox.Filter(saved.get("channel"), saved.get("post"), handled());
        state.setValue(new State(true, false, null, null));
        container.io.execute(() -> {
            try {
                container.oauthStore.restoreChannels();
                var result = container.database.runInTransaction(() -> {
                    var queries = new CommentRoomStore(container.database).inboxQueries();
                    var repository = container.comments();
                    var snapshot = CommentInbox.load(queries, filter, repository::loadCached);
                    var options = CommentInbox.load(queries,
                            new CommentInbox.Filter(null, null, CommentStore.Handled.ALL), repository::loadCached);
                    return new State(false, false, snapshot, options);
                });
                main.post(() -> { if (request == generation) state.setValue(result); });
            } catch (RuntimeException failure) {
                main.post(() -> { if (request == generation) state.setValue(new State(false, true, null, null)); });
            }
        });
    }
    void detach() { generation++; }
    @Override protected void onCleared() { generation++; }
}