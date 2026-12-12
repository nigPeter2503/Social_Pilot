package com.socialpilot.app.data.local.snapshot;

import androidx.room.RoomDatabase;
import com.google.gson.*;
import com.socialpilot.app.data.local.ChannelDao;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.data.remote.social.FollowerResult.Source;
import com.socialpilot.app.domain.contract.social.*;
import java.util.*;

/** Durable adapter. The supplied Room database MUST also own Channel and PublishedPost.
 * No database/file is created here. AppDatabase v7 implements Schema in production. */
public final class RoomSnapshotDao implements SnapshotDao {
    public boolean belongsTo(RoomDatabase db, Source source) { return database == db && namespace == source; }
    public interface Schema {
        ChannelDao snapshotChannels();
        SnapshotRoomQueries snapshotQueries();
    }

    /** Invoked inside the same Room transaction; never use a network or a second database here. */
    public interface PostOwnership {
        String resolve(Snapshot.Scope scope, String externalId);
        boolean owns(Snapshot.Scope scope, String localId);
        PostOwnership UNAVAILABLE = new PostOwnership() {
            @Override public String resolve(Snapshot.Scope scope, String externalId) { return null; }
            @Override public boolean owns(Snapshot.Scope scope, String localId) { return false; }
        };
    }

    private final RoomDatabase database;
    private final Schema schema;
    private final Source namespace;
    private final PostOwnership posts;
    private final Gson gson = new GsonBuilder().registerTypeAdapter(SocialError.class,
            (JsonDeserializer<SocialError>) (json, type, context) -> {
                JsonObject value = json.getAsJsonObject();
                return new SocialError(SocialError.Code.valueOf(value.get("code").getAsString()),
                        SocialError.NextAction.valueOf(value.get("nextAction").getAsString()));
            }).create();

    public RoomSnapshotDao(RoomDatabase database, Source namespace, PostOwnership posts) {
        if (!(database instanceof Schema)) throw new IllegalArgumentException("Snapshot schema not registered");
        if (namespace != Source.API_THAT && namespace != Source.MO_PHONG) throw new IllegalArgumentException("namespace");
        this.database = database;
        this.schema = (Schema) database;
        this.namespace = namespace;
        this.posts = Objects.requireNonNull(posts);
    }

    @Override public <T> T transaction(Work<T> work) {
        return database.runInTransaction(() -> work.run(new Tx()));
    }

    private SnapshotRoomQueries queries() { return schema.snapshotQueries(); }
    private <T> T decode(String json, Class<T> type) {
        return Objects.requireNonNull(gson.fromJson(json, type), "damaged snapshot storage");
    }

    private ChannelInfo info(String id) {
        ChannelEntity row = schema.snapshotChannels().find(id);
        if (row == null) return null;
        return new ChannelInfo(row.channelId, Platform.valueOf(row.platform), row.externalAccountId,
                AccountType.valueOf(row.accountType), row.displayName, ConnectionStatus.valueOf(row.status),
                row.connectionRevision, row.credentialRef);
    }

    private void requireScope(Snapshot.Scope scope, boolean writing) {
        ChannelInfo channel = info(scope.channelId());
        if (!scope.matches(channel) || channel.connectionStatus == ConnectionStatus.DISCONNECTED
                || writing && (channel.connectionStatus != ConnectionStatus.CONNECTED
                || !schema.snapshotChannels().isConnectedRevision(scope.channelId(), scope.connectionRevision(), System.currentTimeMillis()))) {
            throw new IllegalStateException("inactive snapshot scope");
        }
    }

    private void requireSubject(Snapshot.Scope scope, Snapshot.Key key, Source source) {
        requireScope(scope, true);
        if (source != namespace || !scope.channelId().equals(key.channelId())
                || key.subjectType() == Snapshot.Subject.CHANNEL && !key.subjectId().equals(scope.channelId())
                || key.subjectType() == Snapshot.Subject.POST && !posts.owns(scope, key.subjectId())) {
            throw new IllegalStateException("snapshot ownership or namespace");
        }
    }

    private Snapshot hydrate(SnapshotRows.Header row) {
        if (row == null) return null;
        Snapshot metadata = decode(row.payload, Snapshot.class);
        List<MetricSample> samples = new ArrayList<>();
        for (SnapshotRows.Sample sample : queries().samples(row.snapshotId)) {
            MetricSample value = decode(sample.payload, MetricSample.class);
            SnapshotRows.Definition registry = queries().definition(sample.definitionId);
            if (registry == null || !value.definition().equals(decode(registry.payload, MetricDefinition.class))) {
                throw new IllegalStateException("damaged definition registry");
            }
            samples.add(value);
        }
        return new Snapshot(metadata.snapshotId(), metadata.key(), metadata.scope(), metadata.source(),
                metadata.collectionStartedAt(), metadata.collectedAt(), samples);
    }

    private final class Tx implements Transaction {
        @Override public ChannelInfo channel(String id) { return info(id); }
        @Override public String localPostId(Snapshot.Scope scope, String externalId) {
            requireScope(scope, true);
            return posts.resolve(scope, externalId);
        }
        @Override public Snapshot snapshot(Snapshot.Key key) {
            return hydrate(queries().header(namespace.name(), key.channelId(), key.subjectType().name(), key.subjectId(), key.collectionId()));
        }
        @Override public CollectionAttempt attempt(Snapshot.Key key, String id) {
            for (CollectionAttempt row : attemptsForCollection(key)) if (row.attemptId().equals(id)) return row;
            return null;
        }
        @Override public CollectionAttempt firstAttempt(Snapshot.Key key) {
            List<CollectionAttempt> rows = attemptsForCollection(key);
            return rows.isEmpty() ? null : rows.get(0);
        }
        @Override public List<CollectionAttempt> attemptsForCollection(Snapshot.Key key) {
            List<CollectionAttempt> result = new ArrayList<>();
            for (SnapshotRows.Attempt row : queries().collectionAttempts(namespace.name(), key.channelId(),
                    key.subjectType().name(), key.subjectId(), key.collectionId())) result.add(decode(row.payload, CollectionAttempt.class));
            return result;
        }
        @Override public Long rateLimitedUntil(Snapshot.Scope scope, Source source, long now) {
            if (source != namespace) throw new IllegalArgumentException("namespace");
            requireScope(scope, true);
            Long until = null;
            for (SnapshotRows.Attempt row : queries().attempts(source.name(), scope.channelId(), scope.connectionRevision(), Long.MAX_VALUE)) {
                CollectionAttempt attempt = decode(row.payload, CollectionAttempt.class);
                if (!scope.equals(attempt.scope())) continue;
                for (CollectionAttempt.Outcome outcome : attempt.outcomes()) {
                    Long deadline = outcome.retryAfterAt();
                    if (deadline != null && deadline > now && (until == null || deadline > until)) until = deadline;
                }
            }
            return until;
        }
        @Override public void register(MetricDefinition definition) {
            SnapshotRows.Definition previous = queries().definition(definition.definitionId());
            if (previous != null) {
                if (!definition.equals(decode(previous.payload, MetricDefinition.class))) throw new IllegalArgumentException("changed definition");
                return;
            }
            SnapshotRows.Definition row = new SnapshotRows.Definition();
            row.definitionId = definition.definitionId();
            row.payload = gson.toJson(definition);
            queries().insertDefinition(row);
        }
        @Override public void saveSnapshot(Snapshot snapshot) {
            requireSubject(snapshot.scope(), snapshot.key(), snapshot.source());
            Snapshot previous = snapshot(snapshot.key());
            if (previous != null && (!previous.snapshotId().equals(snapshot.snapshotId())
                    || !previous.scope().equals(snapshot.scope()) || previous.collectionStartedAt() != snapshot.collectionStartedAt())) {
                throw new IllegalArgumentException("snapshot identity changed");
            }
            SnapshotRows.Header row = new SnapshotRows.Header();
            row.snapshotId = snapshot.snapshotId(); row.channelId = snapshot.key().channelId();
            row.subjectType = snapshot.key().subjectType().name(); row.subjectId = snapshot.key().subjectId();
            row.collectionId = snapshot.key().collectionId(); row.connectionRevision = snapshot.scope().connectionRevision();
            row.source = namespace.name();
            row.payload = gson.toJson(new Snapshot(snapshot.snapshotId(), snapshot.key(), snapshot.scope(), snapshot.source(),
                    snapshot.collectionStartedAt(), snapshot.collectedAt(), Collections.emptyList()));
            if (previous == null) queries().insertHeader(row); else queries().updateHeader(row);
            Map<String, SnapshotRows.Sample> existing = new HashMap<>();
            for (SnapshotRows.Sample old : queries().samples(row.snapshotId)) existing.put(sampleKey(old), old);
            Set<String> seen = new HashSet<>();
            for (MetricSample value : snapshot.samples()) {
                if (value.source() != namespace) throw new IllegalArgumentException("sample namespace");
                SnapshotRows.Sample sample = new SnapshotRows.Sample();
                sample.snapshotId = row.snapshotId; sample.definitionId = value.definition().definitionId();
                sample.periodKey = periodKey(value); sample.observedAt = value.observedAt(); sample.payload = gson.toJson(value);
                String key = sampleKey(sample);
                if (!seen.add(key)) throw new IllegalArgumentException("duplicate sample");
                SnapshotRows.Sample old = existing.get(key);
                if (old == null) queries().insertSample(sample);
                else {
                    MetricSample measured = decode(old.payload, MetricSample.class);
                    if (measured.value() != null && !measured.equals(value)) throw new IllegalArgumentException("good sample changed");
                    queries().updateSample(sample);
                }
            }
            if (!seen.containsAll(existing.keySet())) throw new IllegalArgumentException("sample removed");
        }
        @Override public void insertAttempt(CollectionAttempt attempt) {
            requireSubject(attempt.scope(), attempt.key(), attempt.source());
            SnapshotRows.Attempt row = new SnapshotRows.Attempt();
            row.source = namespace.name(); row.channelId = attempt.key().channelId();
            row.connectionRevision = attempt.scope().connectionRevision(); row.subjectType = attempt.key().subjectType().name();
            row.subjectId = attempt.key().subjectId(); row.collectionId = attempt.key().collectionId();
            row.attemptId = attempt.attemptId(); row.completedAt = attempt.completedAt(); row.payload = gson.toJson(attempt);
            queries().insertAttempt(row);
        }
    }

    private String sampleKey(SnapshotRows.Sample row) { return gson.toJson(Arrays.asList(row.definitionId, row.periodKey)); }
    private String periodKey(MetricSample sample) {
        Long start = sample.requestedPeriodStart(), end = sample.requestedPeriodEnd();
        if ((start == null) != (end == null) || start != null && start >= end) throw new IllegalArgumentException("requested period bounds");
        return start == null ? "NONE" : gson.toJson(Arrays.asList(start, end));
    }

    private record Series(Snapshot.Subject type, String id, String definition, Long start, Long end) {}
    private static final Comparator<SavedSample> BY_OBSERVATION = (left, right) -> {
        int order = Long.compare(left.sample().observedAt(), right.sample().observedAt());
        if (order == 0) order = Long.compare(left.sample().collectedAt(), right.sample().collectedAt());
        return order == 0 ? left.snapshotId().compareTo(right.snapshotId()) : order;
    };

    @Override public History read(Snapshot.Scope scope, Source source, long from, long through) {
        if (source != namespace || from > through) throw new IllegalArgumentException("namespace or time range");
        return database.runInTransaction(() -> {
            requireScope(scope, false);
            List<Snapshot> snapshots = new ArrayList<>();
            Map<Series, SavedSample> good = new LinkedHashMap<>();
            for (SnapshotRows.Header row : queries().headers(source.name(), scope.channelId(), scope.connectionRevision())) {
                Snapshot snapshot = hydrate(row);
                if (!scope.equals(snapshot.scope())) throw new IllegalStateException("snapshot scope mismatch");
                boolean inWindow = false;
                for (MetricSample sample : snapshot.samples()) {
                    if (sample.observedAt() > through) continue;
                    inWindow |= sample.observedAt() >= from;
                    if (sample.value() == null) continue;
                    Series series = new Series(snapshot.key().subjectType(), snapshot.key().subjectId(), sample.definition().definitionId(),
                            sample.requestedPeriodStart(), sample.requestedPeriodEnd());
                    SavedSample candidate = new SavedSample(snapshot.snapshotId(), snapshot.key(), sample);
                    SavedSample previous = good.get(series);
                    if (previous == null || BY_OBSERVATION.compare(candidate, previous) > 0) good.put(series, candidate);
                }
                if (inWindow) snapshots.add(snapshot);
            }
            Collections.sort(snapshots, (left, right) -> {
                int order = Long.compare(left.collectedAt(), right.collectedAt());
                return order == 0 ? left.snapshotId().compareTo(right.snapshotId()) : order;
            });
            List<CollectionAttempt> attempts = new ArrayList<>();
            CollectionAttempt last = null;
            for (SnapshotRows.Attempt row : queries().attempts(source.name(), scope.channelId(), scope.connectionRevision(), through)) {
                CollectionAttempt attempt = decode(row.payload, CollectionAttempt.class);
                if (!scope.equals(attempt.scope())) throw new IllegalStateException("attempt scope mismatch");
                last = attempt;
                if (attempt.completedAt() >= from) attempts.add(attempt);
            }
            return new History(snapshots, attempts, new ArrayList<>(good.values()), last);
        });
    }

    /** SP-024 commits DISCONNECTED at r before cleanup; reconnect may already be at r+1 on recovery. */
    public void deleteRetired(String platform, String channelId, long revision) {
        database.runInTransaction(() -> {
            ChannelEntity current = schema.snapshotChannels().find(channelId);
            if (revision <= 0 || current == null || !platform.equals(current.platform)
                    || current.connectionRevision < revision || current.connectionRevision == revision
                    && !ConnectionStatus.DISCONNECTED.name().equals(current.status)) {
                throw new IllegalStateException("revision not retired");
            }
            queries().deleteSnapshots(channelId, revision);
            queries().deleteAttempts(channelId, revision);
            // Definitions are immutable public semantics, shared across revisions/namespaces.
            // Retain registry entries; no private channel metadata lives there.
        });
    }
}
