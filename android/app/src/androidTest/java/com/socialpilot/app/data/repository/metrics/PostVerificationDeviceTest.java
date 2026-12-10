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
import com.socialpilot.app.data.repository.ChannelDirectory;
import com.socialpilot.app.data.repository.ChannelDirectoryRepository;
import com.socialpilot.app.data.security.EncryptedOAuthStore;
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
public class PostVerificationDeviceTest {
    private AppDatabase db;
    private ChannelRepository channels;
    private ChannelRepository.Snapshot connected;
    private PublishedPostRepository posts;
    private PublishedPost post;
    private OkHttpClient client;
    private final AtomicInteger requests = new AtomicInteger();
    private final AtomicReference<PublishedPostMetricBindings.Evidence> proof = new AtomicReference<>();
    private Runnable duringGet = () -> {};
    private int responseCode = 200;
    private SecretStore secrets;
    private String responseBody;

    private static final class MemorySecrets implements SecretStore {
        final Map<SecretRef, SecretRead> values = new HashMap<>();
        @Override public SecretNamespace namespace() { return SecretNamespace.SOCIAL_TOKEN; }
        @Override public String write(SecretRef ref, String value) {
            String revision=UUID.randomUUID().toString(); values.put(ref,SecretRead.success(value,revision)); return revision;
        }
        @Override public SecretRead read(SecretRef ref) {
            SecretRead value=values.get(ref); return value==null ? SecretRead.missing() : value;
        }
        @Override public void delete(SecretRef ref) { values.remove(ref); }
    }

    @Before public void setup() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String phase = InstrumentationRegistry.getArguments().getString("postPhase");
        if (!"resume".equals(phase)) context.deleteDatabase("sp045-post-verification.db");
        db = AppDatabase.open(context, "sp045-post-verification.db");
        secrets = new MemorySecrets();
        if (phase != null) secrets = new com.socialpilot.app.data.security.EncryptedSecretStore(context, SecretNamespace.SOCIAL_TOKEN);
        channels = new ChannelRepository(db, secrets);
        if (!"resume".equals(phase)) connected = channels.save(new OAuthExchangeResponse(UUID.randomUUID().toString(), "INSTAGRAM", "999000000000001",
                "PROFESSIONAL", "MO_PHONG", "FAKE-credential", null, "bearer", null, "999000000000002",
                Arrays.asList("instagram_basic", "instagram_manage_insights"), "v27.0"));
        posts = PublishedPostRepository.forProduction(new CommentRoomStore(db).posts);
        if ("resume".equals(phase)) {
            connected = channels.list().get(0);
            post = posts.lookupByExternalId(PublishedPostScope.from(connected.info), "FAKE-media").post;
        } else post = importPost("FAKE-media");
        client = new OkHttpClient.Builder().addInterceptor(chain -> {
            assertFalse(db.inTransaction());
            requests.incrementAndGet();
            assertEquals("GET", chain.request().method());
            assertEquals("/v27.0/FAKE-media/insights", chain.request().url().encodedPath());
            assertEquals("reach", chain.request().url().queryParameter("metric"));
            duringGet.run();
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(responseCode).message("MO_PHONG").body(ResponseBody.create(responseBody != null ? responseBody : responseCode == 401
                            ? "{\"error\":{\"code\":190}}"
                            : "{\"data\":[{\"id\":\"FAKE-media/insights/reach/lifetime\",\"period\":\"lifetime\","
                            + "\"name\":\"reach\",\"values\":[{\"value\":0}]}]}", MediaType.get("application/json"))).build();
        }).build();
    }

    @After public void close() {
        if (db != null) db.close();
        if (client != null) client.dispatcher().executorService().shutdownNow();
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
    private ChannelCapability capability(CapabilityAvailability status) {
        return new ChannelCapability(SocialOperation.READ_POST_METRICS, status, "MO_PHONG-decision", "2026-12-09T00:00:00Z");
    }
    private ChannelMetricProvider provider() {
        return new ChannelMetricProvider(channels, posts, client);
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

    private ChannelMetricProvider.PostVerification verify() throws Exception {
        AtomicReference<ChannelMetricProvider.PostVerification> result = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        provider().verifyPost(request(), PublishedPostMetricBindings.MediaType.IMAGE, value -> {
            assertFalse(db.inTransaction()); result.set(value); done.countDown();
        });
        assertTrue("verification callback missing", done.await(10, TimeUnit.SECONDS));
        return result.get();
    }
    private String journal() { return channels.postMetricEvidence(connected.info.channelId); }
    private void noCollections() {
        for (String table : Arrays.asList("metric_collection_attempts", "snapshots", "metric_samples")) {
            try (android.database.Cursor rows = db.getOpenHelper().getReadableDatabase().query("SELECT COUNT(*) FROM " + table)) {
                assertTrue(rows.moveToFirst()); assertEquals(table, 0, rows.getInt(0));
            }
        }
    }
    private void mutate(String column, Object value) {
        db.getOpenHelper().getWritableDatabase().execSQL("UPDATE channels SET " + column + "=? WHERE channelId=?",
                new Object[] {value, connected.info.channelId});
    }
    private void assertNotVerified() throws Exception {
        assertFalse(verify().verified()); assertEquals("[]", journal()); noCollections();
    }

    @Test public void verifyPersistsOriginalIdentityWithoutPromotingGenericDecisionOrCollecting() throws Exception {
        assertEquals(PostResult.MissingReason.UNVERIFIED, read(provider(), request()).samples.get(0).missingReason);
        assertEquals(0, requests.get());
        assertTrue(verify().verified()); assertEquals(1, requests.get()); noCollections();
        assertNull(ChannelRepository.storedPostDecision(channels.find(connected.info.channelId)));
        String saved = journal();
        assertTrue(saved.contains(post.id)); assertTrue(saved.contains(post.ownershipEvidenceRef));
        assertTrue(saved.contains("UNVERIFIED_CALLER_INPUT"));
        assertTrue(saved.contains(connected.verificationIdentity()));
        for (String forbidden : Arrays.asList("FAKE-credential", "accessToken", "refreshToken", "verifiedGrant", "collectionId", "tokenReference", connected.info.tokenReference))
            assertFalse(forbidden, saved.contains(forbidden));
        assertEquals(Long.valueOf(0), read(provider(), request()).samples.get(0).value);
        assertEquals(2, requests.get()); noCollections();
    }

    @Test public void reopenDatabaseAndRecreateRepositoriesRestoresOriginalEvidence() throws Exception {
        assertTrue(verify().verified()); String saved = journal();
        db.close();
        db = AppDatabase.open(InstrumentationRegistry.getInstrumentation().getTargetContext(), "sp045-post-verification.db");
        channels = new ChannelRepository(db, secrets);
        posts = PublishedPostRepository.forProduction(new CommentRoomStore(db).posts);
        assertEquals(saved, journal());
        assertEquals(Long.valueOf(0), read(provider(), request()).samples.get(0).value); noCollections();
    }

    @Test public void genericAndCommentGrantsCannotCreateJournal() throws Exception {
        for (SocialOperation operation : Arrays.asList(SocialOperation.READ_COMMENTS, SocialOperation.READ_POST_METRICS))
            assertTrue(channels.recordCapability(connected.scope, new ChannelCapability(operation,
                    CapabilityAvailability.AVAILABLE, "FAKE-generic", "2026-12-09T00:00:00Z")));
        assertEquals(PostResult.MissingReason.UNVERIFIED, read(provider(), request()).samples.get(0).missingReason);
        assertEquals("[]", journal()); assertEquals(0, requests.get());
    }

    @Test public void journalSurvivesUnrelatedCapabilityWrite() throws Exception {
        assertTrue(verify().verified()); String saved = journal();
        assertTrue(channels.recordCapability(connected.scope, new ChannelCapability(SocialOperation.READ_COMMENTS,
                CapabilityAvailability.AVAILABLE, "FAKE-comment", "2026-12-09T00:00:00Z")));
        assertEquals(saved, journal()); assertEquals(PostResult.Status.SUCCESS, read(provider(), request()).status);
    }

    @Test public void oauthRestoreAndDirectoryPreserveExactProofWithoutPromotingChannelPermission() throws Exception {
        assertTrue(verify().verified());
        String saved = journal();
        assertTrue(channels.recordCapability(connected.scope, new ChannelCapability(SocialOperation.READ_COMMENTS,
                CapabilityAvailability.AVAILABLE, "FAKE-comment", "2026-12-09T00:00:00Z")));
        db.close();
        Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();
        db = AppDatabase.open(target, "sp045-post-verification.db");
        channels = new ChannelRepository(db, secrets);
        posts = PublishedPostRepository.forProduction(new CommentRoomStore(db).posts);
        // The consumer's legacy preferences are isolated from the installed app's OAuth records.
        Context isolated = new android.content.ContextWrapper(target) {
            @Override public Context getApplicationContext() { return this; }
            @Override public android.content.SharedPreferences getSharedPreferences(String name, int mode) {
                return super.getSharedPreferences("sp045-consumer-empty-" + name, mode);
            }
        };
        AtomicReference<List<ChannelDirectory.Channel>> loaded = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        new ChannelDirectoryRepository(isolated, channels, new EncryptedOAuthStore(isolated, channels), Runnable::run)
                .load(new ChannelDirectoryRepository.Callback() {
                    @Override public void onLoaded(List<ChannelDirectory.Channel> rows, boolean online) {
                        loaded.set(rows); done.countDown();
                    }
                    @Override public void onFailure() { done.countDown(); }
                });
        assertTrue(done.await(10, TimeUnit.SECONDS));
        assertNotNull(loaded.get());
        assertEquals(1, loaded.get().size());
        ChannelDirectory.Channel visible = loaded.get().get(0);
        assertEquals(connected.info.externalAccountId, visible.externalAccountId);
        assertEquals(CapabilityAvailability.UNVERIFIED,
                visible.capability(SocialOperation.READ_POST_METRICS).availability);
        assertEquals(CapabilityAvailability.AVAILABLE,
                visible.capability(SocialOperation.READ_COMMENTS).availability);
        assertEquals(saved, journal());
        assertEquals(connected.verificationIdentity(), channels.selected(Platform.INSTAGRAM).verificationIdentity());
        assertEquals(Long.valueOf(0), read(provider(), request()).samples.get(0).value);
        noCollections();
    }

    @Test public void newerExplicitUnverifiedBlocksOldJournalAndOldProbe() throws Exception {
        duringGet = () -> assertTrue(channels.recordCapability(connected.scope,
                new ChannelCapability(SocialOperation.READ_POST_METRICS, CapabilityAvailability.UNVERIFIED, "NOT_CHECKED", null)));
        assertNotVerified(); assertNotNull(ChannelRepository.storedPostDecision(channels.find(connected.info.channelId)));
        duringGet = () -> {}; assertTrue(verify().verified());
        assertTrue(channels.recordCapability(connected.scope, capability(CapabilityAvailability.PERMISSION_REQUIRED)));
        rejected(read(provider(), request())); assertEquals(2, requests.get());
    }

    @Test public void equalValueNewDecisionCannotReviveStaleVerification() throws Exception {
        ChannelCapability decision=capability(CapabilityAvailability.UNVERIFIED);
        assertTrue(channels.recordCapability(connected.scope,decision));
        String original=channels.find(connected.info.channelId).verificationIdentity();
        duringGet=() -> assertTrue(channels.recordCapability(connected.scope,decision));
        assertNotVerified();
        assertNotEquals(original,channels.find(connected.info.channelId).verificationIdentity());
    }

    @Test public void referenceOnlyRotationRejectsProbeAndRestoredEvidence() throws Exception {
        assertTrue(verify().verified()); String saved = journal();
        SecretRef next = new SecretRef(SecretNamespace.SOCIAL_TOKEN, UUID.randomUUID().toString());
        // Change ONLY the opaque reference; the readable credential and its revision stay identical.
        ((MemorySecrets)secrets).values.put(next,secrets.read(SecretRef.parse(connected.info.tokenReference)));
        duringGet = () -> mutate("credentialRef", next.opaque());
        assertFalse(verify().verified()); assertEquals(saved, journal());
        rejected(read(provider(), request())); assertEquals(2, requests.get());
    }

    @Test public void sameReferenceNewCredentialRevisionRejectsProbe() throws Exception {
        duringGet = () -> {
            SecretRef ref = SecretRef.parse(connected.info.tokenReference);
            try {
                String revision = secrets.write(ref, secrets.read(ref).value.replace("FAKE-credential", "FAKE-rotated"));
                mutate("credentialRevision", revision);
            } catch (SecretStoreException failure) { throw new AssertionError(failure); }
        };
        assertNotVerified(); assertTrue(channels.find(connected.info.channelId).connected());
    }

    @Test public void expiryOnlyRotationsAreIndependentIdentityChanges() throws Exception {
        for (String column : Arrays.asList("tokenExpiresAtMillis", "dataAccessExpiresAtMillis", "effectiveExpiresAtMillis")) {
            duringGet = () -> mutate(column, System.currentTimeMillis() + 600000);
            assertNotVerified(); mutate(column, null);
        }
        assertEquals(3, requests.get());
    }

    @Test public void expiredCredentialCannotRestoreAvailableProof() throws Exception {
        assertTrue(verify().verified()); mutate("effectiveExpiresAtMillis", 1L);
        rejected(read(provider(), request())); assertEquals(1, requests.get()); noCollections();
    }

    @Test public void missingOwnershipAndWrongVersionSpendNoRequest() throws Exception {
        CountDownLatch done = new CountDownLatch(2); AtomicInteger verified = new AtomicInteger();
        ChannelMetricProvider access = provider();
        for (PostRequest target : Arrays.asList(request("FAKE-missing", PostRequest.Query.IG_REACH, "v27.0"),
                request(post.externalPostId, PostRequest.Query.IG_REACH, "v26.0")))
            access.verifyPost(target, PublishedPostMetricBindings.MediaType.IMAGE, value -> { if(value.verified()) verified.incrementAndGet(); done.countDown(); });
        assertTrue(done.await(10, TimeUnit.SECONDS)); assertEquals(0, verified.get()); assertEquals(0, requests.get());
        assertEquals("[]", journal());
    }

    @Test public void wrongQueryPostAndVersionCannotReuseJournal() throws Exception {
        assertTrue(verify().verified()); importPost("FAKE-other");
        assertEquals(PostResult.MissingReason.UNVERIFIED,
                read(provider(), request("FAKE-other", PostRequest.Query.IG_REACH, "v27.0")).samples.get(0).missingReason);
        assertEquals(PostResult.MissingReason.UNVERIFIED,
                read(provider(), request(post.externalPostId, PostRequest.Query.IG_LIKES, "v27.0")).samples.get(0).missingReason);
        rejected(read(provider(), request(post.externalPostId, PostRequest.Query.IG_REACH, "v26.0")));
        assertEquals(1, requests.get());
    }

    @Test public void storageCommitFailureRollsBackJournalAndKeepsLastGoodDecision() throws Exception {
        assertTrue(verify().verified()); String saved = journal();
        db.getOpenHelper().getWritableDatabase().execSQL("CREATE TRIGGER fail_post_evidence BEFORE UPDATE OF capabilitiesJson ON channels BEGIN SELECT RAISE(ABORT,'FAKE'); END");
        assertEquals(ChannelMetricProvider.PostVerificationStatus.LOCAL_ERROR, verify().status());
        assertEquals(saved, journal()); assertEquals(PostResult.Status.SUCCESS, read(provider(), request()).status); noCollections();
    }

    @Test public void malformedJournalIsLocalErrorBeforeHttp() throws Exception {
        mutate("capabilitiesJson", "{\"formatVersion\":1,\"capabilities\":[],\"postMetricEvidence\":[{}]}");
        ChannelMetricProvider.PostVerification result = verify();
        assertFalse(result.verified()); assertEquals(PostResult.Failure.LOCAL_ERROR, result.observation().failure);
        assertEquals(0, requests.get());
    }

    @Test public void invalidNumericAnd401ResponsesDoNotAuthorizeOrCreateAttempts() throws Exception {
        responseBody = "{\"data\":[]}"; assertNotVerified();
        responseBody = null; responseCode = 401;
        ChannelMetricProvider.PostVerification denied = verify();
        assertFalse(denied.verified()); assertEquals(SocialError.Code.AUTH_REQUIRED, denied.observation().error.code);
        assertEquals(PostResult.MissingReason.AUTH_REQUIRED, denied.observation().samples.get(0).missingReason);
        assertNull(denied.observation().samples.get(0).value);
        assertEquals(ConnectionStatus.CONNECTED, channels.find(connected.info.channelId).info.connectionStatus);
        assertEquals("[]", journal()); noCollections();
    }

    @Test public void concurrentVerificationsCommitOneJournalIdentity() throws Exception {
        CountDownLatch entered = new CountDownLatch(2), release = new CountDownLatch(1), done = new CountDownLatch(2);
        AtomicInteger verified = new AtomicInteger();
        duringGet = () -> { entered.countDown(); try { assertTrue(release.await(10, TimeUnit.SECONDS)); } catch(InterruptedException e) { throw new AssertionError(e); } };
        ChannelMetricProvider access = provider();
        for (int i=0;i<2;i++) access.verifyPost(request(), PublishedPostMetricBindings.MediaType.IMAGE, value -> {
            assertFalse(db.inTransaction()); if(value.verified()) verified.incrementAndGet(); done.countDown();
        });
        try {
            assertTrue(entered.await(10, TimeUnit.SECONDS)); release.countDown(); assertTrue(done.await(10, TimeUnit.SECONDS));
            assertEquals(1, verified.get()); assertEquals(2, requests.get());
            assertEquals(1, com.google.gson.JsonParser.parseString(journal()).getAsJsonArray().size()); noCollections();
        } finally { release.countDown(); }
    }

    @Test public void cancelDuringGetSuppressesLateCallbackAndJournalWrite() throws Exception {
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        AtomicInteger callbacks = new AtomicInteger(); ExecutorService executor = Executors.newSingleThreadExecutor();
        duringGet = () -> { entered.countDown(); try { assertTrue(release.await(10,TimeUnit.SECONDS)); } catch(InterruptedException e) { throw new AssertionError(e); } };
        OkHttpClient gated = client.newBuilder().dispatcher(new Dispatcher(executor)).build();
        var handle = new ChannelMetricProvider(channels, posts, gated).verifyPost(request(), PublishedPostMetricBindings.MediaType.IMAGE,
                value -> callbacks.incrementAndGet());
        try {
            assertTrue(entered.await(10,TimeUnit.SECONDS)); handle.cancel(); release.countDown();
            executor.submit(() -> {}).get(10,TimeUnit.SECONDS);
            assertEquals(0,callbacks.get()); assertEquals("[]",journal()); noCollections();
        } finally { release.countDown(); executor.shutdownNow(); }
    }

    @Test public void cancelAtJournalCommitBoundaryWaitsForOneAtomicWinner() throws Exception {
        CountDownLatch atCommit = new CountDownLatch(1), releaseCommit = new CountDownLatch(1);
        CountDownLatch callbackDone = new CountDownLatch(1), cancelDone = new CountDownLatch(1);
        AtomicInteger callbacks = new AtomicInteger();
        AtomicReference<ChannelMetricProvider.PostVerification> observed = new AtomicReference<>();
        ChannelMetricProvider access = new ChannelMetricProvider(channels, posts,
                PublishedPostMetricBindings.EvidenceSource.UNVERIFIED, client, () -> {
                    assertTrue(db.inTransaction());
                    atCommit.countDown();
                    try { assertTrue(releaseCommit.await(10, TimeUnit.SECONDS)); }
                    catch (InterruptedException e) { throw new AssertionError(e); }
                });
        var handle = access.verifyPost(request(), PublishedPostMetricBindings.MediaType.IMAGE, result -> {
            assertFalse(db.inTransaction());
            callbacks.incrementAndGet(); observed.set(result); callbackDone.countDown();
        });
        Thread cancelling = new Thread(() -> { handle.cancel(); cancelDone.countDown(); }, "cancel-at-post-commit");
        try {
            assertTrue(atCommit.await(10, TimeUnit.SECONDS));
            cancelling.start();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (cancelling.getState() != Thread.State.BLOCKED && System.nanoTime() < deadline) Thread.yield();
            assertEquals("Cancel must wait on Pending delivery monitor while Room commits",
                    Thread.State.BLOCKED, cancelling.getState());
            assertEquals(1, cancelDone.getCount());
            releaseCommit.countDown();
            assertTrue(callbackDone.await(10, TimeUnit.SECONDS));
            assertTrue(cancelDone.await(10, TimeUnit.SECONDS));
            assertTrue(observed.get().verified());
            assertEquals(1, callbacks.get());
            assertEquals(1, com.google.gson.JsonParser.parseString(journal()).getAsJsonArray().size());
            assertEquals(1, requests.get()); noCollections();
        } finally { releaseCommit.countDown(); cancelling.join(10000); }
    }

    @Test public void cancellationBeforeExecutorAdmissionDoesNoIo() throws Exception {
        ExecutorService executor=Executors.newSingleThreadExecutor(); CountDownLatch release=new CountDownLatch(1);
        executor.submit(() -> { try { release.await(); } catch(InterruptedException e) { Thread.currentThread().interrupt(); } });
        AtomicInteger callbacks=new AtomicInteger();
        OkHttpClient gated=client.newBuilder().dispatcher(new Dispatcher(executor)).build();
        try {
            new ChannelMetricProvider(channels,posts,gated).verifyPost(request(),PublishedPostMetricBindings.MediaType.IMAGE,
                    value -> callbacks.incrementAndGet()).cancel();
            release.countDown(); executor.submit(() -> {}).get(10,TimeUnit.SECONDS);
            assertEquals(0,callbacks.get()); assertEquals(0,requests.get()); assertEquals("[]",journal());
        } finally { release.countDown(); executor.shutdownNow(); }
    }

    @Test public void changedOwnershipDuringProbeCannotAuthorizeResponse() throws Exception {
        duringGet=() -> db.getOpenHelper().getWritableDatabase().execSQL(
                "UPDATE published_posts SET payload=replace(payload,'MO_PHONG-ownership','MO_PHONG-new-owner') WHERE id=?",new Object[]{post.id});
        assertNotVerified(); assertEquals(1,requests.get());
    }

    @Test public void disconnectReconnectAndChannelBRetainIndependentEvidence() throws Exception {
        assertTrue(verify().verified());
        ChannelRepository.Snapshot a = connected; PublishedPost aPost = post;
        ChannelRepository.Snapshot b = channels.save(new OAuthExchangeResponse(UUID.randomUUID().toString(), "INSTAGRAM", "999000000000003",
                "PROFESSIONAL", "MO_PHONG-B", "FAKE-B", null, "bearer", null, "999000000000002",
                Arrays.asList("instagram_basic", "instagram_manage_insights"), "v27.0"));
        connected = b; post = importPost("FAKE-media"); assertTrue(verify().verified()); String bJournal = journal();
        connected = a; post = aPost;
        duringGet = () -> {
            assertEquals(ChannelRepository.DisconnectResult.DISCONNECTED, channels.disconnect(a.scope));
            connected = channels.save(new OAuthExchangeResponse(UUID.randomUUID().toString(), "INSTAGRAM", a.info.externalAccountId,
                    "PROFESSIONAL", "MO_PHONG-A-new", "FAKE-A-new", null, "bearer", null, "999000000000002",
                    Arrays.asList("instagram_basic", "instagram_manage_insights"), "v27.0"));
        };
        assertFalse(verify().verified());
        assertEquals(a.info.connectionRevision+1, connected.info.connectionRevision); assertEquals("[]",journal());
        assertEquals(bJournal,channels.postMetricEvidence(b.info.channelId));
        duringGet = () -> {}; connected=b;
        assertEquals(PostResult.Status.SUCCESS,read(provider(),request()).status); noCollections();
    }

    @Test public void processRestartRestoresOriginalJournal() throws Exception {
        String phase = InstrumentationRegistry.getArguments().getString("postPhase");
        if (phase == null) { assertTrue(verify().verified()); noCollections(); return; }
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences state = context.getSharedPreferences("sp045-post-restart", 0);
        if ("seed".equals(phase)) {
            assertTrue(verify().verified()); noCollections();
            assertTrue(state.edit().putString("journal", journal()).putInt("pid", android.os.Process.myPid()).commit());
        } else {
            assertEquals("resume", phase); assertNotEquals(state.getInt("pid", -1), android.os.Process.myPid());
            String original = state.getString("journal", null); assertNotNull(original); assertEquals(original, journal());
            assertEquals(0, requests.get());
            assertEquals(PostResult.Status.SUCCESS, read(provider(), request()).status);
            assertEquals(original, journal()); assertEquals(1, requests.get()); noCollections();
            channels.disconnect(connected.scope);
        }
    }

    @Test public void productionCollectionRetainsLastGoodAndCommits401BeforeReconnect() throws Exception {
        assertTrue(verify().verified()); noCollections(); ChannelMetricProvider access = provider();
        Snapshot.Scope scope = new Snapshot.Scope(Platform.INSTAGRAM, FollowerRequest.Account.INSTAGRAM_PROFESSIONAL,
                connected.info.channelId, connected.info.externalAccountId, connected.info.connectionRevision);
        RoomSnapshotDao snapshots = new RoomSnapshotDao(db, FollowerResult.Source.API_THAT,
                new RoomPostOwnership(db, FollowerResult.Source.API_THAT));
        AtomicInteger diagnosticBeforeReconnect = new AtomicInteger();
        MetricCollectionCoordinator collector = new MetricCollectionCoordinator(snapshots, FollowerResult.Source.API_THAT,
                access, System::currentTimeMillis, () -> true, (s, outcomes) -> {
                    if (outcomes.get(0).error() != null) {
                        assertEquals(ConnectionStatus.CONNECTED, channels.find(scope.channelId()).info.connectionStatus);
                        assertEquals(SocialError.Code.AUTH_REQUIRED, snapshots.read(scope,FollowerResult.Source.API_THAT,0,Long.MAX_VALUE)
                                .lastAttempt().outcomes().get(0).error().code);
                        diagnosticBeforeReconnect.incrementAndGet();
                    }
                    access.afterCommit(s,outcomes);
                });
        List<MetricJob.PostTarget> targets = Collections.singletonList(new MetricJob.PostTarget(post.externalPostId, PostRequest.Query.IG_REACH, null));
        MetricJob job = MetricJob.fresh(System.currentTimeMillis(),scope,"v27.0",false,targets);
        collector.run(job,0,new MetricCollectionCoordinator.Control());
        SnapshotDao.History good = snapshots.read(scope,FollowerResult.Source.API_THAT,0,Long.MAX_VALUE);
        assertEquals(post.id,good.lastGood().get(0).key().subjectId());
        assertEquals(job.collectionId(),good.lastGood().get(0).key().collectionId());
        assertEquals(Long.valueOf(0),good.lastGood().get(0).sample().value());
        responseCode=401;
        collector.run(MetricJob.fresh(System.currentTimeMillis(),scope,"v27.0",false,targets),0,new MetricCollectionCoordinator.Control());
        SnapshotDao.History failed=snapshots.read(scope,FollowerResult.Source.API_THAT,0,Long.MAX_VALUE);
        assertEquals(good.lastGood().get(0).snapshotId(),failed.lastGood().get(0).snapshotId());
        assertEquals(1,diagnosticBeforeReconnect.get());
        assertEquals(ConnectionStatus.REAUTH_REQUIRED,channels.find(scope.channelId()).info.connectionStatus);
    }

    @Test public void facebookExactReactionProbePersistsIndependentMetricGrant() throws Exception {
        connected=channels.save(new OAuthExchangeResponse(UUID.randomUUID().toString(),"FACEBOOK","999000000000004",
                "PAGE","MO_PHONG-FB","FAKE-FB",null,"bearer",null,null,
                Arrays.asList("pages_read_engagement","pages_read_user_content"),"v27.0"));
        post=importPost("999000000000004_101");
        PostRequest target=new PostRequest(FollowerRequest.Account.FACEBOOK_PAGE,connected.info.channelId,
                connected.info.connectionRevision,connected.info.externalAccountId,post.externalPostId,"v27.0","FAKE-probe",
                PostRequest.Query.FB_REACTIONS,null);
        OkHttpClient facebook=new OkHttpClient.Builder().addInterceptor(chain -> {
            requests.incrementAndGet(); assertFalse(db.inTransaction());
            assertEquals("GET",chain.request().method());
            assertEquals("/v27.0/999000000000004_101/reactions",chain.request().url().encodedPath());
            assertEquals("true",chain.request().url().queryParameter("summary"));
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("MO_PHONG")
                    .body(ResponseBody.create("{\"summary\":{\"total_count\":0}}",MediaType.get("application/json"))).build();
        }).build();
        try {
            ChannelMetricProvider access=new ChannelMetricProvider(channels,posts,facebook);
            CountDownLatch done=new CountDownLatch(1); AtomicReference<ChannelMetricProvider.PostVerification> verified=new AtomicReference<>();
            access.verifyPost(target,PublishedPostMetricBindings.MediaType.TEXT,value -> {verified.set(value);done.countDown();});
            assertTrue(done.await(10,TimeUnit.SECONDS)); assertTrue(verified.get().verified()); noCollections();
            PostResult result=read(access,target); assertEquals(Long.valueOf(0),result.samples.get(0).value);
            assertEquals(PostResult.Metric.REACTION_COUNT,result.definitions.get(0).metricKey);
            assertEquals(2,requests.get());
        } finally {facebook.dispatcher().executorService().shutdownNow();}
    }
}
