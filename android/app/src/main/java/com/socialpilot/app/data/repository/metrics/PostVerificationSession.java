package com.socialpilot.app.data.repository.metrics;

import com.socialpilot.app.data.local.publishedpost.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.domain.contract.social.*;
import java.util.*;

/** One explicit verification, called only on the adapter executor. Temporary grants never escape. */
final class PostVerificationSession implements PostMetricAdapter.ConnectionSource {
    private final ChannelRepository channels;
    private final PublishedPostRepository posts;
    private final PostVerificationJournal journal;
    private final PostRequest request;
    private final PublishedPostMetricBindings.MediaType media;
    private final Runnable beforeJournalWrite;
    private final ChannelRepository.Snapshot requiredGrant;
    private ChannelRepository.Snapshot grant;
    private PublishedPost root;
    private String priorJournal;
    private boolean initialized;

    PostVerificationSession(ChannelRepository channels, PublishedPostRepository posts,
            PostVerificationJournal journal, PostRequest request, PublishedPostMetricBindings.MediaType media) {
        this(channels, posts, journal, request, media, () -> {});
    }

    PostVerificationSession(ChannelRepository channels, PublishedPostRepository posts,
            PostVerificationJournal journal, PostRequest request, PublishedPostMetricBindings.MediaType media,
            Runnable beforeJournalWrite) {
        this(channels,posts,journal,request,media,beforeJournalWrite,null);
    }
    PostVerificationSession(ChannelRepository channels, PublishedPostRepository posts,
            PostVerificationJournal journal, PostRequest request, PublishedPostMetricBindings.MediaType media,
            Runnable beforeJournalWrite, ChannelRepository.Snapshot requiredGrant) {
        this.channels = channels; this.posts = posts; this.journal = journal;
        this.request = request; this.media = Objects.requireNonNull(media);
        this.beforeJournalWrite = Objects.requireNonNull(beforeJournalWrite);
        this.requiredGrant=requiredGrant;
    }

    @Override public PostMetricAdapter.Binding current(String channelId) {
        ChannelRepository.Snapshot now = channels.find(channelId);
        if (now == null || !request.channelId.equals(channelId) || !now.connected()
                || !request.matches(now.info) || !request.apiVersion.equals(ChannelMetricProvider.version(now))
                || !scopes(request,now)
                || requiredGrant!=null&&(!requiredGrant.sameGrant(now)
                    ||!requiredGrant.verificationIdentity().equals(now.verificationIdentity()))) return null;
        PublishedPost currentPost = owned(now);
        if (currentPost == null) return null;
        String currentJournal = channels.postMetricEvidence(channelId);
        if (!initialized) {
            // Validate the journal before spending even a verification request.
            journal.find(currentJournal, request);
            grant = now; root = currentPost; priorJournal = currentJournal; initialized = true;
        }
        if (!grant.verificationIdentity().equals(now.verificationIdentity())
                || !sameDecision(ChannelRepository.storedPostDecision(grant), ChannelRepository.storedPostDecision(now))
                || !root.id.equals(currentPost.id)
                || !root.ownershipEvidenceRef.equals(currentPost.ownershipEvidenceRef)
                || !priorJournal.equals(currentJournal)) return null;
        EnumMap<PostResult.Metric, ChannelCapability> temporary = new EnumMap<>(PostResult.Metric.class);
        for (PostResult.MetricDefinition definition : PostMetricAdapter.definitions(request)) {
            if (definition.providerMetricName != null) temporary.put(definition.metricKey, available("SP045_PROBE_ONLY"));
        }
        if (temporary.isEmpty()) return null;
        return new PostMetricAdapter.Binding(now.info, request, available("SP045_PROBE_ONLY"), null, temporary);
    }

    boolean commit(PostResult result) {
        if (!initialized || result.status != PostResult.Status.SUCCESS || result.samples.isEmpty()) return false;
        EnumMap<PostResult.Metric, ChannelCapability> verified = new EnumMap<>(PostResult.Metric.class);
        for (PostResult.MetricDefinition definition : result.definitions) {
            PostResult.MetricSample sample = null;
            for (PostResult.MetricSample value : result.samples)
                if (value.definitionId.equals(definition.definitionId)) sample = value;
            if (definition.providerMetricName == null || sample == null || sample.value == null
                    || sample.source != FollowerResult.Source.API_THAT
                    || !sample.entityId.equals(request.postId) || !sample.collectionId.equals(request.collectionId)) return false;
            verified.put(definition.metricKey, available("SP045_POST_PROBE"));
        }
        if (verified.isEmpty()) return false;
        PublishedPostMetricBindings.Evidence evidence = new PublishedPostMetricBindings.Evidence(request,
                root.id, root.ownershipEvidenceRef, media, UUID.randomUUID().toString(), grant,
                available("SP045_POST_PROBE"), verified);
        String next = journal.append(priorJournal, evidence);
        return channels.recordPostMetricEvidence(grant, priorJournal, next, () -> {
            beforeJournalWrite.run();
            PublishedPost now = owned(grant);
            return now != null && root.id.equals(now.id)
                    && root.ownershipEvidenceRef.equals(now.ownershipEvidenceRef);
        });
    }

    private PublishedPost owned(ChannelRepository.Snapshot now) {
        PublishedPostRepository.LookupResult value = posts.lookupByExternalId(PublishedPostScope.from(now.info), request.postId);
        if (value.status == PublishedPostRepository.Status.STORAGE_ERROR)
            throw new IllegalStateException("Post ownership storage unavailable");
        return value.status == PublishedPostRepository.Status.FOUND ? value.post : null;
    }

    static boolean scopes(PostRequest request,ChannelRepository.Snapshot now) {
        return request.platform == Platform.INSTAGRAM && request.query == PostRequest.Query.IG_REACH
                && now.grantedScopes.contains("instagram_basic") && now.grantedScopes.contains("instagram_manage_insights")
                || request.platform == Platform.FACEBOOK && now.grantedScopes.contains("pages_read_engagement")
                && now.grantedScopes.contains("pages_read_user_content");
    }

    private static ChannelCapability available(String reason) {
        java.text.SimpleDateFormat utc = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT);
        utc.setTimeZone(TimeZone.getTimeZone("UTC"));
        return new ChannelCapability(SocialOperation.READ_POST_METRICS, CapabilityAvailability.AVAILABLE,
                reason, utc.format(new Date()));
    }

    private static boolean sameDecision(ChannelCapability a, ChannelCapability b) {
        return a == null || b == null ? a == b : a.operation == b.operation && a.availability == b.availability
                && Objects.equals(a.reasonCode, b.reasonCode) && Objects.equals(a.verifiedAt, b.verifiedAt);
    }
}
