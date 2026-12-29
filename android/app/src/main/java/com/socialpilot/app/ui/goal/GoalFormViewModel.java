package com.socialpilot.app.ui.goal;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import androidx.lifecycle.*;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.repository.goal.GoalFormAccess;
import com.socialpilot.app.domain.contract.Cancelable;
import com.socialpilot.app.domain.goal.*;

/** Lifecycle generation fences apply to prepare, save delivery and source updates. */
public final class GoalFormViewModel extends AndroidViewModel {
    final MutableLiveData<GoalFormAccess.Prepared> form = new MutableLiveData<>();
    final MutableLiveData<GoalRevisionEditor.Result> saved = new MutableLiveData<>();
    final MutableLiveData<GoalReadEnvelope.Result> progress = new MutableLiveData<>();
    final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    final MutableLiveData<Boolean> unavailable = new MutableLiveData<>(false);
    final SavedStateHandle state;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final com.socialpilot.app.core.AppContainer app;
    private final java.util.concurrent.atomic.AtomicLong generation = new java.util.concurrent.atomic.AtomicLong();
    private volatile boolean active;
    private volatile boolean started;
    private Cancelable subscription;
    private GoalFormAccess backend;
    private GoalFormAccess.Selection selected;
    private volatile boolean cleared;
    private final androidx.room.InvalidationTracker.Observer channelChanges =
            new androidx.room.InvalidationTracker.Observer("channels") {
                @Override public void onInvalidated(java.util.Set<String> tables) {
                    boolean reload = started;
                    active = false;
                    long fenced = generation.incrementAndGet();
                    main.post(() -> {
                        if (!cleared && started && reload && fenced == generation.get()) start(selected);
                    });
                }
            };

    public GoalFormViewModel(Application application, SavedStateHandle state) {
        super(application); this.state = state;
        app = ((SocialPilotApplication) application).container();
        app.io.execute(() -> {
            synchronized (channelChanges) { if (!cleared) app.database.getInvalidationTracker().addObserver(channelChanges); }
        });
    }
    void start(GoalFormAccess.Selection selection) {
        stop(); started = true; active = true; selected = selection; backend = app.goalForms;
        long request = generation.incrementAndGet();
        GoalFormAccess pinned = backend;
        form.setValue(null); saved.setValue(null); progress.setValue(null);
        unavailable.setValue(false); busy.setValue(true);
        app.io.execute(() -> {
            GoalFormAccess.Prepared loaded;
            try { loaded = pinned.prepare(selection); } catch (RuntimeException missing) { loaded = null; }
            var result = loaded;
            main.post(() -> {
                if (!active || request != generation.get()) return;
                busy.setValue(false); form.setValue(result); unavailable.setValue(result == null);
                if (result != null) {
                    if (!state.contains("baseline")) state.set("baseline", result.metadata().baseline == null ? "" : result.metadata().baseline.toPlainString());
                    if (!state.contains("target")) state.set("target", result.metadata().target == null ? "" : result.metadata().target.toPlainString());
                    if (selection.goalId() != null) observe(selection.goalId(), request);
                }
            });
        });
    }
    void save(String baseline, String target) {
        var prepared = form.getValue();
        if (!active || prepared == null || Boolean.TRUE.equals(busy.getValue())) return;
        state.set("baseline", baseline); state.set("target", target);
        state.set("submittedGoalId", prepared.metadata().goalId);
        long request = generation.incrementAndGet(); cancelSubscription(); progress.setValue(null); busy.setValue(true);
        GoalFormAccess pinned = backend;
        app.io.execute(() -> {
            if (!active || request != generation.get()) return;
            GoalRevisionEditor.Result result;
            try { result = pinned.save(prepared, baseline, target); }
            catch (RuntimeException missing) { result = null; }
            var delivered = result;
            main.post(() -> {
                if (!active || request != generation.get()) return;
                if (delivered != null && (delivered.status() == GoalRevisionEditor.Status.INVALID
                        || delivered.status() == GoalRevisionEditor.Status.STALE_SCOPE)) {
                    state.remove("submittedGoalId");
                }
                busy.setValue(false); saved.setValue(delivered); unavailable.setValue(delivered == null);
                if (delivered != null && delivered.status() == GoalRevisionEditor.Status.SAVED) {
                    // A committed revision is never saved again from the same form/CAS.
                    form.setValue(null);
                    String id = delivered.revision().goal.goalId;
                    selected = new GoalFormAccess.Selection(selected.channelId(), selected.connectionRevision(), id);
                    state.set("savedGoalId", id); observe(id, request);
                }
            });
        });
    }
    private void observe(String id, long request) {
        cancelSubscription();
        GoalFormAccess pinned = backend;
        // observeProgress registration/source work belongs on IO, not the UI thread.
        app.io.execute(() -> {
            if (!active || request != generation.get()) return;
            Cancelable next;
            try {
                next = pinned.observe(id, value -> main.post(() -> {
                    if (active && request == generation.get()) progress.setValue(value);
                }));
            } catch (RuntimeException missing) {
                main.post(() -> { if (active && request == generation.get()) unavailable.setValue(true); });
                return;
            }
            main.post(() -> {
                if (active && request == generation.get()) subscription = next; else next.cancel();
            });
        });
    }
    private void cancelSubscription() { if (subscription != null) subscription.cancel(); subscription = null; }
    void stop() { started = false; active = false; generation.incrementAndGet(); cancelSubscription(); busy.setValue(false); progress.setValue(null); }
    @Override protected void onCleared() {
        cleared = true; stop();
        app.io.execute(() -> {
            synchronized (channelChanges) { app.database.getInvalidationTracker().removeObserver(channelChanges); }
        });
    }
}
