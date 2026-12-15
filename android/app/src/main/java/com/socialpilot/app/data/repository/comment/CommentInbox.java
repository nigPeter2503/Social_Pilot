package com.socialpilot.app.data.repository.comment;

import com.socialpilot.app.data.local.comment.CommentStore;
import com.socialpilot.app.data.local.comment.StoredComment;
import com.socialpilot.app.data.remote.social.CommentPageRequest;
import java.util.*;

/** Read-only projection. Query status remains per stream, even when a filter returns no rows. */
public final class CommentInbox {
    private CommentInbox() {}
    public record Filter(String channelId, String localPostId, CommentStore.Handled handled) {
        public Filter { Objects.requireNonNull(handled); }
    }
    public record Thread(CommentPageRequest query, CommentRepository.View view) {}
    public record Row(CommentPageRequest query, StoredComment comment) {}
    public record Snapshot(List<Thread> threads, List<Row> rows) {}
    public interface Reader {
        CommentRepository.View load(CommentPageRequest query, CommentStore.Handled handled);
    }
    private record Key(Object platform, String channel, long revision, String commentId) {}

    private static boolean knownParentConflict(StoredComment first, StoredComment second) {
        var unknown = com.socialpilot.app.data.remote.social.CommentRecord.ParentState.UNKNOWN;
        return first.parentState != unknown && second.parentState != unknown
                && (first.parentState != second.parentState
                    || !Objects.equals(first.parentCommentId, second.parentCommentId));
    }

    /** Full immutable selection; receiving consumer must resolve ownership/capability again on IO. */
    public record Selection(CommentPageRequest query, StoredComment comment, CommentRepository.View status) {}

    public static Selection select(Snapshot current, Row target) {
        if (!current.rows().contains(target)) throw new IllegalArgumentException("Obsolete selection");
        for (Thread thread : current.threads()) {
            if (thread.query().queryFingerprint.equals(target.query().queryFingerprint))
                return new Selection(target.query(), target.comment(), thread.view());
        }
        throw new IllegalArgumentException("Missing selection context");
    }

    /** Caller holds the production read transaction. Loading cache never starts collection. */
    public static Snapshot load(List<CommentPageRequest> queries, Filter filter, Reader reader) {
        List<Thread> threads = new ArrayList<>();
        Map<Key, Row> rows = new LinkedHashMap<>();
        for (CommentPageRequest q : queries) {
            if (filter.channelId() != null && !filter.channelId().equals(q.channelId)) continue;
            CommentRepository.View view = reader.load(q, filter.handled());
            threads.add(new Thread(q, view));
            for (StoredComment c : view.rows()) {
                if (filter.localPostId() != null && !filter.localPostId().equals(c.localPostId)) continue;
                var scope = c.observation.scope;
                if (scope.platform != q.platform || !scope.channelId.equals(q.channelId)
                        || scope.connectionRevision != q.connectionRevision || !c.observation.postId.equals(q.postId))
                    throw new IllegalStateException("Inbox scope mismatch");
                Key key = new Key(scope.platform, scope.channelId, scope.connectionRevision, c.observation.commentId);
                Row previous = rows.get(key);
                if (previous != null && (!previous.comment().localPostId.equals(c.localPostId)
                        || !previous.comment().observation.postId.equals(c.observation.postId)
                        || knownParentConflict(previous.comment(), c)))
                    throw new IllegalStateException("Inbox parent conflict");
                if (previous == null || c.observation.syncedAt > previous.comment().observation.syncedAt)
                    rows.put(key, new Row(q, c));
            }
        }
        List<Row> ordered = new ArrayList<>(rows.values());
        Collections.sort(ordered, (a,b) -> {
            Long first=a.comment().createdAt, second=b.comment().createdAt;
            int order=first == null ? (second == null ? 0 : 1) : second == null ? -1 : Long.compare(second,first);
            if (order == 0) order=a.query().platform.name().compareTo(b.query().platform.name());
            if (order == 0) order=a.query().channelId.compareTo(b.query().channelId);
            return order != 0 ? order : a.comment().observation.commentId.compareTo(b.comment().observation.commentId);
        });
        return new Snapshot(Collections.unmodifiableList(threads), Collections.unmodifiableList(ordered));
    }
}