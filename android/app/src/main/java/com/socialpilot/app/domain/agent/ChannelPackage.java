package com.socialpilot.app.domain.agent;

/** A completed channel's draft and private image reference for creating an unapproved editor version. */
public final class ChannelPackage {
    public final String sessionId;
    public final String briefId;
    public final String briefFingerprint;
    public final ChannelTarget target;
    public final String outline;
    public final String draft;
    public final RuleCheck ruleCheck;
    public final String imagePrompt;
    public final ImageAsset image;

    private ChannelPackage(PipelineSnapshot snapshot, ChannelBranch branch, ImageAsset image) {
        this.sessionId = snapshot.sessionId;
        this.briefId = snapshot.briefId;
        this.briefFingerprint = snapshot.briefFingerprint;
        this.target = branch.target;
        this.outline = branch.stage(PipelineStage.OUTLINE).text;
        this.draft = branch.stage(PipelineStage.DRAFT).text;
        this.ruleCheck = branch.ruleCheck;
        this.imagePrompt = branch.stage(PipelineStage.IMAGE_PROMPT).text;
        this.image = image;
    }

    /** Only an entirely completed channel can hand off a package. */
    public static ChannelPackage of(PipelineSnapshot snapshot, String channelId) {
        ChannelBranch branch = snapshot.branch(channelId);
        if (branch == null || branch.status != ChannelBranch.Status.COMPLETE) return null;
        ImageAsset image = branch.stage(PipelineStage.IMAGE).image;
        if (image == null || !channelId.equals(image.channelId)
                || image.connectionRevision != branch.target.connectionRevision) return null;
        for (StageResult stage : branch.stages) {
            if (stage.status != StageResult.Status.COMPLETED) return null;
        }
        return new ChannelPackage(snapshot, branch, image);
    }

    /**
     * Checks the handoff against a fresh validated brief and connection snapshot. The consumer
     * must still check the captured brief timestamp, current version and revision in its write.
     */
    public boolean matchesCurrentInput(PipelineInput current) {
        if (current == null || !current.briefId.equals(briefId)
                || !current.briefFingerprint.equals(briefFingerprint)) return false;
        for (ChannelTarget candidate : current.targets) {
            if (candidate.channelId.equals(target.channelId)) {
                return candidate.platform == target.platform
                        && candidate.connectionRevision == target.connectionRevision;
            }
        }
        return false;
    }
}
