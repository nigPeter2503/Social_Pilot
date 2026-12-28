package com.socialpilot.app.ui;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.MainThread;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.AndroidViewModel;
import com.socialpilot.app.core.AppContainer;
import com.socialpilot.app.core.NetworkStatus;
import com.socialpilot.app.data.ai.pipeline.ChannelPipeline;
import com.socialpilot.app.data.ai.pipeline.RoomAgentStore;
import com.socialpilot.app.data.local.BriefDao.BriefSnapshot;
import com.socialpilot.app.data.local.BriefTargetEntity;
import com.socialpilot.app.data.local.ContentVersionEntity;
import com.socialpilot.app.data.repository.BriefRepository;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.domain.agent.ChannelBranch;
import com.socialpilot.app.domain.agent.ChannelPackage;
import com.socialpilot.app.domain.agent.ChannelTarget;
import com.socialpilot.app.domain.agent.PipelineInput;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import com.socialpilot.app.domain.editor.Brief;
import com.socialpilot.app.domain.editor.ContentVersion;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;

/** Owns one explicit run for the lifetime of the preview screen's ViewModel. */
public final class AgentRunViewModel extends AndroidViewModel {
    enum State { READY, LOADING, RUNNING, INVALID_INPUT }
    static final class RunInput {
        final PipelineInput input;
        final long briefRevision;
        final Map<String, String> baseVersions;
        final Map<String, String> accounts;

        RunInput(PipelineInput input, long briefRevision, Map<String, String> baseVersions,
                Map<String, String> accounts) {
            this.input = input;
            this.briefRevision = briefRevision;
            this.baseVersions = baseVersions;
            this.accounts = accounts;
        }
    }


    private final Handler main = new Handler(Looper.getMainLooper());
    private final MutableLiveData<State> state = new MutableLiveData<>(State.READY);
    private final MutableLiveData<PipelineSnapshot> snapshots = new MutableLiveData<>();
    private final MutableLiveData<String> handoff = new MutableLiveData<>();
    private final MutableLiveData<Boolean> offline = new MutableLiveData<>(false);
    private final NetworkStatus network;
    private ChannelPipeline.Session session;
    private RunInput runInput;
    /** OUTDATED: the brief, version or connection has moved on, so saving the same package again cannot work. */
    enum PackageState { SAVING, SAVED, FAILED, OUTDATED }
    private final Map<String, PackageState> packageStates = new HashMap<>();
    private final MutableLiveData<Integer> packageChanges = new MutableLiveData<>(0);
    private AppContainer persistence;
    private boolean stopped;
    private boolean cleared;

    public AgentRunViewModel(Application application) {
        this(application, NetworkStatus.of(application));
    }

    AgentRunViewModel(Application application, NetworkStatus network) {
        super(application);
        this.network = network;
    }

    LiveData<State> state() { return state; }
    LiveData<PipelineSnapshot> snapshots() { return snapshots; }
    LiveData<String> handoff() { return handoff; }
    LiveData<Boolean> offline() { return offline; }
    LiveData<Integer> packageChanges() { return packageChanges; }
    PackageState packageState(String channelId) { return packageStates.get(channelId); }

    void acknowledgeHandoff() { handoff.setValue(null); }
    void acknowledgeOffline() { offline.setValue(false); }

    private boolean requireNetwork() {
        if (network.isOnline()) return true;
        offline.setValue(true);
        return false;
    }

    String account(String channelId) {
        return runInput == null ? null : runInput.accounts.get(channelId);
    }

    private boolean canSave(ChannelPackage draft) {
        return draft != null && runInput != null && runInput.baseVersions.containsKey(draft.target.channelId);
    }

    @MainThread
    void startForBrief(AppContainer app, String briefId, ChannelPipeline pipeline) {
        loadSession(app, briefId, pipeline, null);
    }

    String currentSessionId() {
        return session == null ? null : session.sessionId;
    }

    @MainThread
    void loadSession(AppContainer app, String briefId, ChannelPipeline pipeline, String expectedId) {
        if (cleared || stopped || session != null || state.getValue() == State.LOADING) return;
        persistence = app;
        if (app.agentHistory == null) {
            if (expectedId == null) startPrepared(app.io, () -> prepare(app, briefId), pipeline);
            return;
        }
        loadWithHistory(app.io, () -> prepare(app, briefId), app.agentHistory, pipeline, expectedId);
    }

    /** The snapshot and the current brief must be validated together before starting or restoring. */
    @MainThread
    void loadWithHistory(Executor reader, androidx.core.util.Supplier<RunInput> load, RoomAgentStore history,
                         ChannelPipeline pipeline, String expectedId) {
        if (cleared || stopped || session != null || state.getValue() == State.LOADING) return;
        state.setValue(State.LOADING);
        try {
            reader.execute(() -> {
                try {
                    RunInput prepared = load.get();
                    if (prepared == null || prepared.input == null) throw new IllegalArgumentException();
                    RoomAgentStore scoped = history.forInput(prepared.briefRevision,
                            prepared.baseVersions, prepared.input);
                    ChannelPipeline bound = pipeline.forCheckpoints(scoped);
                    PipelineSnapshot stored = scoped.interrupted(prepared.input, expectedId);
                    if (stored == null) {
                        // A saved Activity may only restore its own session. Never replay a paid start.
                        if (expectedId != null) throw new IllegalArgumentException();
                        main.post(() -> begin(prepared, bound));
                        return;
                    }
                    ChannelPipeline.Session restored = bound.restore(prepared.input, stored,
                            next -> main.post(() -> show(next)));
                    main.post(() -> {
                        if (cleared || stopped) return;
                        runInput = prepared;
                        session = restored;
                        state.setValue(State.RUNNING);
                        // The first callback may already have arrived on a fast executor.
                        show(restored.snapshot());
                    });
                } catch (RuntimeException unavailable) {
                    main.post(() -> {
                        if (!cleared && !stopped) state.setValue(State.INVALID_INPUT);
                    });
                }
            });
        } catch (RuntimeException rejected) {
            state.setValue(State.INVALID_INPUT);
        }
    }

    @MainThread
    void start(Executor reader, Callable<PipelineInput> load, ChannelPipeline pipeline) {
        startPrepared(reader, () -> new RunInput(load.call(), 0, Collections.emptyMap(),
                Collections.emptyMap()), pipeline);
    }

    private void startPrepared(Executor reader, Callable<RunInput> load, ChannelPipeline pipeline) {
        if (cleared || stopped || session != null || state.getValue() == State.LOADING) return;
        if (!requireNetwork()) return;
        state.setValue(State.LOADING);
        try {
            reader.execute(() -> {
                try {
                    RunInput input = load.call();
                    main.post(() -> begin(input, pipeline));
                } catch (Exception ignored) {
                    main.post(() -> {
                        if (!cleared && !stopped) state.setValue(State.INVALID_INPUT);
                    });
                }
            });
        } catch (RuntimeException ignored) {
            state.setValue(State.INVALID_INPUT);
        }
    }

    private static RunInput prepare(AppContainer app, String briefId) {
        BriefSnapshot stored = app.database.briefs().snapshot(briefId);
        Brief brief = BriefRepository.validated(stored);
        if (stored == null || brief == null) return null;
        Map<String, String> bases = new HashMap<>();
        for (BriefTargetEntity target : stored.targets) bases.put(target.channelId, target.currentVersionId);
        Map<String, Long> revisions = new HashMap<>();
        Map<String, String> accounts = new HashMap<>();
        for (Brief.Target target : brief.targets()) {
            ChannelRepository.Snapshot channel = app.channels.find(target.channelId());
            if (channel == null || !channel.connected()
                    || !target.platform().equals(channel.scope.platform)
                    || !bases.containsKey(target.channelId())) return null;
            revisions.put(target.channelId(), channel.scope.connectionRevision);
            accounts.put(target.channelId(), channel.info.displayName);
        }
        return new RunInput(PipelineInput.from(brief, revisions).input, stored.brief.updatedAt, bases, accounts);
    }

    private void begin(RunInput prepared, ChannelPipeline pipeline) {
        if (cleared || stopped) return;
        if (prepared == null || prepared.input == null) {
            state.setValue(State.INVALID_INPUT);
            return;
        }
        if (!requireNetwork()) {
            state.setValue(State.READY);
            return;
        }
        runInput = prepared;
        session = pipeline.start(prepared.input, snapshot -> main.post(() -> show(snapshot)));
        state.setValue(State.RUNNING);
    }

    @MainThread
    void openDraft(String channelId) {
        if (!cleared && packageState(channelId) == PackageState.SAVED && handoff.getValue() == null) {
            handoff.setValue(channelId);
        }
    }

    boolean workInProgress() {
        if (state.getValue() == State.LOADING) return true;
        if (session != null) {
            for (ChannelBranch branch : session.snapshot().branches) {
                if (branch.status == ChannelBranch.Status.RUNNING) return true;
            }
        }
        return false;
    }

    private void persistCompleted(PipelineSnapshot snapshot) {
        if (persistence == null) return;
        for (ChannelBranch branch : snapshot.branches) {
            String channelId = branch.target.channelId;
            ChannelPackage draft = ChannelPackage.of(snapshot, channelId);
            if (!canSave(draft) || packageStates.containsKey(channelId)) continue;
            packageStates.put(channelId, PackageState.SAVING);
            RunInput original = runInput;
            AppContainer app = persistence;
            try {
                app.io.execute(() -> {
                    PackageState outcome;
                    try {
                        outcome = saveDraft(app, original, draft) ? PackageState.SAVED : PackageState.OUTDATED;
                    } catch (IllegalStateException | IllegalArgumentException refused) {
                        // The editor's own checks: another version, brief or connection is current now.
                        outcome = PackageState.OUTDATED;
                    } catch (RuntimeException failure) {
                        outcome = PackageState.FAILED;
                    }
                    PackageState settled = outcome;
                    main.post(() -> {
                        if (cleared) return;
                        packageStates.put(channelId, settled);
                        packageChanges.setValue(packageChanges.getValue() + 1);
                    });
                });
            } catch (RuntimeException failure) {
                packageStates.put(channelId, PackageState.FAILED);
            }
        }
    }

    /** Saves the finished package again. It never calls AI, and the version ID stays the same. */
    @MainThread
    void retrySave(String channelId) {
        if (cleared || session == null || packageStates.get(channelId) != PackageState.FAILED) return;
        packageStates.remove(channelId);
        persistCompleted(session.snapshot());
        packageChanges.setValue(packageChanges.getValue() + 1);
    }

    private static boolean saveDraft(AppContainer app, RunInput original, ChannelPackage draft) {
        String channelId = draft.target.channelId;
        ChannelRepository.Snapshot channel = app.channels.find(channelId);
        if (channel == null || !channel.connected()) return false;
        Brief current = app.briefs.loadValidated(draft.briefId);
        if (current == null) return false;
        Map<String, Long> revisions = new HashMap<>();
        // Only this package's connection needs revalidation. Another branch may have been retired.
        for (ChannelTarget target : original.input.targets) revisions.put(target.channelId, target.connectionRevision);
        revisions.put(channelId, channel.scope.connectionRevision);
        if (!draft.matchesCurrentInput(PipelineInput.from(current, revisions).input)) return false;
        File image = app.imageStore.file(draft.image.ref);
        if (image == null || !image.isFile() || image.length() == 0) return false;
        String versionId = RoomAgentStore.versionId(draft.sessionId, channelId);
        ContentVersionEntity saved = app.database.editor().version(versionId);
        if (saved != null) return draft.briefId.equals(saved.briefId) && channelId.equals(saved.channelId);

        String parent = original.baseVersions.get(channelId);
        ContentVersion version = new ContentVersion(versionId, draft.briefId, channelId, parent, draft.draft,
                draft.image.ref, System.currentTimeMillis());
        new com.socialpilot.app.data.repository.VersionMediaStore(app.database)
                .saveGeneratedVersion(version, null, parent, original.briefRevision,
                draft.target.connectionRevision);
        return true;
    }

    @MainThread
    void refresh() {
        PipelineSnapshot displayed = snapshots.getValue();
        if (displayed != null) show(displayed);
    }

    private void show(PipelineSnapshot offered) {
        if (cleared || session == null || !session.sessionId.equals(offered.sessionId)) return;
        PipelineSnapshot previous = snapshots.getValue();
        if (previous != null && offered.revision < previous.revision) return;

        // Recheck visibility on the main thread after a possible disconnect, while preserving
        // text and status from this revision so queued deltas are delivered before the terminal.
        PipelineSnapshot current = session.snapshot();
        persistCompleted(current);
        List<ChannelBranch> visible = new ArrayList<>();
        for (ChannelBranch branch : offered.branches) {
            if (current.branch(branch.target.channelId) != null) visible.add(branch);
        }
        if (previous == null || offered.revision > previous.revision
                || visible.size() != previous.branches.size()) {
            snapshots.setValue(visible.size() == offered.branches.size() ? offered
                    : new PipelineSnapshot(offered.sessionId, offered.briefId, offered.briefFingerprint,
                            offered.revision, visible));
        }
    }

    @MainThread
    void cancelBranch(String channelId) {
        if (session != null && session.snapshot().branch(channelId) != null) {
            session.cancelBranch(channelId);
        }
    }

    @MainThread
    boolean retryBranch(String channelId) {
        if (session != null && session.snapshot().branch(channelId) != null) {
            if (!requireNetwork()) return false;
            session.retry(channelId);
            return true;
        }
        return false;
    }

    @MainThread
    void stop() {
        if (stopped) return;
        stopped = true;
        if (session != null) {
            session.cancel();
            persistCompleted(session.snapshot());
        }
    }

    @Override protected void onCleared() {
        cleared = true;
        stop();
        main.removeCallbacksAndMessages(null);
    }
}
