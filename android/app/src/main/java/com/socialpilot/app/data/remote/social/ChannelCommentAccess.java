package com.socialpilot.app.data.remote.social;

import com.socialpilot.app.data.local.comment.CommentCache;
import com.socialpilot.app.data.local.comment.CommentPageWriter;
import com.socialpilot.app.data.local.comment.CommentStore;
import com.socialpilot.app.data.local.publishedpost.*;
import com.socialpilot.app.data.remote.instagram.InstagramGraphClient;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.repository.comment.CommentRepository;
import com.socialpilot.app.data.repository.comment.CommentSyncCoordinator;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.social.*;
import com.socialpilot.app.domain.contract.social.ConnectionLifecycle.Scope;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.Executor;
import okhttp3.OkHttpClient;

/** Meta reads authorized by the persisted Channel, including non-selected channels. */
public final class ChannelCommentAccess {
    private static final String VERIFIED_VERSION = "v27.0";
    private static final int FACEBOOK_PAGE_SIZE = 2;
    private static final int INSTAGRAM_PAGE_SIZE = 1;
    private final ChannelRepository channels;
    private final OkHttpClient http;
    private final InstagramGraphClient graph;

    public ChannelCommentAccess(ChannelRepository channels, OkHttpClient http) {
        this.channels = channels;
        this.http = http;
        graph = new InstagramGraphClient(http, channels::isCurrentGrant);
    }

    /** Worker thread. A caller supplies a candidate ID, never the ownership attestation. */
    public PublishedPostRepository.WriteResult importPost(PublishedPostRepository posts,
            PublishedPostScope scope, String postId) throws IOException {
        ChannelRepository.Snapshot channel = channels.find(scope.channelId);
        if (postId == null || postId.trim().isEmpty() || ".".equals(postId) || "..".equals(postId))
            throw new IllegalArgumentException("Invalid provider post ID");
        if (channel == null || !PublishedPostScope.from(channel.info).same(scope) || !channel.connected()
                || !canPlanRead(channel) || !verifiedVersion(channel))
            throw new IOException("Channel does not allow comment reads or verification");
        OAuthExchangeResponse grant = channels.credential(channel.scope);
        if (grant == null || !scope.externalAccountId.equals(grant.externalAccountId))
            throw new IOException("Channel credential unavailable");
        try {
            graph.verifyPostOwner(grant, VERIFIED_VERSION, postId);
        } catch (InstagramGraphClient.AuthorizationExpired expired) {
            channels.requireReconnect(channel.scope);
            throw expired;
        }
        synchronized (channels) {
            ChannelRepository.Snapshot current = channels.find(scope.channelId);
            if (!channel.sameGrant(current) || !current.connected() || !canPlanRead(current))
                throw new IOException("Channel authorization changed during ownership read");
            String evidence = scope.platform == Platform.INSTAGRAM ? "ig-media-owner" : "fb-post-from";
            PublishedPostInput.Ownership owner = new PublishedPostInput.Ownership(scope, postId, evidence);
            return posts.revalidateOwnership(owner, System.currentTimeMillis());
        }
    }

    /** Worker thread. Ownership is verified before the first-read query is persisted. */
    public CommentPageRequest importAndBootstrap(PublishedPostRepository posts, PublishedPostScope scope,
            String postId, CommentRepository comments) throws IOException {
        var imported = importPost(posts, scope, postId);
        if (imported.status != PublishedPostRepository.Status.COMMITTED)
            throw new IOException("Post import failed: " + imported.status);
        var query = bootstrapPostQuery(imported.entries.get(0).post, comments);
        if (query == null) throw new IOException("Post scope changed before comment query preparation");
        return query;
    }

    private static boolean verifiedVersion(ChannelRepository.Snapshot channel) {
        // Legacy Page exchanges omitted the version. SP-018 and the SP-022 Page client use v27.0.
        return VERIFIED_VERSION.equals(channel.graphApiVersion)
                || channel.info.platform == Platform.FACEBOOK && channel.graphApiVersion == null;
    }

    /** IO-only discovery, no provider request. Persist the first query through the existing
     * current-revision/ownership/source guard so an empty Inbox can later refresh it. */
    public CommentPageRequest bootstrapPostQuery(PublishedPost post, CommentRepository repository) {
        if (post==null||post.source!=PublishedPostInput.Source.API_THAT||post.ownershipEvidenceRef==null
                ||post.ownershipEvidenceRef.isBlank()) return null;
        var channel=channels.find(post.scope.channelId);
        if (channel==null||!channel.connected()||!PublishedPostScope.from(channel.info).same(post.scope)
                ||!verifiedVersion(channel)||!canPlanRead(channel)) return null;
        CommentPageRequest.Account account;
        CommentPageRequest.Query kind;
        if(post.scope.platform==Platform.FACEBOOK&&post.scope.accountType==AccountType.PAGE) {
            account=CommentPageRequest.Account.FACEBOOK_PAGE;kind=CommentPageRequest.Query.FB_TOPLEVEL;
        } else if(post.scope.platform==Platform.INSTAGRAM&&post.scope.accountType==AccountType.PROFESSIONAL) {
            account=CommentPageRequest.Account.INSTAGRAM_PROFESSIONAL;kind=CommentPageRequest.Query.IG_COMMENTS;
        } else return null;
        var query=new CommentPageRequest(account,post.scope.channelId,post.scope.connectionRevision,
                post.scope.externalAccountId,post.externalPostId,CommentPageRequest.Target.POST,post.externalPostId,
                null,kind,maxPageSize(post.scope.platform),null,VERIFIED_VERSION,null);
        repository.prepareWork(query);
        return query;
    }

    public CommentRepository repository(CommentStore store, CommentCursorCodec codec,
            CommentSyncCoordinator.Network network, Executor io, long freshForMillis) {
        CommentPageWriter writer = CommentPageWriter.forProduction(store, codec);
        CommentSyncCoordinator coordinator = new CommentSyncCoordinator(new CommentCache(writer),
                query -> adapter(query, writer, codec), System::currentTimeMillis, network, io,
                CommentSyncCoordinator.MAX_PAGES);
        return new CommentRepository(coordinator, freshForMillis);
    }

    private CommentAdapter adapter(CommentPageRequest query, CommentPageWriter writer, CommentCursorCodec codec) {
        var pinned = new java.util.concurrent.atomic.AtomicReference<ChannelRepository.Snapshot>();
        CommentAdapter.ConnectionSource source = new CommentAdapter.ConnectionSource() {
            @Override public CommentAdapter.Binding current(String channelId) {
                ChannelRepository.Snapshot channel = channels.find(channelId);
                if (channel == null || !query.matches(channel.info) || !verifiedVersion(channel)
                        || !VERIFIED_VERSION.equals(query.apiVersion)) return null;
                pinned.compareAndSet(null, channel);
                if (!pinned.get().sameGrant(channel)) return null;
                PublishedPost post = channel.connected() ? writer.ownedTarget(query) : null;
                boolean probe = post != null && CommentContinuation.isFirstPage(query)
                        && mayVerifyRead(channel);
                return new CommentAdapter.Binding(channel.info, query, channel.capability(SocialOperation.READ_COMMENTS),
                        channel.capability(SocialOperation.REPLY_COMMENT), post == null ? "retired" : post.id,
                        post == null ? null : post.ownershipEvidenceRef, maxPageSize(query.platform), null, null, probe);
            }

            @Override public void observed(CommentAdapter.Binding sent, CommentPageResult result) {
                Scope scope = scopeOf(sent.channel);
                if (result.error != null && result.error.code == SocialError.Code.AUTH_REQUIRED) {
                    channels.requireReconnect(scope);
                } else if (result.status == CommentPageResult.Status.SUCCESS) {
                    SimpleDateFormat utc = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT);
                    utc.setTimeZone(TimeZone.getTimeZone("UTC"));
                    String verifiedAt = utc.format(new Date(result.page.fetchedAt));
                    if (!sent.firstReadProbe && sent.readCapability.verifiedAt != null
                            && verifiedAt.compareTo(sent.readCapability.verifiedAt) <= 0) return;
                    ChannelCapability previous = null;
                    for (var capability : pinned.get().capabilities)
                        if (capability.operation == SocialOperation.READ_COMMENTS) previous = capability;
                    if (!channels.recordVerifiedCapability(pinned.get(), previous, new ChannelCapability(
                            SocialOperation.READ_COMMENTS, CapabilityAvailability.AVAILABLE,
                            sent.firstReadProbe ? "SP041_FIRST_PAGE_VERIFIED" : sent.readCapability.reasonCode, verifiedAt))) {
                        // Another post may have verified this exact grant while our GET was in flight.
                        // A failed CAS alone does not distinguish that promotion from revocation.
                        var current = channels.find(sent.channel.channelId);
                        if (current == null || !current.connected() || !pinned.get().sameGrant(current)
                                || current.capability(SocialOperation.READ_COMMENTS).availability
                                    != CapabilityAvailability.AVAILABLE)
                            throw new IllegalStateException("Comment grant changed before verification commit");
                    }
                }
            }
        };
        CommentAdapter.CredentialSource tokens = channel -> {
            OAuthExchangeResponse grant = channels.credential(scopeOf(channel));
            return grant != null && channel.externalAccountId.equals(grant.externalAccountId)
                    && channel.accountType.name().equals(grant.accountType) ? grant.accessToken : null;
        };
        // Adapter HTTP runs on OkHttp's dispatcher, separate from the coordinator awaiting its callback.
        if (query.platform == Platform.INSTAGRAM) return new InstagramCommentAdapter(http, source, tokens,
                System::currentTimeMillis, null, codec, "ig-graph-comments");
        if (query.platform == Platform.FACEBOOK) return new FacebookCommentAdapter(http, source, tokens,
                System::currentTimeMillis, null, codec, "fb-graph-comments");
        throw new IllegalArgumentException("Unsupported comment platform");
    }

    private static Scope scopeOf(ChannelInfo channel) {
        return new Scope(channel.platform.name(), channel.channelId, channel.connectionRevision);
    }

    private static int maxPageSize(Platform platform) {
        return platform == Platform.INSTAGRAM ? INSTAGRAM_PAGE_SIZE : FACEBOOK_PAGE_SIZE;
    }

    private static boolean canPlanRead(ChannelRepository.Snapshot channel) {
        return channel.capability(SocialOperation.READ_COMMENTS).availability == CapabilityAvailability.AVAILABLE
                || mayVerifyRead(channel);
    }

    private static boolean mayVerifyRead(ChannelRepository.Snapshot channel) {
        if (!channel.connected() || channel.capability(SocialOperation.READ_COMMENTS).availability
                != CapabilityAvailability.UNVERIFIED) return false;
        if (!channel.grantedScopes.contains("pages_read_engagement")) return false;
        return channel.info.platform == Platform.FACEBOOK && channel.info.accountType == AccountType.PAGE
                && channel.grantedScopes.contains("pages_read_user_content")
                || channel.info.platform == Platform.INSTAGRAM && channel.info.accountType == AccountType.PROFESSIONAL
                && channel.grantedScopes.contains("instagram_basic") && channel.grantedScopes.contains("instagram_manage_comments");
    }
}
