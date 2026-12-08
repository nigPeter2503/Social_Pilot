package com.socialpilot.app.data.local.snapshot;

import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.publishedpost.PublishedPostRepository;
import com.socialpilot.app.data.local.publishedpost.PublishedPostScope;
import com.socialpilot.app.data.remote.social.FollowerResult.Source;

/** Scoped SP-041 lookups on the very database executing the Snapshot transaction.
 * Ownership GET/import/revalidation remains the caller's responsibility before collection. */
public final class RoomPostOwnership implements RoomSnapshotDao.PostOwnership {
    private final AppDatabase database;
    private final PublishedPostRepository posts;

    public RoomPostOwnership(AppDatabase database, Source namespace) {
        this.database = database;
        CommentRoomStore store = new CommentRoomStore(database);
        if (namespace == Source.API_THAT) posts = PublishedPostRepository.forProduction(store.posts);
        else if (namespace == Source.MO_PHONG) posts = PublishedPostRepository.forSimulation(store.posts);
        else throw new IllegalArgumentException("namespace");
    }

    private PublishedPostScope scope(Snapshot.Scope scope) {
        if (!database.inTransaction()) throw new IllegalStateException("ownership requires Snapshot transaction");
        return new PublishedPostScope(scope.platform(), scope.account().type, scope.channelId(),
                scope.connectionRevision(), scope.externalAccountId());
    }

    @Override public String resolve(Snapshot.Scope scope, String externalId) {
        PublishedPostRepository.LookupResult result = posts.lookupByExternalId(scope(scope), externalId);
        return result.status == PublishedPostRepository.Status.FOUND ? result.post.id : null;
    }

    @Override public boolean owns(Snapshot.Scope scope, String localId) {
        return posts.lookupByLocalId(scope(scope), localId).status == PublishedPostRepository.Status.FOUND;
    }
}
