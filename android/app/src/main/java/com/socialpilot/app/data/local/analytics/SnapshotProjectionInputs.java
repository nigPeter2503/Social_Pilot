package com.socialpilot.app.data.local.analytics;

import com.google.gson.Gson;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.data.local.publishedpost.*;
import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.remote.social.FollowerRequest;
import com.socialpilot.app.data.remote.social.PostRequest;
import com.socialpilot.app.data.remote.social.FollowerResult.Source;
import com.socialpilot.app.data.repository.metrics.FrozenMetricCollection;
import com.socialpilot.app.data.repository.metrics.MetricJob;
import com.socialpilot.app.domain.analytics.AnalyticsSource.*;
import com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.*;
import com.socialpilot.app.domain.contract.analytics.DashboardData.PostMetadata;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope;
import com.socialpilot.app.domain.contract.social.*;
import java.util.*;

/** Read through SP-045's existing port inside the projection's encompassing shared transaction.
 * The registry is explicit, immutable and versioned; alignment evidence must be supplied separately. */
public final class SnapshotProjectionInputs implements RoomAnalyticsSource.Inputs {
    public interface Alignment { String reviewedEvidence(Snapshot snapshot, MetricSample sample); }
    private final AppDatabase db;
    private final SnapshotDao snapshots;
    private final PublishedPostRepository posts;
    private final Source source;
    private final Map<String, MetricDefinition> registry = new LinkedHashMap<>();
    private final Map<String, Definition> definitions = new LinkedHashMap<>();
    private final Map<ChannelScope, String> followerDefinitions;
    private final Alignment alignment;
    private final DurableProjectionPlanner planner;
    private final Gson json = new Gson();

    public SnapshotProjectionInputs(AppDatabase db, SnapshotDao snapshots, PublishedPostRepository posts,
            Source source, List<MetricDefinition> registry, List<Definition> derived,
            Map<ChannelScope, String> followerDefinitions, Alignment alignment) {
        this(db, snapshots, posts, source, registry, derived, followerDefinitions, alignment, null);
    }

    public SnapshotProjectionInputs(AppDatabase db, SnapshotDao snapshots, PublishedPostRepository posts,
            Source source, List<MetricDefinition> registry, List<Definition> derived,
            Map<ChannelScope, String> followerDefinitions, Alignment alignment, DurableProjectionPlanner planner) {
        this.db = db; this.snapshots = snapshots; this.posts = posts; this.source = source;
        this.planner = planner;
        if (source != Source.API_THAT && source != Source.MO_PHONG) throw new IllegalArgumentException("namespace");
        for (MetricDefinition entry : registry) {
            if (this.registry.put(entry.definitionId(), entry) != null) throw new IllegalArgumentException("duplicate definition");
            if ("ENGAGEMENT".equals(entry.metricKey()) || "ENGAGEMENT_RATE".equals(entry.metricKey())) {
                Definition expected = new Definition(entry.definitionId(), Key.valueOf(entry.metricKey()),
                        Kind.valueOf(entry.measurementKind()), Subject.valueOf(entry.entityType()), entry.unit(), entry.componentDefinitionIds());
                if (!derived.contains(expected) || !"LOCAL_DERIVED_V1".equals(entry.aggregation()) || entry.providerMetricName() != null)
                    throw new IllegalArgumentException("Unbound local formula descriptor");
                continue; // Explicit typed derived entries below own calculation; never a provider sample.
            }
            Key key = switch (entry.metricKey()) {
                case "FOLLOWER_COUNT" -> Key.FOLLOWER;
                case "REACTION_COUNT" -> Key.REACTION;
                case "COMMENT_COUNT" -> Key.COMMENT;
                case "SHARE_COUNT" -> Key.SHARE;
                case "IMPRESSION_COUNT" -> Key.IMPRESSION;
                case "REACH_COUNT" -> Key.REACH;
                default -> throw new IllegalArgumentException("unmapped metric");
            };
            Kind kind;
            try { kind = Kind.valueOf(entry.measurementKind()); }
            catch (IllegalArgumentException unverified) { kind = Kind.UNVERIFIED; }
            if (key == Key.REACH && (!"DISTINCT_TOTAL".equals(entry.aggregation())
                    || !"LIFETIME".equals(entry.measurementWindow()))) throw new IllegalArgumentException("reach semantics");
            definitions.put(entry.definitionId(), new Definition(entry.definitionId(), key, kind,
                    Subject.valueOf(entry.entityType()), entry.unit(), entry.componentDefinitionIds()));
        }
        for (Definition entry : derived) {
            if (entry.key() != Key.ENGAGEMENT && entry.key() != Key.ENGAGEMENT_RATE
                    || definitions.containsKey(entry.id())) throw new IllegalArgumentException("derived registry");
            definitions.put(entry.id(), entry);
        }
        for (MetricDefinition entry : registry) if ("LOCAL_DERIVED_V1".equals(entry.aggregation())) {
            List<Key> expected = "ENGAGEMENT".equals(entry.metricKey()) ? List.of(Key.REACTION, Key.COMMENT, Key.SHARE)
                    : List.of(Key.REACTION, Key.COMMENT, Key.SHARE, Key.IMPRESSION);
            if (entry.componentDefinitionIds().size() != expected.size() || !"POST".equals(entry.entityType())
                    || !(expected.size() == 3 ? "COUNT" : "PERCENT").equals(entry.unit()))
                throw new IllegalArgumentException("Formula shape");
            for (int i = 0; i < expected.size(); i++) {
                Definition component = definitions.get(entry.componentDefinitionIds().get(i));
                if (component == null || component.key() != expected.get(i) || component.subject() != Subject.POST
                        || !"COUNT".equals(component.unit()) || !component.components().isEmpty())
                    throw new IllegalArgumentException("Formula component");
            }
        }
        this.followerDefinitions = Map.copyOf(followerDefinitions);
        for (String id : followerDefinitions.values()) {
            Definition follower = definitions.get(id);
            if (follower == null || follower.key() != Key.FOLLOWER || follower.subject() != Subject.CHANNEL)
                throw new IllegalArgumentException("follower registry");
        }
        this.alignment = Objects.requireNonNull(alignment);
    }

    @Override public RoomAnalyticsSource.Captured read(DashboardQuery query) {
        return readFrozen(query, null);
    }

    @Override public RoomAnalyticsSource.Captured read(DashboardQuery query, String executionId) {
        if (!db.inTransaction()) throw new IllegalStateException("Shared transaction required");
        if (planner == null) throw new IllegalStateException("Durable materialization requires a bound planner");
        return readFrozen(query, planner.restore(query, executionId).request());
    }

    private RoomAnalyticsSource.Captured readFrozen(DashboardQuery query, FrozenMetricCollection.Request frozen) {
        if (!db.inTransaction()) throw new IllegalStateException("Shared transaction required");
        if (frozen != null) {
            if (!frozen.query().equals(query) || frozen.source() != source) throw new IllegalStateException("Frozen query mismatch");
            for (MetricDefinition definition : frozen.definitions())
                if (!definition.equals(registry.get(definition.definitionId()))) throw new IllegalStateException("Frozen registry changed");
        }
        Set<String> selected = new LinkedHashSet<>();
        include(query.metricDefinitionId(), selected);
        for (ChannelScope scope : query.scopes()) {
            String follower = followerDefinitions.get(scope);
            if (follower == null) throw new IllegalStateException("Unbound follower definition");
            include(follower, selected);
        }
        List<Channel> channels = new ArrayList<>();
        List<PostMetadata> metadata = new ArrayList<>();
        List<Sample> samples = new ArrayList<>();
        Set<String> refs = new LinkedHashSet<>();
        Set<String> seen = new HashSet<>();
        Long success = null;
        Long attempted = null;
        boolean offline = false;
        List<DashboardError> errors = new ArrayList<>();
        for (ChannelScope requested : query.scopes()) {
            ChannelEntity channel = db.channels().find(requested.channelId());
            if (channel == null || !channel.platform.equals(requested.platform().name())
                    || channel.connectionRevision != requested.connectionRevision() || !"CONNECTED".equals(channel.status))
                throw new IllegalStateException("Retired scope");
            PublishedPostScope postScope = new PublishedPostScope(requested.platform(), AccountType.valueOf(channel.accountType),
                    channel.channelId, channel.connectionRevision, channel.externalAccountId);
            Set<String> owned = new HashSet<>();
            for (String id : query.cohort().cohortPostIds()) {
                PublishedPostRepository.LookupResult result = posts.lookupByLocalId(postScope, id);
                if (result.status == PublishedPostRepository.Status.MISSING
                        || result.status == PublishedPostRepository.Status.SCOPE_MISMATCH) continue;
                if (result.status != PublishedPostRepository.Status.FOUND) throw new IllegalStateException("Post lookup failed");
                PublishedPost post = result.post;
                owned.add(id);
                metadata.add(new PostMetadata(requested, id, post.content, post.publishedAt, null, null));
            }
            channels.add(new Channel(requested, channel.displayName, followerDefinitions.get(requested)));
            FollowerRequest.Account account = account(postScope);
            Snapshot.Scope scope = new Snapshot.Scope(requested.platform(), account, channel.channelId,
                    channel.externalAccountId, channel.connectionRevision);
            SnapshotDao.History history = snapshots.read(scope, source, query.requestedStart(), query.requestedEnd());
            for (Snapshot snapshot : history.snapshots()) {
                if (!snapshot.scope().equals(scope)) continue;
                for (MetricSample sample : snapshot.samples()) {
                    if (add(query, snapshot.snapshotId(), snapshot.key(), scope, owned, selected, sample,
                            alignment.reviewedEvidence(snapshot, sample), samples, refs, seen))
                        if (sample.value() != null) success = max(success, sample.collectedAt());
                }
            }
            for (SnapshotDao.SavedSample saved : history.lastGood()) {
                // Last-good before the query start is useful only for latest-value channel cards.
                MetricSample sample = saved.sample();
                if (add(query, saved.snapshotId(), saved.key(), scope, owned, selected, sample,
                        null, samples, refs, seen) && sample.value() != null) success = max(success, sample.collectedAt());
            }
            List<CollectionAttempt> attempts = new ArrayList<>(history.attempts());
            if (history.lastAttempt() != null) attempts.add(history.lastAttempt());
            if (frozen != null) {
                // Exact subject/collection lookups run in this materialization transaction, including
                // attempts after requestedEnd. Historical sample reads retain their original bounds.
                for (MetricJob job : frozen.jobs()) if (job.scope().equals(scope)) {
                    if (job.follower()) attempts.addAll(exactAttempts(scope,
                            new Snapshot.Key(scope.channelId(), Snapshot.Subject.CHANNEL, scope.channelId(), job.collectionId())));
                    for (MetricJob.PostTarget post : job.posts()) {
                        String local = snapshots.transaction(tx -> tx.localPostId(scope, post.postId()));
                        if (local == null || !owned.contains(local)) throw new IllegalStateException("Frozen post ownership changed");
                        attempts.addAll(exactAttempts(scope,
                                new Snapshot.Key(scope.channelId(), Snapshot.Subject.POST, local, job.collectionId())));
                    }
                }
            }
            Map<String, CollectionAttempt> latest = new LinkedHashMap<>();
            for (CollectionAttempt attempt : attempts) {
                if (attempt.scope().equals(scope) && attempt.source() == source
                        && subject(attempt.key(), scope, owned)) {
                    refs.add(json.toJson(List.of("subject-attempt", attempt.key(), attempt.attemptId())));
                    String subject = json.toJson(List.of(attempt.key().subjectType(), attempt.key().subjectId()));
                    CollectionAttempt previous = latest.get(subject);
                    if (previous != null && previous.completedAt() == attempt.completedAt()
                            && !previous.attemptId().equals(attempt.attemptId())
                            && !json.toJson(previous.outcomes()).equals(json.toJson(attempt.outcomes())))
                        throw new IllegalStateException("Ambiguous subject attempt order");
                    if (previous == null || previous.completedAt() <= attempt.completedAt()) latest.put(subject, attempt);
                }
            }
            for (CollectionAttempt attempt : latest.values()) {
                attempted = max(attempted, attempt.completedAt());
                for (CollectionAttempt.Outcome outcome : attempt.outcomes()) {
                    if ("SUCCESS".equals(outcome.adapterStatus())) continue;
                    SocialOperation operation;
                    if ("FOLLOWER_COUNT".equals(outcome.operation())) operation = SocialOperation.READ_FOLLOWER_COUNT;
                    else {
                        PostRequest.Query.valueOf(outcome.operation());
                        operation = SocialOperation.READ_POST_METRICS;
                    }
                    SocialError error = outcome.error();
                    errors.add(new DashboardError(requested, operation, error,
                            error == null ? LocalFailure.CACHE_READ_FAILED : null, outcome.retryAfterAt()));
                    offline |= error != null && error.code == SocialError.Code.NETWORK_ERROR;
                }
            }
        }
        List<Definition> selectedDefinitions = new ArrayList<>();
        for (String id : selected) selectedDefinitions.add(definitions.get(id));
        return new RoomAnalyticsSource.Captured(selectedDefinitions, channels, metadata, samples, success,
                new ArrayList<>(refs), attempted, offline, errors);
    }

    private boolean add(DashboardQuery query, String snapshotId, Snapshot.Key key, Snapshot.Scope scope,
            Set<String> owned, Set<String> selected, MetricSample sample, String evidence,
            List<Sample> output, Set<String> refs, Set<String> seen) {
        if (!subject(key, scope, owned) || !selected.contains(sample.definition().definitionId())) return false;
        if (sample.source() != source || !sample.definition().equals(registry.get(sample.definition().definitionId())))
            throw new IllegalStateException("Damaged registry or namespace");
        if (sample.observedAt() > query.requestedEnd()
                || key.subjectType() == Snapshot.Subject.POST && sample.observedAt() < query.requestedStart()) return false;
        // A provider's business period is independent of the historical observation window.
        Definition definition = definitions.get(sample.definition().definitionId());
        if (!definition.components().isEmpty()) throw new IllegalStateException("Provider cannot supply a local formula sample");
        if (!definition.subject().name().equals(key.subjectType().name())) throw new IllegalStateException("Subject mismatch");
        String ref = json.toJson(Arrays.asList("sample", snapshotId, key, sample.definition().definitionId(),
                sample.requestedPeriodStart(), sample.requestedPeriodEnd(), sample.observedAt(), sample.collectedAt()));
        if (!seen.add(ref)) return false;
        refs.add(ref);
        MetricSource provenance = new MetricSource(snapshotId, key.collectionId(),
                new ChannelScope(scope.platform(), scope.channelId(), scope.connectionRevision()), key.subjectId(),
                definition.id(), EvidenceSource.valueOf(source.name()), sample.sourceRef(), sample.observedAt(),
                ObservedAtBasis.valueOf(sample.observedAtBasis()), sample.collectedAt(), sample.providerPeriodStart(),
                sample.providerPeriodEnd(), sample.providerApiVersion());
        output.add(new Sample(definition, definition.subject(), sample.value(),
                sample.value() == null ? MissingReason.valueOf(sample.missingReason()) : null, provenance, evidence));
        return true;
    }

    private static boolean subject(Snapshot.Key key, Snapshot.Scope scope, Set<String> owned) {
        return key.channelId().equals(scope.channelId()) && (key.subjectType() == Snapshot.Subject.CHANNEL
                ? key.subjectId().equals(scope.channelId()) : owned.contains(key.subjectId()));
    }
    private List<CollectionAttempt> exactAttempts(Snapshot.Scope scope, Snapshot.Key key) {
        return snapshots.transaction(tx -> {
            List<CollectionAttempt> attempts = tx.attemptsForCollection(key);
            for (CollectionAttempt attempt : attempts)
                if (!attempt.scope().equals(scope) || attempt.source() != source || !attempt.key().equals(key))
                    throw new IllegalStateException("Exact attempt reference mismatch");
            return attempts;
        });
    }
    private void include(String id, Set<String> selected) {
        Definition definition = definitions.get(id);
        if (definition == null) throw new IllegalStateException("Unknown definition");
        if (!selected.add(id)) return;
        for (String component : definition.components()) include(component, selected);
    }
    private static Long max(Long previous, long value) { return previous == null ? value : Math.max(previous, value); }
    private static FollowerRequest.Account account(PublishedPostScope scope) {
        for (FollowerRequest.Account value : FollowerRequest.Account.values())
            if (value.platform == scope.platform && value.type == scope.accountType) return value;
        throw new IllegalStateException("Unsupported account");
    }
}
