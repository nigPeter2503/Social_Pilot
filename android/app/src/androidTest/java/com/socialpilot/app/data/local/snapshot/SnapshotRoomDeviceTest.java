package com.socialpilot.app.data.local.snapshot;
import com.socialpilot.app.data.local.AppDatabase;

import android.content.Context;
import android.database.Cursor;
import androidx.room.Room;
import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.local.*;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.publishedpost.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.domain.contract.social.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.*;
import static org.junit.Assert.*;

/** Production AppDatabase v7 persistence proof with MO_PHONG inputs; no provider IO. */
public class SnapshotRoomDeviceTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final String name = "sp045-production-tests.db";
    private AppDatabase database;
    private RoomSnapshotDao dao;
    private final Snapshot.Scope a = scope("A", 7), b = scope("B", 7);
    private static final long AT = 1_795_060_800_000L;
    private static final MetricDefinition FOLLOWER = new MetricDefinition("mock-followers-v1", "FOLLOWER_COUNT", "COUNT", "CHANNEL",
            "GAUGE", "LATEST", "followers_count", null, null, false, Collections.emptyList());

    @Rule public final MigrationTestHelper helper = new MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase.class);

    private static Snapshot.Scope scope(String id, long revision) {
        return new Snapshot.Scope(Platform.FACEBOOK, FollowerRequest.Account.FACEBOOK_PAGE, "mock-" + id, "mock-page-" + id, revision);
    }
    private void open() {
        database = AppDatabase.open(context, name);
        dao = new RoomSnapshotDao(database, FollowerResult.Source.MO_PHONG, RoomSnapshotDao.PostOwnership.UNAVAILABLE);
    }
    private String phase() { return InstrumentationRegistry.getArguments().getString("roomPhase"); }
    @Before public void setup() {
        if (!"resume".equals(phase())) context.deleteDatabase(name);
        open();
        if (!"resume".equals(phase())) { bind(a, "CONNECTED"); bind(b, "CONNECTED"); }
    }
    @After public void close() {
        if (database != null) database.close();
        if (!"queue".equals(phase())) context.deleteDatabase(name);
    }
    private void bind(Snapshot.Scope scope, String status) {
        ChannelEntity row = new ChannelEntity();
        row.channelId = scope.channelId(); row.platform = scope.platform().name(); row.accountType = scope.account().type.name();
        row.externalAccountId = scope.externalAccountId(); row.displayName = "MO_PHONG"; row.status = status;
        row.connectionRevision = scope.connectionRevision(); row.credentialRef = "DISCONNECTED".equals(status) ? null : "mock-reference";
        row.credentialRevision = "DISCONNECTED".equals(status) ? null : "mock-secret-revision";
        database.channels().save(row);
    }
    private MetricSample sample(Long value, long at, Long start, Long end) {
        return new MetricSample(FOLLOWER, value, value == null ? "PROVIDER_OMITTED" : null, at, "COLLECTION", at,
                null, null, null, start, end, "v27.0", FollowerResult.Source.MO_PHONG, "MO_PHONG-room");
    }
    private SnapshotReading reading(Snapshot.Scope scope, String collection, List<MetricSample> samples) {
        return normalized(scope, Snapshot.Subject.CHANNEL, scope.channelId(), collection,
                new CollectionAttempt.Outcome("FOLLOWER_COUNT", "SUCCESS", null, null, null, samples));
    }
    /** Storage fault/period fixtures need normalized inputs unavailable from the CHANNEL adapter.
     * Keep construction here instead of widening the production mapper's trusted API. */
    private static SnapshotReading normalized(Snapshot.Scope scope, Snapshot.Subject type, String subject, String collection,
            CollectionAttempt.Outcome outcome) {
        try {
            java.lang.reflect.Constructor<SnapshotReading> constructor = SnapshotReading.class.getDeclaredConstructor(
                    Snapshot.Scope.class, Snapshot.Subject.class, String.class, String.class, CollectionAttempt.Outcome.class);
            constructor.setAccessible(true);
            return constructor.newInstance(scope, type, subject, collection, outcome);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private Snapshot write(String attempt, String collection, long at, MetricSample... samples) {
        return SnapshotWriter.simulation(dao).write(attempt, AT, at, Collections.singletonList(reading(a, collection, Arrays.asList(samples))));
    }
    private SnapshotDao.History history(long from, long through) { return dao.read(a, FollowerResult.Source.MO_PHONG, from, through); }

    @Test public void reopenedDatabaseReplaysAndFillsOnlyMissingPeriods() {
        Snapshot original = write("first", "collection", AT + 1, sample(0L, AT + 1, null, null), sample(null, AT + 1, 10L, 20L));
        database.close(); open();
        Snapshot replay = write("first", "collection", AT + 1, sample(0L, AT + 1, null, null), sample(null, AT + 1, 10L, 20L));
        assertEquals(original, replay);
        Snapshot retry = write("retry", "collection", AT + 2, sample(99L, AT + 2, null, null), sample(4L, AT + 2, 10L, 20L));
        assertEquals(original.snapshotId(), retry.snapshotId());
        assertEquals(2, retry.samples().size());
        MetricSample retainedGauge = null;
        for (MetricSample candidate : retry.samples()) if (candidate.requestedPeriodStart() == null) retainedGauge = candidate;
        assertNotNull(retainedGauge);
        assertEquals(Long.valueOf(0), retainedGauge.value());
        assertEquals(AT + 1, retainedGauge.observedAt());
        assertEquals(2, history(0, Long.MAX_VALUE).attempts().size());
        assertEquals(2, history(AT + 3, AT + 4).lastGood().size());
        assertEquals("retry", history(AT + 3, AT + 4).lastAttempt().attemptId());
    }

    @Test public void failedAttemptRoundTripsErrorDeadlineAndIdentityWithoutReplacingGood() {
        Snapshot old = write("good", "old", AT + 1, sample(0L, AT + 1, null, null));
        CollectionAttempt.Outcome failure = new CollectionAttempt.Outcome("FOLLOWER_COUNT", "FAILURE", "PROVIDER_ERROR",
                new SocialError(SocialError.Code.NETWORK_ERROR, SocialError.NextAction.WAIT), AT + 60_000, Collections.emptyList());
        SnapshotWriter.simulation(dao).write("failure-id", AT + 2, AT + 3, Collections.singletonList(
                normalized(a, Snapshot.Subject.CHANNEL, a.channelId(), "failed-collection", failure)));
        database.close(); open();
        SnapshotDao.History cache = history(AT + 2, AT + 3);
        assertTrue(cache.snapshots().isEmpty()); assertEquals(old.snapshotId(), cache.lastGood().get(0).snapshotId());
        assertEquals("failure-id", cache.lastAttempt().attemptId());
        assertEquals(CollectionAttempt.Status.FAILURE, cache.lastAttempt().status());
        CollectionAttempt.Outcome restored = cache.lastAttempt().outcomes().get(0);
        assertEquals(SocialError.Code.NETWORK_ERROR, restored.error().code);
        assertEquals(SocialError.NextAction.WAIT, restored.error().nextAction);
        assertEquals(Long.valueOf(AT + 60_000), restored.retryAfterAt());
        assertEquals(restored.retryAfterAt(), dao.transaction(tx -> tx.rateLimitedUntil(a, FollowerResult.Source.MO_PHONG, AT + 4)));
    }

    @Test public void transactionRollbackIncludesRegistrySnapshotAndAttempt() {
        assertThrows(IllegalStateException.class, () -> dao.transaction(tx -> {
            write("rollback", "collection", AT + 1, sample(0L, AT + 1, null, null));
            throw new IllegalStateException("MO_PHONG after attempt");
        }));
        assertTrue(history(0, Long.MAX_VALUE).snapshots().isEmpty());
        assertTrue(history(0, Long.MAX_VALUE).attempts().isEmpty());
        assertNull(database.snapshotQueries().definition(FOLLOWER.definitionId()));
        write("retry", "collection", AT + 2, sample(0L, AT + 2, null, null));
        assertEquals(1, history(0, Long.MAX_VALUE).attempts().size());
    }

    @Test public void registryConflictRollsBackAndNullablePeriodCannotDuplicate() {
        Snapshot saved = write("good", "collection", AT + 1, sample(0L, AT + 1, null, null));
        MetricDefinition changed = new MetricDefinition(FOLLOWER.definitionId(), "REACH_COUNT", "COUNT", "POST", "CUMULATIVE", "DISTINCT_TOTAL", "reach", null, "LIFETIME", false, Collections.emptyList());
        assertThrows(IllegalArgumentException.class, () -> dao.transaction(tx -> { tx.register(changed); return null; }));
        SnapshotRows.Sample row = database.snapshotQueries().samples(saved.snapshotId()).get(0);
        assertEquals("NONE", row.periodKey);
        assertThrows(android.database.sqlite.SQLiteConstraintException.class, () -> database.snapshotQueries().insertSample(row));
        row.periodKey = null;
        assertThrows(android.database.sqlite.SQLiteConstraintException.class, () -> database.snapshotQueries().insertSample(row));
        assertEquals(1, history(0, Long.MAX_VALUE).attempts().size());
    }

    @Test public void boundariesLastGoodAndTieBreakUseObservedThenCollectedThenId() {
        write("a", "one", AT + 2, sample(1L, AT + 1, null, null));
        write("b", "two", AT + 3, sample(2L, AT + 3, null, null));
        assertEquals(2, history(AT + 1, AT + 3).snapshots().size());
        assertEquals(1, history(AT + 3, AT + 3).snapshots().size());
        assertEquals(1, history(AT + 3, AT + 3).attempts().size());
        assertEquals(Long.valueOf(2), history(AT + 4, AT + 5).lastGood().get(0).sample().value());
        assertTrue(history(AT + 4, AT + 5).snapshots().isEmpty());
        MetricSample first = sample(3L, AT + 8, null, null);
        Snapshot x = write("c", "three", AT + 8, first);
        Snapshot y = write("d", "four", AT + 8, sample(4L, AT + 8, null, null));
        Snapshot expected = x.snapshotId().compareTo(y.snapshotId()) > 0 ? x : y;
        assertEquals(expected.snapshotId(), history(0, AT + 8).lastGood().get(0).snapshotId());
        assertThrows(IllegalArgumentException.class, () -> history(2, 1));
    }

    @Test public void namespacesAreIsolatedAndForeignKeysRejectOrphans() {
        write("same", "collection", AT + 1, sample(1L, AT + 1, null, null));
        RoomSnapshotDao production = new RoomSnapshotDao(database, FollowerResult.Source.API_THAT, RoomSnapshotDao.PostOwnership.UNAVAILABLE);
        assertTrue(production.read(a, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE).snapshots().isEmpty());
        MetricSample realNamespaceFixture = new MetricSample(FOLLOWER, 9L, null, AT + 1, "COLLECTION", AT + 1,
                null, null, null, null, null, "v27.0", FollowerResult.Source.API_THAT, "MO_PHONG-testing-production-namespace");
        SnapshotWriter.production(production).write("same", AT, AT + 1, Collections.singletonList(reading(a, "collection", Collections.singletonList(realNamespaceFixture))));
        assertEquals(Long.valueOf(9), production.read(a, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE).lastGood().get(0).sample().value());
        assertEquals(Long.valueOf(1), history(0, Long.MAX_VALUE).lastGood().get(0).sample().value());
        assertThrows(IllegalArgumentException.class, () -> production.read(a, FollowerResult.Source.MO_PHONG, 0, Long.MAX_VALUE));
        SnapshotRows.Sample orphan = new SnapshotRows.Sample();
        orphan.snapshotId = "missing"; orphan.definitionId = FOLLOWER.definitionId(); orphan.periodKey = "NONE";
        assertThrows(android.database.sqlite.SQLiteConstraintException.class, () -> database.snapshotQueries().insertSample(orphan));
        SnapshotReading post = normalized(a, Snapshot.Subject.POST, "provider-native", "post",
                new CollectionAttempt.Outcome("IG_REACH", "SUCCESS", null, null, null, Collections.singletonList(sample(0L, AT + 1, null, null))));
        assertThrows(IllegalStateException.class, () -> SnapshotWriter.simulation(dao).write("post", AT, AT + 1, Collections.singletonList(post)));
    }

    @Test public void sameRevisionTombstoneCleansOnlyRetiredRevisionAndCanRetry() {
        write("old", "old", AT + 1, sample(1L, AT + 1, null, null));
        SnapshotWriter.simulation(dao).write("b", AT, AT + 1, Collections.singletonList(reading(b, "b", Collections.singletonList(sample(2L, AT + 1, null, null)))));
        assertThrows(IllegalStateException.class, () -> dao.deleteRetired("FACEBOOK", a.channelId(), 7));
        bind(a, "DISCONNECTED");
        assertThrows(IllegalStateException.class, () -> write("late", "late", AT + 2, sample(3L, AT + 2, null, null)));
        dao.deleteRetired("FACEBOOK", a.channelId(), 7);
        dao.deleteRetired("FACEBOOK", a.channelId(), 7);
        Snapshot.Scope fresh = scope("A", 8); bind(fresh, "CONNECTED");
        SnapshotWriter.simulation(dao).write("new", AT, AT + 3, Collections.singletonList(reading(fresh, "new", Collections.singletonList(sample(4L, AT + 3, null, null)))));
        dao.deleteRetired("FACEBOOK", a.channelId(), 7);
        assertEquals(1, dao.read(fresh, FollowerResult.Source.MO_PHONG, 0, Long.MAX_VALUE).snapshots().size());
        assertEquals(1, dao.read(b, FollowerResult.Source.MO_PHONG, 0, Long.MAX_VALUE).snapshots().size());
        assertNotNull(database.snapshotQueries().definition(FOLLOWER.definitionId()));
        assertThrows(IllegalStateException.class, () -> history(0, Long.MAX_VALUE));
    }

    @Test public void concurrentDeliveryCommitsOneSnapshotAndAttempt() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Snapshot> deliver = () -> write("same", "collection", AT + 1, sample(0L, AT + 1, null, null));
            List<Future<Snapshot>> results = pool.invokeAll(Arrays.asList(deliver, deliver));
            assertEquals(results.get(0).get().snapshotId(), results.get(1).get().snapshotId());
            assertEquals(1, history(0, Long.MAX_VALUE).snapshots().size());
            assertEquals(1, history(0, Long.MAX_VALUE).attempts().size());
        } finally { pool.shutdownNow(); }
    }

    @Test public void retiredCleanupAfterRestartDeletesEveryNamespaceAndKeepsBAndNextRevision() {
        write("old", "old", AT + 1, sample(1L, AT + 1, null, null));
        RoomSnapshotDao real = new RoomSnapshotDao(database, FollowerResult.Source.API_THAT,
                RoomSnapshotDao.PostOwnership.UNAVAILABLE);
        MetricSample fixture = new MetricSample(FOLLOWER, 0L, null, AT + 1, "COLLECTION", AT + 1,
                null, null, null, null, null, "v27.0", FollowerResult.Source.API_THAT, "FAKE-no-HTTP");
        SnapshotWriter.production(real).write("old", AT, AT + 1,
                Collections.singletonList(reading(a, "old", Collections.singletonList(fixture))));
        SnapshotWriter.simulation(dao).write("b", AT, AT + 1, Collections.singletonList(
                reading(b, "b", Collections.singletonList(sample(2L, AT + 1, null, null)))));
        Snapshot.Scope fresh = scope("A", 8); bind(fresh, "CONNECTED");
        SnapshotWriter.simulation(dao).write("fresh", AT, AT + 2, Collections.singletonList(
                reading(fresh, "fresh", Collections.singletonList(sample(3L, AT + 2, null, null)))));
        database.close(); open();
        dao.deleteRetired("FACEBOOK", a.channelId(), 7);
        database.close(); open();
        dao.deleteRetired("FACEBOOK", a.channelId(), 7);
        for (String namespace : Arrays.asList("API_THAT", "MO_PHONG")) {
            assertTrue(database.snapshotQueries().headers(namespace, a.channelId(), 7).isEmpty());
            assertTrue(database.snapshotQueries().attempts(namespace, a.channelId(), 7, Long.MAX_VALUE).isEmpty());
        }
        assertEquals(1, dao.read(fresh, FollowerResult.Source.MO_PHONG, 0, Long.MAX_VALUE).snapshots().size());
        assertEquals(1, dao.read(b, FollowerResult.Source.MO_PHONG, 0, Long.MAX_VALUE).snapshots().size());
        assertNotNull(database.snapshotQueries().definition(FOLLOWER.definitionId()));
        try (Cursor rows = database.getOpenHelper().getReadableDatabase().query("PRAGMA foreign_key_check")) {
            assertEquals(0, rows.getCount());
        }
    }

    @Test public void physicalChannelDeletionCascadesPrivateInputsAndDefinitionsRemainShared() {
        Snapshot saved = write("first", "first", AT + 1, sample(0L, AT + 1, null, null));
        androidx.sqlite.db.SupportSQLiteDatabase sql = database.getOpenHelper().getWritableDatabase();
        assertThrows(android.database.sqlite.SQLiteConstraintException.class, () -> sql.execSQL(
                "DELETE FROM metric_definitions WHERE definitionId='mock-followers-v1'"));
        sql.execSQL("DELETE FROM channels WHERE channelId='mock-A'");
        assertTrue(database.snapshotQueries().samples(saved.snapshotId()).isEmpty());
        assertTrue(database.snapshotQueries().headers("MO_PHONG", a.channelId(), 7).isEmpty());
        assertTrue(database.snapshotQueries().attempts("MO_PHONG", a.channelId(), 7, Long.MAX_VALUE).isEmpty());
        assertNotNull(database.snapshotQueries().definition(FOLLOWER.definitionId()));
        assertNotNull(database.channels().find(b.channelId()));
    }

    @Test public void invalidationSerializesWithCommitAndRejectsLateWrite() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch inside = new CountDownLatch(1), release = new CountDownLatch(1), invalidating = new CountDownLatch(1);
        try {
            Future<?> write = pool.submit(() -> dao.transaction(tx -> {
                Snapshot saved = write("before", "collection", AT + 1, sample(0L, AT + 1, null, null));
                inside.countDown();
                try { if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("timeout"); }
                catch (InterruptedException error) { throw new AssertionError(error); }
                return saved;
            }));
            assertTrue(inside.await(5, TimeUnit.SECONDS));
            Future<?> disconnect = pool.submit(() -> {
                invalidating.countDown();
                database.runInTransaction(() -> bind(a, "DISCONNECTED"));
                dao.deleteRetired("FACEBOOK", a.channelId(), 7);
            });
            assertTrue(invalidating.await(5, TimeUnit.SECONDS));
            assertFalse(disconnect.isDone());
            release.countDown(); write.get(5, TimeUnit.SECONDS); disconnect.get(5, TimeUnit.SECONDS);
            assertThrows(IllegalStateException.class, () -> write("after", "late", AT + 2, sample(1L, AT + 2, null, null)));
            assertTrue(database.snapshotQueries().headers("MO_PHONG", a.channelId(), 7).isEmpty());
        } finally { release.countDown(); pool.shutdownNow(); }
    }

    @Test public void identicalMetadataAttemptsHaveDistinctDurableIds() {
        write("execution-A", "collection", AT + 1, sample(0L, AT + 1, null, null));
        write("execution-B", "collection", AT + 1, sample(0L, AT + 1, null, null));
        database.close(); open();
        List<CollectionAttempt> attempts = history(0, Long.MAX_VALUE).attempts();
        assertEquals(2, attempts.size()); assertEquals("execution-A", attempts.get(0).attemptId());
        assertEquals("execution-B", attempts.get(1).attemptId());
        assertEquals(attempts.get(0).completedAt(), attempts.get(1).completedAt());
        assertEquals(1, history(0, Long.MAX_VALUE).snapshots().size());
    }

    @Test public void sharedProductionV8RegistersSnapshotAndExistingPorts() {
        assertNotNull(new RoomSnapshotDao(database, FollowerResult.Source.API_THAT, RoomSnapshotDao.PostOwnership.UNAVAILABLE));
        AppDatabase current = Room.inMemoryDatabaseBuilder(context, AppDatabase.class).build();
        try {
            assertEquals(AppDatabase.VERSION, current.getOpenHelper().getWritableDatabase().getVersion());
            assertNotNull(new RoomSnapshotDao(current, FollowerResult.Source.API_THAT, RoomSnapshotDao.PostOwnership.UNAVAILABLE));
            assertNotNull(current.commentSync()); assertNotNull(current.publishJobs());
        }
        finally { current.close(); }
    }

    @Test public void cleanupStorageFailureRollsBackBothTablesThenRetries() {
        Snapshot saved = write("old", "old", AT + 1, sample(1L, AT + 1, null, null));
        bind(a, "DISCONNECTED");
        database.getOpenHelper().getWritableDatabase().execSQL("CREATE TRIGGER mock_cleanup_failure BEFORE DELETE ON metric_collection_attempts BEGIN SELECT RAISE(ABORT, 'MO_PHONG'); END");
        assertThrows(android.database.sqlite.SQLiteConstraintException.class, () -> dao.deleteRetired("FACEBOOK", a.channelId(), 7));
        assertEquals(saved.snapshotId(), dao.transaction(tx -> tx.snapshot(saved.key())).snapshotId());
        assertEquals(1, dao.transaction(tx -> tx.attemptsForCollection(saved.key())).size());
        database.getOpenHelper().getWritableDatabase().execSQL("DROP TRIGGER mock_cleanup_failure");
        dao.deleteRetired("FACEBOOK", a.channelId(), 7);
        assertNull(dao.transaction(tx -> tx.snapshot(saved.key())));
        assertTrue(dao.transaction(tx -> tx.attemptsForCollection(saved.key())).isEmpty());
    }

    @Test public void processDeathReadback() {
        android.content.SharedPreferences proof = context.getSharedPreferences("sp045-process-proof", Context.MODE_PRIVATE);
        if (!"resume".equals(phase())) {
            Snapshot saved = write("persisted-attempt", "persisted-collection", AT + 1, sample(0L, AT + 1, null, null));
            assertTrue(proof.edit().putString("snapshot", saved.snapshotId()).putInt("pid", android.os.Process.myPid()).commit());
            if ("queue".equals(phase())) return;
            database.close(); open();
        } else assertNotEquals(proof.getInt("pid", -1), android.os.Process.myPid());
        SnapshotDao.History cache = history(AT + 2, AT + 3);
        assertEquals(proof.getString("snapshot", null), cache.lastGood().get(0).snapshotId());
        assertEquals("persisted-attempt", cache.lastAttempt().attemptId());
        assertEquals("persisted-collection", cache.lastAttempt().key().collectionId());
        assertEquals(Long.valueOf(0), cache.lastGood().get(0).sample().value());
        assertEquals(AT + 1, cache.lastGood().get(0).sample().observedAt());
        assertEquals(AT + 1, cache.lastGood().get(0).sample().collectedAt());
        assertEquals("COLLECTION", cache.lastGood().get(0).sample().observedAtBasis());
        assertTrue(cache.snapshots().isEmpty());
    }

    private PublishedPostRepository postRepository() {
        return PublishedPostRepository.forSimulation(new CommentRoomStore(database).posts);
    }

    private PublishedPostInput.Ownership owner(Snapshot.Scope scope, String external) {
        return new PublishedPostInput.Ownership(new PublishedPostScope(scope.platform(), scope.account().type,
                scope.channelId(), scope.connectionRevision(), scope.externalAccountId()), external, "MO_PHONG-owner-GET");
    }

    private Snapshot postWrite(Snapshot.Scope scope, String collection) {
        MetricDefinition definition = new MetricDefinition("mock-post-reach-v1", "REACH_COUNT", "COUNT", "POST",
                "CUMULATIVE", "DISTINCT_TOTAL", "reach", null, "LIFETIME", false, Collections.emptyList());
        MetricSample sample = new MetricSample(definition, 0L, null, AT + 1, "COLLECTION", AT + 1,
                null, null, null, null, null, "v27.0", FollowerResult.Source.MO_PHONG, "MO_PHONG-post");
        return SnapshotWriter.simulation(dao).write("attempt", AT, AT + 1, Collections.singletonList(
                normalized(scope, Snapshot.Subject.POST, "external", collection,
                        new CollectionAttempt.Outcome("FB_UNIQUE_VIEWERS", "SUCCESS", null, null, null, Collections.singletonList(sample)))));
    }

    @Test public void realPostPortUsesScopedRootAndRejectsForeignOrFixtureNamespace() {
        PublishedPostRepository posts = postRepository();
        assertEquals(PublishedPostRepository.Status.COMMITTED, posts.revalidateOwnership(owner(a, "external"), AT).status);
        String local = posts.lookupByExternalId(owner(a, "external").scope, "external").post.id;
        RoomPostOwnership ownership = new RoomPostOwnership(database, FollowerResult.Source.MO_PHONG);
        assertThrows(IllegalStateException.class, () -> ownership.resolve(a, "external"));
        dao = new RoomSnapshotDao(database, FollowerResult.Source.MO_PHONG, ownership);
        assertEquals(local, dao.transaction(tx -> tx.localPostId(a, "external")));
        assertNull(dao.transaction(tx -> tx.localPostId(b, "external")));
        assertFalse(dao.transaction(tx -> new RoomPostOwnership(database, FollowerResult.Source.API_THAT).owns(a, local)));
        Snapshot saved = postWrite(a, "post-collection");
        assertEquals(local, saved.key().subjectId());
        assertEquals(Long.valueOf(0), saved.samples().get(0).value());
        database.close(); open();
        assertEquals(local, history(0, Long.MAX_VALUE).snapshots().get(0).key().subjectId());
    }

    @Test public void reconnectSamePostRequiresRevalidationAndNeverGrantsOldSnapshotRevision() {
        PublishedPostRepository posts = postRepository();
        assertEquals(PublishedPostRepository.Status.COMMITTED, posts.revalidateOwnership(owner(a, "external"), AT).status);
        dao = new RoomSnapshotDao(database, FollowerResult.Source.MO_PHONG,
                new RoomPostOwnership(database, FollowerResult.Source.MO_PHONG));
        Snapshot old = postWrite(a, "old-post");
        Snapshot.Scope fresh = scope("A", 8); bind(fresh, "CONNECTED");
        assertThrows(IllegalStateException.class, () -> history(0, Long.MAX_VALUE));
        assertNull(dao.transaction(tx -> tx.localPostId(fresh, "external")));
        assertThrows(IllegalStateException.class, () -> postWrite(fresh, "before-owner-GET"));
        assertEquals(PublishedPostRepository.Status.COMMITTED, posts.revalidateOwnership(owner(fresh, "external"), AT + 2).status);
        assertEquals(old.key().subjectId(), dao.transaction(tx -> tx.localPostId(fresh, "external")));
        assertTrue(dao.read(fresh, FollowerResult.Source.MO_PHONG, 0, Long.MAX_VALUE).snapshots().isEmpty());
        Snapshot current = postWrite(fresh, "new-post");
        dao.deleteRetired("FACEBOOK", a.channelId(), 7);
        assertEquals(current.snapshotId(), dao.read(fresh, FollowerResult.Source.MO_PHONG, 0, Long.MAX_VALUE).snapshots().get(0).snapshotId());
        assertEquals(PublishedPostRepository.Status.FOUND, posts.lookupByLocalId(owner(fresh, "external").scope, old.key().subjectId()).status);
    }

    @Test public void postOwnershipCheckedAgainWithinAtomicSampleAttemptWrite() {
        assertEquals(PublishedPostRepository.Status.COMMITTED, postRepository().revalidateOwnership(owner(a, "external"), AT).status);
        dao = new RoomSnapshotDao(database, FollowerResult.Source.MO_PHONG,
                new RoomPostOwnership(database, FollowerResult.Source.MO_PHONG));
        database.getOpenHelper().getWritableDatabase().execSQL("CREATE TRIGGER mock_post_invalidation AFTER INSERT ON metric_samples BEGIN UPDATE channels SET connectionRevision=8 WHERE channelId='mock-A'; END");
        assertThrows(IllegalStateException.class, () -> postWrite(a, "race"));
        assertEquals(7, database.channels().find(a.channelId()).connectionRevision);
        assertTrue(history(0, Long.MAX_VALUE).snapshots().isEmpty());
        assertTrue(history(0, Long.MAX_VALUE).attempts().isEmpty());
        database.getOpenHelper().getWritableDatabase().execSQL("DROP TRIGGER mock_post_invalidation");
        assertNotNull(postWrite(a, "race"));
    }

    @Test public void productionBuilderUpgradesEverySupportedRootAndPreservesAllRows() throws Exception {
        database.close(); database = null;
        for (int version = 1; version <= 7; version++) {
            context.deleteDatabase(name);
            SupportSQLiteDatabase old = helper.createDatabase(name, version);
            old.execSQL("INSERT INTO drafts(id, topic, createdAt) VALUES (7, 'MO_PHONG', 1795060800000), (11, 'MO_PHONG', 1795060800000), (42, NULL, 1795060800001), (50, 'deleted', 1795060800002)");
            old.execSQL("DELETE FROM drafts WHERE id=50");
            if (version >= 2) old.execSQL("INSERT INTO channels(channelId, platform, accountType, externalAccountId, displayName, status, sessionId, tokenType, scopesJson, capabilitiesJson, connectionRevision, selected, credentialRef) VALUES ('mock-A','FACEBOOK','PAGE','mock-page-A','MO_PHONG','CONNECTED','','','[]','[]',7,0,'mock-reference')");
            if (version >= 3) old.execSQL("INSERT INTO briefs(briefId, topic, goal, audience, tone, contentLanguage, createdAt, updatedAt) VALUES ('brief','topic','goal','audience','tone','vi',1,2)");
            if (version >= 4) {
                old.execSQL("INSERT INTO brief_targets(briefId,channelId,platform,currentVersionId,approvedVersionId) VALUES ('brief','mock-A','FACEBOOK','version','version')");
                old.execSQL("INSERT INTO content_versions(versionId,briefId,channelId,text,briefUpdatedAt,createdAt) VALUES ('version','brief','mock-A','MO_PHONG',2,3)");
                old.execSQL("INSERT INTO version_approvals(versionId,approvedAt) VALUES ('version',4)");
            }
            if (version >= 5) {
                old.execSQL("INSERT INTO published_posts(id,channelId,externalPostId,payload) VALUES ('kept-post','mock-A','external-kept','MO_PHONG-preservation')");
                old.execSQL("INSERT INTO comments(platform,channelId,commentId,localPostId,revision,handled,createdAt,payload) VALUES ('FACEBOOK','mock-A','kept-comment','kept-post',7,0,1,'MO_PHONG-preservation')");
                old.execSQL("INSERT INTO comment_queries(fingerprint,localPostId,channelId,revision,definition,checkpoint,attempt,rateLimitedUntil) VALUES ('kept-query','kept-post','mock-A',7,'MO_PHONG-definition','MO_PHONG-checkpoint','MO_PHONG-attempt',1234)");
                old.execSQL("INSERT INTO comment_membership(fingerprint,commentId) VALUES ('kept-query','kept-comment')");
            }
            if (version >= 6) seedQueue(old);
            old.close();
            open();
            assertEquals(AppDatabase.VERSION, database.getOpenHelper().getWritableDatabase().getVersion());
            try (Cursor rows = database.getOpenHelper().getReadableDatabase().query("SELECT id,topic,createdAt FROM drafts ORDER BY createdAt DESC,id DESC")) {
                assertEquals(3, rows.getCount()); assertTrue(rows.moveToFirst()); assertEquals(42, rows.getInt(0));
                assertTrue(rows.isNull(1)); assertEquals(AT + 1, rows.getLong(2));
                assertTrue(rows.moveToNext()); assertEquals(11, rows.getInt(0)); assertEquals("MO_PHONG", rows.getString(1)); assertEquals(AT, rows.getLong(2));
                assertTrue(rows.moveToNext()); assertEquals(7, rows.getInt(0)); assertEquals("MO_PHONG", rows.getString(1)); assertEquals(AT, rows.getLong(2));
            }
            assertTrue(database.drafts().insert(new DraftEntity("MO_PHONG-new", AT + 4)) > 50);
            if (version >= 2) assertEquals(7, database.channels().find(a.channelId()).connectionRevision);
            if (version >= 3) assertEquals("topic", database.briefs().get("brief").topic);
            if (version >= 4) {
                try (Cursor row = database.getOpenHelper().getReadableDatabase().query("SELECT text,approvedAt FROM content_versions JOIN version_approvals USING(versionId)")) {
                    assertTrue(row.moveToFirst()); assertEquals("MO_PHONG", row.getString(0)); assertEquals(4, row.getLong(1));
                }
            }
            if (version >= 5) {
                try (Cursor row = database.getOpenHelper().getReadableDatabase().query(
                        "SELECT id,commentId,comments.payload FROM published_posts JOIN comments ON id=localPostId")) {
                    assertTrue(row.moveToFirst()); assertEquals("kept-post", row.getString(0));
                    assertEquals("kept-comment", row.getString(1)); assertEquals("MO_PHONG-preservation", row.getString(2));
                }
                try (Cursor row = database.getOpenHelper().getReadableDatabase().query(
                        "SELECT checkpoint,attempt,rateLimitedUntil,commentId FROM comment_queries JOIN comment_membership USING(fingerprint)")) {
                    assertTrue(row.moveToFirst()); assertEquals("MO_PHONG-checkpoint", row.getString(0));
                    assertEquals("MO_PHONG-attempt", row.getString(1)); assertEquals(1234, row.getLong(2));
                    assertEquals("kept-comment", row.getString(3));
                }
            }
            if (version >= 6) assertQueue(database.getOpenHelper().getWritableDatabase());
            if (version == 1) bind(a, "CONNECTED");
            write("after-upgrade", "after-upgrade", AT + 5, sample(0L, AT + 5, null, null));
            database.close(); open();
            assertEquals(1, history(0, Long.MAX_VALUE).snapshots().size());
            database.close(); database = null;
        }
    }

    @Test public void failedProductionMigrationRollsBackToV6AndProductionOpenRecovers() throws Exception {
        database.close(); database = null; context.deleteDatabase(name);
        SupportSQLiteDatabase old = helper.createDatabase(name, 6);
        old.execSQL("INSERT INTO drafts(id,topic,createdAt) VALUES (42,'MO_PHONG-kept',1)");
        seedQueue(old);
        old.close();
        AppDatabase failing = AppDatabase.builder(context, name)
                .addMigrations(new androidx.room.migration.Migration(6, 7) {
                    @Override public void migrate(SupportSQLiteDatabase db) {
                        SnapshotSchema.createTables(db);
                        throw new IllegalStateException("MO_PHONG-migration-fault");
                    }
                }).build();
        try { assertThrows(IllegalStateException.class, () -> failing.getOpenHelper().getWritableDatabase()); }
        finally { failing.close(); }
        try (android.database.sqlite.SQLiteDatabase db = android.database.sqlite.SQLiteDatabase.openDatabase(
                context.getDatabasePath(name).getPath(), null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY)) {
            assertEquals(6, db.getVersion());
            try (Cursor row = db.rawQuery("SELECT topic FROM drafts WHERE id=42", null)) {
                assertTrue(row.moveToFirst()); assertEquals("MO_PHONG-kept", row.getString(0));
            }
            try (Cursor row = db.rawQuery("SELECT name FROM sqlite_master WHERE name IN ('snapshots','metric_samples','metric_definitions','metric_collection_attempts')", null)) {
                assertEquals(0, row.getCount());
            }
        }
        AppDatabase production = AppDatabase.open(context, name);
        try {
            assertEquals(AppDatabase.VERSION, production.getOpenHelper().getWritableDatabase().getVersion());
            assertQueue(production.getOpenHelper().getWritableDatabase());
        } finally { production.close(); }
    }
    private void seedQueue(SupportSQLiteDatabase db) {
        db.execSQL("INSERT INTO publish_jobs(jobId,channelId,briefId,approvedVersionId,connectionRevision,createdAt,state,dispatchId,containerId,postId,permalink,errorCode,nextAction,localPostId) VALUES ('kept-job','mock-A','brief','version',7,123,'UNKNOWN','dispatch','container','native-post',NULL,'NETWORK_ERROR','WAIT','kept-post')");
        db.execSQL("INSERT INTO publish_request_keys(requestId,jobId,connectionRevision) VALUES ('kept-request','kept-job',7)");
    }

    private void assertQueue(SupportSQLiteDatabase db) {
        try (Cursor row = db.query("SELECT state,dispatchId,containerId,postId,permalink,errorCode,nextAction,localPostId,createdAt,connectionRevision FROM publish_jobs WHERE jobId='kept-job'")) {
            assertEquals(1, row.getCount()); assertTrue(row.moveToFirst());
            assertEquals("UNKNOWN", row.getString(0)); assertEquals("dispatch", row.getString(1));
            assertEquals("container", row.getString(2)); assertEquals("native-post", row.getString(3));
            assertTrue(row.isNull(4)); assertEquals("NETWORK_ERROR", row.getString(5));
            assertEquals("WAIT", row.getString(6)); assertEquals("kept-post", row.getString(7));
            assertEquals(123, row.getLong(8)); assertEquals(7, row.getLong(9));
        }
        try (Cursor row = db.query("SELECT jobId,connectionRevision FROM publish_request_keys WHERE requestId='kept-request'")) {
            assertTrue(row.moveToFirst()); assertEquals("kept-job", row.getString(0)); assertEquals(7, row.getLong(1));
        }
        assertThrows(android.database.sqlite.SQLiteConstraintException.class, () -> db.execSQL(
                "INSERT INTO publish_jobs(jobId,channelId,briefId,approvedVersionId,connectionRevision,createdAt,state) VALUES ('duplicate','mock-A','brief','version',7,124,'QUEUED')"));
        assertThrows(android.database.sqlite.SQLiteConstraintException.class, () -> db.execSQL(
                "INSERT INTO publish_request_keys(requestId,jobId,connectionRevision) VALUES ('orphan','missing',7)"));
        assertThrows(android.database.sqlite.SQLiteConstraintException.class, () -> db.execSQL(
                "INSERT INTO publish_request_keys(requestId,jobId,connectionRevision) VALUES ('kept-request','kept-job',7)"));
    }

    @Test public void scopedQueriesUseIndexesWithPopulatedHistory() {
        for (int i = 0; i < 160; i++) write("plan-attempt-" + i, "plan-collection-" + i, AT + i + 1, sample((long) i, AT + i + 1, null, null));
        assertPlan("SELECT * FROM snapshots WHERE source='MO_PHONG' AND channelId='mock-A' AND connectionRevision=7 ORDER BY snapshotId",
                "index_snapshots_channelId_connectionRevision_source");
        assertPlan("SELECT * FROM metric_collection_attempts WHERE source='MO_PHONG' AND channelId='mock-A' AND connectionRevision=7 AND completedAt <= " + (AT + 160) + " ORDER BY completedAt,attemptId,subjectType,subjectId,collectionId",
                "index_metric_collection_attempts_channelId_connectionRevision_source_completedAt");
        String snapshot = history(0, Long.MAX_VALUE).lastGood().get(0).snapshotId();
        assertPlan("SELECT * FROM metric_samples WHERE snapshotId='" + snapshot + "' ORDER BY definitionId,periodKey", "sqlite_autoindex_metric_samples");
        assertEquals(160, history(0, Long.MAX_VALUE).snapshots().size());
    }

    private void assertPlan(String sql, String index) {
        boolean indexed = false;
        try (Cursor rows = database.getOpenHelper().getReadableDatabase().query("EXPLAIN QUERY PLAN " + sql)) {
            while (rows.moveToNext()) {
                String detail = rows.getString(3);
                android.util.Log.i("SP045_QUERY_PLAN", detail);
                indexed |= detail.contains(index);
            }
        }
        assertTrue("Expected scoped index " + index, indexed);
    }

}
