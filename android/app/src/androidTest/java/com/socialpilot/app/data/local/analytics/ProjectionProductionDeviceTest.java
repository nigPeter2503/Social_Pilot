package com.socialpilot.app.data.local.analytics;

import android.content.Context;
import android.database.Cursor;
import androidx.room.testing.MigrationTestHelper;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.*;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.repository.analytics.AnalyticsProductionFactory;
import com.socialpilot.app.data.repository.metrics.*;
import com.socialpilot.app.domain.contract.analytics.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.*;
import static org.junit.Assert.*;

/** Offline replay of filtered API evidence on private QA DBs; no provider call or credential. */
public class ProjectionProductionDeviceTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static final String NAME = "sp046-production-replay.db";
    private final Gson json = new Gson();
    @Rule public final MigrationTestHelper helper = new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(), AppDatabase.class);

    private JsonObject asset(String name) throws Exception {
        try (Reader in = new InputStreamReader(InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("sp046-real-evidence/" + name + ".json"), java.nio.charset.StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(in).getAsJsonObject();
        }
    }

    @Test public void failed78MigrationRollsBackRootsAndCanReopen() throws Exception {
        context.deleteDatabase(NAME);
        var original = helper.createDatabase(NAME, 7);
        original.execSQL("INSERT INTO drafts(id,topic,createdAt) VALUES(42,'QA-before-fault',123)");
        original.close();
        AppDatabase failing = AppDatabase.builder(context, NAME)
                .addMigrations(new androidx.room.migration.Migration(7, 8) {
                    @Override public void migrate(androidx.sqlite.db.SupportSQLiteDatabase db) {
                        AppDatabase.MIGRATION_7_8.migrate(db);
                        throw new IllegalStateException("QA-injected-after-DDL");
                    }
                }).build();
        try { failing.getOpenHelper().getWritableDatabase(); fail("Injected migration must fail"); }
        catch (IllegalStateException expected) { assertTrue(expected.getMessage().contains("QA-injected")); }
        finally { failing.close(); }
        try (android.database.sqlite.SQLiteDatabase old = android.database.sqlite.SQLiteDatabase.openDatabase(
                context.getDatabasePath(NAME).getPath(), null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY)) {
            assertEquals(7, old.getVersion());
            try (Cursor c = old.rawQuery("SELECT count(*) FROM sqlite_master WHERE name='analytics_projection_commits'", null)) {
                assertTrue(c.moveToFirst()); assertEquals(0, c.getInt(0));
            }
        }
        AppDatabase reopened = AppDatabase.open(context, NAME);
        try {
            assertEquals(AppDatabase.VERSION, reopened.getOpenHelper().getWritableDatabase().getVersion());
            try (Cursor c = reopened.getOpenHelper().getReadableDatabase().query("SELECT topic FROM drafts WHERE id=42")) {
                assertTrue(c.moveToFirst()); assertEquals("QA-before-fault", c.getString(0));
            }
        } finally { reopened.close(); context.deleteDatabase(NAME); }
    }

    @Test public void realEvidenceSurvives7To8ThenProductionFactoryAndDtoReplayWithoutHttp() throws Exception {
        for (String platform : List.of("F", "I")) {
            context.deleteDatabase(NAME);
            JsonObject first = asset(platform + "2"), last = asset(platform + "3");
            CollectionAttempt a = json.fromJson(first.getAsJsonArray("attempts").get(0), CollectionAttempt.class);
            var old = helper.createDatabase(NAME, 7);
            old.execSQL("INSERT INTO drafts(id,topic,createdAt) VALUES(42,'QA-kept',123)");
            var scope = a.scope();
            old.execSQL("INSERT INTO channels(channelId,platform,accountType,externalAccountId,displayName,status,sessionId,tokenType,scopesJson,capabilitiesJson,connectionRevision,selected,credentialRef,credentialRevision,graphApiVersion) VALUES(?,?,?,?,?,'CONNECTED','QA','Bearer','[]','[]',?,0,'QA-unreadable','QA-revision','v27.0')",
                    new Object[]{scope.channelId(), scope.platform().name(), scope.account().type.name(), scope.externalAccountId(), "QA replay", scope.connectionRevision()});
            for (JsonObject report : List.of(first, last)) {
                CollectionAttempt attempt = json.fromJson(report.getAsJsonArray("attempts").get(0), CollectionAttempt.class);
                MetricSample sample = json.fromJson(report.getAsJsonArray("samples").get(0), MetricSample.class);
                Snapshot snapshot = new Snapshot(report.get("snapshotId").getAsString(), attempt.key(), scope,
                        FollowerResult.Source.API_THAT, attempt.collectionStartedAt(), sample.collectedAt(), List.of(sample));
                old.execSQL("INSERT OR IGNORE INTO metric_definitions VALUES(?,?)", new Object[]{sample.definition().definitionId(), json.toJson(sample.definition())});
                old.execSQL("INSERT INTO snapshots VALUES(?,?,?,?,?,?,?,?)", new Object[]{snapshot.snapshotId(), scope.channelId(), scope.connectionRevision(), "API_THAT", "CHANNEL", scope.channelId(), snapshot.key().collectionId(), json.toJson(snapshot)});
                old.execSQL("INSERT INTO metric_samples VALUES(?,?,?,?,?)", new Object[]{snapshot.snapshotId(), sample.definition().definitionId(), "QA-period", sample.observedAt(), json.toJson(sample)});
                old.execSQL("INSERT INTO metric_collection_attempts VALUES(?,?,?,?,?,?,?,?,?)", new Object[]{"API_THAT", scope.channelId(), scope.connectionRevision(), "CHANNEL", scope.channelId(), attempt.key().collectionId(), attempt.attemptId(), attempt.completedAt(), json.toJson(attempt)});
            }
            old.close();
            MetricDefinition definition = json.fromJson(first.getAsJsonArray("samples").get(0).getAsJsonObject().get("definition"), MetricDefinition.class);
            long start = first.getAsJsonArray("samples").get(0).getAsJsonObject().get("observedAt").getAsLong() - 1;
            long end = last.getAsJsonArray("samples").get(0).getAsJsonObject().get("observedAt").getAsLong() + 1;
            var selected = new DashboardQuery.ChannelScope(scope.platform(), scope.channelId(), scope.connectionRevision());
            var query = new DashboardQuery(List.of(selected), definition.definitionId(), start, end,
                    "Asia/Ho_Chi_Minh", new DashboardQuery.Cohort(List.of()), DashboardQuery.Grouping.TOPIC, 10);
            String projectionId = null;
            for (int pass = 0; pass < 2; pass++) {
                AppDatabase db = AppDatabase.open(context, NAME);
                AnalyticsProductionFactory.Binding binding = null;
                try {
                    assertEquals(AppDatabase.VERSION, db.getOpenHelper().getReadableDatabase().getVersion());
                    try (Cursor c = db.getOpenHelper().getReadableDatabase().query("SELECT topic FROM drafts WHERE id=42")) {
                        assertTrue(c.moveToFirst()); assertEquals("QA-kept", c.getString(0));
                    }
                    var snapshots = new RoomSnapshotDao(db, FollowerResult.Source.API_THAT, RoomSnapshotDao.PostOwnership.UNAVAILABLE);
                    assertEquals(first.get("snapshotId").getAsString(), snapshots.transaction(tx -> tx.snapshot(a.key())).snapshotId());
                    assertEquals(a, snapshots.transaction(tx -> tx.attempt(a.key(), a.attemptId())));
                    var planner = new DurableProjectionPlanner(db, FollowerResult.Source.API_THAT, ignored -> {
                        throw new AssertionError("Cached replay must not freeze/collect");
                    });
                    MetricProvider noHttp = new MetricProvider() {
                        public com.socialpilot.app.domain.contract.Cancelable read(FollowerRequest r, FollowerMetricAdapter.ResultCallback callback) { throw new AssertionError("No HTTP"); }
                        public com.socialpilot.app.domain.contract.Cancelable read(PostRequest r, PostMetricAdapter.ResultCallback callback) { throw new AssertionError("No HTTP"); }
                    };
                    var coordinator = new MetricCollectionCoordinator(snapshots, FollowerResult.Source.API_THAT, noHttp, System::currentTimeMillis, () -> false);
                    var collector = new Sp045ProjectionCollector(new FrozenMetricCollection(coordinator), planner);
                    var deps = new AnalyticsProductionFactory.Dependencies(db, snapshots, collector, List.of(definition), List.of(), Map.of(selected, definition.definitionId()), (s, m) -> null);
                    AppDatabase foreign = AppDatabase.open(context, NAME + ".foreign");
                    try {
                        var foreignStore = new RoomSnapshotDao(foreign, FollowerResult.Source.API_THAT, RoomSnapshotDao.PostOwnership.UNAVAILABLE);
                        var wrong = new AnalyticsProductionFactory.Dependencies(db, foreignStore, collector,
                                List.of(definition), List.of(), Map.of(selected, definition.definitionId()), (s, m) -> null);
                        assertEquals(AnalyticsProductionFactory.Status.DEPENDENCIES_UNAVAILABLE,
                                AnalyticsProductionFactory.bind(db, new ChannelRepository(db, null), wrong,
                                        172800000, Runnable::run, Runnable::run).status());
                    } finally { foreign.close(); context.deleteDatabase(NAME + ".foreign"); }
                    var channels = new ChannelRepository(db, null);
                    var automatic = new com.socialpilot.app.data.repository.analytics.DefaultAnalyticsProvider()
                            .onRuntime(db, channels, snapshots, coordinator);
                    binding = AnalyticsProductionFactory.bind(db, channels, automatic, 172800000, Runnable::run, Runnable::run);
                    assertEquals(AnalyticsProductionFactory.Status.READY, binding.status());
                    binding.source().prepareCached(query);
                    var batch = binding.source().readCached(query);
                    assertEquals(2, batch.samples().size());
                    for (var sample : batch.samples()) {
                        assertEquals(Long.valueOf(1), sample.value());
                        assertNull(sample.alignmentId());
                    }
                    if (pass == 0) projectionId = batch.attempt().attemptId();
                    else assertEquals(projectionId, batch.attempt().attemptId());
                    AtomicReference<DashboardData> data = new AtomicReference<>();
                    var subscription = binding.repository().observeCachedDashboard(query, data::set);
                    assertNotNull(data.get());
                    assertEquals(Long.valueOf(1), data.get().channelCards().get(0).follower().value());
                    subscription.cancel();
                } finally {
                    if (binding != null && binding.repository() != null) binding.repository().close();
                    db.close();
                }
            }
            context.deleteDatabase(NAME);
        }
    }
}
