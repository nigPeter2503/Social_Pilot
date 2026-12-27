package com.socialpilot.app.core;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.work.ListenableWorker;
import androidx.work.testing.TestListenableWorkerBuilder;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.comment.*;
import com.socialpilot.app.data.local.commentsync.*;
import com.socialpilot.app.data.local.publishedpost.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.remote.instagram.InstagramPostOwnershipAccess;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.repository.comment.*;
import com.socialpilot.app.data.security.*;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.secret.SecretNamespace;
import com.socialpilot.app.domain.contract.social.*;
import java.io.IOException;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.*;
import org.junit.*;

/** Real on-disk Room and Keystore, with every provider GET intercepted on-device. */
public class CommentRoomDeviceTest {
    private static final String MEDIA = "00074";
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final AtomicInteger calls = new AtomicInteger();
    private final BlockingQueue<Reply> replies = new LinkedBlockingQueue<>();
    private final CountDownLatch entered = new CountDownLatch(1);
    private final CountDownLatch release = new CountDownLatch(1);
    private volatile boolean holdResponse;
    private String name;
    private Context context;
    private AppDatabase db;
    private ChannelRepository channels;
    private ChannelCommentAccess access;
    private CommentRepository repo;
    private PublishedPostRepository posts;
    private boolean online = true;
    private String phase;
    private boolean keepDatabase;
    private record Reply(String path, String bearer, int status, String body, String after) {}

    @Before public void setUp() {
        phase = InstrumentationRegistry.getArguments().getString("roomPhase");
        name = phase == null ? "sp041-fixture-" + UUID.randomUUID() : "sp041-worker-recovery";
        context = new ContextWrapper(InstrumentationRegistry.getInstrumentation().getTargetContext()) {
            @Override public Context getApplicationContext() { return this; }
            @Override public SharedPreferences getSharedPreferences(String key, int mode) {
                return super.getSharedPreferences(name + key, mode);
            }
        };
        open();
    }

    private void open() {
        db = AppDatabase.open(context, name);
        channels = new ChannelRepository(db, new EncryptedSecretStore(context, SecretNamespace.SOCIAL_TOKEN));
        OkHttpClient http = new OkHttpClient.Builder().addInterceptor(chain -> {
            Request request = chain.request();
            calls.incrementAndGet();
            Reply reply = replies.poll();
            if (reply == null || !request.method().equals("GET") || !request.url().host().equals("graph.facebook.com")
                    || !request.url().encodedPath().equals("/v27.0/" + reply.path())
                    || !("Bearer " + reply.bearer()).equals(request.header("Authorization"))
                    || !java.util.Objects.equals(reply.after(), request.url().queryParameter("after")))
                throw new IOException("Unexpected fixture request");
            if (holdResponse) {
                entered.countDown();
                try {
                    if (!release.await(10, TimeUnit.SECONDS)) throw new IOException("Fixture response timed out");
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Fixture interrupted");
                }
            }
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                    .code(reply.status()).message("fixture").body(ResponseBody.create(reply.body(),
                            MediaType.get("application/json"))).build();
        }).build();
        access = new ChannelCommentAccess(channels, http);
        CommentRoomStore store = new CommentRoomStore(db);
        posts = PublishedPostRepository.forProduction(store.posts);
        repo = access.repository(store.comments, KeystoreRecordCipher.commentCursors(), () -> online, io, 60_000);
    }

    @After public void close() {
        db.close();
        if (!keepDatabase) {
            context.deleteDatabase(name);
            context.getSharedPreferences("secrets_social_v1", Context.MODE_PRIVATE).edit().clear().commit();
        }
        io.shutdownNow();
    }

    private ChannelRepository.Snapshot connect(boolean ig) {
        var channel = saveFixtureGrant(ig);
        attestFixtureReadCapability(channel);
        return channel;
    }

    private ChannelRepository.Snapshot saveFixtureGrant(boolean ig) {
        OAuthExchangeResponse grant = ig ? new OAuthExchangeResponse("ig-session", "INSTAGRAM", "00017",
                "PROFESSIONAL", "IG fixture", "fixture-ig", null, "bearer", null, "00012",
                Collections.singletonList("instagram_manage_comments"), "v27.0")
                : new OAuthExchangeResponse("fb-session", "FACEBOOK", "00012", "PAGE", "Page fixture",
                        "fixture-fb", null, "bearer", null);
        return channels.save(grant);
    }

    private void attestFixtureReadCapability(ChannelRepository.Snapshot channel) {
        assertTrue(channels.recordCapability(channel.scope, new ChannelCapability(SocialOperation.READ_COMMENTS,
                CapabilityAvailability.AVAILABLE, null, "2026-11-01T00:00:00Z")));
    }

    private void reply(String path, String token, String body) {
        replies.add(new Reply(path, token, 200, body, null));
    }

    private PublishedPost importOwned(ChannelRepository.Snapshot channel) throws IOException {
        boolean ig = channel.info.platform == Platform.INSTAGRAM;
        reply(MEDIA, ig ? "fixture-ig" : "fixture-fb", "{\"id\":\"" + MEDIA + "\",\""
                + (ig ? "owner" : "from") + "\":{\"id\":\"" + channel.info.externalAccountId + "\"}}");
        var result = access.importPost(posts, PublishedPostScope.from(channel.info), MEDIA);
        assertEquals(PublishedPostRepository.Status.COMMITTED, result.status);
        return result.entries.get(0).post;
    }

    @Test public void instagramMetricRootNeedsFreshOwnerButNoCommentGrant() throws Exception {
        var channel = channels.save(new OAuthExchangeResponse("ig-metric-session", "INSTAGRAM", "00017",
                "PROFESSIONAL", "IG metric fixture", "fixture-ig-metric", null, "bearer", null, "00012",
                Collections.singletonList("instagram_basic"), "v27.0"));
        var metricRoot = new InstagramPostOwnershipAccess(channels, new OkHttpClient.Builder()
                .addInterceptor(chain -> {
                    Request request = chain.request();
                    assertEquals("GET", request.method());
                    assertEquals("https://graph.facebook.com/v27.0/00074?fields=id%2Cowner%7Bid%7D",
                            request.url().toString());
                    assertEquals("Bearer fixture-ig-metric", request.header("Authorization"));
                    Reply response = replies.remove();
                    return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                            .code(response.status()).message("fixture")
                            .body(ResponseBody.create(response.body(), MediaType.get("application/json"))).build();
                }).build());
        var scope = PublishedPostScope.from(channel.info);
        replies.add(new Reply(MEDIA, "fixture-ig-metric", 200,
                "{\"id\":\"00074\",\"owner\":{\"id\":\"wrong\"}}", null));
        assertThrows(IOException.class, () -> metricRoot.importPost(posts, scope, MEDIA));
        assertEquals(PublishedPostRepository.Status.MISSING, posts.lookupByExternalId(scope, MEDIA).status);
        replies.add(new Reply(MEDIA, "fixture-ig-metric", 200,
                "{\"id\":\"00074\",\"owner\":{\"id\":\"00017\"}}", null));
        var imported = metricRoot.importPost(posts, scope, MEDIA);
        assertEquals(PublishedPostRepository.Status.COMMITTED, imported.status);
        assertEquals(PublishedPostRepository.Status.FOUND, posts.lookupByExternalId(scope, MEDIA).status);
        assertNotNull(imported.entries.get(0).post.id);
        assertEquals(CapabilityAvailability.UNVERIFIED,
                channels.find(scope.channelId).capability(SocialOperation.READ_COMMENTS).availability);
        assertEquals(CapabilityAvailability.UNVERIFIED,
                channels.find(scope.channelId).capability(SocialOperation.READ_POST_METRICS).availability);
    }

    private CommentPageRequest query(ChannelRepository.Snapshot channel, String id) {
        boolean ig = channel.info.platform == Platform.INSTAGRAM;
        return new CommentPageRequest(ig ? CommentPageRequest.Account.INSTAGRAM_PROFESSIONAL
                : CommentPageRequest.Account.FACEBOOK_PAGE, channel.info.channelId, channel.info.connectionRevision,
                channel.info.externalAccountId, MEDIA, id == null ? CommentPageRequest.Target.POST
                : CommentPageRequest.Target.COMMENT, id == null ? MEDIA : id, null,
                ig ? CommentPageRequest.Query.IG_COMMENTS : CommentPageRequest.Query.FB_TOPLEVEL, 1, null, "v27.0", null);
    }

    private CommentSyncCoordinator.Result pull(CommentPageRequest q) throws Exception {
        BlockingQueue<CommentSyncCoordinator.Result> done = new ArrayBlockingQueue<>(1);
        repo.refresh(q, done::offer);
        var result = done.poll(15, TimeUnit.SECONDS);
        assertNotNull(result);
        return result;
    }

    @Test public void firstInboxQueryPerChannelIsDiscoverableAfterOfflineReopen() throws Exception {
        var fb = saveFixtureGrant(false);
        var ig = saveFixtureGrant(true);
        var fbQuery = query(fb, null);
        var igQuery = query(ig, null);
        var fbScope = PublishedPostScope.from(fb.info);
        var igScope = PublishedPostScope.from(ig.info);

        assertTrue(new CommentRoomStore(db).inboxQueries().isEmpty());
        assertThrows(IOException.class, () -> access.importPost(posts, fbScope, MEDIA));
        assertThrows(IOException.class, () -> access.importPost(posts, igScope, MEDIA));
        assertEquals(0, calls.get());
        assertEquals(PublishedPostRepository.Status.MISSING, posts.lookupByExternalId(fbScope, MEDIA).status);
        assertEquals(PublishedPostRepository.Status.MISSING, posts.lookupByExternalId(igScope, MEDIA).status);

        // The fixture supplies the capability decision. All ownership and comment reads below are intercepted.
        attestFixtureReadCapability(fb);
        attestFixtureReadCapability(ig);
        var fbPost = importOwned(fb);
        var igPost = importOwned(ig);
        assertNotEquals(fbPost.id, igPost.id);
        assertTrue(new CommentRoomStore(db).inboxQueries().isEmpty());

        reply(MEDIA + "/comments", "fixture-fb", "{\"data\":[{\"id\":\"first-fb\"}]}");
        assertEquals(CommentSyncCoordinator.State.COMPLETE, pull(fbQuery).state());
        reply(MEDIA + "/comments", "fixture-ig", "{\"data\":[{\"id\":\"first-ig\"}]}");
        assertEquals(CommentSyncCoordinator.State.COMPLETE, pull(igQuery).state());
        assertEquals(4, calls.get());
        assertTrue(replies.isEmpty());

        db.close();
        online = false;
        open();
        assertEquals(2, new CommentRoomStore(db).inboxQueries().size());
        assertFirstCachedComment(fbQuery, fbPost, "first-fb");
        assertFirstCachedComment(igQuery, igPost, "first-ig");
        assertEquals(4, calls.get());
    }

    private void assertFirstCachedComment(CommentPageRequest query, PublishedPost post, String expectedId) {
        var inbox = new InboxRepository(db, () -> repo);
        var filter = new CommentInbox.Filter(query.channelId, post.id, CommentStore.Handled.ALL);
        var snapshot = inbox.load(filter).snapshot();
        assertEquals(1, snapshot.threads().size());
        assertEquals(CommentRepository.State.OFFLINE_CACHED, snapshot.threads().get(0).view().state());
        assertNotNull(snapshot.threads().get(0).view().lastCompleteSyncAt());
        assertEquals(1, snapshot.rows().size());
        var row = snapshot.rows().get(0);
        assertEquals(query.queryFingerprint, row.query().queryFingerprint);
        assertEquals(expectedId, row.comment().observation.commentId);
    }

    @Test public void importedOwnerAndParentStayBoundToChannelAndRevision() throws Exception {
        var ig = connect(true);
        var fb = connect(false);
        reply(MEDIA, "fixture-ig", "{\"id\":\"00074\",\"owner\":{\"id\":\"00012\"}}");
        assertThrows(IOException.class, () -> access.importPost(posts, PublishedPostScope.from(ig.info), MEDIA));
        assertEquals(PublishedPostRepository.Status.MISSING,
                posts.lookupByExternalId(PublishedPostScope.from(ig.info), MEDIA).status);
        var post = importOwned(ig);
        assertEquals(post.id, importOwned(ig).id);
        assertNotEquals(post.id, importOwned(fb).id);
        var q = query(ig, null);
        reply(MEDIA + "/comments", "fixture-ig", "{\"data\":[{\"id\":\"p\"}]}");
        assertEquals(CommentSyncCoordinator.State.COMPLETE, pull(q).state());
        var child = query(ig, "p");
        reply("p/replies", "fixture-ig", "{\"data\":[{\"id\":\"r\"}]}");
        assertEquals(CommentSyncCoordinator.State.COMPLETE, pull(child).state());
        assertEquals("p", repo.loadCached(child, CommentStore.Handled.ALL).rows().get(0).parentCommentId);
        int sent = calls.get();
        assertEquals("POST_CONFLICT", pull(query(fb, "p")).reason());
        assertEquals(sent, calls.get());
        String otherMedia = "0075";
        reply(otherMedia, "fixture-ig", "{\"id\":\"0075\",\"owner\":{\"id\":\"00017\"}}");
        assertEquals(PublishedPostRepository.Status.COMMITTED,
                access.importPost(posts, PublishedPostScope.from(ig.info), otherMedia).status);
        var wrongMedia = new CommentPageRequest(q.account, q.channelId, q.connectionRevision,
                q.externalAccountId, otherMedia, CommentPageRequest.Target.COMMENT, "p", null,
                q.query, q.pageSize, null, q.apiVersion, null);
        assertEquals("POST_CONFLICT", pull(wrongMedia).reason());
        var wrongVersion = new CommentPageRequest(q.account, q.channelId, q.connectionRevision,
                q.externalAccountId, MEDIA, q.target, MEDIA, null, q.query, q.pageSize, null, "v26.0", null);
        assertEquals("SCOPE_MISMATCH", pull(wrongVersion).reason());
        assertEquals(sent + 1, calls.get());
        replies.add(new Reply(MEDIA + "/comments", "fixture-ig", 401, "{}", null));
        assertEquals(SocialError.Code.AUTH_REQUIRED, pull(q).error().code);
        assertEquals(ConnectionStatus.REAUTH_REQUIRED, channels.find(ig.info.channelId).info.connectionStatus);
        assertEquals(1, repo.loadCached(q, CommentStore.Handled.ALL).rows().size());
        connect(true);
        assertEquals("RETIRED_REVISION", pull(q).reason());
        assertTrue(channels.find(fb.info.channelId).connected());
    }

    @Test public void reconnectReimportsSamePostAndKeepsLocalIdAndOtherChannel() throws Exception {
        var ig = connect(true);
        var fb = connect(false);
        var original = importOwned(ig);
        importOwned(fb);
        var old = query(ig, null);
        var other = query(fb, null);
        reply(MEDIA + "/comments", "fixture-ig", "{\"data\":[{\"id\":\"same\",\"text\":\"old\"}]}");
        assertEquals(CommentSyncCoordinator.State.COMPLETE, pull(old).state());
        reply(MEDIA + "/comments", "fixture-fb", "{\"data\":[{\"id\":\"same\",\"message\":\"other\"}]}");
        assertEquals(CommentSyncCoordinator.State.COMPLETE, pull(other).state());
        String beforeOther = new com.google.gson.Gson().toJson(repo.loadCached(other, CommentStore.Handled.ALL).rows());
        assertEquals(ChannelRepository.DisconnectResult.DISCONNECTED, channels.disconnect(ig.scope));
        repo.afterInvalidation(old.channelId, old.connectionRevision, fp -> {});
        var fresh = connect(true);
        var current = query(fresh, null);
        reply(MEDIA, "fixture-ig", "{\"id\":\"00074\",\"owner\":{\"id\":\"00012\"}}");
        assertThrows(IOException.class, () -> access.importPost(posts, PublishedPostScope.from(fresh.info), MEDIA));
        assertEquals(PublishedPostRepository.Status.SCOPE_MISMATCH,
                posts.lookupByLocalId(PublishedPostScope.from(fresh.info), original.id).status);
        var rebound = importOwned(fresh);
        assertEquals(original.id, rebound.id);
        assertEquals(fresh.info.connectionRevision, rebound.scope.connectionRevision);
        assertEquals(0, repo.loadCached(current, CommentStore.Handled.ALL).rows().size());
        reply(MEDIA + "/comments", "fixture-ig", "{\"data\":[{\"id\":\"same\",\"text\":\"new\"}]}");
        assertEquals(CommentSyncCoordinator.State.COMPLETE, pull(current).state());
        int beforeStale = calls.get();
        var stale = pull(old);
        assertEquals(CommentSyncCoordinator.State.FAILED, stale.state());
        assertEquals("RETIRED_REVISION", stale.reason());
        assertEquals(beforeStale, calls.get());
        repo.afterInvalidation(old.channelId, old.connectionRevision, fp -> {});
        db.close();
        open();
        online = false;
        var cached = repo.loadCached(current, CommentStore.Handled.ALL);
        assertEquals(1, cached.rows().size());
        assertEquals("new", cached.rows().get(0).message);
        assertEquals(original.id, cached.rows().get(0).localPostId);
        assertEquals(beforeOther, new com.google.gson.Gson().toJson(
                repo.loadCached(other, CommentStore.Handled.ALL).rows()));
    }

    @Test public void reconnectDuringGetCannotCommitOrRetireTheOtherChannel() throws Exception {
        var ig = connect(true);
        var fb = connect(false);
        importOwned(ig);
        var fbPost = importOwned(fb);
        var pageQuery = query(fb, null);
        reply(MEDIA + "/comments", "fixture-fb", "{\"data\":[{\"id\":\"same\"}]}");
        assertEquals(CommentSyncCoordinator.State.COMPLETE, pull(pageQuery).state());
        db.getOpenHelper().getWritableDatabase().execSQL("INSERT INTO drafts(topic,createdAt) VALUES ('fixture',1)");
        var stale = query(ig, null);
        reply(MEDIA + "/comments", "fixture-ig", "{\"data\":[{\"id\":\"same\"}]}");
        holdResponse = true;
        var done = new ArrayBlockingQueue<CommentSyncCoordinator.Result>(1);
        repo.refresh(stale, done::offer);
        ChannelRepository.Snapshot replacement;
        try {
            assertTrue(entered.await(10, TimeUnit.SECONDS));
            replacement = connect(true);
        } finally {
            holdResponse = false;
            release.countDown();
        }
        assertEquals("RETIRED_REVISION", done.poll(10, TimeUnit.SECONDS).reason());
        assertNull(db.commentSync().checkpoint(stale.queryFingerprint));
        assertNull(db.commentSync().comment("INSTAGRAM", ig.info.channelId, "same"));
        assertEquals("2026-11-01T00:00:00Z", channels.find(replacement.info.channelId)
                .capability(SocialOperation.READ_COMMENTS).verifiedAt);
        repo.afterInvalidation(stale.channelId, stale.connectionRevision, fingerprint -> {});
        assertNull(db.commentSync().definition(stale.queryFingerprint));
        assertEquals(fbPost.id, posts.lookupByExternalId(PublishedPostScope.from(fb.info), MEDIA).post.id);
        assertEquals(1, repo.loadCached(pageQuery, CommentStore.Handled.ALL).rows().size());
        try (var drafts = db.query("SELECT topic FROM drafts", null)) {
            assertTrue(drafts.moveToFirst());
            assertEquals("fixture", drafts.getString(0));
        }
    }

    @Test public void sameRevisionTombstoneCleanupRetriesCancellationAndIsIdempotent() throws Exception {
        var ig = connect(true);
        var fb = connect(false);
        importOwned(ig);
        importOwned(fb);
        var old = query(ig, null);
        var other = query(fb, null);
        var oldWork = repo.prepareWork(old);
        var otherWork = repo.prepareWork(other);
        reply(MEDIA + "/comments", "fixture-ig", "{\"data\":[{\"id\":\"old\"}]}");
        assertEquals(CommentSyncCoordinator.State.COMPLETE, pull(old).state());
        reply(MEDIA + "/comments", "fixture-fb", "{\"data\":[{\"id\":\"other\"}]}");
        assertEquals(CommentSyncCoordinator.State.COMPLETE, pull(other).state());
        String checkpoint = db.commentSync().checkpoint(old.queryFingerprint);
        assertNotNull(checkpoint);
        var beforeOther = cachedView(other);
        assertEquals(CommentPageWriter.Failure.REVISION_NOT_RETIRED,
                assertThrows(CommentPageWriter.Rejected.class, () -> repo.afterInvalidation(old.channelId,
                        old.connectionRevision, fp -> fail("connected revision"))).reason);
        assertEquals(checkpoint, db.commentSync().checkpoint(old.queryFingerprint));
        assertNotNull(db.commentSync().comment("INSTAGRAM", old.channelId, "old"));
        assertWorkSurvives(oldWork);

        assertEquals(ChannelRepository.DisconnectResult.DISCONNECTED, channels.disconnect(ig.scope));
        var tombstone = channels.find(old.channelId).info;
        assertEquals(old.connectionRevision, tombstone.connectionRevision);
        assertEquals(ConnectionStatus.DISCONNECTED, tombstone.connectionStatus);
        assertThrows(ExecutionException.class, () -> repo.afterInvalidation(old.channelId, old.connectionRevision,
                fp -> { throw new ExecutionException(new IOException("fixture cancellation failure")); }));
        assertEquals(checkpoint, db.commentSync().checkpoint(old.queryFingerprint));
        assertNotNull(db.commentSync().definition(oldWork.fingerprint()));
        assertNotNull(db.commentSync().comment("INSTAGRAM", old.channelId, "old"));
        java.util.List<String> cancelled = new java.util.ArrayList<>();
        repo.afterInvalidation(old.channelId, old.connectionRevision, fp -> {
            assertNotNull(db.commentSync().checkpoint(fp));
            cancelled.add(fp);
        });
        assertEquals(Collections.singletonList(oldWork.fingerprint()), cancelled);
        repo.afterInvalidation(old.channelId, old.connectionRevision, fp -> fail("already cleaned"));
        assertNull(db.commentSync().checkpoint(old.queryFingerprint));
        assertNull(db.commentSync().definition(oldWork.fingerprint()));
        assertNull(db.commentSync().comment("INSTAGRAM", old.channelId, "old"));
        assertEquals(beforeOther, cachedView(other));
        assertWorkSurvives(otherWork);
    }

    @Test public void cleanupAfterNextRevisionPreservesNewQueriesAndOtherChannel() throws Exception {
        var ig = connect(true);
        var fb = connect(false);
        importOwned(ig);
        importOwned(fb);
        var old = query(ig, null);
        var other = query(fb, null);
        var oldWork = repo.prepareWork(old);
        var otherWork = repo.prepareWork(other);
        reply(MEDIA + "/comments", "fixture-ig", "{\"data\":[{\"id\":\"old\"}]}");
        assertEquals(CommentSyncCoordinator.State.COMPLETE, pull(old).state());
        reply(MEDIA + "/comments", "fixture-fb", "{\"data\":[{\"id\":\"other\"}]}");
        assertEquals(CommentSyncCoordinator.State.COMPLETE, pull(other).state());
        // Grant replacement commits r+1 independently of a disconnect cleanup retry.
        var fresh = connect(true);
        assertEquals(old.connectionRevision + 1, fresh.info.connectionRevision);
        String freshMedia = "00075";
        reply(freshMedia, "fixture-ig", "{\"id\":\"00075\",\"owner\":{\"id\":\"00017\"}}");
        assertEquals(PublishedPostRepository.Status.COMMITTED,
                access.importPost(posts, PublishedPostScope.from(fresh.info), freshMedia).status);
        var newer = new CommentPageRequest(old.account, old.channelId, fresh.info.connectionRevision,
                old.externalAccountId, freshMedia, old.target, freshMedia, null, old.query,
                old.pageSize, old.historyFrom, old.apiVersion, null);
        var newWork = repo.prepareWork(newer);
        reply(freshMedia + "/comments", "fixture-ig", "{\"data\":[{\"id\":\"new\"}]}");
        assertEquals(CommentSyncCoordinator.State.COMPLETE, pull(newer).state());
        var beforeNew = cachedView(newer);
        var beforeOther = cachedView(other);
        java.util.List<String> cancelled = new java.util.ArrayList<>();
        for (int pass = 0; pass < 2; pass++) {
            repo.afterInvalidation(old.channelId, old.connectionRevision, cancelled::add);
            assertEquals(Collections.singletonList(oldWork.fingerprint()), cancelled);
            assertNull(db.commentSync().definition(oldWork.fingerprint()));
            assertNull(db.commentSync().comment("INSTAGRAM", old.channelId, "old"));
            assertWorkSurvives(newWork);
            assertWorkSurvives(otherWork);
            assertEquals(beforeNew, cachedView(newer));
            assertEquals(beforeOther, cachedView(other));
        }
    }

    @Test public void sameRevisionDisconnectRejectsLateHttpBeforeAndAfterCleanup() throws Exception {
        var ig = connect(true);
        importOwned(ig);
        var q = query(ig, null);
        repo.prepareWork(q);
        reply(MEDIA + "/comments", "fixture-ig", "{\"data\":[{\"id\":\"cached\"}]}");
        assertEquals(CommentSyncCoordinator.State.COMPLETE, pull(q).state());
        String checkpoint = db.commentSync().checkpoint(q.queryFingerprint);
        reply(MEDIA + "/comments", "fixture-ig", "{\"data\":[{\"id\":\"late\"}]}");
        holdResponse = true;
        var done = new ArrayBlockingQueue<CommentSyncCoordinator.Result>(1);
        repo.refresh(q, done::offer);
        try {
            assertTrue(entered.await(10, TimeUnit.SECONDS));
            assertEquals(ChannelRepository.DisconnectResult.DISCONNECTED, channels.disconnect(ig.scope));
            assertEquals(q.connectionRevision, channels.find(q.channelId).info.connectionRevision);
        } finally {
            holdResponse = false;
            release.countDown();
        }
        assertEquals("DISCONNECTED", done.poll(10, TimeUnit.SECONDS).reason());
        assertNull(db.commentSync().comment("INSTAGRAM", q.channelId, "late"));
        assertEquals(checkpoint, db.commentSync().checkpoint(q.queryFingerprint));
        repo.afterInvalidation(q.channelId, q.connectionRevision, fp -> assertEquals(q.queryFingerprint, fp));
        assertNull(db.commentSync().definition(q.queryFingerprint));
        assertNull(db.commentSync().comment("INSTAGRAM", q.channelId, "late"));
        assertNull(db.commentSync().comment("INSTAGRAM", q.channelId, "cached"));
    }

    @Test public void checkpointFailureRollsBackCommentAndMembership() throws Exception {
        var fb = connect(false);
        importOwned(fb);
        var q = query(fb, null);
        db.getOpenHelper().getWritableDatabase().execSQL("CREATE TRIGGER reject_page BEFORE UPDATE OF checkpoint"
                + " ON comment_queries BEGIN SELECT RAISE(ABORT,'fixture'); END");
        reply(MEDIA + "/comments", "fixture-fb", "{\"data\":[{\"id\":\"c\"}]}");
        assertEquals("STORAGE", pull(q).reason());
        db.close();
        open();
        var view = repo.loadCached(q, CommentStore.Handled.ALL);
        assertTrue(view.rows().isEmpty());
        assertNull(view.paging());
        assertEquals("STORAGE", view.failure());
        assertNull(db.commentSync().comment("FACEBOOK", fb.info.channelId, "c"));
        try (var members = db.query("SELECT COUNT(*) FROM comment_membership", null)) {
            assertTrue(members.moveToFirst());
            assertEquals(0, members.getInt(0));
        }
    }

    @Test public void productionRoomCancellationKeepsOtherAndNewRevisionWork() throws Exception {
        var app = (CommentDeviceRunner.FixtureApp) InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getApplicationContext();
        var workers = Executors.newFixedThreadPool(3);
        var original = androidx.work.impl.WorkManagerImpl.getInstance(app);
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(app,
                new androidx.work.Configuration.Builder().setExecutor(workers).build());
        var wm = androidx.work.WorkManager.getInstance(app);
        var driver = androidx.work.testing.WorkManagerTestInitHelper.getTestDriver(app);
        app.roomRepository = repo;
        try {
            var ig = connect(true);
            var fb = connect(false);
            importOwned(ig);
            importOwned(fb);
            var old = query(ig, null);
            var other = query(fb, null);
            reply(MEDIA + "/comments", "fixture-ig", "{\"data\":[{\"id\":\"parent\"}]}");
            assertEquals(CommentSyncCoordinator.State.COMPLETE, pull(old).state());
            reply(MEDIA + "/comments", "fixture-fb", "{\"data\":[{\"id\":\"other\"}]}");
            assertEquals(CommentSyncCoordinator.State.COMPLETE, pull(other).state());
            String beforeOther = cachedView(other);
            holdResponse = true;
            reply(MEDIA + "/comments", "fixture-ig", "{\"data\":[{\"id\":\"late\"}]}");
            UUID active = enqueueRoomWork(app, old);
            UUID waiting = enqueueRoomWork(app, query(ig, "parent"));
            UUID otherWork = enqueueRoomWork(app, other);
            driver.setAllConstraintsMet(active);
            assertTrue(entered.await(10, TimeUnit.SECONDS));
            assertEquals(androidx.work.WorkInfo.State.RUNNING, wm.getWorkInfoById(active).get().getState());
            assertEquals(CommentPageWriter.Failure.REVISION_NOT_RETIRED,
                    assertThrows(CommentPageWriter.Rejected.class, () -> CommentSyncWorker.afterInvalidation(
                            app, repo, old.channelId, old.connectionRevision)).reason);
            assertEquals(androidx.work.WorkInfo.State.ENQUEUED, wm.getWorkInfoById(waiting).get().getState());
            assertEquals(ChannelRepository.DisconnectResult.DISCONNECTED, channels.disconnect(ig.scope));
            assertEquals(old.connectionRevision, channels.find(old.channelId).info.connectionRevision);
            CommentSyncWorker.afterInvalidation(app, repo, old.channelId, old.connectionRevision);
            holdResponse = false;
            release.countDown();
            assertEquals(androidx.work.WorkInfo.State.CANCELLED, wm.getWorkInfoById(active).get().getState());
            assertEquals(androidx.work.WorkInfo.State.CANCELLED, wm.getWorkInfoById(waiting).get().getState());
            assertNull(db.commentSync().definition(old.queryFingerprint));
            assertNull(db.commentSync().comment("INSTAGRAM", old.channelId, "late"));
            assertNull(db.commentSync().comment("INSTAGRAM", old.channelId, "parent"));
            assertEquals(beforeOther, cachedView(other));
            assertEquals(androidx.work.WorkInfo.State.ENQUEUED, wm.getWorkInfoById(otherWork).get().getState());
            var fresh = connect(true);
            assertEquals(old.connectionRevision + 1, fresh.info.connectionRevision);
            reply("00075", "fixture-ig", "{\"id\":\"00075\",\"owner\":{\"id\":\"00017\"}}");
            assertEquals(PublishedPostRepository.Status.COMMITTED,
                    access.importPost(posts, PublishedPostScope.from(fresh.info), "00075").status);
            var newer = new CommentPageRequest(old.account, old.channelId, fresh.info.connectionRevision,
                    old.externalAccountId, "00075", old.target, "00075", null, old.query,
                    old.pageSize, old.historyFrom, old.apiVersion, null);
            reply("00075/comments", "fixture-ig", "{\"data\":[{\"id\":\"new\"}]}");
            assertEquals(CommentSyncCoordinator.State.COMPLETE, pull(newer).state());
            UUID newWork = enqueueRoomWork(app, newer);
            String beforeNew = cachedView(newer);
            CommentSyncWorker.afterInvalidation(app, repo, old.channelId, old.connectionRevision);
            assertEquals(beforeNew, cachedView(newer));
            assertEquals(beforeOther, cachedView(other));
            assertEquals(androidx.work.WorkInfo.State.ENQUEUED, wm.getWorkInfoById(newWork).get().getState());
            assertEquals(androidx.work.WorkInfo.State.ENQUEUED, wm.getWorkInfoById(otherWork).get().getState());
        } finally {
            holdResponse = false;
            release.countDown();
            try {
                wm.cancelAllWork().getResult().get(10, TimeUnit.SECONDS);
                androidx.work.testing.WorkManagerTestInitHelper.closeWorkDatabase();
            } finally {
                androidx.work.impl.WorkManagerImpl.setDelegate(original);
                app.roomRepository = null;
                workers.shutdownNow();
            }
        }
    }

    private UUID enqueueRoomWork(Context app, CommentPageRequest query) throws Exception {
        CommentSyncWorker.enqueue(app, repo, query).getResult().get(10, TimeUnit.SECONDS);
        for (var info : androidx.work.WorkManager.getInstance(app)
                .getWorkInfosForUniqueWork(CommentSyncWorker.uniqueName(query.queryFingerprint)).get())
            if (!info.getState().isFinished()) return info.getId();
        throw new AssertionError("Missing Room-backed work");
    }

    private void finishQueuedWork() throws Exception {
        var app = (CommentDeviceRunner.FixtureApp) InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getApplicationContext();
        var mark = context.getSharedPreferences("recovery", 0);
        assertNotEquals(mark.getInt("pid", -1), android.os.Process.myPid());
        var ig = channels.list().get(0);
        var q = query(ig, null);
        online = false;
        assertEquals(1, repo.loadCached(q, CommentStore.Handled.ALL).rows().size());
        assertEquals(mark.getString("post", null), posts.lookupByExternalId(PublishedPostScope.from(ig.info), MEDIA).post.id);
        var wm = androidx.work.WorkManager.getInstance(app);
        var id = UUID.fromString(mark.getString("work", null));
        assertEquals(androidx.work.WorkInfo.State.ENQUEUED, wm.getWorkInfoById(id).get().getState());
        replies.add(new Reply(MEDIA + "/comments", "fixture-ig", 200,
                "{\"data\":[{\"id\":\"c1\"},{\"id\":\"c2\"}]}", "opaque-fixture"));
        app.roomRepository = repo;
        online = true;
        try {
            CommentWorkDeviceTest.shell("svc wifi enable");
            CommentWorkDeviceTest.shell("svc data enable");
            long end = android.os.SystemClock.elapsedRealtime() + 90_000;
            androidx.work.WorkInfo info;
            do {
                info = wm.getWorkInfoById(id).get(5, TimeUnit.SECONDS);
                if (info.getState().isFinished()) break;
                android.os.SystemClock.sleep(150);
            } while (android.os.SystemClock.elapsedRealtime() < end);
            assertEquals(androidx.work.WorkInfo.State.SUCCEEDED, info.getState());
            assertEquals("COMPLETE", info.getOutputData().getString("state"));
            assertEquals(1, calls.get());
            online = false;
            var view = repo.loadCached(q, CommentStore.Handled.ALL);
            assertEquals(CommentRepository.State.OFFLINE_CACHED, view.state());
            assertEquals(2, view.rows().size());
            assertNotNull(view.lastCompleteSyncAt());
        } finally {
            app.roomRepository = null;
            mark.edit().clear().commit();
        }
    }

    private class WorkerContext extends ContextWrapper implements CommentSyncWorker.Provider {
        WorkerContext() { super(context); }
        @Override public Context getApplicationContext() { return this; }
        @Override public CommentRepository comments() { return repo; }
    }

    // Room materializes fresh DTOs on every read; compare values, including provenance.
    private String cachedView(CommentPageRequest q) {
        return new com.google.gson.Gson().toJson(repo.loadCached(q, CommentStore.Handled.ALL));
    }

    private void assertWorkSurvives(CommentCache.WorkKey key) {
        assertNotNull(db.commentSync().definition(key.fingerprint()));
        var worker = TestListenableWorkerBuilder.from(new WorkerContext(), CommentSyncWorker.class)
                .setInputData(CommentSyncWorker.encode(key)).build();
        assertTrue(worker.doWork() instanceof ListenableWorker.Result.Success);
    }

    @Test public void reopenedWorkerUsesEncryptedCursorAndKeepsOfflineRows() throws Exception {
        if ("resume".equals(phase)) {
            finishQueuedWork();
            return;
        }
        var ig = connect(true);
        var post = importOwned(ig);
        var q = query(ig, null);
        var work = CommentSyncWorker.encode(repo.prepareWork(q));
        String edge = MEDIA + "/comments";
        reply(edge, "fixture-ig", "{\"data\":[{\"id\":\"c1\"}],\"paging\":{\"next\":\"redacted-next\","
                + "\"cursors\":{\"after\":\"opaque-fixture\"}}}");
        replies.add(new Reply(edge, "fixture-ig", 403, "{}", "opaque-fixture"));
        assertEquals(CommentSyncCoordinator.State.FAILED, pull(q).state());
        var partial = repo.loadCached(q, CommentStore.Handled.ALL);
        assertEquals(CommentCheckpoint.State.MORE, partial.paging());
        assertNull(partial.lastCompleteSyncAt());
        assertEquals(1, partial.rows().size());
        String cp = db.commentSync().checkpoint(q.queryFingerprint);
        assertFalse(cp.contains("opaque-fixture"));
        assertFalse(cp.contains("redacted-next"));
        if ("queue".equals(phase)) {
            var wm = androidx.work.WorkManager.getInstance(context);
            CommentSyncWorker.enqueue(context, repo, q).getResult().get(10, TimeUnit.SECONDS);
            var workInfo = wm.getWorkInfosForUniqueWork(CommentSyncWorker.uniqueName(q.queryFingerprint))
                    .get(10, TimeUnit.SECONDS).get(0);
            assertEquals(androidx.work.WorkInfo.State.ENQUEUED, workInfo.getState());
            assertTrue(context.getSharedPreferences("recovery", 0).edit()
                    .putString("work", workInfo.getId().toString()).putString("post", post.id)
                    .putInt("pid", android.os.Process.myPid()).commit());
            keepDatabase = true;
            return;
        }
        db.close();
        open();
        assertEquals(post.id, posts.lookupByExternalId(PublishedPostScope.from(ig.info), MEDIA).post.id);
        replies.add(new Reply(edge, "fixture-ig", 200, "{\"data\":[{\"id\":\"c1\"},{\"id\":\"c2\"}]}", "opaque-fixture"));
        var worker = TestListenableWorkerBuilder.from(new WorkerContext(), CommentSyncWorker.class)
                .setInputData(work).build();
        assertTrue(worker.doWork() instanceof ListenableWorker.Result.Success);
        db.close();
        open();
        online = false;
        var view = repo.loadCached(q, CommentStore.Handled.ALL);
        assertEquals(CommentRepository.State.OFFLINE_CACHED, view.state());
        assertEquals(2, view.rows().size());
        assertEquals(CommentCheckpoint.State.COMPLETE, view.paging());
        assertNotNull(view.lastCompleteSyncAt());
        assertTrue(replies.isEmpty());
    }
}
