package com.socialpilot.app.data.repository.metrics;

import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.domain.contract.Cancelable;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.social.*;
import com.socialpilot.app.domain.contract.social.ConnectionLifecycle.Scope;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;

/** Production follower binding. POST wire admission still requires target-specific metric grants. */
public final class ChannelMetricProvider implements MetricProvider {
    private final ChannelRepository channels;
    private final FollowerMetricAdapter followers;
    private final PostMetricAdapter unavailablePosts;

    public ChannelMetricProvider(ChannelRepository channels) {
        this(channels, new OkHttpClient());
    }

    ChannelMetricProvider(ChannelRepository channels, OkHttpClient transport) {
        this.channels = Objects.requireNonNull(channels);
        OkHttpClient client = transport.newBuilder().callTimeout(15, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS).build();
        followers = new FollowerMetricAdapter(client, this::binding, this::credential,
                System::currentTimeMillis, "SP-045:app-follower-v1");
        // A null binding rejects before credential access/HTTP. No fixture or generic grant can open POST.
        unavailablePosts = new PostMetricAdapter(client, id -> null, info -> null,
                System::currentTimeMillis, "SP-045:post-dependencies-unavailable");
    }

    private FollowerMetricAdapter.Binding binding(String channelId) {
        ChannelRepository.Snapshot current = channels.find(channelId);
        if (current == null) return null;
        FollowerRequest.Account account = account(current.info);
        if (account == null) return null;
        // SP-022 legacy Page grants omit the version; their verified Page client is v27.0.
        String version = current.graphApiVersion;
        if (version == null && account == FollowerRequest.Account.FACEBOOK_PAGE) version = "v27.0";
        if (version == null) return null;
        FollowerRequest scope = new FollowerRequest(account, current.info.channelId, current.info.connectionRevision,
                current.info.externalAccountId, version, "binding-only");
        return new FollowerMetricAdapter.Binding(current.info, scope,
                current.capability(SocialOperation.READ_FOLLOWER_COUNT), null);
    }

    public static FollowerRequest.Account account(ChannelInfo info) {
        if (info.platform == Platform.FACEBOOK && info.accountType == AccountType.PAGE) return FollowerRequest.Account.FACEBOOK_PAGE;
        if (info.platform == Platform.INSTAGRAM && info.accountType == AccountType.PROFESSIONAL) return FollowerRequest.Account.INSTAGRAM_PROFESSIONAL;
        return null;
    }

    private String credential(ChannelInfo expected) {
        ChannelRepository.Snapshot current = channels.find(expected.channelId);
        if (current == null || current.info.platform != expected.platform || current.info.accountType != expected.accountType
                || current.info.connectionRevision != expected.connectionRevision
                || !current.info.externalAccountId.equals(expected.externalAccountId)
                || !Objects.equals(current.info.tokenReference, expected.tokenReference)) return null;
        OAuthExchangeResponse value = channels.credential(new Scope(expected.platform.name(), expected.channelId, expected.connectionRevision));
        return value == null ? null : value.accessToken;
    }

    @Override public Cancelable read(FollowerRequest request, FollowerMetricAdapter.ResultCallback callback) {
        return followers.read(request, callback);
    }

    @Override public Cancelable read(PostRequest request, PostMetricAdapter.ResultCallback callback) {
        return unavailablePosts.read(request, callback);
    }

    /** Run only after the diagnostic attempt commits; invalidating auth earlier would reject that commit. */
    public void afterCommit(com.socialpilot.app.data.local.snapshot.Snapshot.Scope scope,
            java.util.List<com.socialpilot.app.data.local.snapshot.CollectionAttempt.Outcome> outcomes) {
        for (com.socialpilot.app.data.local.snapshot.CollectionAttempt.Outcome outcome : outcomes) {
            if (outcome.error() != null && outcome.error().code == SocialError.Code.AUTH_REQUIRED) {
                channels.requireReconnect(new Scope(scope.platform().name(), scope.channelId(), scope.connectionRevision()));
            }
        }
    }
}
