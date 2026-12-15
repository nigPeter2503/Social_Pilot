package com.socialpilot.app.qa.inbox;

import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.publishedpost.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.repository.comment.*;
import com.socialpilot.app.data.security.KeystoreRecordCipher;
import com.socialpilot.app.domain.contract.Cancelable;
import java.io.IOException;
import java.net.Proxy;
import java.util.concurrent.Executor;

/** Future explicitly approved phase only. Not used by offline preflight; never creates AppContainer. */
public final class InboxScopedSession implements Cancelable {
    private final InboxRequestGate gate;
    private final InboxRequestGate.Scope scope;
    private final okhttp3.OkHttpClient client;
    private final ChannelCommentAccess access;
    private final PublishedPostRepository posts;
    private final CommentRepository repository;
    public InboxScopedSession(InboxRequestGate gate, InboxRequestGate.Scope scope, Proxy proxy,
            ChannelRepository channels, CommentRoomStore store, Executor io) {
        this.gate=gate;this.scope=scope;
        client=gate.client(proxy);
        access=new ChannelCommentAccess(channels,client);
        posts=PublishedPostRepository.forProduction(store.posts);
        repository=access.repository(store.comments,KeystoreRecordCipher.commentCursors(),()->true,io,300000);
    }
    public PublishedPostRepository.WriteResult importOwned(PublishedPostScope owner) throws IOException {
        if (!gate.phase().startsWith("P1") || !owner.channelId.equals(scope.channel())
                || owner.connectionRevision!=scope.revision() || !owner.externalAccountId.equals(scope.account())
                || !owner.platform.name().equals(scope.platform())) throw new IllegalArgumentException("PHASE_SCOPE");
        return access.importPost(posts,owner,scope.post());
    }
    public Cancelable refresh(CommentPageRequest query,CommentSyncCoordinator.Callback callback) {
        if (!(gate.phase().startsWith("P2")||gate.phase().startsWith("P3"))
                || !query.channelId.equals(scope.channel()) || query.connectionRevision!=scope.revision()
                || !query.externalAccountId.equals(scope.account()) || !query.postId.equals(scope.post())
                || !query.platform.name().equals(scope.platform())) throw new IllegalArgumentException("PHASE_SCOPE");
        // Any pagination/retry request is checked again by the same gate. A continuation cannot pass.
        return repository.refresh(query,callback);
    }
    @Override public void cancel(){gate.close();client.dispatcher().cancelAll();}
}
