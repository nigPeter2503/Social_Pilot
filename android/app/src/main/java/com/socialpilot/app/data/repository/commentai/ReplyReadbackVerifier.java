package com.socialpilot.app.data.repository.commentai;

import com.socialpilot.app.data.local.reply.SqlReplyStore;
import java.util.Objects;

/** Reader must resolve current authority and scope before reading. Never sends or retries a reply. */
public final class ReplyReadbackVerifier {
    public enum Status { NOT_CHECKED, VERIFIED, MISMATCH, UNAVAILABLE }
    public record Observation(String contextKey, String replyId, String parentId, String exactText) {}
    public interface Reader {
        Observation read(SqlReplyStore.ApprovedReply approved, String replyId) throws Exception;
    }
    private final Reader reader;
    public ReplyReadbackVerifier(Reader reader) { this.reader = Objects.requireNonNull(reader); }
    public Status verify(SqlReplyStore.ApprovedReply approved, String replyId) {
        if (approved == null || replyId == null || replyId.isBlank()) return Status.UNAVAILABLE;
        try {
            var actual = reader.read(approved, replyId);
            if (actual == null) return Status.UNAVAILABLE;
            return approved.context().key().equals(actual.contextKey())
                    && replyId.equals(actual.replyId())
                    && approved.context().nativeCommentId.equals(actual.parentId())
                    && approved.exactText().equals(actual.exactText()) ? Status.VERIFIED : Status.MISMATCH;
        } catch (Exception unavailable) { return Status.UNAVAILABLE; }
    }
}
