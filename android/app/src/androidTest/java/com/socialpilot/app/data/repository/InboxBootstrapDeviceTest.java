package com.socialpilot.app.data.repository;

import static org.junit.Assert.*;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.comment.CommentStore;
import com.socialpilot.app.data.local.publishedpost.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.comment.*;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.secret.*;
import com.socialpilot.app.domain.contract.social.*;
import java.util.*;
import javax.crypto.spec.SecretKeySpec;
import okhttp3.OkHttpClient;
import org.junit.*;

/** Synthetic persisted ownership/grant receipts; offline network seam. No Meta calls. */
public final class InboxBootstrapDeviceTest {
    private String name;
    private AppDatabase db;
    private ChannelRepository channels;
    private ChannelCommentAccess access;
    private CommentRoomStore store;
    private PublishedPostRepository posts;
    private CommentRepository comments;
    private final Map<SecretRef,SecretRead> secrets=new HashMap<>();
    private final SecretStore secretStore=new SecretStore(){
        public SecretNamespace namespace(){return SecretNamespace.SOCIAL_TOKEN;}
        public String write(SecretRef ref,String value){String r=UUID.randomUUID().toString();secrets.put(ref,SecretRead.success(value,r));return r;}
        public SecretRead read(SecretRef ref){return secrets.getOrDefault(ref,SecretRead.missing());}
        public void delete(SecretRef ref){secrets.remove(ref);}
    };
    @Before public void open(){name="inbox-bootstrap-"+UUID.randomUUID()+".db";connect();}
    private void connect(){
        db=AppDatabase.open(InstrumentationRegistry.getInstrumentation().getTargetContext(),name);
        channels=new ChannelRepository(db,secretStore);store=new CommentRoomStore(db);
        posts=PublishedPostRepository.forProduction(store.posts);access=new ChannelCommentAccess(channels,new OkHttpClient());
        comments=access.repository(store.comments,new CommentCursorCodec(new SecretKeySpec(new byte[32],"AES")),()->false,Runnable::run,300000);
    }
    @After public void close(){db.close();InstrumentationRegistry.getInstrumentation().getTargetContext().deleteDatabase(name);}
    private ChannelRepository.Snapshot page(String session){return channels.save(new OAuthExchangeResponse(session,"FACEBOOK","fixture-page","PAGE","Fixture",
            "synthetic-not-a-token",null,"bearer",null));}
    private void permit(ChannelRepository.Snapshot channel,CapabilityAvailability availability){
        assertTrue(channels.recordCapability(channel.scope,new ChannelCapability(SocialOperation.READ_COMMENTS,availability,
                availability==CapabilityAvailability.AVAILABLE?null:"FIXTURE_MISSING_PERMISSION","2026-12-27T00:00:00Z")));
    }
    private PublishedPost post(ChannelRepository.Snapshot channel,String nativeId){
        var scope=PublishedPostScope.from(channel.info);
        var result=posts.upsert(new PublishedPostInput(scope,nativeId,new PublishedPostInput.Ownership(scope,nativeId,"fixture-owner"),
                "fixture content",null,null,null,1000,PublishedPostInput.Source.API_THAT,"fixture-metadata"));
        assertEquals(PublishedPostRepository.Status.COMMITTED,result.status);return result.entries.get(0).post;
    }
    @Test public void emptyInboxDiscoversFirstQueryOnceAndReopensOfflineWithoutFetch(){
        var channel=page("one");permit(channel,CapabilityAvailability.AVAILABLE);var post=post(channel,"post");
        assertTrue(store.inboxQueries().isEmpty());
        var inbox=new InboxRepository(db,()->comments,()->access.bootstrapPostQuery(post,comments));
        var filter=new CommentInbox.Filter(null,null,CommentStore.Handled.ALL);
        var loaded=inbox.load(filter);
        assertEquals(1,loaded.snapshot().threads().size());assertEquals(1,store.inboxQueries().size());
        assertEquals(post.id,loaded.labels().localPosts().values().iterator().next());
        assertEquals(1,inbox.refreshQueries(filter).size());assertEquals(1,store.inboxQueries().size());
        var q=store.inboxQueries().get(0);
        assertEquals(CommentRepository.State.OFFLINE_NO_CACHE,comments.loadCached(q,CommentStore.Handled.ALL).state());
        db.close();connect();
        assertEquals(q.queryFingerprint,store.inboxQueries().get(0).queryFingerprint);
        assertEquals(CommentRepository.State.OFFLINE_NO_CACHE,comments.loadCached(store.inboxQueries().get(0),CommentStore.Handled.ALL).state());
    }
    @Test public void missingPermissionAndRetiredPostCannotBootstrapNewRevision(){
        var channel=page("one");var post=post(channel,"post");
        assertNull(access.bootstrapPostQuery(post,comments));assertTrue(store.inboxQueries().isEmpty());
        permit(channel,CapabilityAvailability.PERMISSION_REQUIRED);
        assertNull(access.bootstrapPostQuery(post,comments));
        permit(channel,CapabilityAvailability.AVAILABLE);assertNotNull(access.bootstrapPostQuery(post,comments));
        var renewed=page("two");permit(renewed,CapabilityAvailability.AVAILABLE);
        assertNull(access.bootstrapPostQuery(post,comments));assertTrue(store.inboxQueries().isEmpty());
        var scope=PublishedPostScope.from(renewed.info);
        var revalidated=posts.revalidateOwnership(new PublishedPostInput.Ownership(scope,"post","fixture-owner-new"),2000).entries.get(0).post;
        assertEquals(post.id,revalidated.id);
        assertNotNull(access.bootstrapPostQuery(revalidated,comments));assertEquals(1,store.inboxQueries().size());
        channels.disconnect(renewed.scope);
        assertNull(access.bootstrapPostQuery(revalidated,comments));assertTrue(store.inboxQueries().isEmpty());
    }
    @Test public void channelAndPostFiltersUsePersistedLocalIdsWithoutCreatingDuplicates(){
        var a=page("one");permit(a,CapabilityAvailability.AVAILABLE);
        var p1=post(a,"post-one");var p2=post(a,"post-two");
        var q1=access.bootstrapPostQuery(p1,comments);var q2=access.bootstrapPostQuery(p2,comments);
        assertNotNull(q1);assertNotNull(q2);assertNotEquals(q1.queryFingerprint,q2.queryFingerprint);
        var inbox=new InboxRepository(db,()->comments);
        var filtered=inbox.refreshQueries(new CommentInbox.Filter(a.scope.channelId,p1.id,CommentStore.Handled.ALL));
        assertEquals(1,filtered.size());assertEquals(q1.queryFingerprint,filtered.get(0).queryFingerprint);
        assertTrue(inbox.refreshQueries(new CommentInbox.Filter("other-installation",null,CommentStore.Handled.ALL)).isEmpty());
        access.bootstrapPostQuery(p1,comments);access.bootstrapPostQuery(p2,comments);
        assertEquals(2,store.inboxQueries().size());
    }
}
