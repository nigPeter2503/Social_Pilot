package com.socialpilot.app.data.repository;

import static org.junit.Assert.*;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.comment.*;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.publishedpost.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.comment.*;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.secret.*;
import com.socialpilot.app.domain.contract.social.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.crypto.spec.SecretKeySpec;
import okhttp3.*;
import org.junit.*;

/** Synthetic Graph response through production adapter/Room; no provider or paid calls. */
public final class CommentBootstrapFlowDeviceTest {
    private AppDatabase db;
    private String name;
    private ChannelRepository channels;
    private CommentRoomStore store;
    private PublishedPostRepository posts;
    private ChannelCommentAccess access;
    private CommentRepository comments;
    private OkHttpClient client;
    private final ExecutorService io=Executors.newFixedThreadPool(2);
    private final AtomicInteger calls=new AtomicInteger();
    private volatile int status=200;
    private volatile Runnable onRead=()->{};
    private volatile java.util.function.Consumer<String> onPostRead=postId->{};
    private volatile String limit;
    private volatile String ownerId;
    private volatile boolean pagedImport;
    private final AtomicInteger ownershipCalls = new AtomicInteger();
    private final Map<SecretRef,SecretRead> secrets=new HashMap<>();
    private final SecretStore secretStore=new SecretStore(){
        public SecretNamespace namespace(){return SecretNamespace.SOCIAL_TOKEN;}
        public synchronized String write(SecretRef ref,String value){String rev=UUID.randomUUID().toString();secrets.put(ref,SecretRead.success(value,rev));return rev;}
        public synchronized SecretRead read(SecretRef ref){return secrets.getOrDefault(ref,SecretRead.missing());}
        public synchronized void delete(SecretRef ref){secrets.remove(ref);}
    };
    @Before public void open(){
        name="comment-bootstrap-flow-"+UUID.randomUUID()+".db";
        db=AppDatabase.open(InstrumentationRegistry.getInstrumentation().getTargetContext(),name);
        channels=new ChannelRepository(db,secretStore);store=new CommentRoomStore(db);posts=PublishedPostRepository.forProduction(store.posts);
        client=new OkHttpClient.Builder().addInterceptor(chain->{
            assertEquals("graph.facebook.com",chain.request().url().host());
            assertEquals("GET", chain.request().method());
            String fields = chain.request().url().queryParameter("fields");
            if ("id,from{id}".equals(fields) || "id,owner{id}".equals(fields)) {
                ownershipCalls.incrementAndGet();
                String field = fields.startsWith("id,from") ? "from" : "owner";
                String body = "{\"id\":\"" + chain.request().url().pathSegments().get(1)
                        + "\",\"" + field + "\":{\"id\":\"" + ownerId + "\"}}";
                return response(chain, 200, body);
            }
            if (pagedImport) {
                calls.incrementAndGet();
                boolean second = chain.request().url().queryParameter("after") != null;
                if (second) assertEquals("page-two", chain.request().url().queryParameter("after"));
                String id = second ? "second-01" : "shared-01";
                String paging = second ? "" : "{\"next\":\"https://graph.facebook.com/next\","
                        + "\"cursors\":{\"after\":\"page-two\"}}";
                return response(chain, 200, "{\"data\":[{\"id\":\"" + id
                        + "\",\"message\":\"MO_PHONG\",\"text\":\"MO_PHONG\"}],\"paging\":"
                        + (second ? "{}" : paging) + "}");
            }
            calls.incrementAndGet();limit=chain.request().url().queryParameter("limit");
            onRead.run();
            String postId=chain.request().url().pathSegments().get(1);
            onPostRead.accept(postId);
            String body=status==200?"{\"data\":[{\"id\":\"qa-comment-"+postId+"\",\"message\":\"MO_PHONG\",\"text\":\"MO_PHONG\"}],\"paging\":{}}"
                    :"{\"error\":{\"code\":10,\"message\":\"synthetic denial\"}}";
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(status).message("QA synthetic")
                    .header("Retry-After","60").body(ResponseBody.create(body,MediaType.get("application/json"))).build();
        }).build();
        access=new ChannelCommentAccess(channels,client);
        comments=access.repository(store.comments,new CommentCursorCodec(new SecretKeySpec(new byte[32],"AES")),()->true,io,300000);
    }
    private static Response response(Interceptor.Chain chain, int code, String body) {
        return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(code).message("QA synthetic").body(ResponseBody.create(body,
                        MediaType.get("application/json"))).build();
    }

    @After public void close() throws Exception {
        io.shutdownNow();io.awaitTermination(10,TimeUnit.SECONDS);
        client.dispatcher().executorService().shutdownNow();client.dispatcher().executorService().awaitTermination(10,TimeUnit.SECONDS);
        db.close();InstrumentationRegistry.getInstrumentation().getTargetContext().deleteDatabase(name);
    }
    private ChannelRepository.Snapshot grant(boolean ig,String session,boolean scoped){
        List<String> scopes=scoped?ig?List.of("pages_read_engagement","instagram_basic","instagram_manage_comments")
                :List.of("pages_read_engagement","pages_read_user_content"):List.of();
        return channels.save(new OAuthExchangeResponse(session,ig?"INSTAGRAM":"FACEBOOK",ig?"111111":"qa-page",ig?"PROFESSIONAL":"PAGE","QA",
                "synthetic-not-a-token",null,"Bearer",null,ig?"222222":null,scopes,"v27.0"));
    }
    private PublishedPost post(ChannelRepository.Snapshot channel){
        return post(channel,"qa-post");
    }
    private PublishedPost post(ChannelRepository.Snapshot channel,String postId){
        var scope=PublishedPostScope.from(channel.info);
        return posts.upsert(new PublishedPostInput(scope,postId,new PublishedPostInput.Ownership(scope,postId,"qa-owner"),
                "MO_PHONG",null,null,null,1000,PublishedPostInput.Source.API_THAT,"qa-metadata")).entries.get(0).post;
    }
    private CommentSyncCoordinator.Result refresh(CommentPageRequest q) throws Exception {
        var done=new CountDownLatch(1);var result=new AtomicReference<CommentSyncCoordinator.Result>();
        comments.refresh(q,r->{result.set(r);done.countDown();});assertTrue(done.await(10,TimeUnit.SECONDS));return result.get();
    }
    @Test public void importsOwnedPostsWithUnverifiedReadAndTraversesBothPages() throws Exception {
        pagedImport = true;
        var inbox = new InboxRepository(db, () -> comments);
        for (boolean ig : new boolean[]{false, true}) {
            var channel = grant(ig, "import", true);
            ownerId = channel.info.externalAccountId;
            var scope = PublishedPostScope.from(channel.info);
            String postId = ig ? "444444" : "qa-page_333333";
            var query = access.importAndBootstrap(posts, scope, postId, comments);
            assertEquals(CapabilityAvailability.UNVERIFIED,
                    channels.find(scope.channelId).capability(SocialOperation.READ_COMMENTS).availability);
            assertEquals(CommentSyncCoordinator.State.COMPLETE, refresh(query).state());
            assertEquals(CapabilityAvailability.AVAILABLE,
                    channels.find(scope.channelId).capability(SocialOperation.READ_COMMENTS).availability);
            var cache = comments.loadCached(query, CommentStore.Handled.ALL);
            assertEquals(Set.of("shared-01", "second-01"), cache.rows().stream()
                    .map(row -> row.observation.commentId).collect(java.util.stream.Collectors.toSet()));
            assertNotNull(cache.lastCompleteSyncAt());

            String localId = posts.lookupByExternalId(scope, postId).post.id;
            var filter = new CommentInbox.Filter(scope.channelId, localId, CommentStore.Handled.ALL);
            var shared = inbox.load(filter).snapshot().rows().stream()
                    .filter(row -> row.comment().observation.commentId.equals("shared-01")).findFirst().orElseThrow();
            assertTrue(store.markHandled(shared, true));
            assertEquals(CommentSyncCoordinator.State.COMPLETE, refresh(query).state());
            var handled = new CommentInbox.Filter(scope.channelId, localId, CommentStore.Handled.HANDLED);
            assertEquals(1, inbox.load(handled).snapshot().rows().size());
            assertTrue(store.markHandled(inbox.load(handled).snapshot().rows().get(0), false));
            assertTrue(inbox.load(handled).snapshot().rows().isEmpty());
        }
        assertEquals(2, ownershipCalls.get());
        assertEquals(8, calls.get());
        assertEquals(4, inbox.load(new CommentInbox.Filter(null, null, CommentStore.Handled.ALL))
                .snapshot().rows().size());
    }

    @Test public void importRejectsWrongOwnerAndMissingScopesBeforeQuery() throws Exception {
        var scoped = grant(false, "scoped-import", true);
        ownerId = "different-owner";
        assertThrows(java.io.IOException.class, () -> access.importAndBootstrap(posts,
                PublishedPostScope.from(scoped.info), "qa-page_333333", comments));
        var missing = grant(false, "missing-import", false);
        assertThrows(java.io.IOException.class, () -> access.importAndBootstrap(posts,
                PublishedPostScope.from(missing.info), "qa-page_444444", comments));
        assertEquals(1, ownershipCalls.get());
        assertEquals(0, calls.get());
        assertTrue(store.inboxQueries().isEmpty());
    }

    @Test public void concurrentFirstReadsAcceptSameGrantPromotion() throws Exception {
        concurrentPosts(false);
    }
    @Test public void concurrentAvailableReadsAcceptSameGrantVerification() throws Exception {
        concurrentPosts(true);
    }
    private void concurrentPosts(boolean available) throws Exception {
        var channel=grant(false,"concurrent",true);
        if(available) channels.recordCapability(channel.scope,new ChannelCapability(SocialOperation.READ_COMMENTS,
                CapabilityAvailability.AVAILABLE,"QA_VERIFIED","2026-01-01T00:00:00Z"));
        var first=access.bootstrapPostQuery(post(channel,"qa-first"),comments);
        var second=access.bootstrapPostQuery(post(channel,"qa-second"),comments);
        var barrier=new CyclicBarrier(2);var firstDone=new CountDownLatch(1);var bothDone=new CountDownLatch(2);
        var results=new ConcurrentHashMap<String,CommentSyncCoordinator.Result>();
        onPostRead=postId->{
            try {
                barrier.await(10,TimeUnit.SECONDS);
                // Both bindings are pinned before the first request promotes the capability.
                if(postId.equals("qa-second")) assertTrue(firstDone.await(10,TimeUnit.SECONDS));
            } catch(Exception e){throw new AssertionError(e);}
        };
        comments.refresh(first,r->{results.put(first.postId,r);firstDone.countDown();bothDone.countDown();});
        comments.refresh(second,r->{results.put(second.postId,r);bothDone.countDown();});
        assertTrue(bothDone.await(20,TimeUnit.SECONDS));assertEquals(2,calls.get());
        for(var query:List.of(first,second)) {
            assertEquals(query.postId,CommentSyncCoordinator.State.COMPLETE,results.get(query.postId).state());
            var cached=comments.loadCached(query,CommentStore.Handled.ALL);
            assertEquals(1,cached.rows().size());
            assertEquals("qa-comment-"+query.postId,cached.rows().get(0).observation.commentId);
            assertNotNull(cached.lastCompleteSyncAt());
        }
    }
    @Test public void firstReadVerifiesBothPlatformsAndCommitsRoomWithoutPretendingAvailable() throws Exception {
        for(boolean ig:new boolean[]{false,true}){
            var channel=grant(ig,"first",true);var post=post(channel);
            assertEquals(CapabilityAvailability.UNVERIFIED,channel.capability(SocialOperation.READ_COMMENTS).availability);
            var q=access.bootstrapPostQuery(post,comments);assertNotNull(q);assertEquals(ig?1:2,q.pageSize);
            onRead=()->assertEquals(CapabilityAvailability.UNVERIFIED,channels.find(channel.info.channelId).capability(SocialOperation.READ_COMMENTS).availability);
            assertEquals(CommentSyncCoordinator.State.COMPLETE,refresh(q).state());assertEquals(String.valueOf(q.pageSize),limit);
            assertEquals(CapabilityAvailability.AVAILABLE,channels.find(q.channelId).capability(SocialOperation.READ_COMMENTS).availability);
            var view=comments.loadCached(q,CommentStore.Handled.ALL);assertEquals(1,view.rows().size());assertNotNull(view.lastCompleteSyncAt());
            var inbox=new InboxRepository(db,()->comments);var all=inbox.load(new CommentInbox.Filter(q.channelId,post.id,CommentStore.Handled.ALL));
            assertEquals(1,all.snapshot().rows().size());assertTrue(store.markHandled(all.snapshot().rows().get(0),true));
            assertEquals(1,inbox.load(new CommentInbox.Filter(q.channelId,post.id,CommentStore.Handled.HANDLED)).snapshot().rows().size());
            assertTrue(inbox.load(new CommentInbox.Filter(q.channelId,post.id,CommentStore.Handled.UNHANDLED)).snapshot().rows().isEmpty());
        }
        assertEquals(2,calls.get());
    }
    @Test public void missingGrantAndExplicitDenialCannotBootstrap(){
        var channel=grant(false,"missing",false);assertNull(access.bootstrapPostQuery(post(channel),comments));
        var allowed=grant(true,"scoped",true);var target=post(allowed);
        channels.recordCapability(allowed.scope,new ChannelCapability(SocialOperation.READ_COMMENTS,CapabilityAvailability.PERMISSION_REQUIRED,"QA_DENIED","2026-12-28T00:00:00Z"));
        assertNull(access.bootstrapPostQuery(target,comments));assertEquals(0,calls.get());
    }
    @Test public void failedProbeKeepsUnavailableAndPersistsFailure() throws Exception {
        var channel=grant(false,"denied",true);var q=access.bootstrapPostQuery(post(channel),comments);status=403;
        assertEquals(CommentSyncCoordinator.State.FAILED,refresh(q).state());assertEquals(1,calls.get());
        assertEquals(CapabilityAvailability.UNVERIFIED,channels.find(q.channelId).capability(SocialOperation.READ_COMMENTS).availability);
        var view=comments.loadCached(q,CommentStore.Handled.ALL);assertEquals("PROVIDER_ERROR",view.failure());assertTrue(view.rows().isEmpty());
        new InboxRepository(db,()->comments).load(new CommentInbox.Filter(null,null,CommentStore.Handled.ALL));assertEquals(1,calls.get());
    }
    @Test public void rateLimitUsesExistingBackoffWithoutPromotingCapability() throws Exception {
        var channel=grant(false,"rate",true);var q=access.bootstrapPostQuery(post(channel),comments);status=429;
        refresh(q);assertEquals(CommentSyncCoordinator.State.WAIT,refresh(q).state());assertEquals(1,calls.get());
        assertEquals(CapabilityAvailability.UNVERIFIED,channels.find(q.channelId).capability(SocialOperation.READ_COMMENTS).availability);
    }
    @Test public void grantReplacementDuringReadRejectsLatePageAndVerification() throws Exception {
        var channel=grant(false,"old",true);var q=access.bootstrapPostQuery(post(channel),comments);
        onRead=()->grant(false,"replacement",true);assertNotEquals(CommentSyncCoordinator.State.COMPLETE,refresh(q).state());
        assertEquals(1,calls.get());assertEquals(CapabilityAvailability.UNVERIFIED,channels.find(q.channelId).capability(SocialOperation.READ_COMMENTS).availability);
        assertTrue(store.inboxQueries().isEmpty());
    }
    @Test public void permissionDenialDuringReadIsNotASiblingPromotion() throws Exception {
        var channel=grant(false,"deny-in-flight",true);var q=access.bootstrapPostQuery(post(channel),comments);
        onRead=()->channels.recordCapability(channel.scope,new ChannelCapability(SocialOperation.READ_COMMENTS,
                CapabilityAvailability.PERMISSION_REQUIRED,"QA_DENIED","2026-12-28T00:00:00Z"));
        assertNotEquals(CommentSyncCoordinator.State.COMPLETE,refresh(q).state());
        assertEquals(CapabilityAvailability.PERMISSION_REQUIRED,
                channels.find(q.channelId).capability(SocialOperation.READ_COMMENTS).availability);
        assertTrue(comments.loadCached(q,CommentStore.Handled.ALL).rows().isEmpty());
    }
    @Test public void ownershipEvidenceChangeDuringReadRejectsLatePage() throws Exception {
        var channel=grant(false,"ownership",true);var target=post(channel);
        var q=access.bootstrapPostQuery(target,comments);
        onRead=()->assertEquals(PublishedPostRepository.Status.COMMITTED,posts.revalidateOwnership(
                new PublishedPostInput.Ownership(target.scope,target.externalPostId,"qa-owner-replaced"),2000).status);
        assertNotEquals(CommentSyncCoordinator.State.COMPLETE,refresh(q).state());
        assertTrue(comments.loadCached(q,CommentStore.Handled.ALL).rows().isEmpty());
    }
    @Test public void cancelBeforeResponseDoesNotVerifyOrDeliver() throws Exception {
        var channel=grant(false,"cancel",true);var q=access.bootstrapPostQuery(post(channel),comments);
        var entered=new CountDownLatch(1);var release=new CountDownLatch(1);var callbacks=new AtomicInteger();
        onRead=()->{entered.countDown();try{assertTrue(release.await(10,TimeUnit.SECONDS));}catch(InterruptedException e){throw new AssertionError(e);}};
        var task=comments.refresh(q,r->callbacks.incrementAndGet());assertTrue(entered.await(10,TimeUnit.SECONDS));task.cancel();release.countDown();
        io.submit(()->{}).get(10,TimeUnit.SECONDS);client.dispatcher().executorService().shutdown();
        assertTrue(client.dispatcher().executorService().awaitTermination(10,TimeUnit.SECONDS));
        assertEquals(0,callbacks.get());assertEquals(CapabilityAvailability.UNVERIFIED,channels.find(q.channelId).capability(SocialOperation.READ_COMMENTS).availability);
        assertTrue(comments.loadCached(q,CommentStore.Handled.ALL).rows().isEmpty());
    }
}
