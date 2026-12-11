package com.socialpilot.app.data.repository.analytics;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.Gson;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.local.*;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.publishedpost.*;
import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.repository.metrics.*;
import com.socialpilot.app.domain.contract.Cancelable;
import com.socialpilot.app.domain.contract.analytics.*;
import com.socialpilot.app.domain.contract.social.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.*;
import static org.junit.Assert.*;

/** Private QA DB, synthetic provider callbacks only; no transport or credential is installed. */
public class DefaultAnalyticsBindingDeviceTest {
    private static final String FILE = "sp046-default-binding-tests.db";
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private AppDatabase db;
    private ChannelRepository channels;
    private RoomSnapshotDao snapshots;
    private MetricCollectionCoordinator coordinator;
    private AnalyticsProductionFactory.Dependencies dependencies;
    private AnalyticsProductionFactory.Binding binding;
    private int calls;

    @Before public void open() {
        context.deleteDatabase(FILE);
        db = AppDatabase.open(context, FILE);
        channels = new ChannelRepository(db, null);
        snapshots = new RoomSnapshotDao(db, FollowerResult.Source.API_THAT,
                new RoomPostOwnership(db, FollowerResult.Source.API_THAT));
        MetricProvider synthetic = new MetricProvider() {
            public Cancelable read(FollowerRequest request, FollowerMetricAdapter.ResultCallback callback) {
                assertFalse(db.inTransaction());
                assertFalse(db.analyticsExecutions().all().isEmpty());
                calls++;
                callback.complete(ProjectionFollowerFixture.syntheticApi(request, 11, System.currentTimeMillis()));
                return () -> {};
            }
            public Cancelable read(PostRequest request, PostMetricAdapter.ResultCallback callback) {
                throw new AssertionError("No POST collection in these tests");
            }
        };
        coordinator = new MetricCollectionCoordinator(snapshots, FollowerResult.Source.API_THAT,
                synthetic, System::currentTimeMillis, () -> true);
        dependencies = new DefaultAnalyticsProvider().onRuntime(db, channels, snapshots, coordinator);
    }
    @After public void close() {
        if (binding != null && binding.repository() != null) binding.repository().close();
        db.close(); context.deleteDatabase(FILE);
    }
    private void bind(Executor callbacks) {
        binding = AnalyticsProductionFactory.bind(db, channels, dependencies, 172800000,
                Runnable::run, callbacks);
        assertEquals(AnalyticsProductionFactory.Status.READY, binding.status());
    }
    private ChannelEntity channel(String id, String platform, long revision, String version) {
        ChannelEntity row = new ChannelEntity(); row.channelId = id; row.platform = platform;
        row.accountType = "FACEBOOK".equals(platform) ? "PAGE" : "PROFESSIONAL";
        row.externalAccountId = "QA-external-" + id; row.displayName = "QA synthetic";
        row.status = "CONNECTED"; row.connectionRevision = revision; row.graphApiVersion = version;
        row.credentialRef = "QA-unreadable"; row.credentialRevision = "QA-only";
        db.channels().save(row); return row;
    }
    private MetricDefinition follower(ChannelEntity row) {
        return SnapshotReading.expectedDefinitions(new FollowerRequest(
                "FACEBOOK".equals(row.platform) ? FollowerRequest.Account.FACEBOOK_PAGE : FollowerRequest.Account.INSTAGRAM_PROFESSIONAL,
                row.channelId, row.connectionRevision, row.externalAccountId, row.graphApiVersion, "registry")).get(0);
    }
    private DashboardQuery query(ChannelEntity row, String definition, List<String> cohort) {
        long now = System.currentTimeMillis();
        return new DashboardQuery(List.of(new DashboardQuery.ChannelScope(Platform.valueOf(row.platform), row.channelId, row.connectionRevision)),
                definition, now - 60000, now + 60000, "Asia/Ho_Chi_Minh", new DashboardQuery.Cohort(cohort), DashboardQuery.Grouping.TOPIC, 10);
    }
    private DefaultAnalyticsProvider.Catalog catalog() { return (DefaultAnalyticsProvider.Catalog) dependencies.registryProvider(); }

    @Test public void normalApplicationUsesReadyDefaultBinding() {
        var app = (SocialPilotApplication) context.getApplicationContext();
        assertEquals(AnalyticsProductionFactory.Status.READY, app.container().analytics.status());
        assertNotNull(app.container().analytics.repository());
        assertNotNull(app.container().analytics.source());
        assertNotNull(app.container().analytics.registryProvider());
        assertEquals(0, calls);
    }

    @Test public void defaultProviderAndFactoryOnMainThreadDoNotOpenRoomOrCollect() {
        assertFalse(db.isOpen());
        Queue<Runnable> io = new ArrayDeque<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            binding = AnalyticsProductionFactory.bind(db, channels, dependencies, 172800000,
                    io::add, Runnable::run);
            assertEquals(AnalyticsProductionFactory.Status.READY, binding.status());
        });
        assertFalse(db.isOpen()); assertEquals(0, calls);
        while (!io.isEmpty()) io.remove().run();
        assertEquals(0, calls);
    }

    @Test public void channelsConnectedAfterBindingAppearWithoutRecreatingProvider() throws Exception {
        bind(Runnable::run);
        for (String platform : List.of("FACEBOOK", "INSTAGRAM")) {
            ChannelEntity row = channel(platform, platform, 1, "v27.0");
            var query = query(row, follower(row).definitionId(), List.of());
            var discovered = binding.registryProvider().forScopes(query.scopes());
            assertEquals(follower(row).definitionId(), discovered.followers().get(query.scopes().get(0)));
            assertEquals("FACEBOOK".equals(platform) ? 4 : 0, discovered.derived().size());
            binding.source().prepareCached(query);
            var batch = binding.source().readCached(query);
            assertEquals(1, batch.channels().size()); assertTrue(batch.samples().isEmpty());
            assertEquals("[]", db.channels().find(row.channelId).capabilitiesJson);
        }
        assertEquals(0, calls); assertTrue(db.analyticsExecutions().all().isEmpty());
    }

    @Test public void onlyExplicitRefreshCollectsAndDoesNotGrantCapability() throws Exception {
        ChannelEntity row = channel("A", "FACEBOOK", 1, "v27.0"); bind(Runnable::run);
        var query = query(row, follower(row).definitionId(), List.of());
        AtomicReference<DashboardData> data = new AtomicReference<>();
        var observe = binding.repository().observeCachedDashboard(query, data::set);
        assertEquals(0, calls);
        AtomicReference<AnalyticsRepository.RefreshResult> refreshed = new AtomicReference<>();
        binding.repository().refresh(query, refreshed::set);
        assertEquals(1, calls); assertNotNull(refreshed.get());
        assertEquals(AnalyticsRepository.RefreshOutcome.SUCCESS, refreshed.get().outcome());
        assertEquals(Long.valueOf(11), data.get().channelCards().get(0).follower().value());
        assertEquals("[]", db.channels().find("A").capabilitiesJson);
        observe.cancel();
    }

    @Test public void realMetricProviderWithUnreadableCredentialCannotSendHttpOrProduceZero() {
        ChannelEntity row = channel("A", "FACEBOOK", 1, "v27.0");
        AtomicInteger transports = new AtomicInteger();
        var blocked = new okhttp3.OkHttpClient.Builder().addInterceptor(chain -> {
            transports.incrementAndGet(); throw new java.io.IOException("QA transport prohibited");
        }).build();
        var posts = PublishedPostRepository.forProduction(new CommentRoomStore(db).posts);
        var access = new ChannelMetricProvider(channels, posts, blocked);
        coordinator = new MetricCollectionCoordinator(snapshots, FollowerResult.Source.API_THAT,
                access, System::currentTimeMillis, () -> true, access::afterCommit);
        dependencies = new DefaultAnalyticsProvider().onRuntime(db, channels, snapshots, coordinator);
        bind(Runnable::run);
        AtomicReference<AnalyticsRepository.RefreshResult> terminal = new AtomicReference<>();
        AtomicReference<DashboardData> data = new AtomicReference<>();
        var query = query(row, follower(row).definitionId(), List.of());
        var subscription = binding.repository().observeCachedDashboard(query, data::set);
        binding.repository().refresh(query, terminal::set);
        if (terminal.get() != null) assertNotEquals(AnalyticsRepository.RefreshOutcome.SUCCESS, terminal.get().outcome());
        else assertNotEquals("CONNECTED", db.channels().find("A").status); // Auth invalidation suppresses a stale-scope callback.
        assertEquals(0, transports.get());
        if (!data.get().channelCards().isEmpty()) assertNull(data.get().channelCards().get(0).follower().value());
        assertFalse(db.channels().find("A").capabilitiesJson.contains("\"AVAILABLE\""));
        subscription.cancel(); blocked.dispatcher().executorService().shutdownNow(); blocked.connectionPool().evictAll();
    }

    @Test public void revisionAndVersionChangesRejectStaleOrUnknownCollectionBeforeProvider() {
        ChannelEntity row = channel("A", "FACEBOOK", 1, "v27.0");
        var old = query(row, follower(row).definitionId(), List.of());
        row.connectionRevision = 2; row.graphApiVersion = "v28.0"; db.channels().save(row);
        assertThrows(IllegalStateException.class, () -> db.runInTransaction(() -> catalog().freeze(old)));
        var current = query(row, follower(row).definitionId(), List.of());
        var request = db.runInTransaction(() -> catalog().freeze(current));
        assertEquals("v28.0", request.jobs().get(0).apiVersion());
        assertEquals(2, request.jobs().get(0).scope().connectionRevision());
        var unknown = query(row, "unreviewed-derived-engagement", List.of());
        assertThrows(IllegalStateException.class, () -> db.runInTransaction(() -> catalog().freeze(unknown)));
        var reaction = SnapshotReading.expectedDefinitions(new PostRequest(FollowerRequest.Account.FACEBOOK_PAGE,
                row.channelId, row.connectionRevision, row.externalAccountId, "QA-post", row.graphApiVersion,
                "QA", PostRequest.Query.FB_REACTIONS, null)).get(0);
        var retained = new MetricDefinition("QA-history-only-components", "REACTION_COUNT", "COUNT", "POST", "CUMULATIVE",
                "TOTAL", "QA-only", null, null, false, List.of(reaction.definitionId()));
        SnapshotRows.Definition stored = new SnapshotRows.Definition(); stored.definitionId = retained.definitionId();
        stored.payload = new Gson().toJson(retained); db.snapshotQueries().insertDefinition(stored);
        assertThrows(IllegalStateException.class, () -> db.runInTransaction(() -> catalog().freeze(query(row, retained.definitionId(), List.of()))));
        assertEquals(0, calls); assertTrue(db.analyticsExecutions().all().isEmpty());
    }

    @Test public void frozenCohortResolvesOwnedIdsAndChunksWithoutDuplicatingFollower() {
        ChannelEntity row = channel("A", "FACEBOOK", 1, "v27.0");
        var scope = new PublishedPostScope(Platform.FACEBOOK, AccountType.PAGE, "A", 1, row.externalAccountId);
        var posts = PublishedPostRepository.forProduction(new CommentRoomStore(db).posts);
        List<String> localIds = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            String external = "QA-post-" + i;
            var result = posts.upsert(new PublishedPostInput(scope, external,
                    new PublishedPostInput.Ownership(scope, external, "QA-only-owner"), "QA", null,
                    150L, null, 200, PublishedPostInput.Source.API_THAT, "QA-only"));
            assertEquals(PublishedPostRepository.Status.COMMITTED, result.status);
            localIds.add(result.entries.get(0).post.id);
        }
        localIds.add("missing-local-root");
        var definition = SnapshotReading.expectedDefinitions(new PostRequest(FollowerRequest.Account.FACEBOOK_PAGE,
                "A", 1, row.externalAccountId, "QA-post-0", "v27.0", "registry", PostRequest.Query.FB_REACTIONS, null)).get(0);
        var request = db.runInTransaction(() -> catalog().freeze(query(row, definition.definitionId(), localIds)));
        assertEquals(2, request.jobs().size());
        int followerJobs = 0; Set<String> externalIds = new HashSet<>();
        for (MetricJob job : request.jobs()) {
            if (job.follower()) followerJobs++;
            assertTrue(job.posts().size() + (job.follower() ? 1 : 0) <= MetricJob.MAX_TARGETS);
            for (var post : job.posts()) { assertEquals(PostRequest.Query.FB_REACTIONS, post.query()); assertTrue(externalIds.add(post.postId())); }
        }
        assertEquals(1, followerJobs); assertEquals(9, externalIds.size()); assertEquals(0, calls);
    }

    @Test public void registryConflictAndMissingAlignmentCannotPromoteMetrics() {
        ChannelEntity row = channel("A", "FACEBOOK", 1, "v27.0");
        MetricDefinition canonical = follower(row);
        var poisoned = new MetricDefinition(canonical.definitionId(), canonical.metricKey(), "PERCENT", canonical.entityType(),
                canonical.measurementKind(), canonical.aggregation(), canonical.providerMetricName(), null, null, false, List.of());
        SnapshotRows.Definition stored = new SnapshotRows.Definition(); stored.definitionId = canonical.definitionId(); stored.payload = new Gson().toJson(poisoned);
        db.snapshotQueries().insertDefinition(stored);
        var query = query(row, canonical.definitionId(), List.of());
        assertThrows(IllegalStateException.class, () -> db.runInTransaction(() -> catalog().forQuery(query)));
        assertNull(DefaultAnalyticsProvider.UNVERIFIED_ALIGNMENT.reviewedEvidence(null, null));
        assertEquals("[]", db.channels().find("A").capabilitiesJson); assertEquals(0, calls);
    }

    @Test public void queuedCallbacksAreDroppedAfterDisconnectOrCancel() {
        ChannelEntity row = channel("A", "FACEBOOK", 1, "v27.0");
        Queue<Runnable> queue = new ConcurrentLinkedQueue<>(); bind(queue::add);
        AtomicInteger emitted = new AtomicInteger();
        var watch = binding.repository().observeCachedDashboard(query(row, follower(row).definitionId(), List.of()), data -> emitted.incrementAndGet());
        row.status = "DISCONNECTED"; db.channels().save(row);
        for (Runnable task; (task = queue.poll()) != null; ) task.run();
        assertEquals(0, emitted.get()); watch.cancel();
        row.status = "CONNECTED"; db.channels().save(row);
        var cancelled = binding.repository().observeCachedDashboard(query(row, follower(row).definitionId(), List.of()), data -> emitted.incrementAndGet());
        cancelled.cancel();
        for (Runnable task; (task = queue.poll()) != null; ) task.run();
        assertEquals(0, emitted.get()); assertEquals(0, calls);
    }

    private String root(ChannelEntity row, String external) {
        var scope = new PublishedPostScope(Platform.FACEBOOK, AccountType.PAGE, row.channelId,
                row.connectionRevision, row.externalAccountId);
        var result = PublishedPostRepository.forProduction(new CommentRoomStore(db).posts).upsert(new PublishedPostInput(
                scope, external, new PublishedPostInput.Ownership(scope, external, "QA-only-owner"), "QA", null,
                50L, null, 50, PublishedPostInput.Source.API_THAT, "QA-only"));
        assertEquals(PublishedPostRepository.Status.COMMITTED, result.status);
        return result.entries.get(0).post.id;
    }
    private com.socialpilot.app.domain.analytics.AnalyticsSource.Definition formula(ChannelEntity row, boolean rate) {
        var scopes = List.of(new DashboardQuery.ChannelScope(Platform.FACEBOOK, row.channelId, row.connectionRevision));
        for (var d : dependencies.registryProvider().forScopes(scopes).derived())
            if (d.key().name().equals(rate ? "ENGAGEMENT_RATE" : "ENGAGEMENT")
                    && d.components().get(1).contains("FB_COMMENTS_TOPLEVEL")) return d;
        throw new AssertionError("Formula not discovered");
    }
    private com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.CalculatedValue calculated(DashboardData data, String id) {
        for (var value : data.postMetrics().get(0).calculated()) if (value.definitionId().equals(id)) return value;
        throw new AssertionError("Missing calculated metric");
    }
    private DashboardQuery historical(ChannelEntity row, String definition, String localId) {
        return new DashboardQuery(List.of(new DashboardQuery.ChannelScope(Platform.FACEBOOK, row.channelId, row.connectionRevision)),
                definition, 100, 300, "Asia/Ho_Chi_Minh", new DashboardQuery.Cohort(List.of(localId)), DashboardQuery.Grouping.TOPIC, 10);
    }
    @Test public void engagementPlanPinsThreeExactOperationsAndChunksTheWholeCohort() {
        ChannelEntity row = channel("A", "FACEBOOK", 1, "v27.0");
        List<String> roots = new ArrayList<>(); for (int i = 0; i < 9; i++) roots.add(root(row, "QA-derived-" + i));
        var query = query(row, formula(row, false).id(), roots);
        var planner = ((com.socialpilot.app.data.local.analytics.Sp045ProjectionCollector) dependencies.collector()).planner();
        var plan = planner.prepare(query);
        assertNotNull(db.analyticsExecutions().byId(plan.commitId()));
        assertEquals(plan.request(), planner.restore(query, plan.commitId()).request());
        assertEquals(5, plan.request().jobs().size());
        Set<String> targets = new HashSet<>(); Map<String, String> collections = new HashMap<>(); int followers = 0;
        for (var job : plan.request().jobs()) {
            if (job.follower()) followers++;
            assertTrue(job.posts().size() + (job.follower() ? 1 : 0) <= MetricJob.MAX_TARGETS);
            for (var target : job.posts()) {
                assertTrue(List.of(PostRequest.Query.FB_REACTIONS, PostRequest.Query.FB_COMMENTS_TOPLEVEL, PostRequest.Query.FB_SHARES).contains(target.query()));
                assertTrue(targets.add(target.postId() + ":" + target.query()));
                String previous = collections.get(target.postId());
                if (previous == null) collections.put(target.postId(), job.collectionId());
                else assertEquals(previous, job.collectionId());
            }
        }
        assertEquals(27, targets.size()); assertEquals(1, followers); assertEquals(0, calls);
        assertEquals("[]", db.channels().find("A").capabilitiesJson);
    }
    @Test public void unverifiedRateIsReadableAsAGapButCannotStartAnyCollection() throws Exception {
        ChannelEntity row = channel("A", "FACEBOOK", 1, "v27.0"); String local = root(row, "QA-rate");
        var formula = formula(row, true); assertEquals(com.socialpilot.app.domain.analytics.AnalyticsSource.Kind.UNVERIFIED, formula.kind());
        var query = historical(row, formula.id(), local); bind(Runnable::run);
        AtomicReference<DashboardData> data = new AtomicReference<>(); var watch = binding.repository().observeCachedDashboard(query, data::set);
        var calculated = calculated(data.get(), formula.id());
        assertNull(calculated.value()); assertEquals(com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.CalculationReason.INCOMPATIBLE_DEFINITION, calculated.reason());
        assertThrows(IllegalStateException.class, () -> ((com.socialpilot.app.data.local.analytics.Sp045ProjectionCollector) dependencies.collector()).planner().prepare(query));
        assertTrue(db.analyticsExecutions().all().isEmpty()); assertEquals(0, calls);
        assertEquals("[]", db.channels().find("A").capabilitiesJson); watch.cancel();
    }
    @Test public void cachedEngagementKeepsNullAlignmentAndExactInputsAcrossDatabaseReopen() throws Exception {
        ChannelEntity row = channel("A", "FACEBOOK", 1, "v27.0"); String local = root(row, "QA-engagement");
        for (long at : List.of(100L, 300L)) {
            List<SnapshotReading> readings = new ArrayList<>();
            for (var operation : List.of(PostRequest.Query.FB_REACTIONS, PostRequest.Query.FB_COMMENTS_TOPLEVEL, PostRequest.Query.FB_SHARES)) {
                var request = new PostRequest(FollowerRequest.Account.FACEBOOK_PAGE, "A", 1, row.externalAccountId,
                        "QA-engagement", "v27.0", "QA-collection-" + at, operation, null);
                readings.add(SnapshotReading.from(request, ProjectionFollowerFixture.syntheticPostApi(request, at == 100 ? 2 : 5, at)));
            }
            SnapshotWriter.production(snapshots).write("QA-attempt-" + at, at, at, readings);
        }
        var query = historical(row, formula(row, false).id(), local); bind(Runnable::run);
        binding.source().prepareCached(query); var before = binding.source().readCached(query);
        assertEquals(6, before.samples().size()); for (var sample : before.samples()) assertNull(sample.alignmentId());
        AtomicReference<DashboardData> data = new AtomicReference<>(); var watch = binding.repository().observeCachedDashboard(query, data::set);
        var calculated = calculated(data.get(), query.metricDefinitionId());
        assertNull(calculated.value()); assertEquals(com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.CalculationReason.INCOMPATIBLE_PERIOD, calculated.reason());
        assertEquals(6, calculated.provenance().size()); watch.cancel(); binding.repository().close(); db.close();
        db = AppDatabase.open(context, FILE); channels = new ChannelRepository(db, null);
        snapshots = new RoomSnapshotDao(db, FollowerResult.Source.API_THAT, new RoomPostOwnership(db, FollowerResult.Source.API_THAT));
        MetricProvider prohibited = new MetricProvider() {
            public Cancelable read(FollowerRequest r, FollowerMetricAdapter.ResultCallback c) { throw new AssertionError("Offline reopen"); }
            public Cancelable read(PostRequest r, PostMetricAdapter.ResultCallback c) { throw new AssertionError("Offline reopen"); }
        };
        coordinator = new MetricCollectionCoordinator(snapshots, FollowerResult.Source.API_THAT, prohibited, System::currentTimeMillis, () -> false);
        dependencies = new DefaultAnalyticsProvider().onRuntime(db, channels, snapshots, coordinator); bind(Runnable::run);
        var after = binding.source().readCached(query);
        assertEquals(before.attempt().attemptId(), after.attempt().attemptId()); assertEquals(before.samples(), after.samples());
        assertEquals("[]", db.channels().find("A").capabilitiesJson); assertEquals(0, calls);
    }
    @Test public void explicitSyntheticEngagementRefreshUsesPinnedComponentsWithoutInventingAlignment() {
        ChannelEntity row = channel("A", "FACEBOOK", 1, "v27.0"); String local = root(row, "QA-refresh");
        AtomicLong at = new AtomicLong(); List<PostRequest.Query> operations = new ArrayList<>();
        MetricProvider synthetic = new MetricProvider() {
            public Cancelable read(FollowerRequest r, FollowerMetricAdapter.ResultCallback c) {
                assertFalse(db.inTransaction()); assertFalse(db.analyticsExecutions().all().isEmpty()); calls++;
                at.set(System.currentTimeMillis());
                c.complete(ProjectionFollowerFixture.syntheticApi(r, 11, at.get())); return () -> {};
            }
            public Cancelable read(PostRequest r, PostMetricAdapter.ResultCallback c) {
                assertFalse(db.inTransaction()); assertFalse(db.analyticsExecutions().all().isEmpty()); calls++; operations.add(r.query);
                c.complete(ProjectionFollowerFixture.syntheticPostApi(r, calls, at.get())); return () -> {};
            }
        };
        coordinator = new MetricCollectionCoordinator(snapshots, FollowerResult.Source.API_THAT, synthetic, System::currentTimeMillis, () -> true);
        dependencies = new DefaultAnalyticsProvider().onRuntime(db, channels, snapshots, coordinator);
        var query = query(row, formula(row, false).id(), List.of(local)); bind(Runnable::run);
        AtomicReference<DashboardData> data = new AtomicReference<>(); var watch = binding.repository().observeCachedDashboard(query, data::set);
        for (int i = 0; i < 2; i++) {
            AtomicReference<AnalyticsRepository.RefreshResult> terminal = new AtomicReference<>();
            binding.repository().refresh(query, terminal::set);
            assertNotNull(terminal.get()); assertEquals(AnalyticsRepository.RefreshOutcome.SUCCESS, terminal.get().outcome());
        }
        assertEquals(8, calls); assertEquals(6, operations.size());
        for (var operation : List.of(PostRequest.Query.FB_REACTIONS, PostRequest.Query.FB_COMMENTS_TOPLEVEL, PostRequest.Query.FB_SHARES))
            assertEquals(2, Collections.frequency(operations, operation));
        var value = calculated(data.get(), query.metricDefinitionId());
        assertNull(value.value()); assertEquals(com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.CalculationReason.INCOMPATIBLE_PERIOD, value.reason());
        assertEquals("[]", db.channels().find("A").capabilitiesJson); watch.cancel();
    }
}
