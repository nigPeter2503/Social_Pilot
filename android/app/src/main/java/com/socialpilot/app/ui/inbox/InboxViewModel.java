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
    public final MutableLiveData<com.socialpilot.app.domain.commentai.ReplyComposer.State> composerState = new MutableLiveData<>();
    public final com.socialpilot.app.data.repository.commentai.DurableReplyComposer composer;
    public final MutableLiveData<com.socialpilot.app.data.repository.commentai.SelectedCommentContext.Result> composerContext = new MutableLiveData<>();
    private volatile long contextGeneration;
    private volatile com.socialpilot.app.domain.commentai.CommentContext verifiedComposerContext;
    private final Object composerAiLock = new Object();
    private long composerAiGeneration;
    public final MutableLiveData<String> sendStatus = new MutableLiveData<>("IDLE");
    public final MutableLiveData<com.socialpilot.app.data.repository.commentai.ReplySendResult> sendResult = new MutableLiveData<>();
    public boolean sendAvailable(){return container.replySender.available();}
    public void sendApproved(){
        if("SENDING".equals(sendStatus.getValue())||"SUCCESS".equals(sendStatus.getValue())||"UNKNOWN".equals(sendStatus.getValue()))return;
        long selected=contextGeneration;
        sendStatus.setValue("SENDING");
        composer.sendResult(container.replySender,result->{
            if(active&&selected==contextGeneration){sendResult.setValue(result);sendStatus.setValue(result.outcome().name());}
        });
    }
    public void compose(InboxRepository.SelectedComment selected) {
        sendStatus.setValue("IDLE");sendResult.setValue(null);
        var q = selected.selection().query(); var c = selected.selection().comment();
        String key = new com.google.gson.Gson().toJson(java.util.Arrays.asList(q.queryFingerprint,c.observation.commentId,q.connectionRevision));
        long operation=++contextGeneration;
        composer.select(key,null);
        container.io.execute(()->{
            var result=com.socialpilot.app.data.repository.commentai.SelectedCommentContext.resolve(selected,container.replyContextAuthority);
            main.post(()->{if(operation!=contextGeneration||!active)return;verifiedComposerContext=result.context();composerContext.setValue(result);composer.select(key,result.context());
                container.io.execute(()->{
                    com.socialpilot.app.data.repository.commentai.ReplySendResult restored;
                    try{restored=container.replySender.restored(result.context());}catch(RuntimeException unavailable){return;}
                    var receipt=restored;
                    main.post(()->{if(active&&operation==contextGeneration&&receipt!=null&&!"SENDING".equals(sendStatus.getValue())){sendResult.setValue(receipt);sendStatus.setValue(receipt.outcome().name());}});
                });});
        });
    }
    private Cancelable refresh, observer;
    private final android.content.BroadcastReceiver connectivity = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context context, android.content.Intent intent) { if (active) reload(); }
    };
    public InboxViewModel(Application app, SavedStateHandle saved) {
        super(app);
        this.saved = saved;
        container = ((SocialPilotApplication) app).container();
        inbox = new InboxRepository(container.database, container::comments, container::bootstrapCommentQueries);
        var ai = new com.socialpilot.app.data.commentai.CommentAiService(container.ai, context -> context == verifiedComposerContext && container.replyDrafts.current(context));
        composer = new com.socialpilot.app.data.repository.commentai.DurableReplyComposer(container.replyDrafts,new com.socialpilot.app.domain.commentai.ReplyComposer.Suggestions() {
            public void start(com.socialpilot.app.domain.commentai.CommentContext context, com.socialpilot.app.domain.commentai.ReplyComposer.Callback callback) {
                final long operation; synchronized(composerAiLock){operation=composerAiGeneration;}
                container.io.execute(() -> { synchronized(composerAiLock){if(operation!=composerAiGeneration)return;ai.start(context,true,(response,error) -> main.post(() -> callback.complete(response,error)));} });
            }
            public void cancel() { synchronized(composerAiLock){composerAiGeneration++;ai.cancel();} }
        }, composerState::setValue, container.io, main::post);
        preferences = app.getSharedPreferences("inbox_filters_v1", Context.MODE_PRIVATE);
        for (String key : new String[]{"channel", "post", "handled"})
            if (!saved.contains(key)) saved.set(key, preferences.getString(key, null));
    }
    void select(String channel, String post, CommentStore.Handled handled) {
        contextGeneration++; composer.invalidate(); verifiedComposerContext = null; cancelRefresh();
        saved.set("channel", channel); saved.set("post", post); saved.set("handled", handled.name());
        preferences.edit().putString("channel", channel).putString("post", post).putString("handled", handled.name()).apply();
        State previous = state.getValue();
        state.setValue(new State(true, false, null, previous == null ? null : previous.options(), previous == null ? null : previous.labels()));
        reload();
    }
    void importChannels(java.util.function.Consumer<java.util.List<com.socialpilot.app.domain.contract.social.ChannelInfo>> callback) {
        container.io.execute(() -> {
            var channels = container.channels.list().stream()
                    .filter(channel -> channel.connected() &&
                            (channel.info.platform == com.socialpilot.app.domain.contract.social.Platform.FACEBOOK
                            || channel.info.platform == com.socialpilot.app.domain.contract.social.Platform.INSTAGRAM))
                    .map(channel -> channel.info).collect(java.util.stream.Collectors.toList());
            main.post(() -> { if (active) callback.accept(channels); });
        });
    }

    void importPost(com.socialpilot.app.domain.contract.social.ChannelInfo channel, String postId,
            java.util.function.Consumer<Boolean> done) {
        container.io.execute(() -> {
            boolean queued;
            try {
                container.importInboxPost(
                        com.socialpilot.app.data.local.publishedpost.PublishedPostScope.from(channel), postId);
                queued = true;
            } catch (java.io.IOException | RuntimeException rejected) {
                queued = false;
            }
            boolean result = queued;
            main.post(() -> {
                if (!active) return;
                if (result) select(channel.channelId, null, CommentStore.Handled.ALL);
                done.accept(result);
            });
        });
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
            contextGeneration++; composer.invalidate(); verifiedComposerContext = null;
            if (channelChanged) { contextGeneration++; composer.invalidate(); verifiedComposerContext = null; cancelRefresh(); state.setValue(new State(true, false, null, null, null)); }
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
    public void markHandled(CommentInbox.Row row,boolean handled,java.util.function.Consumer<Boolean> callback) {
        container.io.execute(()->{
            boolean saved;
            try{saved=container.markCommentHandled(row,handled);}catch(RuntimeException stale){saved=false;}
            boolean result=saved;
            main.post(()->{if(active){callback.accept(result);reload();}});
        });
    }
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
        contextGeneration++; composer.invalidate(); verifiedComposerContext = null;
        boolean wasActive = active;
        active = false; generation++; cancelRefresh();
        if (wasActive) getApplication().unregisterReceiver(connectivity);
        if (observer != null) { observer.cancel(); observer = null; }
    }
    @Override protected void onCleared() { detach(); composer.close(); }
}
