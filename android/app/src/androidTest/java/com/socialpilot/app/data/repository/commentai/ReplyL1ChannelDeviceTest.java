package com.socialpilot.app.data.repository.commentai;

import androidx.room.Room;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.reply.SqlReplyStore;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.domain.commentai.CommentContext;
import com.socialpilot.app.domain.commentai.ReplyActionIdentity;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.secret.*;
import com.socialpilot.app.domain.contract.social.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.mockwebserver.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;

/** Real ChannelRepository.disconnect and Room DAO with a fake in-memory credential store and HTTPS. */
public class ReplyL1ChannelDeviceTest {
    @Test public void actualDisconnectCompletesWhileHttpIsPendingWithDaoOnlyAuthority() throws Exception { exercise(false); }
    @Test public void actualRevokeWhileCredentialsPreparedSendsNoRequest() throws Exception { exercise(true); }

    private void exercise(boolean beforeDispatch) throws Exception {
        var app=InstrumentationRegistry.getInstrumentation().getTargetContext();
        var room=Room.inMemoryDatabaseBuilder(app,AppDatabase.class).build();
        var lock=new Object();var reply=new AtomicReference<SqlReplyStore>();
        var values=new ConcurrentHashMap<String,SecretRead>();
        SecretStore secrets=new SecretStore(){
            public SecretNamespace namespace(){return SecretNamespace.SOCIAL_TOKEN;}
            public String write(SecretRef ref,String value){String revision=java.util.UUID.randomUUID().toString();values.put(ref.opaque(),SecretRead.success(value,revision));return revision;}
            public SecretRead read(SecretRef ref){return values.getOrDefault(ref.opaque(),SecretRead.missing());}
            public void delete(SecretRef ref){values.remove(ref.opaque());}
        };
        var channels=new ChannelRepository(room,secrets,new ChannelRepository.RetiredWork(){
            public Object authorityLock(){return lock;}
            public void clean(ConnectionLifecycle.Scope scope,String account,long at){
                synchronized(lock){reply.get().deleteRetired(scope.channelId,scope.connectionRevision);}
            }
        });
        var arrived=new CountDownLatch(1);var release=new CountDownLatch(1);
        var workers=Executors.newFixedThreadPool(2);
        try(var loop=new ReplyHttpFixture.Loopback()){
            var channel=channels.save(new OAuthExchangeResponse("fixture-session","FACEBOOK","1234567890",
                    "PAGE","Fixture","fixture-token",null,"bearer",null));
            var db=room.getOpenHelper().getWritableDatabase();SqlReplyStore.createCandidateSchema(db);
            var c=new CommentContext("FACEBOOK","PAGE",channel.info.externalAccountId,channel.scope.channelId,
                    channel.scope.connectionRevision,"local","123","456","query","POST",null,
                    CommentContext.Parent.ROOT,null,"MO_PHONG","source","content","tone","post","comment","friendly","en");
            var store=new SqlReplyStore(db,context->{
                assertTrue(db.inTransaction());
                var row=room.channels().find(context.channelId); // DAO only, same Room/SQLite connection.
                return row!=null&&row.connectionRevision==context.connectionRevision&&"CONNECTED".equals(row.status);
            },action->new SqlReplyStore.ProtectedIdentity("fixture-action","fixture-target"));
            reply.set(store);assertTrue(store.saveDraft("channel",c,0,1,"exact"));assertTrue(store.approve("channel",1,1,"exact"));
            loop.server.setDispatcher(new Dispatcher(){
                public MockResponse dispatch(RecordedRequest request)throws InterruptedException{
                    arrived.countDown();release.await(10,TimeUnit.SECONDS);return new MockResponse().setBody("{\"id\":\"789\"}");
                }
            });
            var http=new MetaManualReplyTransport(loop.client,context->{
                assertFalse(Thread.holdsLock(lock));assertFalse(db.inTransaction());
                var credential=channels.credential(channel.scope);
                return credential==null?null:new MetaManualReplyTransport.Grant(context.key(),credential.accessToken);
            },loop.server.url("/"));
            CandidateReplyDispatcher.Transport transport=payload->{
                var prepared=http.prepare(payload);
                if(beforeDispatch){arrived.countDown();assertTrue(release.await(5,TimeUnit.SECONDS));}
                return prepared;
            };
            var identity=new ReplyActionIdentity("qa",Platform.FACEBOOK,AccountType.PAGE,c.accountId,
                    c.nativePostId,null,CommentContext.Parent.ROOT,null,c.nativeCommentId);
            var dispatcher=new CandidateReplyDispatcher(store,lock,transport);
            var pending=workers.submit(()->dispatcher.send("channel",1,"channel-attempt",identity,(connection,id)->true));
            assertTrue(arrived.await(5,TimeUnit.SECONDS));
            try{assertEquals(ChannelRepository.DisconnectResult.DISCONNECTED,
                    workers.submit(()->channels.disconnect(channel.scope)).get(2,TimeUnit.SECONDS));}
            finally{release.countDown();}
            assertEquals(beforeDispatch?CandidateReplyDispatcher.Outcome.BLOCKED:CandidateReplyDispatcher.Outcome.UNKNOWN,pending.get(5,TimeUnit.SECONDS));
            assertEquals(beforeDispatch?0:1,loop.server.getRequestCount());assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_receipts"));
            assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_drafts"));
            if(!beforeDispatch)assertEquals("UNKNOWN",text(db,"SELECT state FROM reply_claims"));
        }finally{release.countDown();workers.shutdownNow();room.close();}
    }
}
