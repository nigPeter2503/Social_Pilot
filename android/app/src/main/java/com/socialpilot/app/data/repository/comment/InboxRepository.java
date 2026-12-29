package com.socialpilot.app.data.repository.comment;

import androidx.room.InvalidationTracker;
import com.google.gson.Gson;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.comment.CommentStore;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.publishedpost.PublishedPost;
import com.socialpilot.app.data.remote.social.CommentPageRequest;
import com.socialpilot.app.domain.contract.Cancelable;
import com.socialpilot.app.domain.contract.social.ChannelCapability;
import com.socialpilot.app.domain.contract.social.SocialOperation;
import java.util.*;

/** Read-only inbox binding on the shared production database. All data methods are IO-only. */
public final class InboxRepository {
    public interface Comments { CommentRepository get(); }
    public interface Changed { void changed(boolean channelChanged); }
    public record Labels(Map<String,String> channels, Map<String,String> posts,
            Map<String,String> localPosts, Map<String,PublishedPost> context) {}
    public record Loaded(CommentInbox.Snapshot snapshot, CommentInbox.Snapshot options, Labels labels) {}
    public record SelectedComment(CommentInbox.Selection selection, PublishedPost postContext,
            ChannelCapability currentReplyCapability) {}
    private final AppDatabase db;
    private final Comments comments;
    private final Runnable discoverQueries;
    private final Gson json = new Gson();
    public InboxRepository(AppDatabase db, Comments comments) { this(db,comments,()->{}); }
    public InboxRepository(AppDatabase db, Comments comments, Runnable discoverQueries) {
        this.db=db;this.comments=comments;this.discoverQueries=Objects.requireNonNull(discoverQueries);
    }

    public Cancelable observe(Changed changed) {
        var observer = new InvalidationTracker.Observer("channels", "published_posts", "comments", "comment_queries", "comment_membership") {
            @Override public void onInvalidated(Set<String> tables) { changed.changed(tables.contains("channels")); }
        };
        db.getInvalidationTracker().addObserver(observer);
        return () -> db.getInvalidationTracker().removeObserver(observer);
    }
    public Loaded load(CommentInbox.Filter filter) {
        discoverQueries.run(); // ChannelRepository reads must remain outside the Room transaction.
        return db.runInTransaction(() -> {
            var queries = new CommentRoomStore(db).inboxQueries();
            var repository = comments.get();
            var snapshot = CommentInbox.load(queries, filter, repository::loadCached);
            var options = CommentInbox.load(queries,
                    new CommentInbox.Filter(null, null, CommentStore.Handled.ALL), repository::loadCached);
            Map<String,String> channels = new LinkedHashMap<>(), posts = new LinkedHashMap<>(), local = new HashMap<>();
            Map<String,PublishedPost> context = new HashMap<>();
            for (var q : queries) {
                var channel = db.channels().find(q.channelId);
                channels.put(q.channelId, channel == null ? "" : channel.displayName);
                PublishedPost post = post(q);
                if (post != null && post.scope.connectionRevision == q.connectionRevision) {
                    posts.put(post.id, post.content == null ? "" : post.content);
                    local.put(q.queryFingerprint, post.id); context.put(post.id, post);
                }
            }
            return new Loaded(snapshot, options, new Labels(Collections.unmodifiableMap(channels),
                    Collections.unmodifiableMap(posts), Collections.unmodifiableMap(local), Collections.unmodifiableMap(context)));
        });
    }
    private PublishedPost post(CommentPageRequest q) {
        String payload = db.commentSync().post(q.channelId, q.postId);
        return payload == null ? null : json.fromJson(payload, PublishedPost.class);
    }
    public List<CommentPageRequest> refreshQueries(CommentInbox.Filter filter) {
        discoverQueries.run();
        return db.runInTransaction(() -> {
            List<CommentPageRequest> result = new ArrayList<>();
            for (var q : new CommentRoomStore(db).inboxQueries()) {
                if (filter.channelId() != null && !filter.channelId().equals(q.channelId)) continue;
                if (filter.localPostId() != null) {
                    PublishedPost post = post(q);
                    if (post == null || !filter.localPostId().equals(post.id)) continue;
                }
                result.add(q);
            }
            return result;
        });
    }
    public Cancelable refresh(List<CommentPageRequest> queries, Runnable changed) {
        return InboxRefresh.start(queries, comments.get()::refresh, changed);
    }
    public SelectedComment select(CommentInbox.Filter filter, CommentInbox.Row target) {
        return db.runInTransaction(() -> {
            var queries = new CommentRoomStore(db).inboxQueries();
            var current = CommentInbox.load(queries, filter, comments.get()::loadCached);
            for (var row : current.rows()) {
                if (!row.query().queryFingerprint.equals(target.query().queryFingerprint)
                        || !row.comment().localPostId.equals(target.comment().localPostId)
                        || !row.comment().observation.commentId.equals(target.comment().observation.commentId)) continue;
                var channel = db.channels().find(row.query().channelId);
                if (channel == null || channel.connectionRevision != row.query().connectionRevision
                        || "DISCONNECTED".equals(channel.status)) return null;
                ChannelCapability reply = null;
                ChannelCapability[] capabilities = json.fromJson(channel.capabilitiesJson, ChannelCapability[].class);
                if (capabilities != null) for (var capability : capabilities)
                    if (capability.operation == SocialOperation.REPLY_COMMENT) reply = capability;
                return new SelectedComment(CommentInbox.select(current, row), post(row.query()), reply);
            }
            return null;
        });
    }
}
