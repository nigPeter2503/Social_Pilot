package com.socialpilot.app.data.repository.metrics;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.publishedpost.*;
import com.socialpilot.app.data.local.snapshot.RoomPostOwnership;
import com.socialpilot.app.data.local.snapshot.RoomSnapshotDao;
import com.socialpilot.app.data.local.snapshot.Snapshot;
import com.socialpilot.app.data.local.snapshot.SnapshotDao;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.secret.*;
import com.socialpilot.app.domain.contract.social.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import okhttp3.*;
import org.junit.*;
import static org.junit.Assert.*;

/** Real production Room/ownership binding, FAKE transport/evidence only. Zero Meta requests. */
public class PublishedPostMetricBindingDeviceTest {
    private AppDatabase db;
    private ChannelRepository channels;
    private ChannelRepository.Snapshot connected;
    private PublishedPostRepository posts;
    private PublishedPost post;
    private OkHttpClient client;
    private final AtomicInteger requests = new AtomicInteger();
    private final AtomicInteger credentialReads = new AtomicInteger();
    private final AtomicReference<PublishedPostMetricBindings.Evidence> proof = new AtomicReference<>();
    private Runnable duringGet = () -> {};
    private int responseCode = 200;

    @Before public void setup() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.deleteDatabase("sp045-post-binding.db");
        db = AppDatabase.open(context, "sp045-post-binding.db");
        channels = new ChannelRepository(db, new SecretStore() {
            private final Map<SecretRef, SecretRead> values = new HashMap<>();
            @Override public SecretNamespace namespace() { return SecretNamespace.SOCIAL_TOKEN; }
            @Override public String write(SecretRef ref, String value) {
                String revision = UUID.randomUUID().toString();
                values.put(ref, SecretRead.success(value, revision)); return revision;
            }
            @Override public SecretRead read(SecretRef ref) {
                credentialReads.incrementAndGet();
                SecretRead value = values.get(ref); return value == null ? SecretRead.missing() : value;
            }
            @Override public void delete(SecretRef ref) { values.remove(ref); }
        });
        connected = channels.save(new OAuthExchangeResponse(UUID.randomUUID().toString(), "INSTAGRAM", "999000000000001",
                "PROFESSIONAL", "MO_PHONG", "FAKE-credential", null, "bearer", null, "999000000000002",
                Arrays.asList("instagram_basic", "instagram_manage_insights"), "v27.0"));
        posts = PublishedPostRepository.forProduction(new CommentRoomStore(db).posts);
        post = importPost("FAKE-media");
        client = new OkHttpClient.Builder().addInterceptor(chain -> {
            assertFalse(db.inTransaction());
            requests.incrementAndGet();
            assertEquals("GET", chain.request().method());
            assertEquals("/v27.0/FAKE-media/insights", chain.request().url().encodedPath());
            assertEquals("reach", chain.request().url().queryParameter("metric"));
            duringGet.run();
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(responseCode).message("MO_PHONG").body(ResponseBody.create(responseCode == 401
                            ? "{\"error\":{\"code\":190}}"
                            : "{\"data\":[{\"id\":\"FAKE-media/insights/reach/lifetime\",\"period\":\"lifetime\","
                            + "\"name\":\"reach\",\"values\":[{\"value\":0}]}]}", MediaType.get("application/json"))).build();
        }).build();
    }

    @Test public void fortyPostRefreshReadsCredentialOncePerPlanAndOnceAtEnqueue() throws Exception {
        var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(context,
                new androidx.work.Configuration.Builder().setExecutor(new androidx.work.testing.SynchronousExecutor()).build());
        var fixture=new DeviceMetricFixture(System::currentTimeMillis);
        var work=new com.socialpilot.app.core.MetricCollectionWork(context,fixture.coordinator,System::currentTimeMillis);
        try {
            var ids=new ArrayList<String>();
            for(int i=0;i<40;i++)ids.add(importPost("batch-"+i).externalPostId);
            assertTrue(channels.recordCapability(connected.scope,new ChannelCapability(SocialOperation.READ_FOLLOWER_COUNT,
                    CapabilityAvailability.AVAILABLE,"MO_PHONG","2026-12-28T00:00:00Z")));
            var queries=new AtomicInteger();
            var provider=new ChannelMetricProvider(channels,posts,(request,owned)->{
                assertFalse("planning must not hold Channel monitor",Thread.holdsLock(channels));
                assertEquals(Platform.INSTAGRAM,request.platform);queries.incrementAndGet();return null;
            },client);
            var entries=new com.socialpilot.app.core.MetricCollectionEntryPoints(channels,provider,work);
            credentialReads.set(0);
            assertEquals(1,entries.refreshChannel(com.socialpilot.app.core.MetricCollectionEntryPoints.scopeOf(connected),ids));
            assertEquals(200,queries.get()); // 40 * the five IG query definitions; no FB/LinkedIn planning.
            assertEquals("constant credential reads, independent of 40*19 old loop",2,credentialReads.get());
            assertEquals(0,requests.get());
        } finally {work.cancel(connected.info.channelId,connected.info.connectionRevision).getResult().get(10,TimeUnit.SECONDS);
            androidx.work.testing.WorkManagerTestInitHelper.closeWorkDatabase();}
    }

    @After public void close() {
        if (db != null) db.close();
        if (client != null) client.dispatcher().executorService().shutdownNow();
    }

    @Test public void failedFollowerProbeKeepsAlreadyQueuedPostRefreshInCompletion() throws Exception {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(context,
                new androidx.work.Configuration.Builder().setExecutor(new androidx.work.testing.SynchronousExecutor()).build());
        var releaseFollower = new CountDownLatch(1);
        var followerTransport = new OkHttpClient.Builder().addInterceptor(chain -> {
            assertTrue(chain.request().url().queryParameter("fields").contains("followers_count"));
            try {
                assertTrue(releaseFollower.await(8, TimeUnit.SECONDS));
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new java.io.IOException(interrupted);
            }
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(500).message("MO_PHONG").body(ResponseBody.create(
                            "{\"error\":{\"code\":2}}", MediaType.get("application/json"))).build();
        }).build();
        var fixture = new DeviceMetricFixture(System::currentTimeMillis);
        var work = new com.socialpilot.app.core.MetricCollectionWork(context, fixture.coordinator, System::currentTimeMillis);
        var scope = com.socialpilot.app.core.MetricCollectionEntryPoints.scopeOf(connected);
        try {
            var verified = new ArrayBlockingQueue<ChannelMetricProvider.PostVerification>(1);
            assertNotNull(new ChannelMetricProvider(channels, posts, client).verifyInitialPost(
                    request(), PublishedPostMetricBindings.MediaType.IMAGE, verified::offer));
            var verification = verified.poll(10, TimeUnit.SECONDS);
            assertNotNull("Post verification callback must arrive", verification);
            assertTrue(verification.verified());

            var provider = new ChannelMetricProvider(channels, posts, followerTransport, () -> true, System::currentTimeMillis);
            var entries = new com.socialpilot.app.core.MetricCollectionEntryPoints(channels, provider, work);
            var completion = new ArrayBlockingQueue<Integer>(1);
            var result = entries.refreshChannel(scope, List.of(post.externalPostId), completion::offer);
            assertEquals(1, result.queued());
            assertTrue(result.verifying());
            releaseFollower.countDown();
            assertEquals(Integer.valueOf(1), completion.poll(10, TimeUnit.SECONDS));
            assertEquals(com.socialpilot.app.data.repository.InitialFollowerProbeState.Status.RETRYABLE,
                    channels.find(scope.channelId()).initialFollowerProbe.status());
        } finally {
            releaseFollower.countDown();
            followerTransport.dispatcher().executorService().shutdownNow();
            work.cancel(scope.channelId(), scope.connectionRevision()).getResult().get(10, TimeUnit.SECONDS);
            androidx.work.testing.WorkManagerTestInitHelper.closeWorkDatabase();
        }
    }

    private PublishedPost importPost(String externalId) {
        PublishedPostScope scope = PublishedPostScope.from(connected.info);
        PublishedPostInput input = new PublishedPostInput(scope, externalId,
                new PublishedPostInput.Ownership(scope, externalId, "MO_PHONG-ownership"), null, null,
                null, null, System.currentTimeMillis(), PublishedPostInput.Source.API_THAT, "MO_PHONG-metadata");
        PublishedPostRepository.WriteResult result = posts.upsert(input);
        assertEquals(PublishedPostRepository.Status.COMMITTED, result.status);
        return result.entries.get(0).post;
    }

    private PostRequest request(String postId, PostRequest.Query query, String version) {
        return new PostRequest(FollowerRequest.Account.INSTAGRAM_PROFESSIONAL, connected.info.channelId,
                connected.info.connectionRevision, connected.info.externalAccountId, postId, version,
                UUID.randomUUID().toString(), query, null);
    }

    private PostRequest request() { return request(post.externalPostId, PostRequest.Query.IG_REACH, "v27.0"); }
    @Test public void initialPostEntryPointPersistsExactProofOnceWithRequiredMedia() throws Exception {
        var provider=new ChannelMetricProvider(channels,posts,client);
        var entries=new com.socialpilot.app.core.MetricCollectionEntryPoints(channels,provider,
                new com.socialpilot.app.core.MetricCollectionWork(InstrumentationRegistry.getInstrumentation().getTargetContext(),null,System::currentTimeMillis));
        var done=new CountDownLatch(1);var result=new AtomicReference<ChannelMetricProvider.PostVerification>();
        var request=request();
        assertNotNull(entries.verifyPost(request,PublishedPostMetricBindings.MediaType.IMAGE,value->{result.set(value);done.countDown();}));
        assertTrue(done.await(10,TimeUnit.SECONDS));assertTrue(result.get().verified());assertEquals(1,requests.get());
        assertNull(entries.verifyPost(request,PublishedPostMetricBindings.MediaType.IMAGE,value->fail("one first probe")));
        assertEquals("v27.0",provider.collectionVersion(com.socialpilot.app.core.MetricCollectionEntryPoints.scopeOf(connected),false,
                List.of(new MetricJob.PostTarget(request.postId,request.query,null))));
        assertEquals(CapabilityAvailability.UNVERIFIED,channels.find(connected.info.channelId).capability(SocialOperation.READ_POST_METRICS).availability);
    }
    @Test public void failedInitialPostJournalDoesNotRepeatAfterProviderRecreation() throws Exception {
        responseCode=401;var provider=new ChannelMetricProvider(channels,posts,client);var request=request();
        var done=new CountDownLatch(1);
        assertNotNull(provider.verifyInitialPost(request,PublishedPostMetricBindings.MediaType.IMAGE,value->{assertFalse(value.verified());done.countDown();}));
        assertTrue(done.await(10,TimeUnit.SECONDS));assertEquals(1,requests.get());
        assertTrue(channels.postMetricEvidence(request.channelId).contains("SP046_INITIAL_POST_FAILED"));
        var restored=new ChannelMetricProvider(channels,posts,client);
        assertNull(restored.verifyInitialPost(request,PublishedPostMetricBindings.MediaType.IMAGE,value->fail("durable failure")));
        assertNull(restored.collectionVersion(com.socialpilot.app.core.MetricCollectionEntryPoints.scopeOf(connected),false,
                List.of(new MetricJob.PostTarget(request.postId,request.query,null))));assertEquals(1,requests.get());
    }
    @Test public void missingPostMediaAndUnownedTargetCannotDispatchInitialProbe() {
        var provider=new ChannelMetricProvider(channels,posts,client);
        assertThrows(NullPointerException.class,()->provider.verifyInitialPost(request(),null,value->fail()));
        assertNull(provider.verifyInitialPost(request("missing",PostRequest.Query.IG_REACH,"v27.0"),
                PublishedPostMetricBindings.MediaType.IMAGE,value->fail()));assertEquals(0,requests.get());
    }
    @Test public void changedGrantDuringInitialPostProbeCannotPublishPermission() throws Exception {
        var provider=new ChannelMetricProvider(channels,posts,client);var request=request();
        duringGet=()->{var row=db.channels().find(request.channelId);row.credentialRevision="changed-synthetic-revision";db.channels().save(row);};
        var done=new CountDownLatch(1);
        assertNotNull(provider.verifyInitialPost(request,PublishedPostMetricBindings.MediaType.IMAGE,value->{assertFalse(value.verified());done.countDown();}));
        assertTrue(done.await(10,TimeUnit.SECONDS));assertEquals(1,requests.get());
        assertNull(provider.collectionVersion(com.socialpilot.app.core.MetricCollectionEntryPoints.scopeOf(connected),false,
                List.of(new MetricJob.PostTarget(request.postId,request.query,null))));
    }
    private ChannelCapability capability(CapabilityAvailability status) {
        return new ChannelCapability(SocialOperation.READ_POST_METRICS, status, "MO_PHONG-decision", "2026-12-09T00:00:00Z");
    }
    private PublishedPostMetricBindings.Evidence evidence(PostRequest request, Map<PostResult.Metric, ChannelCapability> metrics) {
        return new PublishedPostMetricBindings.Evidence(request, post.id, post.ownershipEvidenceRef,
                PublishedPostMetricBindings.MediaType.IMAGE, "MO_PHONG-exact-metric-proof",
                channels.find(connected.info.channelId), capability(CapabilityAvailability.AVAILABLE), metrics);
    }
    private void bind() {
        proof.set(evidence(request(), Collections.singletonMap(PostResult.Metric.REACH_COUNT,
                capability(CapabilityAvailability.AVAILABLE))));
    }
    private ChannelMetricProvider provider() {
        return new ChannelMetricProvider(channels, posts, (request, root) -> proof.get(), client);
    }
    private PostResult read(ChannelMetricProvider provider, PostRequest request) throws Exception {
        AtomicReference<PostResult> result = new AtomicReference<>(); CountDownLatch done = new CountDownLatch(1);
        provider.read(request, value -> { assertFalse(db.inTransaction()); result.set(value); done.countDown(); });
        assertTrue("post callback missing", done.await(10, TimeUnit.SECONDS)); return result.get();
    }
    private void rejected(PostResult result) {
        assertEquals(PostResult.Status.REJECTED, result.status);
        assertEquals(PostResult.Failure.SCOPE_MISMATCH, result.failure);
        assertTrue(result.samples.isEmpty());
    }

    @Test public void ownedMetadataAndGenericGrantsCannotAuthorizePostTarget() throws Exception {
        for (SocialOperation operation : Arrays.asList(SocialOperation.READ_COMMENTS,
                SocialOperation.READ_FOLLOWER_COUNT, SocialOperation.READ_POST_METRICS))
            assertTrue(channels.recordCapability(connected.scope, new ChannelCapability(operation,
                    CapabilityAvailability.AVAILABLE, "MO_PHONG-generic", "2026-12-09T00:00:00Z")));
        PostResult result = read(provider(), request());
        assertEquals(PostResult.MissingReason.UNVERIFIED, result.samples.get(0).missingReason);
        assertEquals(PostResult.Failure.CAPABILITY_BLOCKED, result.failure);
        assertEquals(0, requests.get());
    }

    @Test public void exactOwnedTargetAndIndependentMetricGrantAllowZero() throws Exception {
        bind(); PostResult result = read(provider(), request());
        assertEquals(PostResult.Status.SUCCESS, result.status);
        assertEquals(Long.valueOf(0), result.samples.get(0).value);
        assertEquals(1, requests.get());
        // A transport read is not a collection, verification grant write or journal mutation.
        try (android.database.Cursor rows = db.getOpenHelper().getReadableDatabase().query(
                "SELECT COUNT(*) FROM metric_collection_attempts")) {
            assertTrue(rows.moveToFirst()); assertEquals(0, rows.getInt(0));
        }
        assertEquals(CapabilityAvailability.UNVERIFIED,
                channels.find(connected.info.channelId).capability(SocialOperation.READ_POST_METRICS).availability);
        ChannelMetricProvider access = provider();
        Snapshot.Scope scope = new Snapshot.Scope(Platform.INSTAGRAM, FollowerRequest.Account.INSTAGRAM_PROFESSIONAL,
                connected.info.channelId, connected.info.externalAccountId, connected.info.connectionRevision);
        RoomSnapshotDao snapshots = new RoomSnapshotDao(db, FollowerResult.Source.API_THAT,
                new RoomPostOwnership(db, FollowerResult.Source.API_THAT));
        MetricCollectionCoordinator collector = new MetricCollectionCoordinator(snapshots, FollowerResult.Source.API_THAT,
                access, System::currentTimeMillis, () -> true, access::afterCommit);
        List<MetricJob.PostTarget> targets = Collections.singletonList(
                new MetricJob.PostTarget(post.externalPostId, PostRequest.Query.IG_REACH, null));
        MetricJob firstJob = MetricJob.fresh(System.currentTimeMillis(), scope, "v27.0", false, targets);
        assertEquals(MetricCollectionCoordinator.State.COMPLETE,
                collector.run(firstJob, 0, new MetricCollectionCoordinator.Control()).state());
        SnapshotDao.History good = snapshots.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE);
        assertEquals(1, good.lastGood().size());
        assertEquals(post.id, good.lastGood().get(0).key().subjectId());
        assertEquals(firstJob.collectionId(), good.lastGood().get(0).key().collectionId());
        assertEquals(Long.valueOf(0), good.lastGood().get(0).sample().value());
        responseCode = 401;
        collector.run(MetricJob.fresh(System.currentTimeMillis(), scope, "v27.0", false, targets),
                0, new MetricCollectionCoordinator.Control());
        SnapshotDao.History failed = snapshots.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE);
        assertEquals(good.lastGood().get(0).snapshotId(), failed.lastGood().get(0).snapshotId());
        assertEquals(SocialError.Code.AUTH_REQUIRED, failed.lastAttempt().outcomes().get(0).error().code);
        assertEquals(ConnectionStatus.REAUTH_REQUIRED, channels.find(scope.channelId()).info.connectionStatus);
        assertEquals(3, requests.get());
    }

    @Test public void missingSubmetricGrantDoesNotFallBackToOperationGrant() throws Exception {
        proof.set(evidence(request(), Collections.emptyMap()));
        PostResult result = read(provider(), request());
        assertEquals(PostResult.Status.UNAVAILABLE, result.status);
        assertEquals(PostResult.MissingReason.UNVERIFIED, result.samples.get(0).missingReason);
        assertEquals(0, requests.get());
    }

    @Test public void anotherPostQueryVersionOrMissingRootCannotReuseEvidence() throws Exception {
        bind(); importPost("FAKE-other"); ChannelMetricProvider provider = provider();
        rejected(read(provider, request("FAKE-other", PostRequest.Query.IG_REACH, "v27.0")));
        rejected(read(provider, request("FAKE-missing", PostRequest.Query.IG_REACH, "v27.0")));
        rejected(read(provider, request(post.externalPostId, PostRequest.Query.IG_LIKES, "v27.0")));
        rejected(read(provider, request(post.externalPostId, PostRequest.Query.IG_REACH, "v26.0")));
        assertEquals(0, requests.get());
    }

    @Test public void localIdAndOwnershipEvidenceMustMatchCurrentRoot() throws Exception {
        bind(); PublishedPostMetricBindings.Evidence valid = proof.get();
        for (boolean wrongLocalId : Arrays.asList(true, false)) {
            proof.set(new PublishedPostMetricBindings.Evidence(valid.target,
                    wrongLocalId ? "FAKE-wrong-local-id" : valid.localPostId,
                    wrongLocalId ? valid.ownershipEvidenceRef : "MO_PHONG-stale-ownership",
                    valid.mediaType, valid.decisionRef, valid.verifiedGrant, valid.operation, valid.metrics));
            rejected(read(provider(), request()));
        }
        assertEquals(0, requests.get());
    }

    @Test public void changedCredentialRevisionDuringGetDiscardsOldResponse() throws Exception {
        bind(); duringGet = () -> {
            ChannelEntity row = db.channels().find(connected.info.channelId);
            row.credentialRevision = "MO_PHONG-new-credential-revision"; db.channels().save(row);
        };
        rejected(read(provider(), request())); assertEquals(1, requests.get());
    }

    @Test public void newPermissionDecisionDuringGetIsRetained() throws Exception {
        bind(); duringGet = () -> assertTrue(channels.recordCapability(connected.scope,
                capability(CapabilityAvailability.PERMISSION_REQUIRED)));
        rejected(read(provider(), request())); assertEquals(1, requests.get());
        assertEquals(CapabilityAvailability.PERMISSION_REQUIRED,
                channels.find(connected.info.channelId).capability(SocialOperation.READ_POST_METRICS).availability);
    }

    @Test public void explicitUnverifiedDecisionCannotMasqueradeAsAbsentCapability() throws Exception {
        assertFalse(hasPostDecision());
        bind(); duringGet = () -> assertTrue(channels.recordCapability(connected.scope,
                new ChannelCapability(SocialOperation.READ_POST_METRICS,
                        CapabilityAvailability.UNVERIFIED, "NOT_CHECKED", null)));
        rejected(read(provider(), request())); assertEquals(1, requests.get());
        assertTrue(hasPostDecision());
    }

    private boolean hasPostDecision() {
        for (ChannelCapability value : channels.find(connected.info.channelId).capabilities)
            if (value.operation == SocialOperation.READ_POST_METRICS) return true;
        return false;
    }

    @Test public void evidenceDecisionOrMediaChangeDuringGetDiscardsOldResponse() throws Exception {
        bind(); PublishedPostMetricBindings.Evidence valid = proof.get();
        duringGet = () -> proof.set(new PublishedPostMetricBindings.Evidence(valid.target, valid.localPostId,
                valid.ownershipEvidenceRef, PublishedPostMetricBindings.MediaType.VIDEO, "MO_PHONG-new-decision",
                valid.verifiedGrant, valid.operation, valid.metrics));
        rejected(read(provider(), request())); assertEquals(1, requests.get());
    }

    @Test public void recreatedDefaultProviderDoesNotInventDurableEvidence() throws Exception {
        bind(); assertEquals(PostResult.Status.SUCCESS, read(provider(), request()).status);
        ChannelMetricProvider restored = new ChannelMetricProvider(channels, posts,
                PublishedPostMetricBindings.EvidenceSource.UNVERIFIED, client);
        assertEquals(PostResult.MissingReason.UNVERIFIED, read(restored, request()).samples.get(0).missingReason);
        assertEquals(1, requests.get());
    }

    @Test public void verificationStorageFailureIsLocalErrorNotEmptySuccess() throws Exception {
        ChannelMetricProvider provider = new ChannelMetricProvider(channels, posts,
                (request, root) -> { throw new IllegalStateException("MO_PHONG-storage-failure"); }, client);
        PostResult result = read(provider, request());
        assertEquals(PostResult.Failure.LOCAL_ERROR, result.failure);
        assertEquals(PostResult.Status.REJECTED, result.status);
        assertTrue(result.samples.isEmpty()); assertEquals(0, requests.get());
    }

    @Test public void concurrentQueryCannotReplaceInFlightTarget() throws Exception {
        bind(); CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        duringGet = () -> {
            entered.countDown();
            try { assertTrue(release.await(10, TimeUnit.SECONDS)); }
            catch (InterruptedException interrupted) { throw new AssertionError(interrupted); }
        };
        ChannelMetricProvider provider = provider(); AtomicReference<PostResult> first = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        provider.read(request(), result -> { first.set(result); done.countDown(); });
        try {
            assertTrue(entered.await(10, TimeUnit.SECONDS));
            rejected(read(provider, request(post.externalPostId, PostRequest.Query.IG_LIKES, "v27.0")));
        } finally { release.countDown(); }
        assertTrue(done.await(10, TimeUnit.SECONDS));
        assertEquals(PostResult.Status.SUCCESS, first.get().status); assertEquals(1, requests.get());
    }
}
