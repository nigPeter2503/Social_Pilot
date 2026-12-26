package com.socialpilot.app.data.repository.commentai;

import com.socialpilot.app.domain.commentai.CommentContext;

/** IO port bound by the lifecycle owner after storage, authority and transport are available. */
public interface ReplySendAccess {
    default ReplySendResult sendResult(CommentContext context,long revision,long generation,String exactText) {
        return ReplySendResult.of(send(context,revision,generation,exactText));
    }
    default ReplySendResult restored(CommentContext context) { return null; }
    default boolean available() { return true; }
    CandidateReplyDispatcher.Outcome send(CommentContext context, long revision, long generation, String exactText);

    static ReplySendAccess unavailable() {
        return new ReplySendAccess() {
            public boolean available() { return false; }
            public CandidateReplyDispatcher.Outcome send(CommentContext c, long r, long g, String text) {
                return CandidateReplyDispatcher.Outcome.BLOCKED;
            }
        };
    }
}
