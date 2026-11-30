package com.socialpilot.app.ui;

import android.os.Handler;
import android.os.Looper;
import androidx.annotation.MainThread;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.socialpilot.app.data.ai.pipeline.ChannelPipeline;
import com.socialpilot.app.domain.agent.PipelineInput;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;

/** Owns one explicit run for the lifetime of the preview screen's ViewModel. */
public final class AgentRunViewModel extends ViewModel {
    enum State { READY, LOADING, RUNNING, INVALID_INPUT }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final MutableLiveData<State> state = new MutableLiveData<>(State.READY);
    private final MutableLiveData<PipelineSnapshot> snapshots = new MutableLiveData<>();
    private ChannelPipeline.Session session;
    private boolean cleared;

    LiveData<State> state() { return state; }
    LiveData<PipelineSnapshot> snapshots() { return snapshots; }

    @MainThread
    void start(Executor reader, Callable<PipelineInput> load, ChannelPipeline pipeline) {
        if (cleared || session != null || state.getValue() == State.LOADING) return;
        state.setValue(State.LOADING);
        try {
            reader.execute(() -> {
                try {
                    PipelineInput input = load.call();
                    main.post(() -> begin(input, pipeline));
                } catch (Exception ignored) {
                    main.post(() -> {
                        if (!cleared) state.setValue(State.INVALID_INPUT);
                    });
                }
            });
        } catch (RuntimeException ignored) {
            state.setValue(State.INVALID_INPUT);
        }
    }

    private void begin(PipelineInput input, ChannelPipeline pipeline) {
        if (cleared) return;
        if (input == null) {
            state.setValue(State.INVALID_INPUT);
            return;
        }
        session = pipeline.start(input, snapshot -> main.post(this::refresh));
        state.setValue(State.RUNNING);
        refresh();
    }

    @MainThread
    void refresh() {
        if (cleared || session == null) return;
        PipelineSnapshot snapshot = session.snapshot();
        PipelineSnapshot previous = snapshots.getValue();
        if (previous == null || snapshot.revision > previous.revision
                || snapshot.branches.size() != previous.branches.size()) {
            snapshots.setValue(snapshot);
        }
    }

    @MainThread
    void cancelBranch(String channelId) {
        if (session != null && session.snapshot().branch(channelId) != null) {
            session.cancelBranch(channelId);
        }
    }

    @MainThread
    void retryBranch(String channelId) {
        if (session != null && session.snapshot().branch(channelId) != null) {
            session.retry(channelId);
        }
    }

    @Override protected void onCleared() {
        cleared = true;
        if (session != null) session.cancel();
        main.removeCallbacksAndMessages(null);
    }
}
