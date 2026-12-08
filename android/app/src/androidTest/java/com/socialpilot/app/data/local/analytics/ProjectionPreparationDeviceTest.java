package com.socialpilot.app.data.local.analytics;

import android.content.Context;
import androidx.room.Room;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.publishedpost.PublishedPostRepository;
import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.repository.metrics.*;
import com.socialpilot.app.domain.analytics.AnalyticsSource.*;
import com.socialpilot.app.domain.contract.Cancelable;
import com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.*;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery;
import com.socialpilot.app.domain.contract.social.Platform;
import java.util.*;
import org.junit.*;
import static org.junit.Assert.*;

/** Shared real Room candidate; provider is FAKE, no credentials/Meta requests. */
public class ProjectionPreparationDeviceTest {
    private static final String FILE = "sp046-preparation-only.db";
    private static final Snapshot.Scope SCOPE = new Snapshot.Scope(Platform.FACEBOOK,
            FollowerRequest.Account.FACEBOOK_PAGE, "A", "external-A", 7);
    private static final DashboardQuery.ChannelScope A = new DashboardQuery.ChannelScope(Platform.FACEBOOK, "A", 7);
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private ProjectionPreparationDatabase db;
    private RoomSnapshotDao snapshots;
    private DurableProjectionPlanner planner;
    private RoomAnalyticsSource source;
    private MetricDefinition follower;
    private int calls, freezes;
    private long now = 200, value = 0;

    private String phase() { return InstrumentationRegistry.getArguments().getString("planPhase"); }
    @Before public void setup() {
        if (!"resume".equals(phase())) context.deleteDatabase(FILE);
        open();
        if (!"resume".equals(phase())) bind(SCOPE);
    }
    @After public void close() {
        if (db != null) db.close();
        if (!"queue".equals(phase())) context.deleteDatabase(FILE);
    }
    private void bind(Snapshot.Scope scope) {
        ChannelEntity row = new ChannelEntity(); row.channelId = scope.channelId(); row.platform = "FACEBOOK";
        row.accountType = "PAGE"; row.externalAccountId = scope.externalAccountId(); row.displayName = "FAKE";
        row.status = "CONNECTED"; row.connectionRevision = scope.connectionRevision();
        row.credentialRef = "fake-ref"; row.credentialRevision = "fake-revision"; db.channels().save(row);
    }
    private void open() {
        db = Room.databaseBuilder(context, ProjectionPreparationDatabase.class, FILE).build();
        snapshots = new RoomSnapshotDao(db, FollowerResult.Source.MO_PHONG, RoomSnapshotDao.PostOwnership.UNAVAILABLE);
        FollowerRequest canonical = new FollowerRequest(SCOPE.account(), "A", 7, "external-A", "v27.0", "canonical");
        follower = SnapshotReading.expectedDefinitions(canonical).get(0);
        planner = new DurableProjectionPlanner(db, FollowerResult.Source.MO_PHONG, q -> {
            freezes++;
            return new FrozenMetricCollection.Request(q, FollowerResult.Source.MO_PHONG,
                    List.of(MetricJob.fresh(now, SCOPE, "v27.0", true, List.of())), List.of(follower));
        });
        MetricProvider provider = new MetricProvider() {
            @Override public Cancelable read(FollowerRequest request, FollowerMetricAdapter.ResultCallback callback) {
                assertFalse(db.inTransaction()); assertFalse(db.analyticsExecutions().all().isEmpty());
                calls++; callback.complete(result(request, value, now)); return () -> {};
            }
            @Override public Cancelable read(PostRequest request, PostMetricAdapter.ResultCallback callback) {
                throw new AssertionError("No POST permission/binding in follower fixture");
            }
        };
        MetricCollectionCoordinator coordinator = new MetricCollectionCoordinator(snapshots, FollowerResult.Source.MO_PHONG,
                provider, () -> now, () -> true);
        SnapshotProjectionInputs inputs = new SnapshotProjectionInputs(db, snapshots,
                PublishedPostRepository.forSimulation(new CommentRoomStore(db).posts), FollowerResult.Source.MO_PHONG,
                List.of(follower), List.of(), Map.of(A, follower.definitionId()), (s, m) -> null, planner);
        source = new RoomAnalyticsSource(db, EvidenceSource.MO_PHONG, inputs,
                new Sp045ProjectionCollector(new FrozenMetricCollection(coordinator), planner),
                new ChannelAnalyticsPublication(db, new ChannelRepository(db, null)));
    }
    private static FollowerResult result(FollowerRequest r, long value, long at) {
        return ProjectionFollowerFixture.result(r, value, at);
    }
    private DashboardQuery query() {
        return new DashboardQuery(List.of(A), follower.definitionId(), 100, 300, "UTC",
                new DashboardQuery.Cohort(List.of()), DashboardQuery.Grouping.TOPIC, 10);
    }
    private void seed(String collection, long at, long number) {
        FollowerRequest request = new FollowerRequest(SCOPE.account(), "A", 7, "external-A", "v27.0", collection);
        SnapshotWriter.simulation(snapshots).write("attempt-" + collection, at, at,
                List.of(SnapshotReading.from(request, result(request, number, at))));
    }

    @Test public void requestIsDurableBeforeExecutionAndRecoveryNeverFreezesAgain() throws Exception {
        DurableProjectionPlanner.Plan plan = planner.prepare(query());
        String payload = db.analyticsExecutions().byId(plan.commitId()).payload;
        assertEquals(0, calls); db.close(); open();
        DurableProjectionPlanner.Plan restored = planner.restore(query(), plan.commitId());
        assertEquals(plan.request().jobs(), restored.request().jobs());
        assertEquals(payload, db.analyticsExecutions().byId(plan.commitId()).payload);
        Batch committed = source.resumeProjection(query(), plan.commitId());
        assertEquals(plan.commitId(), committed.attempt().attemptId()); assertEquals(1, calls);
        assertEquals(1, freezes); assertEquals(Long.valueOf(0), source.readCached(query()).samples().get(0).value());
    }

    @Test public void freshExactAttemptAfterHistoricalEndDoesNotExpandSampleWindow() throws Exception {
        seed("last-good", 150, 10); now = 500; value = 99;
        Batch committed = source.refreshProjection(query());
        assertEquals(1, committed.samples().size()); assertEquals(Long.valueOf(10), committed.samples().get(0).value());
        assertTrue(committed.attempt().lastAttemptAt() >= 500);
        String payload = db.analyticsProjections().byId(committed.attempt().attemptId()).payload;
        DurableProjectionPlanner.Plan plan = planner.restore(query(), committed.attempt().attemptId());
        Snapshot.Key key = new Snapshot.Key("A", Snapshot.Subject.CHANNEL, "A", plan.request().jobs().get(0).collectionId());
        String attempt = snapshots.transaction(tx -> tx.attemptsForCollection(key).get(0).attemptId());
        assertTrue(payload.contains(attempt)); assertTrue(payload.contains("subject-attempt"));
        assertNotEquals(committed.attempt().attemptId(), attempt);
        source.materializeAffected(A);
        String metadataId = source.readCached(query()).attempt().attemptId();
        assertNotEquals(committed.attempt().attemptId(), metadataId);
        assertTrue(db.analyticsProjections().byId(metadataId).payload.contains(attempt));
        seed("background-after-end", 550, 12);
        source.materializeAffected(A, new MetricJob("background-after-end", 550, SCOPE, "v27.0", true, List.of()));
        Batch background = source.readCached(query());
        assertEquals(1, background.samples().size()); assertEquals(Long.valueOf(10), background.samples().get(0).value());
        assertTrue(db.analyticsProjections().byId(background.attempt().attemptId()).payload.contains("attempt-background-after-end"));
        assertEquals(1, calls);
    }

    @Test public void rollbackMaterializationThenRedeliveryUsesSamePlanAndNoExtraHttp() throws Exception {
        String id = planner.prepare(query()).commitId();
        db.getOpenHelper().getWritableDatabase().execSQL("CREATE TRIGGER fail_projection BEFORE INSERT ON analytics_projection_commits BEGIN SELECT RAISE(ABORT,'FAKE'); END");
        try { source.resumeProjection(query(), id); fail(); } catch (SourceFailure expected) {}
        assertEquals(1, calls); assertNull(db.analyticsProjections().byId(id));
        db.close(); open();
        db.getOpenHelper().getWritableDatabase().execSQL("DROP TRIGGER fail_projection");
        assertEquals(id, source.resumeProjection(query(), id).attempt().attemptId()); assertEquals(1, calls);
    }

    @Test public void planStorageFailurePreventsCollectionAndCorruptPlanFailsClosed() throws Exception {
        db.getOpenHelper().getWritableDatabase().execSQL("CREATE TRIGGER fail_plan BEFORE INSERT ON analytics_projection_executions BEGIN SELECT RAISE(ABORT,'FAKE'); END");
        try { source.refreshProjection(query()); fail(); } catch (SourceFailure expected) {}
        assertEquals(0, calls); assertTrue(db.analyticsExecutions().all().isEmpty());
        db.getOpenHelper().getWritableDatabase().execSQL("DROP TRIGGER fail_plan");
        String id = planner.prepare(query()).commitId();
        db.getOpenHelper().getWritableDatabase().execSQL("UPDATE analytics_projection_executions SET payload='{}'");
        try { source.resumeProjection(query(), id); fail(); } catch (SourceFailure expected) {}
        assertEquals(0, calls); assertNull(db.analyticsProjections().byId(id));
        bind(new Snapshot.Scope(Platform.FACEBOOK, SCOPE.account(), "A", "external-A", 8));
        assertThrows(IllegalStateException.class, () -> planner.prepare(query()));
        assertEquals(0, calls);
    }

    @Test public void newExecutionsAreDistinctAndOldReplayCannotPromoteLatest() throws Exception {
        Batch first = source.refreshProjection(query()), second = source.refreshProjection(query());
        assertNotEquals(first.attempt().attemptId(), second.attempt().attemptId()); assertEquals(2, calls);
        assertEquals(first.attempt().attemptId(), source.resumeProjection(query(), first.attempt().attemptId()).attempt().attemptId());
        assertEquals(second.attempt().attemptId(), source.readCached(query()).attempt().attemptId()); assertEquals(2, calls);
    }

    @Test public void collectionAndMetadataHooksMaterializeOnlyAfterCommitWithoutCollecting() throws Exception {
        source.refreshProjection(query()); int before = calls; seed("background", 250, 12);
        source.materializeAffected(A, new MetricJob("background", 250, SCOPE, "v27.0", true, List.of()));
        boolean found = false;
        for (Sample sample : source.readCached(query()).samples()) if (Long.valueOf(12).equals(sample.value())) found = true;
        assertTrue(found); assertEquals(before, calls);
        assertThrows(IllegalStateException.class, () -> db.runInTransaction(() -> {
            try { source.materializeAffected(A); } catch (SourceFailure failure) { throw new AssertionError(failure); }
        }));
    }

    @Test public void cleanupAndProjectionRemovalRollBackTogetherThenRetryAfterReopen() throws Exception {
        String id = source.refreshProjection(query()).attempt().attemptId();
        assertThrows(IllegalStateException.class, () -> source.retireInputs(A, () -> {
            db.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM snapshots");
            throw new IllegalStateException("FAKE-cleanup-failure");
        }));
        assertNotNull(db.analyticsProjections().byId(id)); assertNotNull(db.analyticsExecutions().byId(id));
        assertEquals(1, snapshots.read(SCOPE, FollowerResult.Source.MO_PHONG, 0, 300).snapshots().size());
        db.close(); open();
        source.retireInputs(A, () -> db.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM snapshots WHERE channelId='A' AND connectionRevision=7"));
        source.retireInputs(A, () -> {});
        assertNull(db.analyticsProjections().byId(id)); assertNull(db.analyticsExecutions().byId(id));
        assertNotNull(db.snapshotQueries().definition(follower.definitionId()));
    }

    @Test public void offlineProcessDeathKeepsFrozenRequestUuidAndExactInputIds() throws Exception {
        var proof = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        if (!"resume".equals(phase())) {
            String id = planner.prepare(query()).commitId();
            Batch committed = source.resumeProjection(query(), id);
            assertTrue(proof.edit().putString("id", id).putString("input", committed.samples().get(0).provenance().snapshotId())
                    .putInt("pid", android.os.Process.myPid()).commit());
            if ("queue".equals(phase())) return;
            db.close(); open();
        } else assertNotEquals(proof.getInt("pid", -1), android.os.Process.myPid());
        String id = proof.getString("id", null);
        Batch cached = source.readCached(query());
        assertEquals(id, cached.attempt().attemptId()); assertEquals(proof.getString("input", null), cached.samples().get(0).provenance().snapshotId());
        assertEquals(id, source.resumeProjection(query(), id).attempt().attemptId());
        assertEquals(1, planner.restore(query(), id).request().jobs().size());
    }

    @Test public void pendingFrozenPlanSurvivesProcessDeathBeforeFirstExecution() throws Exception {
        var proof = context.getSharedPreferences(FILE + "-pending", Context.MODE_PRIVATE);
        if (!"resume".equals(phase())) {
            DurableProjectionPlanner.Plan plan = planner.prepare(query());
            assertTrue(proof.edit().putString("id", plan.commitId())
                    .putString("collection", plan.request().jobs().get(0).collectionId())
                    .putInt("pid", android.os.Process.myPid()).commit());
            assertEquals(0, calls);
            if ("queue".equals(phase())) return;
            db.close(); open();
        } else assertNotEquals(proof.getInt("pid", -1), android.os.Process.myPid());
        String id = proof.getString("id", null);
        assertEquals(proof.getString("collection", null), planner.restore(query(), id).request().jobs().get(0).collectionId());
        assertEquals(id, source.resumeProjection(query(), id).attempt().attemptId()); assertEquals(1, calls);
    }

    @Test public void retentionChecksExactReferencesInSameTransaction() throws Exception {
        String id = source.refreshProjection(query()).attempt().attemptId();
        String payload = db.analyticsProjections().byId(id).payload;
        String reference = com.google.gson.JsonParser.parseString(payload).getAsJsonObject()
                .getAsJsonArray("inputReferences").get(0).getAsString();
        assertThrows(IllegalStateException.class, () -> source.retainsInput(reference));
        assertTrue(db.runInTransaction(() -> source.retainsInput(reference)));
        source.retireInputs(A, () -> {});
        assertFalse(db.runInTransaction(() -> source.retainsInput(reference)));
    }

    @Test public void retiredScopeRemovesMultiChannelAndAllNamespacesButKeepsBAndNextRevision() throws Exception {
        Snapshot.Scope b = new Snapshot.Scope(Platform.FACEBOOK, SCOPE.account(), "B", "external-B", 7);
        bind(b);
        DashboardQuery.ChannelScope bs = new DashboardQuery.ChannelScope(Platform.FACEBOOK, "B", 7);
        RoomAnalyticsSource.Inputs inputs = q -> {
            List<Channel> channels = new ArrayList<>();
            for (DashboardQuery.ChannelScope scope : q.scopes()) channels.add(new Channel(scope, "FAKE", follower.definitionId()));
            return new RoomAnalyticsSource.Captured(List.of(new Definition(follower.definitionId(), Key.FOLLOWER,
                    Kind.GAUGE, Subject.CHANNEL, "COUNT", List.of())), channels, List.of(), List.of(), null,
                    List.of(), null, false, List.of());
        };
        RoomAnalyticsSource isolated = new RoomAnalyticsSource(db, EvidenceSource.MO_PHONG, inputs,
                q -> new RoomAnalyticsSource.Refresh(null, false, List.of()),
                new ChannelAnalyticsPublication(db, new ChannelRepository(db, null)));
        DashboardQuery both = new DashboardQuery(List.of(A, bs), follower.definitionId(), 100, 300, "UTC",
                query().cohort(), query().grouping(), 10);
        DashboardQuery onlyB = new DashboardQuery(List.of(bs), follower.definitionId(), 100, 300, "UTC",
                query().cohort(), query().grouping(), 10);
        String multi = isolated.refreshProjection(both).attempt().attemptId();
        String keepB = isolated.refreshProjection(onlyB).attempt().attemptId();
        RoomAnalyticsSource realNamespaceFixture = new RoomAnalyticsSource(db, EvidenceSource.API_THAT, inputs,
                q -> new RoomAnalyticsSource.Refresh(null, false, List.of()),
                new ChannelAnalyticsPublication(db, new ChannelRepository(db, null)));
        String real = realNamespaceFixture.refreshProjection(both).attempt().attemptId();
        Snapshot.Scope fresh = new Snapshot.Scope(Platform.FACEBOOK, SCOPE.account(), "A", "external-A", 8); bind(fresh);
        DashboardQuery next = new DashboardQuery(List.of(new DashboardQuery.ChannelScope(Platform.FACEBOOK, "A", 8)),
                follower.definitionId(), 100, 300, "UTC", query().cohort(), query().grouping(), 10);
        String keepNext = isolated.refreshProjection(next).attempt().attemptId();
        isolated.retireInputs(A, () -> {});
        assertNull(db.analyticsProjections().byId(multi)); assertNull(db.analyticsProjections().byId(real));
        assertNotNull(db.analyticsProjections().byId(keepB)); assertNotNull(db.analyticsProjections().byId(keepNext));
    }
}
