package com.socialpilot.app.data.local.analytics;

import android.content.Context;
import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.socialpilot.app.data.local.*;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.publishedpost.*;
import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.remote.social.FollowerRequest;
import com.socialpilot.app.data.remote.social.FollowerResult.Source;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.repository.analytics.*;
import com.socialpilot.app.domain.analytics.AnalyticsSource.*;
import com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.*;
import com.socialpilot.app.domain.contract.analytics.*;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.*;
import com.socialpilot.app.domain.contract.social.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** All provider inputs are MO_PHONG. Room projection and PublishedPost metadata are durable. */
@RunWith(AndroidJUnit4.class)
public class RoomAnalyticsSourceDeviceTest {
    private static final String FILE = "sp046-projection-fixture.db";
    private static final ChannelScope A = new ChannelScope(Platform.FACEBOOK, "A", 1);
    private static final ChannelScope B = new ChannelScope(Platform.INSTAGRAM, "B", 1);
    private static final Definition FOLLOWER = new Definition("follower-v1", Key.FOLLOWER, Kind.GAUGE, Subject.CHANNEL, "COUNT", List.of());
    private Context context;
    private ProjectionCandidateDatabase db;
    private ChannelRepository channels;
    private ChannelAnalyticsPublication publication;
    private RoomAnalyticsSource source;
    private final AtomicInteger reads = new AtomicInteger();
    private RoomAnalyticsSource.Captured captured;
    private RoomAnalyticsSource.Refresh refresh;

    @Before public void open() {
        context = ApplicationProvider.getApplicationContext();
        context.deleteDatabase(FILE);
        reopen();
        db.channels().save(channel(A)); db.channels().save(channel(B));
        captured = capture(List.of(A), 0);
        refresh = new RoomAnalyticsSource.Refresh(200L, false, List.of());
        source = source();
    }
    private void reopen() {
        db = Room.databaseBuilder(context, ProjectionCandidateDatabase.class, FILE).build();
        channels = new ChannelRepository(db, null);
        publication = new ChannelAnalyticsPublication(db, channels);
    }
    @After public void close() { if (db != null) db.close(); context.deleteDatabase(FILE); }
    private RoomAnalyticsSource source() {
        return new RoomAnalyticsSource(db, EvidenceSource.MO_PHONG, q -> { reads.incrementAndGet(); return captured; },
                q -> refresh, publication);
    }
    private static ChannelEntity channel(ChannelScope scope) {
        ChannelEntity row = new ChannelEntity(); row.channelId = scope.channelId(); row.platform = scope.platform().name();
        row.accountType = scope.platform() == Platform.FACEBOOK ? "PAGE" : "PROFESSIONAL";
        row.externalAccountId = "external-" + scope.channelId(); row.displayName = "MO_PHONG";
        row.status = "CONNECTED"; row.connectionRevision = scope.connectionRevision();
        row.credentialRef = "fixture-ref"; row.credentialRevision = "fixture-revision";
        return row;
    }
    private static DashboardQuery query(ChannelScope... scopes) {
        return new DashboardQuery(Arrays.asList(scopes), FOLLOWER.id(), 100, 300, "UTC", new Cohort(List.of()), Grouping.TOPIC, 10);
    }
    private static RoomAnalyticsSource.Captured capture(List<ChannelScope> scopes, long value) {
        List<Channel> channels = new ArrayList<>(); List<Sample> samples = new ArrayList<>(); List<String> refs = new ArrayList<>();
        for (ChannelScope scope : scopes) {
            channels.add(new Channel(scope, "MO_PHONG", FOLLOWER.id()));
            MetricSource p = new MetricSource("snapshot-" + scope.channelId(), "collection-1", scope, scope.channelId(), FOLLOWER.id(),
                    EvidenceSource.MO_PHONG, "fixture", 150, ObservedAtBasis.COLLECTION, 151, null, null, "v27.0");
            samples.add(new Sample(FOLLOWER, Subject.CHANNEL, value, null, p, null)); refs.add("subject-attempt-" + scope.channelId());
        }
        return new RoomAnalyticsSource.Captured(List.of(FOLLOWER), channels, List.of(), samples, 151L, refs, null, false, List.of());
    }
    private static String id() { return UUID.randomUUID().toString(); }

    @Test public void reopenRetainsCommitZeroErrorsAndNeverReadsInputs() throws Exception {
        DashboardError error = new DashboardError(A, SocialOperation.READ_FOLLOWER_COUNT,
                new SocialError(SocialError.Code.NETWORK_ERROR, SocialError.NextAction.RETRY_WHEN_SAFE), null, null);
        refresh = new RoomAnalyticsSource.Refresh(200L, true, List.of(error));
        Batch committed = source.refreshProjection(query(A));
        db.close(); reopen(); source = source();
        Batch restored = source.readCached(query(A));
        assertEquals(committed.attempt().attemptId(), restored.attempt().attemptId());
        assertEquals(Long.valueOf(0), restored.samples().get(0).value());
        assertTrue(restored.attempt().offline()); assertEquals(151L, restored.attempt().lastSuccessAt().longValue());
        assertEquals(SocialError.Code.NETWORK_ERROR, restored.attempt().errors().get(0).error().code);
        assertEquals(1, reads.get());
    }

    @Test public void identicalMetadataCreatesDistinctQueryCommitAndReplayDoesNotPromoteOld() throws Exception {
        String first = id(), second = id(); DashboardQuery q = query(A);
        source.commit(q, first, refresh); captured = capture(List.of(A), 5);
        source.commit(q, second, refresh);
        assertEquals(Long.valueOf(0), source.commit(q, first, refresh).samples().get(0).value());
        assertEquals(second, source.readCached(q).attempt().attemptId()); assertNotEquals(first, second);
        assertEquals(2, reads.get());
    }

    @Test public void entireMultiScopeQueryOwnsCommitIdentityAndCannotBeBorrowed() throws Exception {
        captured = capture(List.of(A, B), 0); String execution = id();
        source.commit(query(A, B), execution, refresh);
        assertEquals(2, source.readCached(query(A, B)).samples().size());
        try { source.commit(query(A), execution, refresh); fail(); } catch (SourceFailure expected) {}
        try { source.readCached(query(B, A)); fail(); } catch (SourceFailure expected) {}
        assertEquals(execution, source.readCached(query(A, B)).attempt().attemptId());
    }

    @Test public void rollbackRetainsPreviousPayloadAndCommitId() throws Exception {
        String good = source.refreshProjection(query(A)).attempt().attemptId();
        try {
            db.runInTransaction(() -> {
                try { source.commit(query(A), id(), refresh); } catch (SourceFailure failure) { throw new AssertionError(failure); }
                throw new IllegalStateException("fixture rollback");
            }); fail();
        } catch (IllegalStateException expected) {}
        assertEquals(good, source.readCached(query(A)).attempt().attemptId());
    }

    @Test public void storageFailureAndMissingQueryAreFailuresNotEmpty() throws Exception {
        try { source.readCached(query(A)); fail(); } catch (SourceFailure expected) { assertFalse(expected.errors.isEmpty()); }
        source.refreshProjection(query(A));
        db.getOpenHelper().getWritableDatabase().execSQL("UPDATE analytics_projection_commits SET payload = '{}' ");
        try { source.readCached(query(A)); fail(); } catch (SourceFailure expected) {
            assertEquals(LocalFailure.CACHE_READ_FAILED, expected.errors.get(0).localFailure());
        }
    }

    @Test public void namespaceAndQueryWindowAreSeparateDurableKeys() throws Exception {
        source.refreshProjection(query(A));
        RoomAnalyticsSource production = new RoomAnalyticsSource(db, EvidenceSource.API_THAT, q -> captured, q -> refresh, publication);
        try { production.readCached(query(A)); fail(); } catch (SourceFailure expected) {}
        DashboardQuery q = query(A);
        DashboardQuery changed = new DashboardQuery(q.scopes(), q.metricDefinitionId(), 99, q.requestedEnd(), q.zoneId(), q.cohort(), q.grouping(), q.topLimit());
        try { source.readCached(changed); fail(); } catch (SourceFailure expected) {}
    }

    @Test public void watchReadsOnlyCommittedPayload() throws Exception {
        CountDownLatch observed = new CountDownLatch(1); AtomicReference<Batch> result = new AtomicReference<>();
        var watch = source.watch(() -> {
            try { result.set(source.readCached(query(A))); observed.countDown(); } catch (SourceFailure ignored) {}
        });
        try {
            Batch batch = source.refreshProjection(query(A));
            assertTrue(observed.await(5, TimeUnit.SECONDS));
            assertEquals(batch.attempt().attemptId(), result.get().attempt().attemptId());
        } finally { watch.cancel(); }
    }

    @Test public void publicationSerializesWithRealChannelInvalidationAndDropsOldRevision() throws Exception {
        source.refreshProjection(query(A));
        ExecutorService worker = Executors.newSingleThreadExecutor(); CountDownLatch started = new CountDownLatch(1);
        try {
            AtomicReference<Future<Boolean>> invalidation = new AtomicReference<>();
            assertTrue(source.withCurrentScopes(List.of(A), () -> {
                assertFalse(db.inTransaction());
                invalidation.set(worker.submit(() -> { started.countDown(); return channels.requireReconnect(
                        new ConnectionLifecycle.Scope("FACEBOOK", "A", 1)); }));
                try { assertTrue(started.await(3, TimeUnit.SECONDS)); } catch (InterruptedException e) { throw new AssertionError(e); }
                assertFalse(invalidation.get().isDone());
            }));
            assertTrue(invalidation.get().get(5, TimeUnit.SECONDS));
            assertFalse(source.withCurrentScopes(List.of(A), () -> fail("stale publication")));
            try { source.readCached(query(A)); fail(); } catch (SourceFailure expected) {}
            assertTrue(source.withCurrentScopes(List.of(B), () -> {}));
        } finally { worker.shutdownNow(); }
    }

    @Test public void productionBuilderRemainsV5AndFactoryHasNoMemoryFallback() {
        AppDatabase production = AppDatabase.open(context);
        try {
            assertEquals(5, production.getOpenHelper().getReadableDatabase().getVersion());
            assertEquals(AnalyticsProductionFactory.Status.DEPENDENCIES_UNAVAILABLE,
                    AnalyticsProductionFactory.bind(production, new ChannelRepository(production, null), null, 1000,
                            Runnable::run, Runnable::run).status());
        } finally { production.close(); }
    }

    @Test public void partialKeepsFullHistoryThroughRepositoryAndNewConsumer() throws Exception {
        source.refreshProjection(query(A));
        DashboardError error = new DashboardError(A, SocialOperation.READ_POST_METRICS,
                new SocialError(SocialError.Code.PERMISSION_REQUIRED, SocialError.NextAction.RESOLVE_PERMISSION), null, null);
        refresh = new RoomAnalyticsSource.Refresh(201L, true, List.of(error));
        captured = capture(List.of(A), 7);
        ExecutorService io = Executors.newSingleThreadExecutor(), callbacks = Executors.newSingleThreadExecutor();
        DefaultAnalyticsRepository repository = new DefaultAnalyticsRepository(source, EvidenceSource.MO_PHONG, 1000, io, callbacks, () -> 250);
        try {
            CountDownLatch terminal = new CountDownLatch(1); AtomicReference<AnalyticsRepository.RefreshResult> outcome = new AtomicReference<>();
            repository.refresh(query(A), value -> { outcome.set(value); terminal.countDown(); });
            assertTrue(terminal.await(5, TimeUnit.SECONDS));
            assertEquals(AnalyticsRepository.RefreshOutcome.PARTIAL, outcome.get().outcome()); repository.close();
            repository = new DefaultAnalyticsRepository(source(), EvidenceSource.MO_PHONG, 1000, io, callbacks, () -> 250);
            CountDownLatch rendered = new CountDownLatch(1); AtomicReference<DashboardData> screen = new AtomicReference<>();
            var observer = repository.observeCachedDashboard(query(A), value -> {
                if (value.contentState() == DashboardData.ContentState.CONTENT) { screen.set(value); rendered.countDown(); }
            });
            assertTrue(rendered.await(5, TimeUnit.SECONDS));
            assertEquals(Long.valueOf(7), screen.get().channelCards().get(0).follower().value());
            assertEquals(SyncState.ERROR, screen.get().syncState()); assertTrue(screen.get().offline()); observer.cancel();
        } finally { repository.close(); io.shutdownNow(); callbacks.shutdownNow(); }
    }

    @Test public void snapshotPortMapsLocalPostAndRetainsAllLastGoodWithInputManifest() throws Exception {
        var postScope = new PublishedPostScope(Platform.FACEBOOK, AccountType.PAGE, "A", 1, "external-A");
        var posts = PublishedPostRepository.forSimulation(new CommentRoomStore(db).posts);
        var input = new PublishedPostInput(postScope, "native-post", new PublishedPostInput.Ownership(postScope, "native-post", "fixture"),
                "title", null, 120L, null, 140, PublishedPostInput.Source.MO_PHONG, "fixture");
        var inserted = posts.upsert(input); assertEquals(PublishedPostRepository.Status.COMMITTED, inserted.status);
        String localId = inserted.entries.get(0).post.id;
        MetricDefinition follower = new MetricDefinition(FOLLOWER.id(), "FOLLOWER_COUNT", "COUNT", "CHANNEL", "GAUGE", "LATEST", "followers", null, null, false, List.of());
        MetricDefinition reach = new MetricDefinition("reach-v1", "REACH_COUNT", "COUNT", "POST", "CUMULATIVE", "DISTINCT_TOTAL", "reach", null, "LIFETIME", false, List.of());
        Snapshot.Scope scope = new Snapshot.Scope(Platform.FACEBOOK, FollowerRequest.Account.FACEBOOK_PAGE, "A", "external-A", 1);
        MetricSample before = new MetricSample(follower, 0L, null, 50, "COLLECTION", 51, null, null, null, null, null, "v27.0", Source.MO_PHONG, "fixture");
        MetricSample measured = new MetricSample(reach, 0L, null, 200, "COLLECTION", 201, null, null, null, null, null, "v27.0", Source.MO_PHONG, "fixture");
        Snapshot.Key postKey = new Snapshot.Key("A", Snapshot.Subject.POST, localId, "collection-post");
        Snapshot snapshot = new Snapshot("post-snapshot", postKey, scope, Source.MO_PHONG, 199, 201, List.of(measured));
        SnapshotDao fixture = new SnapshotDao() {
            public <T> T transaction(Work<T> work) { throw new UnsupportedOperationException(); }
            public History read(Snapshot.Scope requested, Source source, long from, long through) {
                assertTrue(db.inTransaction()); assertEquals(scope, requested);
                CollectionAttempt failure = new CollectionAttempt("subject-execution", new Snapshot.Key("A", Snapshot.Subject.CHANNEL, "A", "failed-collection"),
                        scope, Source.MO_PHONG, 249, 250, CollectionAttempt.Status.FAILURE,
                        List.of(new CollectionAttempt.Outcome("FOLLOWER_COUNT", "FAILURE", "NETWORK_ERROR",
                                new SocialError(SocialError.Code.NETWORK_ERROR, SocialError.NextAction.RETRY_WHEN_SAFE), null, List.of())));
                return new History(List.of(snapshot), List.of(failure), List.of(new SavedSample("old-follower",
                        new Snapshot.Key("A", Snapshot.Subject.CHANNEL, "A", "old-collection"), before)), failure);
            }
        };
        SnapshotProjectionInputs mapper = new SnapshotProjectionInputs(db, fixture, posts, Source.MO_PHONG,
                List.of(follower, reach), List.of(), Map.of(A, FOLLOWER.id()), (s, m) -> null);
        DashboardQuery q = new DashboardQuery(List.of(A), "reach-v1", 100, 300, "UTC", new Cohort(List.of(localId)), Grouping.TOPIC, 10);
        RoomAnalyticsSource mapped = new RoomAnalyticsSource(db, EvidenceSource.MO_PHONG, mapper, ignored -> refresh, publication);
        Batch committed = mapped.refreshProjection(q);
        assertEquals(localId, committed.posts().get(0).postId()); assertEquals("title", committed.posts().get(0).title());
        assertEquals(2, committed.samples().size()); assertEquals(Long.valueOf(0), committed.samples().get(0).value());
        assertNull(committed.samples().get(0).alignmentId());
        assertTrue(committed.attempt().offline()); assertEquals(250L, committed.attempt().lastAttemptAt().longValue());
        assertEquals(SocialOperation.READ_FOLLOWER_COUNT, committed.attempt().errors().get(0).operation());
        assertEquals(1, committed.attempt().errors().size());
        assertTrue(db.analyticsProjections().byId(committed.attempt().attemptId()).payload.contains("old-follower"));
        assertTrue(db.analyticsProjections().byId(committed.attempt().attemptId()).payload.contains("subject-execution"));
        ChannelEntity reconnected = channel(new ChannelScope(Platform.FACEBOOK, "A", 2)); db.channels().save(reconnected);
        assertFalse(mapped.withCurrentScopes(List.of(A), () -> fail()));
    }

    @Test public void indexedLatestQueryUsesCompositeIndex() throws Exception {
        source.refreshProjection(query(A));
        try (android.database.Cursor cursor = db.getOpenHelper().getReadableDatabase().query(
                "EXPLAIN QUERY PLAN SELECT * FROM analytics_projection_commits WHERE queryKey = ? ORDER BY sequence DESC LIMIT 1", new Object[]{"fixture"})) {
            assertTrue(cursor.moveToFirst()); assertTrue(cursor.getString(3).contains("index_analytics_projection_commits_queryKey_sequence"));
        }
    }

    @Test public void proposalMigrationPreservesV5DraftChannelAndPublishedPost() {
        db.close(); context.deleteDatabase(FILE);
        AppDatabase v5 = AppDatabase.open(context, FILE);
        v5.channels().save(channel(A));
        DraftEntity draft = new DraftEntity(null, 123); draft.id = 42; v5.drafts().insert(draft);
        var posts = PublishedPostRepository.forSimulation(new CommentRoomStore(v5).posts);
        var scope = new PublishedPostScope(Platform.FACEBOOK, AccountType.PAGE, "A", 1, "external-A");
        String localId = posts.upsert(new PublishedPostInput(scope, "native-post", new PublishedPostInput.Ownership(scope, "native-post", "fixture"),
                "title", null, 120L, null, 140, PublishedPostInput.Source.MO_PHONG, "fixture")).entries.get(0).post.id;
        v5.close();
        db = Room.databaseBuilder(context, ProjectionCandidateDatabase.class, FILE)
                .addMigrations(ProjectionCandidateDatabase.PROPOSED_5_6).build();
        assertEquals(6, db.getOpenHelper().getReadableDatabase().getVersion());
        assertEquals(1, db.channels().find("A").connectionRevision);
        assertEquals(localId, PublishedPostRepository.forSimulation(new CommentRoomStore(db).posts).lookupByLocalId(scope, localId).post.id);
        try (android.database.Cursor rows = db.getOpenHelper().getReadableDatabase().query("SELECT topic, createdAt FROM drafts WHERE id=42")) {
            assertTrue(rows.moveToFirst()); assertTrue(rows.isNull(0)); assertEquals(123, rows.getLong(1));
        }
    }

    @Test public void incompleteScopesAndWrongNamespaceNeverCommit() throws Exception {
        try { source.refreshProjection(query(A, B)); fail(); } catch (SourceFailure expected) {}
        var production = new RoomAnalyticsSource(db, EvidenceSource.API_THAT, q -> captured, q -> refresh, publication);
        try { production.refreshProjection(query(A)); fail(); } catch (SourceFailure expected) {}
        try (android.database.Cursor rows = db.getOpenHelper().getReadableDatabase().query("SELECT COUNT(*) FROM analytics_projection_commits")) {
            assertTrue(rows.moveToFirst()); assertEquals(0, rows.getInt(0));
        }
    }

    @Test public void collectorFailureCommitsErrorAndRetainsLastGood() throws Exception {
        source.refreshProjection(query(A));
        DashboardError error = new DashboardError(A, SocialOperation.READ_FOLLOWER_COUNT,
                new SocialError(SocialError.Code.NETWORK_ERROR, SocialError.NextAction.RETRY_WHEN_SAFE), null, null);
        source = new RoomAnalyticsSource(db, EvidenceSource.MO_PHONG, q -> captured,
                q -> { throw new SourceFailure(List.of(error), true); }, publication);
        Batch failed = source.refreshProjection(query(A));
        Batch readback = source.readCached(query(A));
        assertEquals(failed.attempt().attemptId(), readback.attempt().attemptId());
        assertTrue(readback.attempt().offline()); assertEquals(SyncState.ERROR, readback.attempt().state());
        assertEquals(Long.valueOf(0), readback.samples().get(0).value()); assertEquals(151L, readback.attempt().lastSuccessAt().longValue());
    }

    @Test public void registeringNewOfflineQueryUsesLocalHistoryAndKeepsStableIdentity() throws Exception {
        source = new RoomAnalyticsSource(db, EvidenceSource.MO_PHONG, q -> { reads.incrementAndGet(); return captured; },
                q -> { throw new AssertionError("Cache observation cannot collect"); }, publication);
        source.prepareCached(query(A));
        Batch cached = source.readCached(query(A));
        source.prepareCached(query(A));
        assertEquals(cached.attempt().attemptId(), source.readCached(query(A)).attempt().attemptId());
        assertEquals(1, reads.get()); assertEquals(Long.valueOf(0), cached.samples().get(0).value());
        assertNull(cached.attempt().lastAttemptAt());
        captured = new RoomAnalyticsSource.Captured(List.of(FOLLOWER), List.of(new Channel(B, "fixture", FOLLOWER.id())),
                List.of(), List.of(), null, List.of(), null, false, List.of());
        source.prepareCached(query(B));
        Batch empty = source.readCached(query(B));
        source.prepareCached(query(B));
        assertTrue(empty.available()); assertTrue(empty.samples().isEmpty()); assertNull(empty.attempt().lastSuccessAt());
        assertEquals(empty.attempt().attemptId(), source.readCached(query(B)).attempt().attemptId());
    }
}
