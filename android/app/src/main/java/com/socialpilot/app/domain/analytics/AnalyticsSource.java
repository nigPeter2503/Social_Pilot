package com.socialpilot.app.domain.analytics;

import com.socialpilot.app.domain.contract.Cancelable;
import com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.*;
import com.socialpilot.app.domain.contract.analytics.DashboardData.PostMetadata;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope;
import java.util.List;
import java.util.Objects;

/** SP-046 local projection port, not a Room DAO or a provider adapter. */
public interface AnalyticsSource {
    enum Key { FOLLOWER, REACTION, COMMENT, SHARE, IMPRESSION, REACH, ENGAGEMENT, ENGAGEMENT_RATE }
    enum Kind { GAUGE, CUMULATIVE, PERIOD, UNVERIFIED }
    enum Subject { CHANNEL, POST }

    /** IDs pin provider/filter/unit/aggregation semantics; components are ordered registry IDs. */
    record Definition(String id, Key key, Kind kind, Subject subject, String unit,
                      List<String> components) {
        public Definition {
            Objects.requireNonNull(id);
            Objects.requireNonNull(key);
            Objects.requireNonNull(kind);
            Objects.requireNonNull(subject);
            Objects.requireNonNull(unit);
            components = List.copyOf(components);
        }
    }

    /** alignmentId is reviewed measurement-window evidence, never merely collectionId. */
    record Sample(Definition definition, Subject subject, Long value, MissingReason missingReason,
                  MetricSource provenance, String alignmentId) {
        public Sample {
            Objects.requireNonNull(definition);
            Objects.requireNonNull(subject);
            Objects.requireNonNull(provenance);
            if (!definition.id().equals(provenance.definitionId()) || subject != definition.subject()
                    || (value == null) != (missingReason != null)) {
                throw new IllegalArgumentException("Invalid normalized sample");
            }
        }
    }

    record Channel(ChannelScope scope, String displayName, String followerDefinitionId) {}
    /**
     * attemptId identifies one source projection commit for the exact query/namespace/scopes.
     * The source/coordinator allocates a fresh durable ID (e.g. UUID) for each new attempt,
     * even with identical timestamps/results; replay of the same commit keeps its ID.
     * Persist it atomically with samples and attempt/errors. Reads/copies must retain it,
     * never generate an ID or borrow one from a different commit. A repository/UI counter
     * or metadata hash is not a commit identity. No legacy constructor synthesizes an ID.
     */
    record Attempt(String attemptId, Long lastSuccessAt, Long lastAttemptAt, SyncState state,
                   boolean offline, List<DashboardError> errors) {
        public Attempt {
            Objects.requireNonNull(attemptId);
            if (attemptId.trim().isEmpty()) throw new IllegalArgumentException("Attempt needs a commit ID");
            errors = List.copyOf(errors);
        }
    }
    /** One consistent local read, including ownership-checked LOCAL PublishedPost metadata. */
    record Batch(boolean available, EvidenceSource source, List<Definition> definitions,
                 List<Channel> channels, List<PostMetadata> posts, List<Sample> samples,
                 Attempt attempt) {
        public Batch {
            Objects.requireNonNull(source);
            Objects.requireNonNull(attempt);
            definitions = List.copyOf(definitions);
            channels = List.copyOf(channels);
            posts = List.copyOf(posts);
            samples = List.copyOf(samples);
        }
    }

    /**
     * IO-only query registration before an offline read. A durable source may materialize its
     * first frozen query commit from existing local history here, without collecting. Repeated
     * registration must preserve an existing commit and its errors. readCached never allocates IDs.
     */
    default void prepareCached(DashboardQuery query) throws SourceFailure {}

    /**
     * One consistent, durable projection for the exact query. Include every retained good
     * sample, even when the latest refresh failed for another operation or entity, plus
     * the latest attempt/errors and its stored attemptId. Reading/rehydrating must not
     * allocate or replace that ID. Exclude disconnected or older connection revisions.
     * A successful read with no rows differs from a failed read; failures must throw.
     */
    Batch readCached(DashboardQuery query) throws SourceFailure;

    /**
     * Delegate to a future sync coordinator; this module contains no network/collector.
     * Allocate a unique attemptId at the source commit boundary, not at repository read.
     * Commit that ID, successful samples and the attempt/errors atomically before returning.
     * Independent attempts/queries/scopes must not share a commit ID; IDs must not be reused
     * after restart. An empty projection also carries a stable source-allocated identity.
     * The returned batch identifies that attempt; it may contain only samples read during it.
     * The immediately following readCached(query) must return the same stored attemptId,
     * matching metadata/errors (compared by value, not SocialError object identity), and
     * the full retained good history for that query. An operation error must not remove
     * successful samples from another entity or the earlier good samples it could not read.
     * Sample identity includes scope/revision, entity, definition semantics and window;
     * never carry samples across a changed identity. The repository publishes only the
     * full readCached projection, never this possibly incomplete attempt batch.
     */
    Batch refreshProjection(DashboardQuery query) throws SourceFailure;

    /** Notify after local projection/connection changes. Registration does not refresh. */
    Cancelable watch(Runnable invalidated);

    /**
     * Serialize revision/connected/ownership checks and action against disconnect/reconnect.
     * Implement using the same coordination boundary as Channel invalidation. False drops work.
     * No credential fields cross this port. This is a required integration gate, not a preflight.
     */
    boolean withCurrentScopes(List<ChannelScope> scopes, Runnable action);

    final class SourceFailure extends Exception {
        public final List<DashboardError> errors;
        public final boolean offline;
        public SourceFailure(List<DashboardError> errors, boolean offline) {
            super("Analytics source failed");
            if (errors.isEmpty()) throw new IllegalArgumentException("Failure needs normalized error");
            this.errors = List.copyOf(errors);
            this.offline = offline;
        }
    }
}
