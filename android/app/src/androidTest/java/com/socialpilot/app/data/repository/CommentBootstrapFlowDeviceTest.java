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
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final AtomicInteger calls=new AtomicInteger();
    private volatile int status=200;
    private volatile Runnable onRead=()->{};
    private volatile String limit;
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
            assertEquals("GET",chain.request().method());calls.incrementAndGet();limit=chain.request().url().queryParameter("limit");
            onRead.run();
            String body=status==200?"{\"data\":[{\"id\":\"qa-comment\",\"message\":\"MO_PHONG\",\"text\":\"MO_PHONG\"}],\"paging\":{}}"
                    :"{\"error\":{\"code\":10,\"message\":\"synthetic denial\"}}";
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(status).message("QA synthetic")
                    .header("Retry-After","60").body(ResponseBody.create(body,MediaType.get("application/json"))).build();
        }).build();
        access=new ChannelCommentAccess(channels,client);
        comments=access.repository(store.comments,new CommentCursorCodec(new SecretKeySpec(new byte[32],"AES")),()->true,io,300000);
    }
    @After public void close() throws Exception {
        io.shutdownNow();io.awaitTermination(10,TimeUnit.SECONDS);
        client.dispatcher().executorService().shutdownNow();client.dispatcher().executorService().awaitTermination(10,TimeUnit.SECONDS);
        db.close();InstrumentationRegistry.getInstrumentation().getTargetContext().deleteDatabase(name);
    }
    private ChannelRepository.Snapshot grant(boolean ig,String session,boolean scoped){
        List<String> scopes=scoped?ig?List.of("pages_read_engagement","instagram_basic","instagram_manage_comments")
                :List.of("pages_read_engagement","pages_read_user_content"):List.of();
        return channels.save(new OAuthExchangeResponse(session,ig?"INSTAGRAM":"FACEBOOK",ig?"qa-ig":"qa-page",ig?"PROFESSIONAL":"PAGE","QA",
                "synthetic-not-a-token",null,"Bearer",null,ig?"qa-linked-page":null,scopes,"v27.0"));
    }
    private PublishedPost post(ChannelRepository.Snapshot channel){
        var scope=PublishedPostScope.from(channel.info);
        return posts.upsert(new PublishedPostInput(scope,"qa-post",new PublishedPostInput.Ownership(scope,"qa-post","qa-owner"),
                "MO_PHONG",null,null,null,1000,PublishedPostInput.Source.API_THAT,"qa-metadata")).entries.get(0).post;
    }
    private CommentSyncCoordinator.Result refresh(CommentPageRequest q) throws Exception {
        var done=new CountDownLatch(1);var result=new AtomicReference<CommentSyncCoordinator.Result>();
        comments.refresh(q,r->{result.set(r);done.countDown();});assertTrue(done.await(10,TimeUnit.SECONDS));return result.get();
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
