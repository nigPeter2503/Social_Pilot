package com.socialpilot.app.domain.agent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Immutable typed snapshot of one channel branch; branches never share stages or text. */
public final class ChannelBranch {
    public enum Status {
        RUNNING,
        /** Outline, draft and rule check completed in a text-only pipeline. */
        TEXT_READY,
        /** A stage failed or was rejected; {@link #failedStage} names it. Earlier results are kept. */
        FAILED,
        CANCELLED,
        /** Restored from a checkpoint after process death; waits for an explicit user retry. */
        INTERRUPTED,
        /** All six stages finished and the channel has an editor handoff. */
        COMPLETE
    }

    public final ChannelTarget target;
    public final Status status;
    /** All six stages in order. Text-only sessions leave the last three unimplemented. */
    public final List<StageResult> stages;
    public final PipelineStage failedStage;
    /** Set once the rule-check stage completed. */
    public final RuleCheck ruleCheck;

    public ChannelBranch(ChannelTarget target, Status status, List<StageResult> stages, PipelineStage failedStage,
                         RuleCheck ruleCheck) {
        this.target = Objects.requireNonNull(target);
        this.status = Objects.requireNonNull(status);
        if (stages.size() != PipelineStage.values().length) throw new IllegalArgumentException("all stages required");
        this.stages = Collections.unmodifiableList(new ArrayList<>(stages));
        this.failedStage = failedStage;
        this.ruleCheck = ruleCheck;
    }

    public static ChannelBranch initial(ChannelTarget target) {
        return initial(target, false);
    }

    public static ChannelBranch initial(ChannelTarget target, boolean includeImages) {
        List<StageResult> stages = new ArrayList<>();
        for (PipelineStage stage : PipelineStage.values()) {
            stages.add(StageResult.initial(stage, includeImages || stage.textStage));
        }
        return new ChannelBranch(target, Status.RUNNING, stages, null, null);
    }

    public StageResult stage(PipelineStage stage) {
        return stages.get(stage.ordinal());
    }

    ChannelBranch with(StageResult result, Status status, PipelineStage failedStage, RuleCheck ruleCheck) {
        List<StageResult> next = new ArrayList<>(stages);
        next.set(result.stage.ordinal(), result);
        return new ChannelBranch(target, status, next, failedStage, ruleCheck);
    }

    public ChannelBranch withStage(StageResult result) {
        return with(result, status, failedStage, ruleCheck);
    }

    public ChannelBranch withStatus(StageResult result, Status status, PipelineStage failedStage) {
        return with(result, status, failedStage, ruleCheck);
    }

    public ChannelBranch withRuleCheck(StageResult result, RuleCheck check) {
        return with(result, stage(PipelineStage.IMAGE_PROMPT).status == StageResult.Status.NOT_IMPLEMENTED
                ? Status.TEXT_READY : Status.RUNNING, null, check);
    }

    /** The stage to resume from after a failure, or null when nothing failed. */
    public PipelineStage resumeStage() {
        return status == Status.FAILED || status == Status.CANCELLED || status == Status.INTERRUPTED
                ? firstIncompleteStage() : null;
    }

    PipelineStage firstIncompleteStage() {
        for (StageResult result : stages) {
            if (result.status != StageResult.Status.COMPLETED && result.status != StageResult.Status.NOT_IMPLEMENTED) {
                return result.stage;
            }
        }
        return null;
    }
}
