package com.socialpilot.app.data.ai.pipeline;

import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.ai.ContentFallback;
import com.socialpilot.app.data.ai.image.ImageService;
import com.socialpilot.app.domain.agent.ChannelBranch;
import com.socialpilot.app.domain.agent.CheckpointPolicy;
import com.socialpilot.app.domain.agent.ChannelTarget;
import com.socialpilot.app.domain.agent.ImageAsset;
import com.socialpilot.app.domain.agent.ImageSpec;
import com.socialpilot.app.domain.agent.PipelineInput;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import com.socialpilot.app.domain.agent.PipelineStage;
import com.socialpilot.app.domain.agent.PromptBuilder;
import com.socialpilot.app.domain.agent.RuleCheck;
import com.socialpilot.app.domain.agent.StageResult;
import com.socialpilot.app.domain.contract.Cancelable;
import com.socialpilot.app.domain.contract.ai.AiError;
import com.socialpilot.app.domain.contract.ai.AiEvent;
import com.socialpilot.app.domain.contract.ai.AiTaskType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.logging.Logger;

/**
 * For each selected target, runs the text stages, requests a channel image and hands off the
 * completed draft to the editor. Text goes through {@link AiGateway}; images use {@link ImageService}
 * and the same budget ledger. Packaging is local.
 *
 * <p>One target runs exactly one branch. Two targets run two independent branches at the same
 * time; a failure, rejection or cancel in one never touches the other. An opt-in fallback
 * can replace one definitely unsent attempt. {@link Session#retry} always requires explicit action.
 *
 * <p>Checkpoints (SP-033, partial): a {@link CheckpointStore} receives structural changes and
 * bounded partial text during streaming. {@link #restore} rebuilds a stored snapshot through
 * {@link CheckpointPolicy#recover}: stages that were running become INTERRUPTED and nothing is
 * scheduled or re-sent; the user decides whether to {@link Session#retry}. The production Room
 * store is not wired yet.
 */
public final class ChannelPipeline {
    private static final int STREAM_CHECKPOINT_CHARS = 512;
    private static final Logger LOGGER = Logger.getLogger(ChannelPipeline.class.getName());

    public interface Observer {
        /** Serial delivery in revision order, outside the session lock. Post UI work to the main thread. */
        void onSnapshot(PipelineSnapshot snapshot);
    }

    public interface Clock {
        long nowMillis();
    }

    /** Output caps per stage; the registry still blocks models whose cap is lower. */
    static final int OUTLINE_TOKENS = 400;
    static final int DRAFT_TOKENS = 1000;
    static final int RULE_CHECK_TOKENS = 300;
    static final int IMAGE_PROMPT_TOKENS = 300;

    private final AiGateway gateway;
    private final Executor workers;
    private final Clock clock;
    private final CheckpointStore checkpoints;
    private final ImageService images;
    private final AiGateway.ConnectionCheck wasRetired;

    public ChannelPipeline(AiGateway gateway, Executor workers, Clock clock) {
        this(gateway, workers, clock, CheckpointStore.NONE);
    }

    public ChannelPipeline(AiGateway gateway, Executor workers, Clock clock, CheckpointStore checkpoints) {
        this(gateway, workers, clock, checkpoints, (id, revision) -> false);
    }

    public ChannelPipeline(AiGateway gateway, Executor workers, Clock clock, CheckpointStore checkpoints,
                           ImageService images) {
        this(gateway, workers, clock, checkpoints, images, (id, revision) -> false);
    }

    public ChannelPipeline(AiGateway gateway, Executor workers, Clock clock, CheckpointStore checkpoints,
                           AiGateway.ConnectionCheck wasRetired) {
        this(gateway, workers, clock, checkpoints, null, wasRetired);
    }

    public ChannelPipeline(AiGateway gateway, Executor workers, Clock clock, CheckpointStore checkpoints,
                           ImageService images, AiGateway.ConnectionCheck wasRetired) {
        this.wasRetired = Objects.requireNonNull(wasRetired);
        this.gateway = Objects.requireNonNull(gateway);
        this.workers = Objects.requireNonNull(workers);
        this.clock = Objects.requireNonNull(clock);
        this.checkpoints = Objects.requireNonNull(checkpoints);
        this.images = images;
    }

    /** Bind one brief's immutable editor parents without sharing them with other sessions. */
    public ChannelPipeline forCheckpoints(RoomAgentStore store) {
        return new ChannelPipeline(gateway, workers, clock, store, images, wasRetired);
    }

    /** Starts one branch per target of a validated input. Safe to call from the main thread. */
    public Session start(PipelineInput input, Observer observer) {
        List<ChannelBranch> branches = new ArrayList<>();
        for (ChannelTarget target : input.targets) branches.add(ChannelBranch.initial(target, images != null));
        PipelineSnapshot initial = new PipelineSnapshot(UUID.randomUUID().toString(), input.briefId,
                input.briefFingerprint, 1, branches);
        Session session = new Session(input, Objects.requireNonNull(observer), initial);
        saveCheckpoint(initial);
        session.dispatchSnapshots();
        for (Run run : session.runs.values()) session.schedule(run, PipelineStage.OUTLINE, run.generation);
        return session;
    }

    /**
     * Rebuilds a session after process death from its last checkpoint. Nothing is scheduled or sent:
     * interrupted branches wait for {@link Session#retry}, which uses a new requestId and reserves
     * again. Throws when the checkpoint is stale, missing from the configured store, or incompatible.
     */
    public Session restore(PipelineInput input, PipelineSnapshot checkpoint, Observer observer) {
        Objects.requireNonNull(observer);
        if (images == null) {
            for (ChannelBranch branch : checkpoint.branches) {
                if (branch.stage(PipelineStage.IMAGE).status != StageResult.Status.NOT_IMPLEMENTED) {
                    throw new IllegalArgumentException("Image pipeline required for this checkpoint");
                }
            }
        }
        PipelineSnapshot recovered = checkpoints.claimRecovery(input, checkpoint, now());
        Session session = new Session(input, observer, recovered);
        session.dispatchSnapshots();
        return session;
    }

    static int tokensFor(PipelineStage stage) {
        switch (stage) {
            case OUTLINE: return OUTLINE_TOKENS;
            case DRAFT: return DRAFT_TOKENS;
            case RULE_CHECK: return RULE_CHECK_TOKENS;
            case IMAGE_PROMPT: return IMAGE_PROMPT_TOKENS;
            default: throw new IllegalArgumentException("No text request for " + stage);
        }
    }

    /** Per-branch mutable state, guarded by the session lock. */
    private static final class Run {
        final ChannelTarget target;
        ChannelBranch branch;
        /** Bumped by retry so callbacks of an older attempt can never write. */
        volatile int generation;
        volatile boolean cancelled;
        Cancelable current;
        final StringBuilder streamed = new StringBuilder();
        int checkpointedChars;

        Run(ChannelBranch branch) {
            this.target = branch.target;
            this.branch = branch;
        }
    }

    public final class Session implements Cancelable {
        public final String sessionId;
        private final PipelineInput input;
        private final Observer observer;
        private final Object lock = new Object();
        private final Map<String, Run> runs = new LinkedHashMap<>();
        private final ArrayDeque<PipelineSnapshot> pendingSnapshots = new ArrayDeque<>();
        private boolean delivering;
        private long revision;
        private PipelineSnapshot snapshot;

        private Session(PipelineInput input, Observer observer, PipelineSnapshot initial) {
            this.input = Objects.requireNonNull(input);
            this.observer = observer;
            sessionId = initial.sessionId;
            revision = initial.revision;
            snapshot = initial;
            for (ChannelBranch branch : initial.branches) runs.put(branch.target.channelId, new Run(branch));
            pendingSnapshots.addLast(initial);
        }

        public PipelineSnapshot snapshot() {
            synchronized (lock) {
                return visibleSnapshot(snapshot);
            }
        }

        /** Cancels every branch; finished results and partial text stay in the snapshot. */
        @Override
        public void cancel() {
            for (String channelId : new ArrayList<>(runs.keySet())) cancelBranch(channelId);
        }

        /** Cancels one branch only. Returns false when it is unknown or already finished. */
        public boolean cancelBranch(String channelId) {
            Cancelable inFlight;
            synchronized (lock) {
                Run run = runs.get(channelId);
                if (run == null || run.branch.status != ChannelBranch.Status.RUNNING || run.cancelled) return false;
                run.cancelled = true;
                inFlight = run.current;
            }
            // The terminal CANCELLED callback finalizes the stage; a stage not yet submitted is
            // finalized by runStage when it sees the flag.
            if (inFlight != null) inFlight.cancel();
            return true;
        }

        /**
         * Explicit user retry of a failed, cancelled or interrupted branch from its first incomplete
         * stage. A new provider call uses a new requestId. Completed stages are kept.
         */
        public boolean retry(String channelId) {
            PipelineStage stage;
            int generation;
            Run run;
            synchronized (lock) {
                run = runs.get(channelId);
                if (run == null || run.current != null) return false;
                stage = run.branch.resumeStage();
                if (stage == null) return false;
                run.cancelled = false;
                generation = ++run.generation;
                run.branch = run.branch.withStatus(run.branch.stage(stage), ChannelBranch.Status.RUNNING, null);
                publish();
            }
            dispatchSnapshots();
            schedule(run, stage, generation);
            return true;
        }

        private void schedule(Run run, PipelineStage stage, int generation) {
            schedule(run, stage, generation, null);
        }

        private void schedule(Run run, PipelineStage stage, int generation, ContentFallback fallback) {
            try {
                workers.execute(() -> runStage(run, stage, generation, fallback));
            } catch (RejectedExecutionException full) {
                synchronized (lock) {
                    if (run.generation != generation) return;
                    StageResult result = run.branch.stage(stage).running(run.branch.stage(stage).attempt + 1, now())
                            .rejected(null, AiGateway.Rejection.WORKER_UNAVAILABLE.name(), null, now());
                    run.branch = run.branch.withStatus(result, ChannelBranch.Status.FAILED, stage);
                    publish();
                }
                dispatchSnapshots();
            }
        }

        /** Worker thread: builds the prompt from earlier stages and submits one attempt. */
        private void runStage(Run run, PipelineStage stage, int generation, ContentFallback fallback) {
            if (stage == PipelineStage.IMAGE || stage == PipelineStage.PACKAGE) {
                runOutputStage(run, stage, generation);
                return;
            }
            AiGateway.Call call = null;
            synchronized (lock) {
                if (run.generation != generation || run.branch.status != ChannelBranch.Status.RUNNING) return;
                if (run.cancelled) {
                    run.branch = run.branch.withStatus(run.branch.stage(stage), ChannelBranch.Status.CANCELLED, stage);
                } else {
                    StageResult running = run.branch.stage(stage).running(run.branch.stage(stage).attempt + 1, now());
                    run.branch = run.branch.withStage(running);
                    run.streamed.setLength(0);
                    run.checkpointedChars = 0;
                    call = new AiGateway.Call(sessionId, run.target.channelId, run.target.connectionRevision,
                            stage.stepId, AiTaskType.CONTENT_TEXT, prompt(run, stage), tokensFor(stage));
                }
                publish();
            }
            dispatchSnapshots();
            if (call == null) return;
            synchronized (lock) {
                if (run.cancelled) {
                    StageResult stopped = run.branch.stage(stage).finished(StageResult.Status.CANCELLED, null,
                            null, null, null, false, now());
                    run.branch = run.branch.withStatus(stopped, ChannelBranch.Status.CANCELLED, stage);
                    publish();
                    call = null;
                }
            }
            if (call == null) {
                dispatchSnapshots();
                return;
            }

            AiGateway.Submission submission;
            try {
                StageCallback callback = new StageCallback(run, stage, generation, fallback == null);
                submission = fallback == null ? gateway.submit(call, callback)
                        : fallback.submit(call, callback, () -> !run.cancelled && generation == run.generation);
            } catch (RuntimeException failure) {
                synchronized (lock) {
                    StageResult result = run.branch.stage(stage);
                    if (run.generation != generation || result.status != StageResult.Status.RUNNING) return;
                    if (run.cancelled) {
                        result = result.finished(StageResult.Status.CANCELLED, null, null, null, null, false, now());
                        run.branch = run.branch.withStatus(result, ChannelBranch.Status.CANCELLED, stage);
                    } else {
                        result = result.rejected(null, "SUBMISSION_FAILED", null, now());
                        run.branch = run.branch.withStatus(result, ChannelBranch.Status.FAILED, stage);
                    }
                    publish();
                }
                dispatchSnapshots();
                return;
            }
            boolean cancelNow = false;
            synchronized (lock) {
                if (run.generation != generation) return;
                StageResult result = run.branch.stage(stage);
                // A terminal may already have arrived before submit() returned.
                if (result.status != StageResult.Status.RUNNING) return;
                if (!submission.accepted()) {
                    result = result.rejected(submission.requestId, submission.rejection.name(),
                            submission.block == null ? null : submission.block.name(), now());
                    run.branch = run.branch.withStatus(result, ChannelBranch.Status.FAILED, stage);
                    publish();
                } else {
                    run.current = submission;
                    cancelNow = run.cancelled;
                    if (result.requestId == null) {
                        run.branch = run.branch.withStage(result.accepted(submission.requestId));
                        publish();
                    }
                }
            }
            if (cancelNow) submission.cancel();
            dispatchSnapshots();
        }

        private void runOutputStage(Run run, PipelineStage stage, int generation) {
            synchronized (lock) {
                if (run.generation != generation || run.branch.status != ChannelBranch.Status.RUNNING) return;
                StageResult previous = run.branch.stage(stage);
                run.branch = run.branch.withStage(previous.running(previous.attempt + 1, now()));
                publish();
            }
            dispatchSnapshots();
            boolean current = images.isCurrent(run.target);
            ImageService.Job job = null;
            synchronized (lock) {
                if (run.cancelled) {
                    cancelOutputStage(run, stage);
                } else if (!current) {
                    StageResult stale = run.branch.stage(stage).rejected(null, "STALE_CHANNEL", null, now());
                    run.branch = run.branch.withStatus(stale, ChannelBranch.Status.FAILED, stage);
                    publish();
                } else if (stage == PipelineStage.PACKAGE) {
                    StageResult completed = run.branch.stage(stage).finished(StageResult.Status.COMPLETED,
                            null, null, null, null, false, now());
                    run.branch = run.branch.withStatus(completed, ChannelBranch.Status.COMPLETE, null);
                    publish();
                } else {
                    ImageService.Request request = new ImageService.Request(sessionId, run.target, stage.stepId,
                            ImageSpec.defaults(run.target.platform), run.branch.stage(PipelineStage.IMAGE_PROMPT).text,
                            input.topic, "");
                    job = images.prepareGeneration(request, result -> onImageFinished(run, generation, result));
                    run.current = job;
                }
            }
            if (job == null) dispatchSnapshots();
            else job.enqueue();
        }

        private void onImageFinished(Run run, int generation, ImageService.Result result) {
            boolean stale = result.status == ImageService.Result.Status.STALE
                    || (result.asset != null && !images.isCurrent(run.target));
            boolean accepted = false;
            synchronized (lock) {
                StageResult running = run.branch.stage(PipelineStage.IMAGE);
                if (run.generation == generation && running.status == StageResult.Status.RUNNING) {
                    run.current = null;
                    boolean cancelled = run.cancelled || result.status == ImageService.Result.Status.CANCELLED;
                    accepted = result.status == ImageService.Result.Status.READY && result.asset != null
                            && !cancelled && !stale;
                    ImageAsset asset = accepted ? result.asset : null;
                    StageResult.Status status = accepted ? StageResult.Status.COMPLETED
                            : cancelled && !result.budgetStopped ? StageResult.Status.CANCELLED : StageResult.Status.FAILED;
                    String reason = stale ? "STALE_CHANNEL" : result.reason;
                    StageResult finished = running.imageFinished(status, result.requestId, asset, reason, result.error,
                            result.settlement, result.estimateMicros, result.budgetStopped, result.ledgerWriteFailed, now());
                    if (accepted) {
                        run.branch = run.branch.withStage(finished);
                    } else {
                        ChannelBranch.Status branchStatus = status == StageResult.Status.CANCELLED
                                ? ChannelBranch.Status.CANCELLED : ChannelBranch.Status.FAILED;
                        run.branch = run.branch.withStatus(finished, branchStatus, PipelineStage.IMAGE);
                    }
                    publish();
                }
            }
            if (!accepted) images.discardUnclaimed(result);
            dispatchSnapshots();
            if (accepted) schedule(run, PipelineStage.PACKAGE, generation);
        }

        /** Holds the lock. */
        private void cancelOutputStage(Run run, PipelineStage stage) {
            StageResult cancelled = run.branch.stage(stage).finished(StageResult.Status.CANCELLED,
                    null, null, null, null, false, now());
            run.branch = run.branch.withStatus(cancelled, ChannelBranch.Status.CANCELLED, stage);
            publish();
        }

        private String prompt(Run run, PipelineStage stage) {
            switch (stage) {
                case OUTLINE:
                    return PromptBuilder.outline(input, run.target);
                case DRAFT:
                    return PromptBuilder.draft(input, run.target, run.branch.stage(PipelineStage.OUTLINE).text);
                case RULE_CHECK:
                    return PromptBuilder.ruleCheck(input, run.target, run.branch.stage(PipelineStage.DRAFT).text);
                case IMAGE_PROMPT:
                    return PromptBuilder.imagePrompt(input, run.target, run.branch.stage(PipelineStage.DRAFT).text);
                default:
                    throw new IllegalArgumentException("No text prompt for " + stage);
            }
        }

        private final class StageCallback implements AiGateway.Callback {
            private final Run run;
            private final PipelineStage stage;
            private final int generation;

            private final boolean primary;
            private final long consent = ContentFallback.revision(gateway);

            StageCallback(Run run, PipelineStage stage, int generation, boolean primary) {
                this.primary = primary;
                this.run = run;
                this.stage = stage;
                this.generation = generation;
            }

            @Override
            public void onEvent(AiEvent event) {
                if (event.type != AiEvent.Type.TEXT_DELTA) return;
                synchronized (lock) {
                    if (run.generation != generation || run.cancelled
                            || !gateway.canDeliver(run.target.channelId, run.target.connectionRevision)) return;
                    StageResult result = run.branch.stage(stage);
                    if (result.status != StageResult.Status.RUNNING) return;
                    // A provider worker can emit before submit() has returned the cancel handle.
                    if (result.requestId == null) result = result.accepted(event.requestId);
                    run.streamed.append(event.delta);
                    run.branch = run.branch.withStage(result.streaming(run.streamed.toString()));
                    int length = run.streamed.length();
                    boolean checkpoint = length > 0 && (run.checkpointedChars == 0
                            || length - run.checkpointedChars >= STREAM_CHECKPOINT_CHARS);
                    if (publish(checkpoint)) run.checkpointedChars = length;
                }
                dispatchSnapshots();
            }

            @Override
            public void onFinished(AiGateway.Finished finished) {
                PipelineStage next = null;
                ContentFallback fallback = null;
                if (primary && !run.cancelled && run.generation == generation) {
                    try {
                        fallback = ContentFallback.plan(gateway, finished, consent);
                    } catch (RuntimeException unreadableSettings) {
                        // Keep the primary failure when the opt-in cannot be verified.
                    }
                }
                int replacement = -1;
                synchronized (lock) {
                    // A retry started after this attempt: its result must not overwrite the new one.
                    if (run.generation != generation) return;
                    StageResult result = run.branch.stage(stage);
                    if (result.status != StageResult.Status.RUNNING) return;
                    run.current = null;
                    if (finished.request == null
                            || !gateway.canDeliver(run.target.channelId, run.target.connectionRevision)) {
                        result = result.finished(StageResult.Status.CANCELLED, finished.requestId,
                                "", null, null, false, now());
                        run.branch = run.branch.withStatus(result, ChannelBranch.Status.CANCELLED, stage);
                    } else if (run.cancelled || finished.budgetStopped) {
                        String requestId = finished.requestId;
                        AiEvent terminal = finished.terminal;
                        ChannelBranch.Status branchStatus = finished.budgetStopped
                                ? ChannelBranch.Status.FAILED : ChannelBranch.Status.CANCELLED;
                        StageResult.Status stageStatus = finished.budgetStopped
                                ? StageResult.Status.FAILED : StageResult.Status.CANCELLED;
                        String partial = run.cancelled ? result.text : finished.text;
                        result = result.finished(stageStatus, requestId, partial, terminal.error,
                                finished.usage, finished.budgetStopped, now());
                        run.branch = run.branch.withStatus(result, branchStatus, stage);
                    } else if (fallback != null) {
                        // Invalidate the primary handle even if its worker completed before submit returned.
                        run.branch = run.branch.withStage(result.finished(StageResult.Status.FAILED,
                                finished.requestId, "", finished.terminal.error, finished.usage, false, now()));
                        replacement = ++run.generation;
                    } else if (finished.terminal.type == AiEvent.Type.COMPLETED && !finished.text.trim().isEmpty()) {
                        result = result.finished(StageResult.Status.COMPLETED, finished.requestId, finished.text, null,
                                finished.usage, false, now());
                        if (stage == PipelineStage.RULE_CHECK) {
                            RuleCheck check = RuleCheck.of(finished.text,
                                    run.branch.stage(PipelineStage.DRAFT).text, input.sources);
                            run.branch = run.branch.withRuleCheck(result, check);
                            if (run.branch.status == ChannelBranch.Status.RUNNING) next = PipelineStage.IMAGE_PROMPT;
                        } else {
                            run.branch = run.branch.withStage(result);
                            next = PipelineStage.values()[stage.ordinal() + 1];
                        }
                    } else {
                        StageResult.Status status;
                        AiEvent terminal = finished.terminal;
                        AiError error = terminal.error;
                        if (terminal.type == AiEvent.Type.COMPLETED) {
                            status = StageResult.Status.FAILED; // Completed with no text: nothing to build on.
                            error = new AiError(AiError.Code.INCOMPLETE, null);
                        } else {
                            status = terminal.type == AiEvent.Type.CANCELLED
                                    ? StageResult.Status.CANCELLED : StageResult.Status.FAILED;
                        }
                        result = result.finished(status, finished.requestId, finished.text, error, finished.usage,
                                finished.budgetStopped, now());
                        run.branch = run.branch.withStatus(result, ChannelBranch.Status.FAILED, stage);
                    }
                    publish();
                }
                dispatchSnapshots();
                if (replacement >= 0) schedule(run, stage, replacement, fallback);
                else if (next != null) schedule(run, next, generation);
            }
        }

        /** Holds the lock. Structural change: published and checkpointed. */
        private void publish() {
            publish(true);
        }

        /** Holds the lock. Publishes every revision and saves the selected checkpoints. */
        private boolean publish(boolean checkpoint) {
            List<ChannelBranch> branches = new ArrayList<>();
            for (Run run : runs.values()) branches.add(run.branch);
            snapshot = new PipelineSnapshot(sessionId, input.briefId, input.briefFingerprint, ++revision, branches);
            boolean saved = checkpoint && saveCheckpoint(visibleSnapshot(snapshot));
            pendingSnapshots.addLast(snapshot);
            return saved;
        }

        private void dispatchSnapshots() {
            synchronized (lock) {
                if (delivering || pendingSnapshots.isEmpty()) return;
                delivering = true;
            }
            try {
                workers.execute(this::drainSnapshots);
            } catch (RejectedExecutionException unavailable) {
                // Deliver even the terminal snapshot reporting a rejected worker.
                drainSnapshots();
            }
        }

        private void drainSnapshots() {
            while (true) {
                PipelineSnapshot next;
                synchronized (lock) {
                    next = pendingSnapshots.pollFirst();
                    if (next == null) {
                        delivering = false;
                        return;
                    }
                }
                try {
                    observer.onSnapshot(visibleSnapshot(next));
                } catch (RuntimeException ignored) {
                    // Observer errors cannot interrupt dispatch or delivery of later revisions.
                }
            }
        }
    }

    private PipelineSnapshot visibleSnapshot(PipelineSnapshot snapshot) {
        List<ChannelBranch> visible = new ArrayList<>();
        for (ChannelBranch branch : snapshot.branches) {
            if (!wasRetired.matches(branch.target.channelId, branch.target.connectionRevision)) visible.add(branch);
        }
        return visible.size() == snapshot.branches.size() ? snapshot
                : new PipelineSnapshot(snapshot.sessionId, snapshot.briefId, snapshot.briefFingerprint,
                        snapshot.revision, visible);
    }

    private boolean saveCheckpoint(PipelineSnapshot snapshot) {
        try {
            return checkpoints.save(snapshot) == CheckpointPolicy.Write.ACCEPTED;
        } catch (RuntimeException failed) {
            // A failed writer must not strand a live stage or hide its snapshot from observers.
            LOGGER.warning("Pipeline checkpoint write failed");
            return false;
        }
    }

    private long now() {
        return clock.nowMillis();
    }
}
