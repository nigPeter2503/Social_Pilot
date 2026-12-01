package com.socialpilot.app.data.remote.instagram;

import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.social.PublishRequest;
import com.socialpilot.app.domain.contract.social.PublishResult;
import com.socialpilot.app.domain.contract.social.SocialError;
import java.io.File;
import java.io.IOException;
import okhttp3.HttpUrl;

/** Network steps for the publish worker. The worker owns approval, claim and durable state. */
public final class MetaPublishAdapter {
    private final InstagramGraphClient graph;

    public MetaPublishAdapter(InstagramGraphClient graph) {
        this.graph = graph;
    }

    public String prepareInstagram(OAuthExchangeResponse connection, String imageUrl, String caption)
            throws IOException {
        requireInstagram(connection);
        HttpUrl url = imageUrl == null ? null : HttpUrl.parse(imageUrl);
        if (url == null || !url.isHttps() || !url.username().isEmpty() || !url.password().isEmpty()) {
            throw new IllegalArgumentException("A readable HTTPS image URL is required");
        }
        return graph.createContainer(connection, imageUrl, caption);
    }

    public String instagramStatus(OAuthExchangeResponse connection, String containerId) throws IOException {
        requireInstagram(connection);
        return graph.containerStatus(connection, containerId);
    }

    public PublishResult publishInstagram(PublishRequest request, OAuthExchangeResponse connection,
            String containerId) {
        requireInstagram(connection);
        return send(request, () -> graph.publishContainer(connection, containerId));
    }

    public PublishResult publishFacebook(PublishRequest request, OAuthExchangeResponse connection,
            File image, String mimeType, String caption) {
        return send(request, () -> graph.publishPagePhoto(connection, image, mimeType, caption));
    }

    /** Run only after persisting the post ID. A failed read cannot enable another POST. */
    public PublishResult readPermalink(PublishRequest request, OAuthExchangeResponse connection, String postId) {
        try {
            if ("FACEBOOK".equals(connection.provider)) {
                return PublishResult.success(request, postId, graph.pagePostPermalink(connection, postId));
            }
            requireInstagram(connection);
            return PublishResult.success(request, postId, graph.permalink(connection, postId));
        } catch (IOException failure) {
            return PublishResult.publishedUrlPending(request, postId);
        }
    }

    private PublishResult send(PublishRequest request, PublishCall operation) {
        try {
            return PublishResult.publishedUrlPending(request, operation.run());
        } catch (InstagramGraphClient.AuthorizationExpired failure) {
            return PublishResult.rejected(request, new SocialError(
                    SocialError.Code.AUTH_REQUIRED, SocialError.NextAction.RECONNECT));
        } catch (InstagramGraphClient.PermissionDenied failure) {
            return PublishResult.rejected(request, new SocialError(
                    SocialError.Code.PERMISSION_REQUIRED, SocialError.NextAction.RESOLVE_PERMISSION));
        } catch (IOException failure) {
            return PublishResult.unknown(request);
        }
    }

    private static void requireInstagram(OAuthExchangeResponse connection) {
        if (!"INSTAGRAM".equals(connection.provider) || !"PROFESSIONAL".equals(connection.accountType)) {
            throw new IllegalArgumentException("Instagram Professional credential required");
        }
    }

    private interface PublishCall {
        String run() throws IOException;
    }
}
