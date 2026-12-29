package com.socialpilot.app.data.repository.analytics;

import android.content.Context;
import android.os.Looper;
import androidx.room.testing.MigrationTestHelper;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.*;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.analytics.*;
import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.repository.metrics.*;
import com.socialpilot.app.domain.analytics.AnalyticsSource.*;
import com.socialpilot.app.domain.contract.Cancelable;
import com.socialpilot.app.domain.contract.analytics.*;
import com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.*;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.*;
import static org.junit.Assert.*;

/** Replays filtered live inputs on a private QA database, never the continuous live clone.
 * Default production binding is used; any attempt to collect throws before a provider exists. */
public final class PublicShareProductionReplayDeviceTest {
    private static final String FILE = "sp046-public-share-production-replay.db";
    private static final String REPORT = "sp046-public-share-production-replay.json";
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final Gson gson = new GsonBuilder().serializeNulls().create();
    @Rule public final MigrationTestHelper helper = new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(), AppDatabase.class);
    private final AtomicInteger providerCalls = new AtomicInteger();
    private JsonObject capture;
    private List<Snapshot> capturedSnapshots;
    private List<CollectionAttempt> capturedAttempts;
    private ChannelScope scope;
    private String postId;
    private long from, through;

    private void load() throws Exception {
        Assume.assumeTrue("Private QA package required; never run against a user installation", "com.socialpilot.app.qa.sp046v8qa".equals(context.getPackageName()));
        try (Reader input = new InputStreamReader(InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("sp046-real-evidence/public-share-t1t2.json"), StandardCharsets.UTF_8)) {
            capture = JsonParser.parseReader(input).getAsJsonObject();
        }
        capturedSnapshots = new ArrayList<>(); capturedAttempts = new ArrayList<>();
        from = Long.MAX_VALUE; through = 0;
        for (var element : capture.getAsJsonArray("snapshots")) {
            Snapshot snapshot = gson.fromJson(element, Snapshot.class); capturedSnapshots.add(snapshot);
            for (var sample : snapshot.samples()) {
                from = Math.min(from, sample.observedAt() - 1); through = Math.max(through, sample.observedAt() + 1);
            }
        }
        for (var element : capture.getAsJsonArray("attempts"))
            capturedAttempts.add(gson.fromJson(element, CollectionAttempt.class));
        var first = capturedSnapshots.get(0);
        scope = new ChannelScope(first.scope().platform(), first.scope().channelId(), first.scope().connectionRevision());
        postId = first.key().subjectId();
        assertEquals(2, capturedSnapshots.size()); assertEquals(6, capturedAttempts.size());
    }
    private MetricProvider noProvider() {
        return new MetricProvider() {
            public Cancelable read(FollowerRequest r, FollowerMetricAdapter.ResultCallback callback) {
                providerCalls.incrementAndGet(); throw new AssertionError("Offline replay must never collect followers");
            }
            public Cancelable read(PostRequest r, PostMetricAdapter.ResultCallback callback) {
                providerCalls.incrementAndGet(); throw new AssertionError("Offline replay must never collect posts");
            }
        };
    }
    private AnalyticsProductionFactory.Binding bind(AppDatabase db, java.util.concurrent.Executor io,
            java.util.concurrent.Executor callbacks) {
        var channels = new ChannelRepository(db, null);
        var snapshots = new RoomSnapshotDao(db, FollowerResult.Source.API_THAT,
                new RoomPostOwnership(db, FollowerResult.Source.API_THAT));
        var coordinator = new MetricCollectionCoordinator(snapshots, FollowerResult.Source.API_THAT,
                noProvider(), System::currentTimeMillis, () -> false);
        var deps = new DefaultAnalyticsProvider().onRuntime(db, channels, snapshots, coordinator);
        var binding = AnalyticsProductionFactory.bind(db, channels, deps, 172800000, io, callbacks);
        assertEquals(AnalyticsProductionFactory.Status.READY, binding.status()); return binding;
    }
    private void seedV7() throws Exception {
        context.deleteDatabase(FILE);
        var old = helper.createDatabase(FILE, 7);
        old.execSQL("INSERT INTO drafts(id,topic,createdAt) VALUES(46,'QA-redacted-replay-sentinel',123)");
        var source = capturedSnapshots.get(0).scope();
        old.execSQL("INSERT INTO channels(channelId,platform,accountType,externalAccountId,displayName,status,sessionId,tokenType,scopesJson,capabilitiesJson,connectionRevision,selected,credentialRef,credentialRevision,graphApiVersion) VALUES(?,?,?,?,?,'CONNECTED','QA_ONLY','Bearer','[]','[]',?,0,'QA_UNREADABLE','QA_ONLY','v27.0')",
                new Object[]{source.channelId(), source.platform().name(), source.account().type.name(),
                        source.externalAccountId(), "QA redacted real-input replay", source.connectionRevision()});
        JsonObject root = capture.getAsJsonObject("post");
        old.execSQL("INSERT INTO published_posts(id,channelId,externalPostId,payload) VALUES(?,?,?,?)",
                new Object[]{postId, source.channelId(), root.get("externalPostId").getAsString(), gson.toJson(root)});
        for (var snapshot : capturedSnapshots) {
            old.execSQL("INSERT INTO snapshots VALUES(?,?,?,?,?,?,?,?)", new Object[]{snapshot.snapshotId(),
                    scope.channelId(), scope.connectionRevision(), "API_THAT", "POST", postId,
                    snapshot.key().collectionId(), gson.toJson(snapshot)});
            for (var sample : snapshot.samples()) {
                old.execSQL("INSERT OR IGNORE INTO metric_definitions VALUES(?,?)",
                        new Object[]{sample.definition().definitionId(), gson.toJson(sample.definition())});
                old.execSQL("INSERT INTO metric_samples VALUES(?,?,?,?,?)", new Object[]{snapshot.snapshotId(),
                        sample.definition().definitionId(), "NONE", sample.observedAt(), gson.toJson(sample)});
            }
        }
        for (var attempt : capturedAttempts) old.execSQL("INSERT INTO metric_collection_attempts VALUES(?,?,?,?,?,?,?,?,?)",
                new Object[]{"API_THAT", scope.channelId(), scope.connectionRevision(), "POST", postId,
                        attempt.key().collectionId(), attempt.attemptId(), attempt.completedAt(), gson.toJson(attempt)});
        old.close();
    }
    private List<Definition> selected(AnalyticsProductionFactory.Binding binding) {
        var registry = binding.registryProvider().forScopes(List.of(scope));
        List<Definition> result = new ArrayList<>();
        for (String key : List.of("REACTION_COUNT", "COMMENT_COUNT", "SHARE_COUNT")) {
            MetricDefinition d = null;
            for (var candidate : registry.definitions()) if (key.equals(candidate.metricKey())
                    && (!key.equals("COMMENT_COUNT") || candidate.definitionId().contains("TOPLEVEL"))) { d = candidate; break; }
            assertNotNull("Canonical raw definition", d);
            result.add(new Definition(d.definitionId(), key.equals("REACTION_COUNT") ? Key.REACTION
                    : key.equals("COMMENT_COUNT") ? Key.COMMENT : Key.SHARE, Kind.CUMULATIVE, Subject.POST, "COUNT", List.of()));
        }
        for (var definition : registry.derived())
            if (definition.components().get(1).contains("TOPLEVEL")) result.add(definition);
        assertEquals(5, result.size()); return result;
    }
    private DashboardQuery query(Definition d) {
        return new DashboardQuery(List.of(scope), d.id(), from, through, "Asia/Ho_Chi_Minh",
                new Cohort(List.of(postId)), Grouping.TOPIC, 10);
    }
    private void verifyRaw(AppDatabase db) {
        var store = new RoomSnapshotDao(db, FollowerResult.Source.API_THAT,
                new RoomPostOwnership(db, FollowerResult.Source.API_THAT));
        for (var expected : capturedSnapshots) {
            Snapshot actual = store.transaction(tx -> tx.snapshot(expected.key()));
            assertEquals(gson.toJson(expected), gson.toJson(actual));
        }
        for (var expected : capturedAttempts)
            assertEquals(expected, store.transaction(tx -> tx.attempt(expected.key(), expected.attemptId())));
        assertEquals(6, count(db, "metric_samples")); assertEquals(6, count(db, "metric_collection_attempts"));
        try (var c = db.getOpenHelper().getReadableDatabase().query("SELECT topic FROM drafts WHERE id=46")) {
            assertTrue(c.moveToFirst()); assertEquals("QA-redacted-replay-sentinel", c.getString(0));
        }
        assertEquals("[]", db.channels().find(scope.channelId()).capabilitiesJson);
    }
    private int count(AppDatabase db, String table) {
        try (var c = db.getOpenHelper().getReadableDatabase().query("SELECT COUNT(*) FROM " + table)) {
            assertTrue(c.moveToFirst()); return c.getInt(0);
        }
    }
    private DashboardData consume(AnalyticsProductionFactory.Binding binding, DashboardQuery query) {
        var value = new AtomicReference<DashboardData>();
        var subscription = binding.repository().observeCachedDashboard(query, data -> {
            assertNotEquals(Looper.getMainLooper(), Looper.myLooper()); value.set(data);
        });
        try { assertNotNull(value.get()); assertEquals(query, value.get().query()); return value.get(); }
        finally { subscription.cancel(); }
    }
    private CalculatedValue selectedValue(DashboardData data) {
        for (var value : data.postMetrics().get(0).calculated())
            if (value.definitionId().equals(data.query().metricDefinitionId())) return value;
        throw new AssertionError("Selected metric missing");
    }
    private JsonObject replay(AppDatabase db, AnalyticsProductionFactory.Binding binding, boolean resume) throws Exception {
        var prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        JsonObject cases = new JsonObject(); Set<String> uuid = new HashSet<>();
        int commitsBefore = count(db, "analytics_projection_commits");
        for (var definition : selected(binding)) {
            var q = query(definition); binding.source().prepareCached(q);
            var batch = binding.source().readCached(q); String commit = batch.attempt().attemptId();
            UUID.fromString(commit); assertTrue(uuid.add(commit));
            for (var s : batch.samples()) { assertNull(s.alignmentId()); assertEquals(EvidenceSource.API_THAT, s.provenance().source()); }
            int expectedSamples = definition.components().isEmpty() ? 2 : 6;
            assertEquals(expectedSamples, batch.samples().size());
            var data = consume(binding, q); assertEquals(EvidenceSource.API_THAT, data.source());
            assertEquals(1, data.postMetrics().size());
            var value = selectedValue(data);
            if (definition.components().isEmpty()) {
                assertEquals(Long.valueOf(0), value.value());
                MetricReading raw = null;
                for (var reading : data.postMetrics().get(0).readings()) if (reading.definitionId().equals(definition.id())) raw = reading;
                assertNotNull(raw);
                assertEquals(Long.valueOf(definition.key() == Key.SHARE ? 1 : 0), raw.value());
                assertEquals(com.socialpilot.app.domain.analytics.AnalyticsCalculator.freshness(raw.collectedAt(), System.currentTimeMillis(), 172800000).isStale(), raw.freshness().isStale());
            } else {
                assertNull(value.value()); assertEquals(definition.key() == Key.ENGAGEMENT
                        ? CalculationReason.INCOMPATIBLE_PERIOD : CalculationReason.INCOMPATIBLE_DEFINITION, value.reason());
            }
            String batchJson = gson.toJson(batch), dtoJson = stableDto(data);
            if (resume) {
                assertEquals(prefs.getString("commit-" + definition.id(), null), commit);
                assertEquals(prefs.getString("batch-" + definition.id(), null), batchJson);
                assertEquals(prefs.getString("dto-" + definition.id(), null), dtoJson);
            } else assertTrue(prefs.edit().putString("commit-" + definition.id(), commit)
                    .putString("batch-" + definition.id(), batchJson).putString("dto-" + definition.id(), dtoJson).commit());
            JsonObject row = new JsonObject(); row.addProperty("projectionCommitId", commit);
            row.addProperty("sampleCount", batch.samples().size()); row.add("dto", gson.toJsonTree(data));
            cases.add(definition.key().name(), row);
            int commits = count(db, "analytics_projection_commits"); binding.source().prepareCached(q);
            assertEquals(batchJson, gson.toJson(binding.source().readCached(q)));
            assertEquals(commits, count(db, "analytics_projection_commits"));
        }
        assertEquals(resume ? commitsBefore : commitsBefore + 5, count(db, "analytics_projection_commits"));
        assertEquals(0, providerCalls.get()); return cases;
    }
    private String stableDto(DashboardData data) {
        JsonElement tree = gson.toJsonTree(data); clearFreshnessFlag(tree); return gson.toJson(tree);
    }
    // Freshness is recomputed at read time, not persisted input identity. Verify it separately.
    private void clearFreshnessFlag(JsonElement element) {
        if (element.isJsonObject()) {
            var object = element.getAsJsonObject();
            if (object.has("isStale")) object.add("isStale", JsonNull.INSTANCE);
            for (var entry : object.entrySet()) clearFreshnessFlag(entry.getValue());
        } else if (element.isJsonArray()) for (var child : element.getAsJsonArray()) clearFreshnessFlag(child);
    }
    private void drain(Queue<Runnable> queue) {
        int safety = 0; while (!queue.isEmpty()) { assertTrue(++safety < 1000); queue.remove().run(); }
    }
    private void consumerGuards(AppDatabase db) {
        Queue<Runnable> io = new ArrayDeque<>(), callbacks = new ArrayDeque<>();
        var binding = bind(db, io::add, callbacks::add);
        try {
            Definition share = null;
            for (var definition : selected(binding)) if (definition.key() == Key.SHARE) share = definition;
            assertNotNull(share);
            var q = query(share); AtomicInteger called = new AtomicInteger();
            var cancelled = binding.repository().observeCachedDashboard(q, value -> called.incrementAndGet());
            cancelled.cancel(); drain(io); drain(callbacks); assertEquals(0, called.get());
            List<DashboardQuery> delivered = new ArrayList<>();
            var a = binding.repository().observeCachedDashboard(q, value -> delivered.add(value.query()));
            var q2 = new DashboardQuery(q.scopes(), q.metricDefinitionId(), q.requestedStart(), q.requestedEnd(),
                    "UTC", q.cohort(), Grouping.FORMAT, 1);
            var b = binding.repository().observeCachedDashboard(q2, value -> delivered.add(value.query()));
            drain(io); drain(callbacks); assertTrue(delivered.contains(q)); assertTrue(delivered.contains(q2));
            a.cancel(); b.cancel();
            var wrong = new DashboardQuery(q.scopes(), q.metricDefinitionId(), q.requestedStart(), q.requestedEnd(),
                    q.zoneId(), new Cohort(List.of("QA_NON_EXISTENT_LOCAL_ROOT")), Grouping.TOPIC, 10);
            var result = new AtomicReference<DashboardData>();
            var sub = binding.repository().observeCachedDashboard(wrong, result::set);
            drain(io); drain(callbacks); assertNotNull(result.get()); assertTrue(result.get().postMetrics().isEmpty()); sub.cancel();
            var stale = binding.repository().observeCachedDashboard(q, value -> called.incrementAndGet());
            drain(io); var row = db.channels().find(scope.channelId()); row.connectionRevision = 2; db.channels().save(row);
            drain(callbacks); assertEquals(0, called.get()); stale.cancel();
            row.connectionRevision = 1; db.channels().save(row);
            var closed = binding.repository().observeCachedDashboard(q, value -> called.incrementAndGet());
            binding.repository().close(); drain(io); drain(callbacks); assertEquals(0, called.get()); closed.cancel();
            assertEquals(0, providerCalls.get());
        } finally { binding.repository().close(); }
    }
    @Test public void realCaptureThroughDefaultBindingAndRestart() throws Exception {
        load(); String phase = InstrumentationRegistry.getArguments().getString("sp046ReplayPhase", "ROUNDTRIP");
        assertTrue(List.of("ROUNDTRIP", "SEED", "RESUME", "GUARDS").contains(phase));
        if (phase.equals("ROUNDTRIP") || phase.equals("SEED")) seedV7();
        AppDatabase db = AppDatabase.open(context, FILE);
        JsonObject report = new JsonObject(); report.addProperty("phase", phase); report.addProperty("pid", android.os.Process.myPid());
        report.addProperty("package", context.getPackageName()); report.addProperty("kind", "REDACTED_REAL_INPUT_REPLAY_PRIVATE_QA_DB_NOT_LIVE_COLLECTION");
        AnalyticsProductionFactory.Binding binding = null;
        try {
            assertEquals(AppDatabase.VERSION, db.getOpenHelper().getReadableDatabase().getVersion()); verifyRaw(db);
            if (phase.equals("GUARDS")) { consumerGuards(db); report.addProperty("consumerGuards", "PASS_CANCEL_FILTER_SCOPE_REVISION_AND_CLOSE"); }
            else {
                binding = bind(db, Runnable::run, Runnable::run);
                var cases = replay(db, binding, phase.equals("RESUME")); report.add("cases", cases);
                var prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
                if (phase.equals("RESUME")) assertNotEquals(prefs.getInt("seedPid", 0), android.os.Process.myPid());
                else assertTrue(prefs.edit().putInt("seedPid", android.os.Process.myPid()).commit());
            }
            verifyRaw(db); assertEquals(0, providerCalls.get()); assertTrue(db.analyticsExecutions().all().isEmpty());
            report.addProperty("newProviderOperations", 0); report.addProperty("databaseVersion", 8);
            report.addProperty("source", "API_THAT_CAPTURE_REPLAY_NOT_NEW_PROVIDER_EVIDENCE");
            report.addProperty("rawSnapshots", 2); report.addProperty("rawSamples", 6); report.addProperty("rawAttempts", 6);
            report.addProperty("projectionCommits", count(db, "analytics_projection_commits")); report.addProperty("alignmentEvidence", "NULL_UNVERIFIED");
            report.addProperty("humanConsumerAck", false); report.addProperty("status", "PASS");
        } finally {
            if (binding != null) binding.repository().close(); db.close();
            try (Writer out = new OutputStreamWriter(new FileOutputStream(new File(context.getFilesDir(), REPORT)), StandardCharsets.UTF_8)) { out.write(gson.toJson(report)); }
            if (phase.equals("ROUNDTRIP") || phase.equals("GUARDS")) context.deleteDatabase(FILE);
        }
    }
}
