package com.socialpilot.app.data.repository.metrics;

import com.socialpilot.app.data.local.publishedpost.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.domain.contract.social.*;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/** IO-only target binding. Ownership/metadata never manufactures a metric grant. */
public final class PublishedPostMetricBindings {
    /** Trusted verification port: return only provider-verified, exact-target evidence.
     * No implementation is inferred from Channel metadata, comment grants or fixtures.
     * Production reads its journal; absent evidence remains UNVERIFIED. */
    public interface EvidenceSource {
        Evidence find(PostRequest request, PublishedPost post);
        default EvidenceSource snapshot(String channelId) { return this; }
        EvidenceSource UNVERIFIED = (request, post) -> null;
    }

    public enum MediaType { TEXT, LINK, IMAGE, VIDEO, CAROUSEL, ARTICLE }
    /** A verified state needs a separate provider readback contract and cannot be minted here. */
    public enum MediaVerification { UNVERIFIED_CALLER_INPUT }

    /** Credential-free evidence descriptor. verifiedGrant stays in memory; never serialize it.
     * A durable producer must restore its original grant identity, not re-pin an old decision
     * to the current credential. decisionRef must change for every new verification decision. */
    public static final class Evidence {
        public final PostRequest target;
        public final String localPostId;
        public final String ownershipEvidenceRef;
        public final MediaType mediaType;
        /** Metric GET does not classify media. Caller input remains explicitly unverified. */
        public final MediaVerification mediaVerification;
        public final String decisionRef;
        public final ChannelRepository.Snapshot verifiedGrant;
        public final String grantIdentity;
        public final ChannelCapability priorDecision;
        public final ChannelCapability operation;
        public final Map<PostResult.Metric, ChannelCapability> metrics;

        public Evidence(PostRequest target, String localPostId, String ownershipEvidenceRef,
                MediaType mediaType, String decisionRef, ChannelRepository.Snapshot verifiedGrant,
                ChannelCapability operation, Map<PostResult.Metric, ChannelCapability> metrics) {
            this(target, localPostId, ownershipEvidenceRef, mediaType, decisionRef,
                    Objects.requireNonNull(verifiedGrant).verificationIdentity(),
                    ChannelRepository.storedPostDecision(verifiedGrant), verifiedGrant, operation, metrics,
                    MediaVerification.UNVERIFIED_CALLER_INPUT);
        }

        /** Restore ORIGINAL identity from the journal, never from a current Snapshot. */
        Evidence(PostRequest target, String localPostId, String ownershipEvidenceRef, MediaType mediaType,
                String decisionRef, String grantIdentity, ChannelCapability priorDecision,
                ChannelRepository.Snapshot verifiedGrant, ChannelCapability operation,
                Map<PostResult.Metric, ChannelCapability> metrics) {
            this(target, localPostId, ownershipEvidenceRef, mediaType, decisionRef, grantIdentity,
                    priorDecision, verifiedGrant, operation, metrics, MediaVerification.UNVERIFIED_CALLER_INPUT);
        }

        Evidence(PostRequest target, String localPostId, String ownershipEvidenceRef, MediaType mediaType,
                String decisionRef, String grantIdentity, ChannelCapability priorDecision,
                ChannelRepository.Snapshot verifiedGrant, ChannelCapability operation,
                Map<PostResult.Metric, ChannelCapability> metrics, MediaVerification mediaVerification) {
            this.target = Objects.requireNonNull(target);
            this.localPostId = reference(localPostId);
            this.ownershipEvidenceRef = reference(ownershipEvidenceRef);
            this.mediaType = Objects.requireNonNull(mediaType);
            this.mediaVerification = Objects.requireNonNull(mediaVerification);
            this.decisionRef = reference(decisionRef);
            this.verifiedGrant = verifiedGrant;
            if (grantIdentity == null || !grantIdentity.matches("[a-f0-9]{64}"))
                throw new IllegalArgumentException("grant identity");
            this.grantIdentity = grantIdentity;
            this.priorDecision = priorDecision;
            this.operation = Objects.requireNonNull(operation);
            EnumMap<PostResult.Metric, ChannelCapability> copy = new EnumMap<>(PostResult.Metric.class);
            copy.putAll(Objects.requireNonNull(metrics));
            for (ChannelCapability metric : copy.values()) Objects.requireNonNull(metric);
            this.metrics = Collections.unmodifiableMap(copy);
        }

        private static String reference(String value) {
            if (value == null || !value.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,199}"))
                throw new IllegalArgumentException("post binding reference");
            return value;
        }

        @Override public String toString() { return "PostMetricEvidence[redacted]"; }
    }

    private final ChannelRepository channels;
    private final PublishedPostRepository posts;
    private final EvidenceSource evidence;

    public PublishedPostMetricBindings(ChannelRepository channels, PublishedPostRepository posts,
            EvidenceSource evidence) {
        this.channels = Objects.requireNonNull(channels);
        this.posts = Objects.requireNonNull(posts);
        this.evidence = Objects.requireNonNull(evidence);
    }

    /** IO planning only: one ownership lookup per post, one durable journal snapshot per batch.
     * Caller must recheck the pinned grant before enqueue; worker admission remains independent. */
    public java.util.List<com.socialpilot.app.data.repository.metrics.MetricJob.PostTarget> admitted(
            ChannelRepository.Snapshot current, String api,
            java.util.List<com.socialpilot.app.data.repository.metrics.MetricJob.PostTarget> targets) {
        var source = evidence.snapshot(current.info.channelId);
        var roots = new java.util.HashMap<String, PublishedPostRepository.LookupResult>();
        var result = new java.util.ArrayList<com.socialpilot.app.data.repository.metrics.MetricJob.PostTarget>();
        String identity = current.verificationIdentity();
        for (var target : targets) {
            var lookup = roots.computeIfAbsent(target.postId(), id -> posts.lookupByExternalId(
                    PublishedPostScope.from(current.info), id));
            if (lookup.status == PublishedPostRepository.Status.STORAGE_ERROR)
                throw new IllegalStateException("post binding storage unavailable");
            if (lookup.status != PublishedPostRepository.Status.FOUND) continue;
            var request = new PostRequest(ChannelMetricProvider.account(current.info), current.info.channelId,
                    current.info.connectionRevision, current.info.externalAccountId, target.postId(), api,
                    "admission-only", target.query(), target.period());
            Evidence proof = source.find(request, lookup.post);
            if (proof != null && request.sameTarget(proof.target) && lookup.post.id.equals(proof.localPostId)
                    && lookup.post.ownershipEvidenceRef.equals(proof.ownershipEvidenceRef)
                    && identity.equals(proof.grantIdentity)
                    && sameCapability(proof.priorDecision, storedPostDecision(current))
                    && proof.operation.availability == CapabilityAvailability.AVAILABLE
                    && proof.metrics.values().stream().anyMatch(c -> c.availability == CapabilityAvailability.AVAILABLE))
                result.add(target);
        }
        return java.util.List.copyOf(result);
    }

    /** A separate closure per read prevents concurrent queries from sharing a mutable target. */
    public PostMetricAdapter.ConnectionSource forRequest(PostRequest request) {
        return new PostMetricAdapter.ConnectionSource() {
            private ChannelRepository.Snapshot pinned;
            private Evidence firstEvidence;
            private boolean initialized;

            @Override public PostMetricAdapter.Binding current(String channelId) {
                if (!request.channelId.equals(channelId)) return null;
                ChannelRepository.Snapshot current = channels.find(channelId);
                if (current == null || !current.connected() || !request.matches(current.info)
                        || !request.apiVersion.equals(ChannelMetricProvider.version(current))) return null;
                if (initialized && (!pinned.sameGrant(current)
                        || !pinned.verificationIdentity().equals(current.verificationIdentity())
                        || !sameCapability(storedPostDecision(pinned), storedPostDecision(current)))) return null;
                PublishedPostRepository.LookupResult lookup = posts.lookupByExternalId(
                        PublishedPostScope.from(current.info), request.postId);
                if (lookup.status == PublishedPostRepository.Status.STORAGE_ERROR)
                    throw new IllegalStateException("post binding storage unavailable");
                if (lookup.status != PublishedPostRepository.Status.FOUND) return null;
                Evidence proof = evidence.find(request, lookup.post);
                if (!initialized) { pinned = current; firstEvidence = proof; initialized = true; }
                else if (!sameEvidence(firstEvidence, proof)) return null;
                if (proof == null) return new PostMetricAdapter.Binding(current.info, request,
                        new ChannelCapability(SocialOperation.READ_POST_METRICS,
                                CapabilityAvailability.UNVERIFIED, "POST_TARGET_NOT_VERIFIED", null),
                        null, Collections.emptyMap());
                if (!request.sameTarget(proof.target) || !lookup.post.id.equals(proof.localPostId)
                        || !lookup.post.ownershipEvidenceRef.equals(proof.ownershipEvidenceRef)
                        || !proof.grantIdentity.equals(current.verificationIdentity())
                        || !sameCapability(proof.priorDecision, storedPostDecision(current))) return null;
                return new PostMetricAdapter.Binding(current.info, proof.target, proof.operation, null, proof.metrics);
            }
        };
    }

    private static boolean sameEvidence(Evidence left, Evidence right) {
        if (left == null || right == null) return left == right;
        if (!left.target.sameTarget(right.target) || !left.localPostId.equals(right.localPostId)
                || !left.ownershipEvidenceRef.equals(right.ownershipEvidenceRef)
                || left.mediaType != right.mediaType || left.mediaVerification != right.mediaVerification
                || !left.decisionRef.equals(right.decisionRef)
                || !left.grantIdentity.equals(right.grantIdentity)
                || !sameCapability(left.priorDecision, right.priorDecision)
                || !sameCapability(left.operation, right.operation)
                || !left.metrics.keySet().equals(right.metrics.keySet())) return false;
        for (PostResult.Metric key : left.metrics.keySet())
            if (!sameCapability(left.metrics.get(key), right.metrics.get(key))) return false;
        return true;
    }

    private static boolean sameCapability(ChannelCapability left, ChannelCapability right) {
        if (left == null || right == null) return left == right;
        return left.operation == right.operation && left.availability == right.availability
                && Objects.equals(left.reasonCode, right.reasonCode) && Objects.equals(left.verifiedAt, right.verifiedAt);
    }

    private static ChannelCapability storedPostDecision(ChannelRepository.Snapshot grant) {
        for (ChannelCapability value : grant.capabilities)
            if (value.operation == SocialOperation.READ_POST_METRICS) return value;
        return null; // Presence is part of identity; Snapshot.capability() synthesizes a default.
    }
}
