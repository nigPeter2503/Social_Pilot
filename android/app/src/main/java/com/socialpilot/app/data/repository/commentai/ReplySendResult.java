package com.socialpilot.app.data.repository.commentai;

/** A provider ID confirms acceptance; readback is a separate, explicit result. */
public record ReplySendResult(CandidateReplyDispatcher.Outcome outcome, String replyId,
                              ReplyReadbackVerifier.Status verification) {
    public static ReplySendResult of(CandidateReplyDispatcher.Outcome outcome) {
        return new ReplySendResult(outcome, null, ReplyReadbackVerifier.Status.NOT_CHECKED);
    }
}
