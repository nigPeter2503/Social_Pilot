package com.socialpilot.app.data.repository.metrics;

import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.local.publishedpost.PublishedPostRepository;
import com.socialpilot.app.domain.contract.Cancelable;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.social.*;
import com.socialpilot.app.domain.contract.social.ConnectionLifecycle.Scope;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;

/** Production bindings. POST wire admission requires independently verified target-specific grants. */
public final class ChannelMetricProvider implements MetricProvider {
    /** IO-only pre-enqueue admission. Worker/adapter recheck the same scope/grant before read/write.
     * This confers no observed/Goal/report reuse authority and produces no source IDs. */
    public String collectionVersion(com.socialpilot.app.data.local.snapshot.Snapshot.Scope scope,
            boolean follower,java.util.List<MetricJob.PostTarget> targets) {
        if(scope==null||targets==null||!follower&&targets.isEmpty()
                ||targets.size()+(follower?1:0)>MetricJob.MAX_TARGETS)return null;
        var plan=prepare(scope,targets);
        return plan==null||follower&&!plan.follower()||plan.posts().size()!=targets.size()?null:plan.version();
    }

    public record Admission(ChannelRepository.Snapshot grant,String version,boolean follower,
                            java.util.List<MetricJob.PostTarget> posts) {}
    /** IO outside the Channel monitor. No HTTP, no synthetic grant and no new measurement. */
    public Admission prepare(com.socialpilot.app.data.local.snapshot.Snapshot.Scope scope,
                             java.util.List<MetricJob.PostTarget> targets) {
        if(scope==null||targets==null)return null;
        var current=channels.find(scope.channelId());
        if(current==null||!current.connected()||!scope.matches(current.info)||version(current)==null)return null;
        var admitted=postBindings==null||targets.isEmpty()?java.util.List.<MetricJob.PostTarget>of()
                :postBindings.admitted(current,version(current),targets);
        return new Admission(current,version(current),
                current.capability(SocialOperation.READ_FOLLOWER_COUNT).availability==CapabilityAvailability.AVAILABLE,admitted);
    }
    /** Called under the shared Channel monitor immediately before local enqueue. */
    public boolean isCurrent(Admission plan) {
        var now=channels.find(plan.grant().info.channelId);
        return now!=null&&now.connected()&&plan.grant().sameGrant(now)
                &&plan.grant().verificationIdentity().equals(now.verificationIdentity())
                &&sameCapability(storedFollower(plan.grant()),storedFollower(now));
    }

    /** Startup never retries durable failure/pending. Explicit Refresh may recover only transient
     * failure or an orphaned attempt; the process registry fences live attempts across providers. */
    public Cancelable verifyInitialFollower(com.socialpilot.app.data.local.snapshot.Snapshot.Scope scope,
                                           VerificationCallback callback) {
        return verifyInitialFollower(scope, false, callback);
    }

    public Cancelable retryInitialFollower(com.socialpilot.app.data.local.snapshot.Snapshot.Scope scope,
                                          VerificationCallback callback) {
        return verifyInitialFollower(scope, true, callback);
    }

    private static final java.util.Map<String, InitialProbe> INITIAL_PROBES = new java.util.HashMap<>();
    private static final class InitialProbe implements Cancelable {
        final String key;
        private Cancelable delegate;
        private boolean stopped;
        InitialProbe(String key) { this.key = key; }
        void attach(Cancelable value) {
            boolean cancel;
            synchronized (this) { cancel = stopped; if (!cancel) delegate = value; }
            if (cancel) value.cancel();
        }
        void finished() {
            synchronized (this) { stopped = true; }
            synchronized (INITIAL_PROBES) { INITIAL_PROBES.remove(key, this); }
        }
        @Override public void cancel() {
            Cancelable value;
            synchronized (this) { stopped = true; value = delegate; }
            if (value != null) value.cancel();
            finished();
        }
    }

    private Cancelable verifyInitialFollower(com.socialpilot.app.data.local.snapshot.Snapshot.Scope scope,
            boolean explicit, VerificationCallback callback) {
        Objects.requireNonNull(callback);
        if (scope == null || !probeNetwork.getAsBoolean()) return null;
        ChannelRepository.Snapshot expected;
        ChannelRepository.Snapshot pinned;
        com.socialpilot.app.data.repository.InitialFollowerProbeState pendingState;
        var pending = new ChannelCapability(SocialOperation.READ_FOLLOWER_COUNT,
                CapabilityAvailability.UNVERIFIED, "SP046_INITIAL_PROBE_PENDING", null);
        InitialProbe flight;
        synchronized (INITIAL_PROBES) {
            expected = channels.find(scope.channelId());
            if (expected == null || !expected.connected() || !scope.matches(expected.info)
                    || version(expected) == null || !probeScopes(expected)) return null;
            String key = scope.platform() + "/" + scope.channelId() + "/" + scope.connectionRevision();
            if (INITIAL_PROBES.containsKey(key)) return null;
            var previous = storedFollower(expected);
            if (previous != null && previous.availability != CapabilityAvailability.UNVERIFIED) return null;
            var state = expected.initialFollowerProbe;
            boolean fresh = state == null && (previous == null || "NOT_CHECKED".equals(previous.reasonCode));
            boolean orphan = previous != null && "SP046_INITIAL_PROBE_PENDING".equals(previous.reasonCode)
                    && (state == null || state.status() == com.socialpilot.app.data.repository.InitialFollowerProbeState.Status.PENDING);
            boolean retryable = previous != null && "SP046_INITIAL_PROBE_RETRYABLE".equals(previous.reasonCode)
                    && state != null && state.status() == com.socialpilot.app.data.repository.InitialFollowerProbeState.Status.RETRYABLE
                    && (state.retryAfterAt() == null || probeNow.getAsLong() >= state.retryAfterAt());
            if (!fresh && !(explicit && (orphan || retryable))) return null;
            pendingState = new com.socialpilot.app.data.repository.InitialFollowerProbeState(
                    java.util.UUID.randomUUID().toString(),
                    com.socialpilot.app.data.repository.InitialFollowerProbeState.Status.PENDING, null);
            if (!channels.recordInitialFollowerProbe(expected, previous, state, pending, pendingState)) return null;
            pinned = channels.find(scope.channelId());
            if (pinned == null || !expected.sameGrant(pinned) || !pendingState.equals(pinned.initialFollowerProbe)
                    || !sameCapability(pending, storedFollower(pinned))) return null;
            flight = new InitialProbe(key);
            INITIAL_PROBES.put(key, flight);
        }
        var request = new FollowerRequest(scope.account(), scope.channelId(), scope.connectionRevision(),
                scope.externalAccountId(), version(expected), java.util.UUID.randomUUID().toString());
        try {
            flight.attach(verifyFollower(request, pinned, result -> {
                try {
                    if (!result.verified()) {
                        var observed = result.observation();
                        boolean terminal = observed == null || observed.failure == FollowerResult.Failure.SCOPE_MISMATCH
                                || observed.error != null && (observed.error.code == SocialError.Code.AUTH_REQUIRED
                                    || observed.error.code == SocialError.Code.PERMISSION_REQUIRED
                                    || observed.error.code == SocialError.Code.CHANNEL_DISCONNECTED
                                    || observed.error.code == SocialError.Code.UNSUPPORTED_OPERATION);
                        boolean retryable = !terminal && (observed.failure == FollowerResult.Failure.NETWORK_ERROR
                                || observed.httpStatus != null && observed.httpStatus >= 500 && observed.httpStatus <= 599
                                || observed.error != null && (observed.error.code == SocialError.Code.NETWORK_ERROR
                                    || observed.error.code == SocialError.Code.RATE_LIMITED));
                        var state = new com.socialpilot.app.data.repository.InitialFollowerProbeState(pendingState.attemptId(),
                                retryable ? com.socialpilot.app.data.repository.InitialFollowerProbeState.Status.RETRYABLE
                                    : com.socialpilot.app.data.repository.InitialFollowerProbeState.Status.FAILED,
                                retryable ? observed.retryAfterAt : null);
                        channels.recordInitialFollowerProbe(expected, pending, pendingState,
                                new ChannelCapability(SocialOperation.READ_FOLLOWER_COUNT, CapabilityAvailability.UNVERIFIED,
                                    retryable ? "SP046_INITIAL_PROBE_RETRYABLE" : "SP046_INITIAL_PROBE_FAILED", null), state);
                    }
                } catch (RuntimeException storageUnavailable) {
                    // Durable PENDING stays closed; only a later explicit action may recover it.
                } finally { flight.finished(); }
                callback.complete(result);
            }));
            return flight;
        } catch (RuntimeException dispatchFailed) { flight.finished(); throw dispatchFailed; }
    }
    private final ChannelRepository channels;
    private final FollowerMetricAdapter followers;
    private final PostMetricAdapter unavailablePosts;
    private final OkHttpClient client;
    private final PublishedPostMetricBindings postBindings;
    private final PublishedPostRepository posts;
    private final PostVerificationJournal postJournal;
    private final Runnable beforePostJournalWrite;
    private java.util.function.BooleanSupplier probeNetwork = () -> true;
    private java.util.function.LongSupplier probeNow = System::currentTimeMillis;

    /** Production initial probes must check connectivity before changing durable state. */
    public ChannelMetricProvider(ChannelRepository channels, PublishedPostRepository posts, OkHttpClient transport,
            java.util.function.BooleanSupplier online, java.util.function.LongSupplier now) {
        this(channels, posts, transport);
        probeNetwork = Objects.requireNonNull(online);
        probeNow = Objects.requireNonNull(now);
    }

    public ChannelMetricProvider(ChannelRepository channels) {
        this(channels, new OkHttpClient());
    }

    /** Caller may supply a constrained transport for an explicit read-only verification session. */
    public ChannelMetricProvider(ChannelRepository channels, OkHttpClient transport) {
        this(channels, null, PublishedPostMetricBindings.EvidenceSource.UNVERIFIED, transport);
    }

    public ChannelMetricProvider(ChannelRepository channels, PublishedPostRepository posts) {
        this(channels, posts, new PostVerificationJournal(channels), new OkHttpClient());
    }

    public ChannelMetricProvider(ChannelRepository channels, PublishedPostRepository posts, OkHttpClient transport) {
        this(channels, posts, new PostVerificationJournal(channels), transport);
    }

    public ChannelMetricProvider(ChannelRepository channels, PublishedPostRepository posts,
            PublishedPostMetricBindings.EvidenceSource evidence, OkHttpClient transport) {
        this(channels, posts, evidence, transport, () -> {});
    }

    /** Package-scoped commit boundary seam for deterministic Room/cancel regressions. */
    ChannelMetricProvider(ChannelRepository channels, PublishedPostRepository posts,
            PublishedPostMetricBindings.EvidenceSource evidence, OkHttpClient transport,
            Runnable beforePostJournalWrite) {
        this.channels = Objects.requireNonNull(channels);
        this.posts = posts;
        this.postJournal = new PostVerificationJournal(channels);
        this.beforePostJournalWrite = Objects.requireNonNull(beforePostJournalWrite);
        postBindings = posts == null ? null : new PublishedPostMetricBindings(channels, posts, evidence);
        client = transport.newBuilder().callTimeout(15, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS).build();
        followers = new FollowerMetricAdapter(client, this::binding, this::credential,
                System::currentTimeMillis, "SP-045:app-follower-v1");
        // Compatibility path for callers without PublishedPost ownership. Production supplies posts.
        unavailablePosts = new PostMetricAdapter(client, id -> null, info -> null,
                System::currentTimeMillis, "SP-045:post-dependencies-unavailable");
    }

    private FollowerMetricAdapter.Binding binding(String channelId) {
        ChannelRepository.Snapshot current = channels.find(channelId);
        if (current == null) return null;
        FollowerRequest.Account account = account(current.info);
        if (account == null) return null;
        // SP-022 legacy Page grants omit the version; their verified Page client is v27.0.
        String version = version(current);
        if (version == null) return null;
        FollowerRequest scope = new FollowerRequest(account, current.info.channelId, current.info.connectionRevision,
                current.info.externalAccountId, version, "binding-only");
        return new FollowerMetricAdapter.Binding(current.info, scope,
                current.capability(SocialOperation.READ_FOLLOWER_COUNT), null);
    }

    /** Explicit capability probe. The observation is NOT a persisted T1/T2 collection.
     * Ordinary read()/Worker admission remains closed until a valid probe has committed capability.
     * Callback runs on the adapter thread, after all capability/Room transactions have ended. */
    public record FollowerVerification(boolean verified, FollowerResult observation) {}
    public interface VerificationCallback { void complete(FollowerVerification result); }

    public Cancelable verifyFollower(FollowerRequest request, VerificationCallback callback) {
        return verifyFollower(request,null,callback);
    }
    private Cancelable verifyFollower(FollowerRequest request,ChannelRepository.Snapshot requiredGrant,
                                      VerificationCallback callback) {
        Objects.requireNonNull(request);
        Objects.requireNonNull(callback);
        // All lookup/credential/storage work runs on the adapter executor, including the first lookup.
        // Its Pending handle linearizes cancel with delivery (and the capability write below).
        java.util.concurrent.atomic.AtomicReference<ChannelRepository.Snapshot> pinned = new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicBoolean initialized = new java.util.concurrent.atomic.AtomicBoolean();
        FollowerMetricAdapter probe = new FollowerMetricAdapter(client,
                id -> {
                    if (!initialized.get()) {
                        pinned.set(requiredGrant==null?channels.find(request.channelId):requiredGrant);
                        initialized.set(true);
                    }
                    return probeBinding(request, pinned.get(), storedFollower(pinned.get()));
                }, this::credential,
                probeNow::getAsLong, "SP-045:app-follower-capability-probe");
        return probe.read(request, result -> {
            ChannelRepository.Snapshot expected = pinned.get();
            ChannelCapability previous = storedFollower(expected);
            boolean verified = false;
            if (result.status == FollowerResult.Status.SUCCESS && result.sample != null
                    && result.sample.value != null && result.sample.source == FollowerResult.Source.API_THAT) {
                try {
                    synchronized (channels) {
                        ChannelRepository.Snapshot current = channels.find(request.channelId);
                        if (probeBinding(request, expected, previous) != null
                                && sameCapability(previous, storedFollower(current))) {
                            java.text.SimpleDateFormat utc = new java.text.SimpleDateFormat(
                                    "yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.ROOT);
                            utc.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
                            verified = channels.recordVerifiedCapability(expected, previous,
                                    new ChannelCapability(SocialOperation.READ_FOLLOWER_COUNT,
                                            CapabilityAvailability.AVAILABLE, "SP045_FOLLOWER_PROBE",
                                            utc.format(new java.util.Date(result.sample.collectedAt))));
                        }
                    }
                } catch (RuntimeException storageFailure) {
                    verified = false;
                }
            }
            callback.complete(new FollowerVerification(verified, result));
        });
    }

    private FollowerMetricAdapter.Binding probeBinding(FollowerRequest request,
            ChannelRepository.Snapshot expected, ChannelCapability previous) {
        ChannelRepository.Snapshot current = channels.find(request.channelId);
        if (expected == null || current == null || !request.matches(current.info) || !current.connected()
                || !request.matches(expected.info) || !request.apiVersion.equals(version(current))
                || !expected.sameGrant(current)
                || !Objects.equals(expected.initialFollowerProbe, current.initialFollowerProbe)
                || !sameCapability(previous, storedFollower(current)) || !probeScopes(current)) return null;
        // This temporary grant is confined to an explicitly requested, current-scope verification GET.
        // It never enters the repository before a successful normalized numeric response.
        return new FollowerMetricAdapter.Binding(current.info, request,
                new ChannelCapability(SocialOperation.READ_FOLLOWER_COUNT, CapabilityAvailability.AVAILABLE,
                        "SP045_PROBE_ONLY", "1970-01-01T00:00:00Z"), null);
    }

    private static boolean probeScopes(ChannelRepository.Snapshot current) {
        return current.info.platform == Platform.FACEBOOK
                ? current.grantedScopes.contains("pages_read_engagement")
                : current.info.platform == Platform.INSTAGRAM && current.grantedScopes.contains("instagram_basic")
                        && current.grantedScopes.contains("instagram_manage_insights");
    }

    public enum PostVerificationStatus { VERIFIED, NOT_VERIFIED, LOCAL_ERROR }
    public record PostVerification(PostVerificationStatus status, PostResult observation) {
        public boolean verified() { return status == PostVerificationStatus.VERIFIED; }
    }
    public interface PostVerificationCallback { void complete(PostVerification result); }

    /** Explicit GET only. Never writes Snapshot/sample/attempt or a generic operation grant.
     * Cancel and the entire local CAS commit linearize at PostMetricAdapter.Pending.deliver. */
    public Cancelable verifyPost(PostRequest request, PublishedPostMetricBindings.MediaType media,
            PostVerificationCallback callback) {
        return verifyPost(request,media,null,callback);
    }
    private Cancelable verifyPost(PostRequest request, PublishedPostMetricBindings.MediaType media,
            ChannelRepository.Snapshot requiredGrant,PostVerificationCallback callback) {
        Objects.requireNonNull(request); Objects.requireNonNull(callback);
        if (posts == null) return unavailablePosts.read(request,
                result -> callback.complete(new PostVerification(PostVerificationStatus.NOT_VERIFIED, result)));
        PostVerificationSession session = new PostVerificationSession(channels, posts, postJournal, request, media,
                beforePostJournalWrite,requiredGrant);
        return new PostMetricAdapter(client, session, this::credential, System::currentTimeMillis,
                "SP-045:app-post-capability-probe").read(request, result -> {
            PostVerificationStatus status;
            try { status = result.failure == PostResult.Failure.LOCAL_ERROR ? PostVerificationStatus.LOCAL_ERROR
                    : session.commit(result) ? PostVerificationStatus.VERIFIED : PostVerificationStatus.NOT_VERIFIED; }
            catch (RuntimeException storageFailure) { status = PostVerificationStatus.LOCAL_ERROR; }
            callback.complete(new PostVerification(status, result));
        });
    }

    /** Conditional one-time first probe. Caller supplies actual media metadata; ownership alone
     * is insufficient. Pending/failed descriptors in the EXISTING journal grant no read authority. */
    public Cancelable verifyInitialPost(PostRequest request,PublishedPostMetricBindings.MediaType media,
                                        PostVerificationCallback callback){
        Objects.requireNonNull(request);Objects.requireNonNull(media);Objects.requireNonNull(callback);
        if(posts==null)return null;
        var expected=channels.find(request.channelId);
        if(expected==null||!expected.connected()||!request.matches(expected.info)
                ||!request.apiVersion.equals(version(expected))||!PostVerificationSession.scopes(request,expected))return null;
        var decision=ChannelRepository.storedPostDecision(expected);
        if(decision!=null&&decision.availability!=CapabilityAvailability.UNVERIFIED
                &&decision.availability!=CapabilityAvailability.AVAILABLE)return null;
        if(PostMetricAdapter.definitions(request).stream().noneMatch(d->d.providerMetricName!=null))return null;
        var lookup=posts.lookupByExternalId(com.socialpilot.app.data.local.publishedpost.PublishedPostScope.from(expected.info),request.postId);
        if(lookup.status!=PublishedPostRepository.Status.FOUND)return null;
        String prior=channels.postMetricEvidence(request.channelId);
        var existing=postJournal.find(prior,request);
        if(existing!=null&&existing.grantIdentity.equals(expected.verificationIdentity())
                &&existing.localPostId.equals(lookup.post.id)&&existing.ownershipEvidenceRef.equals(lookup.post.ownershipEvidenceRef))return null;
        var pending=new PublishedPostMetricBindings.Evidence(request,lookup.post.id,lookup.post.ownershipEvidenceRef,
                media,java.util.UUID.randomUUID().toString(),expected,new ChannelCapability(SocialOperation.READ_POST_METRICS,
                CapabilityAvailability.UNVERIFIED,"SP046_INITIAL_POST_PENDING",null),java.util.Map.of());
        String marked=postJournal.append(prior,pending);
        if(!channels.recordPostMetricEvidence(expected,prior,marked,()->{
            var now=posts.lookupByExternalId(com.socialpilot.app.data.local.publishedpost.PublishedPostScope.from(expected.info),request.postId);
            return now.status==PublishedPostRepository.Status.FOUND&&now.post.id.equals(lookup.post.id)
                    &&now.post.ownershipEvidenceRef.equals(lookup.post.ownershipEvidenceRef);
        }))return null;
        return verifyPost(request,media,expected,result->{
            if(!result.verified())try{
                var failed=new PublishedPostMetricBindings.Evidence(request,lookup.post.id,lookup.post.ownershipEvidenceRef,
                        media,java.util.UUID.randomUUID().toString(),expected,new ChannelCapability(SocialOperation.READ_POST_METRICS,
                        CapabilityAvailability.UNVERIFIED,"SP046_INITIAL_POST_FAILED",null),java.util.Map.of());
                channels.recordPostMetricEvidence(expected,marked,postJournal.append(marked,failed),()->true);
            }catch(RuntimeException storageUnavailable){/* Pending remains unavailable across restart. */}
            callback.complete(result);
        });
    }

    static String version(ChannelRepository.Snapshot current) {
        return current.graphApiVersion == null && current.info.platform == Platform.FACEBOOK
                ? "v27.0" : current.graphApiVersion;
    }

    private static ChannelCapability storedFollower(ChannelRepository.Snapshot current) {
        if (current != null) for (ChannelCapability capability : current.capabilities)
            if (capability.operation == SocialOperation.READ_FOLLOWER_COUNT) return capability;
        return null;
    }

    private static boolean sameCapability(ChannelCapability left, ChannelCapability right) {
        if (left == null || right == null) return left == right;
        return left.operation == right.operation && left.availability == right.availability
                && Objects.equals(left.reasonCode, right.reasonCode) && Objects.equals(left.verifiedAt, right.verifiedAt);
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
        if (postBindings == null) return unavailablePosts.read(request, callback);
        return new PostMetricAdapter(client, postBindings.forRequest(request), this::credential,
                System::currentTimeMillis, "SP-045:app-post-v1").read(request, callback);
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
