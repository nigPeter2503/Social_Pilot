package com.socialpilot.app.data.repository.metrics;

import android.content.Context;
import com.socialpilot.app.data.local.AppDatabase;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.secret.*;
import com.socialpilot.app.domain.contract.social.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.*;
import org.junit.*;
import static org.junit.Assert.*;

/** FAKE transport through production binding/AppDatabase v7. No Meta request, no live evidence. */
public class ChannelMetricBindingDeviceTest {
    @Test public void initialProbeOpensOnlyAfterResponseAndDoesNotCollectSample() throws Exception {
        var done=new CountDownLatch(1);var result=new java.util.concurrent.atomic.AtomicBoolean();
        assertNotNull(provider.verifyInitialFollower(scope,value->{result.set(value.verified());done.countDown();}));
        assertTrue(done.await(10,TimeUnit.SECONDS));assertTrue(result.get());assertEquals(1,calls.get());
        assertEquals("v27.0",provider.collectionVersion(scope,true,List.of()));
        assertTrue(store.read(scope,FollowerResult.Source.API_THAT,0,Long.MAX_VALUE).lastGood().isEmpty());
        assertNull(provider.verifyInitialFollower(scope,value->fail("no repeated startup probe")));
    }
    @Test public void initialFailureSurvivesDatabaseReopenAndDoesNotRepeat() throws Exception {
        responseCode=403;body="{\"error\":{\"code\":10}}";
        var done=new CountDownLatch(1);
        assertNotNull(provider.verifyInitialFollower(scope,value->{assertFalse(value.verified());done.countDown();}));
        assertTrue(done.await(10,TimeUnit.SECONDS));assertEquals(1,calls.get());
        database.close();database=AppDatabase.open(InstrumentationRegistry.getInstrumentation().getTargetContext(),"sp045-binding-production.db");
        channels=new ChannelRepository(database,secrets);
        var reopened=new ChannelMetricProvider(channels);
        assertEquals("SP046_INITIAL_PROBE_FAILED",channels.find(scope.channelId()).capability(SocialOperation.READ_FOLLOWER_COUNT).reasonCode);
        assertNull(reopened.verifyInitialFollower(scope,value->fail("durable failure must not auto retry")));
        assertNull(reopened.collectionVersion(scope,true,List.of()));assertEquals(1,calls.get());
    }
    @Test public void missingInsightsScopeCannotStartInitialProbe() {
        var row=database.channels().find(scope.channelId());row.scopesJson="[\"instagram_basic\"]";database.channels().save(row);
        assertNull(provider.verifyInitialFollower(scope,value->fail("missing scope")));assertEquals(0,calls.get());
    }
    @Test public void grantReplacementRejectsInitialProbeLateCompletion() throws Exception {
        initialProbeRace(false);
    }
    @Test public void cancelLeavesDurablePendingWithoutCallbackOrRetry() throws Exception {
        initialProbeRace(true);
    }
    private void initialProbeRace(boolean cancel) throws Exception {
        var entered=new CountDownLatch(1);var release=new CountDownLatch(1);var done=new CountDownLatch(1);
        var executor=Executors.newSingleThreadExecutor();var deliveries=new AtomicInteger();
        var client=new OkHttpClient.Builder().dispatcher(new Dispatcher(executor)).addInterceptor(chain->{
            entered.countDown();try{if(!release.await(10,TimeUnit.SECONDS))throw new java.io.IOException("fixture timeout");}
            catch(InterruptedException e){Thread.currentThread().interrupt();throw new java.io.IOException("fixture interrupted");}
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("MO_PHONG")
                    .body(ResponseBody.create("{\"followers_count\":0}",MediaType.get("application/json"))).build();
        }).build();
        var guarded=new ChannelMetricProvider(channels,client);
        try {
            var handle=guarded.verifyInitialFollower(scope,value->{assertFalse(value.verified());deliveries.incrementAndGet();done.countDown();});
            assertNotNull(handle);assertTrue(entered.await(10,TimeUnit.SECONDS));
            if(cancel)handle.cancel();else {
                var row=database.channels().find(scope.channelId());row.scopesJson="[\"instagram_basic\"]";database.channels().save(row);
            }
            release.countDown();executor.submit(()->{}).get(10,TimeUnit.SECONDS);
            if(cancel){assertEquals(0,deliveries.get());assertEquals("SP046_INITIAL_PROBE_PENDING",
                    channels.find(scope.channelId()).capability(SocialOperation.READ_FOLLOWER_COUNT).reasonCode);}
            else{assertTrue(done.await(10,TimeUnit.SECONDS));assertEquals(1,deliveries.get());}
            assertEquals(CapabilityAvailability.UNVERIFIED,channels.find(scope.channelId()).capability(SocialOperation.READ_FOLLOWER_COUNT).availability);
            assertNull(guarded.verifyInitialFollower(scope,value->fail("no implicit retry")));
        } finally {release.countDown();executor.shutdownNow();assertTrue(executor.awaitTermination(10,TimeUnit.SECONDS));}
    }
    @Test public void collectionEntryAdmissionNeverInfersGrantAndRejectsReconnectedScope() {
        assertNull(provider.collectionVersion(scope,true,List.of()));
        assertEquals(0,calls.get());
        assertTrue(channels.recordCapability(connected.scope,new ChannelCapability(SocialOperation.READ_FOLLOWER_COUNT,
                CapabilityAvailability.AVAILABLE,null,"2026-12-27T00:00:00Z")));
        assertEquals("v27.0",provider.collectionVersion(scope,true,List.of()));
        assertNull(provider.collectionVersion(scope,false,List.of()));
        assertEquals(0,calls.get());
        channels.requireReconnect(connected.scope);
        assertNull(provider.collectionVersion(scope,true,List.of()));
        assertEquals(0,calls.get());
    }
    private AppDatabase database;
    private ChannelRepository channels;
    private ChannelRepository.Snapshot connected;
    private ChannelMetricProvider provider;
    private RoomSnapshotDao store;
    private AtomicInteger calls;
    private int responseCode;
    private String body;
    private Snapshot.Scope scope;
    private SecretStore secrets;

    @Before public void setup() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.deleteDatabase("sp045-binding-production.db");
        database = AppDatabase.open(context, "sp045-binding-production.db");
        secrets = new SecretStore() {
            private final Map<SecretRef, SecretRead> records = new HashMap<>();
            @Override public SecretNamespace namespace() { return SecretNamespace.SOCIAL_TOKEN; }
            @Override public String write(SecretRef reference, String value) {
                String revision = UUID.randomUUID().toString(); records.put(reference, SecretRead.success(value, revision)); return revision;
            }
            @Override public SecretRead read(SecretRef reference) {
                SecretRead stored = records.get(reference);
                return stored == null ? SecretRead.missing() : stored;
            }
            @Override public void delete(SecretRef reference) { records.remove(reference); }
        };
        channels = new ChannelRepository(database, secrets);
        connected = channels.save(new OAuthExchangeResponse(UUID.randomUUID().toString(), "INSTAGRAM", "17841459976957663",
                "PROFESSIONAL", "MO_PHONG", "FAKE-NOT-A-CREDENTIAL", null, "bearer", null, "1234567890",
                Arrays.asList("instagram_basic", "instagram_manage_insights"), "v27.0"));
        scope = new Snapshot.Scope(Platform.INSTAGRAM, FollowerRequest.Account.INSTAGRAM_PROFESSIONAL,
                connected.info.channelId, connected.info.externalAccountId, connected.info.connectionRevision);
        calls = new AtomicInteger(); responseCode = 200;
        body = "{\"id\":\"17841459976957663\",\"followers_count\":0}";
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            calls.incrementAndGet();
            assertEquals("/v27.0/17841459976957663", chain.request().url().encodedPath());
            assertEquals("id,followers_count", chain.request().url().queryParameter("fields"));
            assertEquals("Bearer FAKE-NOT-A-CREDENTIAL", chain.request().header("Authorization"));
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(responseCode).message("MO_PHONG").body(ResponseBody.create(body, MediaType.get("application/json"))).build();
        }).build();
        provider = new ChannelMetricProvider(channels, client);
        store = new RoomSnapshotDao(database, FollowerResult.Source.API_THAT, RoomSnapshotDao.PostOwnership.UNAVAILABLE);
    }
    @After public void close() { database.close(); }
    private MetricCollectionCoordinator collector() {
        return new MetricCollectionCoordinator(store, FollowerResult.Source.API_THAT, provider,
                System::currentTimeMillis, () -> true, provider::afterCommit);
    }
    private MetricJob job() { return MetricJob.fresh(System.currentTimeMillis(), scope, "v27.0", true, Collections.emptyList()); }
    private void grant() {
        assertTrue(channels.recordCapability(connected.scope, new ChannelCapability(SocialOperation.READ_FOLLOWER_COUNT,
                CapabilityAvailability.AVAILABLE, "MO_PHONG-TEST-ONLY", "2026-11-30T00:00:00Z")));
    }

    @Test public void unverifiedDoesNotCallHttpOrPromoteExplorerEvidence() {
        collector().run(job(), 0, new MetricCollectionCoordinator.Control());
        assertEquals(0, calls.get());
        assertEquals(CapabilityAvailability.UNVERIFIED, channels.find(scope.channelId()).capability(SocialOperation.READ_FOLLOWER_COUNT).availability);
        SnapshotDao.History cache = store.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE);
        assertTrue(cache.lastGood().isEmpty()); assertNotNull(cache.lastAttempt());
    }

    @Test public void scopedCredentialFollowerZeroPersistsAndReplayDoesNoHttp() {
        grant(); MetricJob job = job();
        assertEquals(MetricCollectionCoordinator.State.COMPLETE, collector().run(job, 0, new MetricCollectionCoordinator.Control()).state());
        assertEquals(MetricCollectionCoordinator.State.COMPLETE, collector().run(job, 0, new MetricCollectionCoordinator.Control()).state());
        assertEquals(1, calls.get());
        SnapshotDao.History cache = store.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE);
        assertEquals(Long.valueOf(0), cache.lastGood().get(0).sample().value());
        assertEquals(scope.channelId(), cache.lastGood().get(0).key().subjectId());
        assertEquals(job.collectionId(), cache.lastAttempt().key().collectionId());
        String persisted = database.snapshotQueries().collectionAttempts("API_THAT", scope.channelId(), "CHANNEL", scope.channelId(), job.collectionId()).get(0).payload;
        assertFalse(persisted.contains("FAKE-NOT-A-CREDENTIAL")); assertFalse(persisted.contains("secret://"));
    }

    @Test public void authDiagnosticCommitsBeforeChannelRequiresReconnect() {
        grant(); responseCode = 401; body = "{\"error\":{\"code\":190}}";
        collector().run(job(), 0, new MetricCollectionCoordinator.Control());
        assertEquals(1, calls.get());
        assertEquals(ConnectionStatus.REAUTH_REQUIRED, channels.find(scope.channelId()).info.connectionStatus);
        SnapshotDao.History cache = store.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE);
        assertEquals(SocialError.Code.AUTH_REQUIRED, cache.lastAttempt().outcomes().get(0).error().code);
        assertTrue(cache.lastGood().isEmpty());
        collector().run(job(), 0, new MetricCollectionCoordinator.Control()); assertEquals(1, calls.get());
    }

    @Test public void wrongVersionAndRetiredRevisionRejectBeforeHttp() {
        grant();
        MetricJob wrong = MetricJob.fresh(System.currentTimeMillis(), scope, "v26.0", true, Collections.emptyList());
        collector().run(wrong, 0, new MetricCollectionCoordinator.Control()); assertEquals(0, calls.get());
        assertEquals(ChannelRepository.DisconnectResult.DISCONNECTED, channels.disconnect(connected.scope));
        collector().run(job(), 0, new MetricCollectionCoordinator.Control()); assertEquals(0, calls.get());
    }

    @Test public void readCommentsGrantCannotAuthorizeFollowerOrPostMetrics() {
        assertTrue(channels.recordCapability(connected.scope, new ChannelCapability(SocialOperation.READ_COMMENTS,
                CapabilityAvailability.AVAILABLE, "MO_PHONG-comments-only", "2026-12-01T00:00:00Z")));
        collector().run(job(), 0, new MetricCollectionCoordinator.Control());
        assertEquals(0, calls.get());
        assertEquals(CapabilityAvailability.UNVERIFIED, channels.find(scope.channelId()).capability(SocialOperation.READ_FOLLOWER_COUNT).availability);
        assertEquals(CapabilityAvailability.UNVERIFIED, channels.find(scope.channelId()).capability(SocialOperation.READ_POST_METRICS).availability);
    }

    @Test public void missingPostRootDoesNotPreventGrantedFollowerCollection() {
        grant();
        MetricJob mixed = MetricJob.fresh(System.currentTimeMillis(), scope, "v27.0", true,
                Collections.singletonList(new MetricJob.PostTarget("MO_PHONG-unimported-media", PostRequest.Query.IG_REACH, null)));
        MetricCollectionCoordinator.Result result = collector().run(mixed, 0, new MetricCollectionCoordinator.Control());
        assertEquals(MetricCollectionCoordinator.State.PARTIAL, result.state());
        assertEquals(1, calls.get());
        assertEquals(Long.valueOf(0), store.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE).lastGood().get(0).sample().value());
    }

    @Test public void legacyPageGrantUsesVerifiedV27ButStillRequiresFollowerCapability() {
        ChannelRepository.Snapshot page = channels.save(new OAuthExchangeResponse(UUID.randomUUID().toString(),
                "FACEBOOK", "MO_PHONG-page", "PAGE", "MO_PHONG", "FAKE-PAGE-TOKEN", null, "bearer", null, null,
                Collections.singletonList("pages_read_engagement"), null));
        Snapshot.Scope pageScope = new Snapshot.Scope(Platform.FACEBOOK, FollowerRequest.Account.FACEBOOK_PAGE,
                page.info.channelId, page.info.externalAccountId, page.info.connectionRevision);
        AtomicInteger pageCalls = new AtomicInteger();
        ChannelMetricProvider pageProvider = new ChannelMetricProvider(channels, new OkHttpClient.Builder().addInterceptor(chain -> {
            pageCalls.incrementAndGet();
            assertEquals("/v27.0/MO_PHONG-page", chain.request().url().encodedPath());
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("MO_PHONG")
                    .body(ResponseBody.create("{\"id\":\"MO_PHONG-page\",\"followers_count\":0}", MediaType.get("application/json"))).build();
        }).build());
        MetricCollectionCoordinator collector = new MetricCollectionCoordinator(store, FollowerResult.Source.API_THAT,
                pageProvider, System::currentTimeMillis, () -> true);
        collector.run(MetricJob.fresh(System.currentTimeMillis(), pageScope, "v27.0", true, Collections.emptyList()),
                0, new MetricCollectionCoordinator.Control());
        assertEquals(0, pageCalls.get());
        assertTrue(channels.recordCapability(page.scope, new ChannelCapability(SocialOperation.READ_FOLLOWER_COUNT,
                CapabilityAvailability.AVAILABLE, "MO_PHONG-TEST-ONLY", "2026-12-01T00:00:00Z")));
        assertEquals(MetricCollectionCoordinator.State.COMPLETE, collector.run(MetricJob.fresh(System.currentTimeMillis(),
                pageScope, "v27.0", true, Collections.emptyList()), 0, new MetricCollectionCoordinator.Control()).state());
        assertEquals(1, pageCalls.get());
    }

    private ChannelMetricProvider.FollowerVerification verify(ChannelMetricProvider access, FollowerRequest request) throws Exception {
        CountDownLatch completed = new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicReference<ChannelMetricProvider.FollowerVerification> result = new java.util.concurrent.atomic.AtomicReference<>();
        access.verifyFollower(request, value -> {
            assertFalse(database.inTransaction()); result.set(value); completed.countDown();
        });
        assertTrue("Verification callback missing", completed.await(10, TimeUnit.SECONDS));
        return result.get();
    }

    @Test public void explicitNumericProbePersistsCapabilityThenNormalCollectionAndReplayUseSharedStore() throws Exception {
        assertTrue(verify(provider, job().followerRequest()).verified());
        assertEquals(1, calls.get());
        assertEquals(CapabilityAvailability.AVAILABLE, channels.find(scope.channelId()).capability(SocialOperation.READ_FOLLOWER_COUNT).availability);
        assertTrue(store.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE).snapshots().isEmpty());
        MetricJob first = job();
        assertEquals(MetricCollectionCoordinator.State.COMPLETE, collector().run(first, 0, new MetricCollectionCoordinator.Control()).state());
        assertEquals(MetricCollectionCoordinator.State.COMPLETE, collector().run(first, 0, new MetricCollectionCoordinator.Control()).state());
        assertEquals(2, calls.get());
        assertEquals(Long.valueOf(0), store.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE).lastGood().get(0).sample().value());
    }

    @Test public void failedOrOmittedProbeDoesNotPromoteCapability() throws Exception {
        responseCode = 403; body = "{\"error\":{\"code\":200}}";
        assertFalse(verify(provider, job().followerRequest()).verified());
        responseCode = 200; body = "{\"id\":\"17841459976957663\"}";
        assertFalse(verify(provider, job().followerRequest()).verified());
        assertEquals(CapabilityAvailability.UNVERIFIED, channels.find(scope.channelId()).capability(SocialOperation.READ_FOLLOWER_COUNT).availability);
        collector().run(job(), 0, new MetricCollectionCoordinator.Control()); assertEquals(2, calls.get());
    }

    @Test public void probeVersionScopeAndMetadataRejectBeforeHttp() throws Exception {
        MetricJob wrong = MetricJob.fresh(System.currentTimeMillis(), scope, "v26.0", true, Collections.emptyList());
        assertFalse(verify(provider, wrong.followerRequest()).verified()); assertEquals(0, calls.get());
        database.getOpenHelper().getWritableDatabase().execSQL("UPDATE channels SET scopesJson='[]'");
        assertFalse(verify(provider, job().followerRequest()).verified()); assertEquals(0, calls.get());
    }

    @Test public void staleProbeCannotOverwriteNewPermissionDecision() throws Exception {
        ChannelMetricProvider access = new ChannelMetricProvider(channels, new OkHttpClient.Builder().addInterceptor(chain -> {
            calls.incrementAndGet();
            assertTrue(channels.recordCapability(connected.scope, new ChannelCapability(SocialOperation.READ_FOLLOWER_COUNT,
                    CapabilityAvailability.PERMISSION_REQUIRED, "NEWER_CHECK", "2026-12-08T00:00:00Z")));
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("FAKE")
                    .body(ResponseBody.create(body, MediaType.get("application/json"))).build();
        }).build());
        assertFalse(verify(access, job().followerRequest()).verified()); assertEquals(1, calls.get());
        assertEquals(CapabilityAvailability.PERMISSION_REQUIRED, channels.find(scope.channelId()).capability(SocialOperation.READ_FOLLOWER_COUNT).availability);
    }

    @Test public void retiredProbeCannotGrantNextRevisionOrOtherOperation() throws Exception {
        ChannelMetricProvider access = new ChannelMetricProvider(channels, new OkHttpClient.Builder().addInterceptor(chain -> {
            calls.incrementAndGet();
            database.getOpenHelper().getWritableDatabase().execSQL("UPDATE channels SET connectionRevision=connectionRevision+1");
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("FAKE")
                    .body(ResponseBody.create(body, MediaType.get("application/json"))).build();
        }).build());
        assertFalse(verify(access, job().followerRequest()).verified()); assertEquals(1, calls.get());
        assertEquals(CapabilityAvailability.UNVERIFIED, channels.find(scope.channelId()).capability(SocialOperation.READ_FOLLOWER_COUNT).availability);
        assertEquals(CapabilityAvailability.UNVERIFIED, channels.find(scope.channelId()).capability(SocialOperation.READ_POST_METRICS).availability);
    }

    @Test public void capabilityStorageFailureReturnsUnverifiedAndPreservesOtherCapabilities() throws Exception {
        assertTrue(channels.recordCapability(connected.scope, new ChannelCapability(SocialOperation.READ_COMMENTS,
                CapabilityAvailability.AVAILABLE, "FAKE", "2026-12-08T00:00:00Z")));
        database.getOpenHelper().getWritableDatabase().execSQL("CREATE TRIGGER fail_capability BEFORE UPDATE OF capabilitiesJson ON channels BEGIN SELECT RAISE(ABORT,'FAKE'); END");
        assertFalse(verify(provider, job().followerRequest()).verified()); assertEquals(1, calls.get());
        assertEquals(CapabilityAvailability.UNVERIFIED, channels.find(scope.channelId()).capability(SocialOperation.READ_FOLLOWER_COUNT).availability);
        assertEquals(CapabilityAvailability.AVAILABLE, channels.find(scope.channelId()).capability(SocialOperation.READ_COMMENTS).availability);
    }

    @Test public void credentialRevisionChangedDuringGetCannotPromoteOldProbe() throws Exception {
        ChannelMetricProvider access = new ChannelMetricProvider(channels, new OkHttpClient.Builder().addInterceptor(chain -> {
            calls.incrementAndGet();
            database.getOpenHelper().getWritableDatabase().execSQL("UPDATE channels SET sessionId='NEW_SESSION', effectiveExpiresAtMillis=9999999999999");
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("FAKE")
                    .body(ResponseBody.create(body, MediaType.get("application/json"))).build();
        }).build());
        assertFalse("A response sent under the old session cannot verify the new session", verify(access, job().followerRequest()).verified());
        assertEquals(1, calls.get());
        assertEquals(CapabilityAvailability.UNVERIFIED, channels.find(scope.channelId()).capability(SocialOperation.READ_FOLLOWER_COUNT).availability);
        assertTrue(store.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE).snapshots().isEmpty());
    }

    @Test public void initialStorageFailureIsReportedThroughCallback() throws Exception {
        database.close();
        ChannelMetricProvider.FollowerVerification result = verify(provider, job().followerRequest());
        assertFalse(result.verified());
        assertEquals(FollowerResult.Failure.LOCAL_ERROR, result.observation().failure);
        assertEquals(0, calls.get());
    }

    private ChannelMetricProvider gated(CountDownLatch entered, CountDownLatch release) {
        return gated(entered, release, Executors.newCachedThreadPool());
    }
    private ChannelMetricProvider gated(CountDownLatch entered, CountDownLatch release, ExecutorService executor) {
        return new ChannelMetricProvider(channels, new OkHttpClient.Builder().dispatcher(new Dispatcher(executor)).addInterceptor(chain -> {
            calls.incrementAndGet(); entered.countDown();
            try { assertTrue(release.await(10, TimeUnit.SECONDS)); }
            catch (InterruptedException interrupted) { throw new java.io.IOException("FAKE interrupted"); }
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("FAKE")
                    .body(ResponseBody.create(body, MediaType.get("application/json"))).build();
        }).build());
    }

    @Test public void cancellationBeforeExecutorStartsDoesNotLookupDatabaseOrSendHttp() throws Exception {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        executor.submit(() -> { entered.countDown(); try { release.await(); } catch (InterruptedException ignored) {} });
        assertTrue(entered.await(5, TimeUnit.SECONDS));
        AtomicInteger callbacks = new AtomicInteger();
        ChannelMetricProvider access = new ChannelMetricProvider(channels,
                new OkHttpClient.Builder().dispatcher(new Dispatcher(executor)).build());
        try {
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                access.verifyFollower(job().followerRequest(), ignored -> callbacks.incrementAndGet()).cancel();
            });
            release.countDown(); executor.submit(() -> {}).get(5, TimeUnit.SECONDS);
            assertEquals(0, callbacks.get()); assertEquals(0, calls.get());
            assertEquals(CapabilityAvailability.UNVERIFIED, channels.find(scope.channelId()).capability(SocialOperation.READ_FOLLOWER_COUNT).availability);
        } finally { release.countDown(); executor.shutdownNow(); }
    }

    @Test public void cancellationDuringGetSuppressesLateCallbackAndCapabilityWrite() throws Exception {
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        AtomicInteger callbacks = new AtomicInteger();
        // A sentinel on the same dispatcher proves the canceled response has finished before assertions.
        ExecutorService executor = Executors.newSingleThreadExecutor();
        ChannelMetricProvider access = gated(entered, release, executor);
        var handle = access.verifyFollower(job().followerRequest(), ignored -> callbacks.incrementAndGet());
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS)); handle.cancel(); release.countDown();
            executor.submit(() -> {}).get(5, TimeUnit.SECONDS);
            assertEquals(0, callbacks.get()); assertEquals(1, calls.get());
            assertEquals(CapabilityAvailability.UNVERIFIED, channels.find(scope.channelId()).capability(SocialOperation.READ_FOLLOWER_COUNT).availability);
            assertTrue(store.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE).attempts().isEmpty());
        } finally { release.countDown(); handle.cancel(); executor.shutdownNow(); }
    }

    @Test public void concurrentProbesOnlyOneCanReplacePriorCapability() throws Exception {
        CountDownLatch entered = new CountDownLatch(2), release = new CountDownLatch(1), done = new CountDownLatch(2);
        AtomicInteger verified = new AtomicInteger();
        ExecutorService executor = Executors.newCachedThreadPool();
        ChannelMetricProvider access = gated(entered, release, executor);
        var callback = (ChannelMetricProvider.VerificationCallback) result -> {
            assertFalse(database.inTransaction()); if (result.verified()) verified.incrementAndGet(); done.countDown();
        };
        var first = access.verifyFollower(job().followerRequest(), callback);
        var second = access.verifyFollower(job().followerRequest(), callback);
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS)); release.countDown(); assertTrue(done.await(5, TimeUnit.SECONDS));
            assertEquals(1, verified.get()); assertEquals(2, calls.get());
            assertTrue(channels.find(scope.channelId()).capability(SocialOperation.READ_FOLLOWER_COUNT).verifiedAt
                    .matches("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z"));
            assertTrue(store.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE).attempts().isEmpty());
        } finally { release.countDown(); first.cancel(); second.cancel(); executor.shutdownNow(); }
    }

    @Test public void sameReferenceNewCredentialRevisionRejectsOldResponse() throws Exception {
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1), done = new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicReference<ChannelMetricProvider.FollowerVerification> result = new java.util.concurrent.atomic.AtomicReference<>();
        ExecutorService executor = Executors.newCachedThreadPool();
        var handle = gated(entered, release, executor).verifyFollower(job().followerRequest(), r -> { result.set(r); done.countDown(); });
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            SecretRef reference = SecretRef.parse(connected.info.tokenReference);
            String revision = secrets.write(reference, secrets.read(reference).value.replace("FAKE-NOT-A-CREDENTIAL", "FAKE-ROTATED"));
            database.getOpenHelper().getWritableDatabase().execSQL("UPDATE channels SET credentialRevision=? WHERE channelId=?", new Object[] {revision, scope.channelId()});
            assertTrue(channels.find(scope.channelId()).connected()); release.countDown(); assertTrue(done.await(5, TimeUnit.SECONDS));
            assertFalse(result.get().verified()); assertEquals(1, calls.get());
            assertEquals(CapabilityAvailability.UNVERIFIED, channels.find(scope.channelId()).capability(SocialOperation.READ_FOLLOWER_COUNT).availability);
        } finally { release.countDown(); handle.cancel(); executor.shutdownNow(); }
    }
}
