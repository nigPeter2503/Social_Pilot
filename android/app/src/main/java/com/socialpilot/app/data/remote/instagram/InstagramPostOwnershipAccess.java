package com.socialpilot.app.data.remote.instagram;

import com.socialpilot.app.data.local.publishedpost.PublishedPostInput;
import com.socialpilot.app.data.local.publishedpost.PublishedPostRepository;
import com.socialpilot.app.data.local.publishedpost.PublishedPostScope;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.social.Platform;
import java.io.IOException;
import java.util.Objects;
import okhttp3.OkHttpClient;

/** Imports one Instagram root after a fresh owner read under the current Channel grant. */
public final class InstagramPostOwnershipAccess {
    private static final String VERSION = "v27.0";
    private final ChannelRepository channels;
    private final InstagramGraphClient graph;

    public InstagramPostOwnershipAccess(ChannelRepository channels, OkHttpClient transport) {
        this.channels = Objects.requireNonNull(channels);
        graph = new InstagramGraphClient(Objects.requireNonNull(transport), channels::isCurrentGrant);
    }

    /** Worker thread. The caller supplies a candidate ID, never an ownership attestation. */
    public PublishedPostRepository.WriteResult importPost(PublishedPostRepository posts,
            PublishedPostScope scope, String postId) throws IOException {
        Objects.requireNonNull(posts);
        Objects.requireNonNull(scope);
        if (scope.platform != Platform.INSTAGRAM || postId == null || !postId.matches("[0-9]{5,30}"))
            throw new IllegalArgumentException("Instagram media ID required");
        ChannelRepository.Snapshot pinned = channels.find(scope.channelId);
        if (!eligible(pinned, scope)) throw new IOException("Current Instagram Channel unavailable");
        OAuthExchangeResponse credential = channels.credential(pinned.scope);
        if (credential == null || !"INSTAGRAM".equals(credential.provider)
                || !"PROFESSIONAL".equals(credential.accountType)
                || !scope.externalAccountId.equals(credential.externalAccountId))
            throw new IOException("Current Instagram credential unavailable");
        try {
            graph.verifyPostOwner(credential, VERSION, postId);
        } catch (InstagramGraphClient.AuthorizationExpired expired) {
            channels.requireReconnect(pinned.scope);
            throw expired;
        }
        PublishedPostRepository.WriteResult result = channels.writeIfCurrentGrant(pinned, () -> {
            PublishedPostInput.Ownership proof = new PublishedPostInput.Ownership(scope, postId, "ig-media-owner");
            return posts.revalidateOwnership(proof, System.currentTimeMillis());
        });
        if (result == null) throw new IOException("Instagram grant changed during ownership read");
        return result;
    }

    private static boolean eligible(ChannelRepository.Snapshot channel, PublishedPostScope scope) {
        return channel != null && channel.connected() && channel.info.platform == Platform.INSTAGRAM
                && PublishedPostScope.from(channel.info).same(scope)
                && VERSION.equals(channel.graphApiVersion);
    }
}
