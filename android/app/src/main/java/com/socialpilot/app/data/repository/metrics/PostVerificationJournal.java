package com.socialpilot.app.data.repository.metrics;

import com.google.gson.*;
import com.socialpilot.app.data.local.publishedpost.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.domain.contract.social.*;
import java.util.*;

/** Durable exact-target verification descriptors in the existing Channel JSON column.
 * No serialized Snapshot, credential, numeric observation, collection ID or temporary authorization. */
final class PostVerificationJournal implements PublishedPostMetricBindings.EvidenceSource {
    private final ChannelRepository channels;
    private final Gson gson = new Gson();

    PostVerificationJournal(ChannelRepository channels) { this.channels = channels; }

    @Override public PublishedPostMetricBindings.EvidenceSource snapshot(String channelId) {
        var values = new ArrayList<PublishedPostMetricBindings.Evidence>();
        for (JsonElement element : JsonParser.parseString(channels.postMetricEvidence(channelId)).getAsJsonArray())
            values.add(gson.fromJson(element, Record.class).restore());
        return (request, post) -> {
            PublishedPostMetricBindings.Evidence found = null;
            for (var value : values) if (request.sameTarget(value.target)) {
                if (found != null) throw new IllegalStateException("Duplicate post verification target");
                found = value;
            }
            return found;
        };
    }

    @Override public PublishedPostMetricBindings.Evidence find(PostRequest request, PublishedPost post) {
        return find(channels.postMetricEvidence(request.channelId), request);
    }

    PublishedPostMetricBindings.Evidence find(String journal, PostRequest request) {
        PublishedPostMetricBindings.Evidence found = null;
        for (JsonElement element : JsonParser.parseString(journal).getAsJsonArray()) {
            Record record = gson.fromJson(element, Record.class);
            PublishedPostMetricBindings.Evidence evidence = record.restore();
            if (request.sameTarget(evidence.target)) {
                if (found != null) throw new IllegalStateException("Duplicate post verification target");
                found = evidence;
            }
        }
        return found;
    }

    String append(String journal, PublishedPostMetricBindings.Evidence evidence) {
        JsonArray next = new JsonArray();
        for (JsonElement element : JsonParser.parseString(journal).getAsJsonArray()) {
            Record old = gson.fromJson(element, Record.class);
            if (!evidence.target.sameTarget(old.restore().target)) next.add(element);
        }
        next.add(gson.toJsonTree(new Record(evidence)));
        return next.toString();
    }

    private static ChannelCapability checked(ChannelCapability value) {
        return value == null ? null : new ChannelCapability(value.operation, value.availability,
                value.reasonCode, value.verifiedAt);
    }

    /** Flat target descriptor deliberately omits PostRequest.accountScope and collectionId. */
    private static final class Record {
        int formatVersion = 1;
        FollowerRequest.Account account;
        String channelId, externalAccountId, postId, apiVersion;
        long connectionRevision;
        PostRequest.Query query;
        String startDate, endDate, zoneId, periodEvidence;
        String localPostId, ownershipEvidenceRef, decisionRef, grantIdentity;
        PublishedPostMetricBindings.MediaType mediaType;
        PublishedPostMetricBindings.MediaVerification mediaVerification;
        ChannelCapability priorDecision, operation;
        Map<PostResult.Metric, ChannelCapability> metrics;
        String definitions;

        Record(PublishedPostMetricBindings.Evidence value) {
            PostRequest r = value.target;
            account = r.account; channelId = r.channelId; externalAccountId = r.externalAccountId;
            connectionRevision = r.connectionRevision; postId = r.postId; apiVersion = r.apiVersion; query = r.query;
            if (r.period != null) {
                startDate = r.period.startDate; endDate = r.period.endDate;
                zoneId = r.period.verifiedZoneId; periodEvidence = r.period.evidenceRef;
            }
            localPostId = value.localPostId; ownershipEvidenceRef = value.ownershipEvidenceRef;
            decisionRef = value.decisionRef; grantIdentity = value.grantIdentity; mediaType = value.mediaType;
            mediaVerification = value.mediaVerification;
            priorDecision = value.priorDecision; operation = value.operation; metrics = value.metrics;
            definitions = new Gson().toJson(PostMetricAdapter.definitions(r));
        }

        PublishedPostMetricBindings.Evidence restore() {
            if (formatVersion != 1) throw new IllegalStateException("Unsupported post evidence format");
            boolean hasPeriod = startDate != null || endDate != null || zoneId != null || periodEvidence != null;
            PostRequest target = new PostRequest(account, channelId, connectionRevision, externalAccountId,
                    postId, apiVersion, "restored-verification-only", query,
                    hasPeriod ? new PostRequest.Period(startDate, endDate, zoneId, periodEvidence) : null);
            if (!Objects.equals(definitions, new Gson().toJson(PostMetricAdapter.definitions(target))))
                throw new IllegalStateException("Post metric definition changed");
            EnumMap<PostResult.Metric, ChannelCapability> restored = new EnumMap<>(PostResult.Metric.class);
            for (Map.Entry<PostResult.Metric, ChannelCapability> entry : metrics.entrySet())
                restored.put(entry.getKey(), Objects.requireNonNull(checked(entry.getValue())));
            return new PublishedPostMetricBindings.Evidence(target, localPostId, ownershipEvidenceRef,
                    mediaType, decisionRef, grantIdentity, checked(priorDecision), null,
                    Objects.requireNonNull(checked(operation)), restored,
                    mediaVerification == null ? PublishedPostMetricBindings.MediaVerification.UNVERIFIED_CALLER_INPUT
                            : mediaVerification);
        }
    }
}
