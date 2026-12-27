package com.socialpilot.app.data.remote.social;

import static org.junit.Assert.*;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.reply.*;
import com.socialpilot.app.data.repository.commentai.*;
import com.socialpilot.app.data.security.ReplyKeyLifecycle;
import com.socialpilot.app.domain.autoreply.QuotaProtocol;
import com.socialpilot.app.domain.commentai.CommentContext;
import com.socialpilot.app.domain.contract.social.*;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.crypto.spec.SecretKeySpec;
import okhttp3.mockwebserver.*;
import okhttp3.tls.*;
import org.junit.*;

/** Synthetic owner inputs and local TLS only; no production authority/permit asserted. */
public final class ReplyRuntimeFactoryDeviceTest {
    private static final Instant NOW=Instant.parse("2026-12-27T00:00:00Z");
    private AppDatabase room;
    private String name;
    private MockWebServer server;
    private HandshakeCertificates trust;
    private final AtomicLong elapsed=new AtomicLong();
    private final AtomicInteger sends=new AtomicInteger();
    private final AtomicBoolean continuity=new AtomicBoolean(true),authority=new AtomicBoolean(true);
    private final AtomicBoolean history=new AtomicBoolean(true); // explicit synthetic provider-history fixture
    private final AtomicReference<ReplyRuntimeFactory.Access> bound=new AtomicReference<>();
    private DurableUtcHighWater water;
    private ReplyRuntimeFactory factory;
    private androidx.sqlite.db.SupportSQLiteDatabase db;
    private CommentContext selected;

    @Before public void open() throws Exception {
        name="reply-runtime-"+UUID.randomUUID();
        var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        room=AppDatabase.open(context,name+".db");db=room.getOpenHelper().getWritableDatabase();
        var certificate=new HeldCertificate.Builder().addSubjectAlternativeName("localhost").build();
        trust=new HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate()).build();
        server=new MockWebServer();server.useHttps(new HandshakeCertificates.Builder().heldCertificate(certificate).build().sslSocketFactory(),false);
        server.start();server.setDispatcher(new Dispatcher(){public MockResponse dispatch(RecordedRequest r){return response(r);}});
        water=new DurableUtcHighWater(new PreferencesUtcHighWaterStore(context.getSharedPreferences(name,0)),continuity::get);
        water.initializeFirstInstall(()->true); // synthetic explicit fixture proof, not a production decision
        factory=new ReplyRuntimeFactory(db);
    }
    private MockResponse response(RecordedRequest r){return new MockResponse().setHeader("Content-Type","application/json")
            .setHeader("Cache-Control","no-store").setBody("{\"contract\":\"reply-utc/1-proposal\",\"requestId\":\""
                    +r.getRequestUrl().queryParameter("requestId")+"\",\"utc\":\""+NOW+"\"}");}
    @After public void close() throws Exception {
        server.close();room.close();var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.deleteDatabase(name+".db");context.getSharedPreferences(name,0).edit().clear().commit();
    }
    private CommentContext context(){if(selected==null)selected=new CommentContext("FACEBOOK","PAGE","owner","a",1,"local","native",
            "comment","query","POST",null,CommentContext.Parent.ROOT,null,"MO_PHONG","v1","c1","t1","post","comment","friendly","en");return selected;}
    private QuotaProtocol.Bucket bucket(){return new QuotaProtocol.Bucket(new QuotaProtocol.Owner("MO_PHONG",Platform.FACEBOOK,AccountType.PAGE,"owner",ReplyBinding.ZONE),"2026-12-27");}
    private ReplyRuntimeFactory.Inputs inputs(CandidateReplyDispatcher.Transport transport,ReplyKeyLifecycle.Result key){
        return new ReplyRuntimeFactory.Inputs("MO_PHONG",key,
                new BackendUtcTransport("https://localhost:"+server.getPort()+"/",trust.sslSocketFactory(),trust.trustManager(),elapsed::get),
                water,(p,n)->true,new ReplyRuntimeFactory.DaoAuthority(){
                    public boolean reply(androidx.sqlite.db.SupportSQLiteDatabase same,CommentContext c){assertSame(db,same);return authority.get();}
                    public boolean quota(androidx.sqlite.db.SupportSQLiteDatabase same,QuotaProtocol.Bucket b){assertSame(db,same);return authority.get();}
                },(same,c,t)->{assertSame(db,same);assertTrue(db.inTransaction());return new ReplyRuntimeFactory.QuotaAdmission(bucket(),10);},transport,
                new ReplyReadbackVerifier((approved,id)->{assertFalse(Thread.holdsLock(bound.get().binding().stores.binding.scopeLock));
                    return new ReplyReadbackVerifier.Observation(approved.context().key(),id,approved.context().nativeCommentId,approved.exactText());}),
                (same,scope)->null,scope->{},(same,c)->{assertSame(db,same);return history.get();});
    }
    private ReplyRuntimeFactory.Inputs inputs(CandidateReplyDispatcher.Transport transport){return inputs(transport,
            new ReplyKeyLifecycle.Result(ReplyKeyLifecycle.Status.AVAILABLE,new SecretKeySpec(new byte[32],"HmacSHA256")));}
    private ReplyRuntimeFactory.Access bind(CandidateReplyDispatcher.Transport transport){var a=factory.bind(inputs(transport));bound.set(a);return a;}
    private void approve(ReplyRuntimeFactory.Access a){var c=context();assertNotNull(a.drafts().load("selection",c));
        assertTrue(a.drafts().save("selection",c,1,1,"exact"));assertTrue(a.drafts().approve("selection",c,2,1,"exact"));}

    @Test public void missingInputsKeyOrContinuityCannotExposeAccess(){
        assertFalse(factory.bind(null).available());
        var missing=new ReplyKeyLifecycle.Result(ReplyKeyLifecycle.Status.CONTINUITY_LOST,null);
        assertFalse(factory.bind(inputs(p->c->{},missing)).available());
        continuity.set(false);assertFalse(factory.bind(inputs(p->c->{})).available());
        assertEquals(0,server.getRequestCount());assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_drafts"));
    }
    @Test public void singletonAndManualSuccessUseSharedClockStoreAndLock(){
        var in=inputs(p->{assertFalse(db.inTransaction());assertFalse(Thread.holdsLock(bound.get().binding().stores.binding.scopeLock));
            return completion->{sends.incrementAndGet();completion.complete("reply");};});
        var a=factory.bind(in);bound.set(a);assertSame(a,factory.bind(in));
        assertSame(a.binding().stores.binding.scopeLock,a.binding().retiredWork().authorityLock());
        approve(a);var result=a.sender().sendResult(context(),2,1,"exact");
        assertEquals(CandidateReplyDispatcher.Outcome.SUCCESS,result.outcome());assertEquals(1,sends.get());
        assertEquals(ReplyReadbackVerifier.Status.VERIFIED,result.verification());
        assertEquals(NOW,water.load());assertEquals(1,server.getRequestCount());
        var preferences=InstrumentationRegistry.getInstrumentation().getTargetContext().getSharedPreferences(name,0);
        assertEquals(NOW,new DurableUtcHighWater(new PreferencesUtcHighWaterStore(preferences),continuity::get).load());
        assertThrows(IllegalStateException.class,()->factory.bind(inputs(p->c->{})));
    }
    @Test public void currentAuthorityCanWithdrawAfterBindingWithoutCreatingDraftOrRequest(){
        var a=bind(p->completion->{sends.incrementAndGet();completion.complete("unexpected");});
        authority.set(false);
        assertFalse(a.drafts().current(context()));assertNull(a.drafts().load("selection",context()));
        assertEquals(CandidateReplyDispatcher.Outcome.BLOCKED,a.sender().send(context(),1,0,"exact"));
        assertEquals(0,server.getRequestCount());assertEquals(0,sends.get());
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_drafts"));
    }
    @Test public void revokedDuringUtcNetworkWaitDoesNotWaitOnScopeLockOrHandoff() throws Exception {
        var requested=new CountDownLatch(1);var release=new CountDownLatch(1);var pool=Executors.newSingleThreadExecutor();
        server.setDispatcher(new Dispatcher(){public MockResponse dispatch(RecordedRequest r)throws InterruptedException{
            requested.countDown();release.await(5,TimeUnit.SECONDS);return response(r);}});
        var a=bind(p->completion->{sends.incrementAndGet();completion.complete("unexpected");});approve(a);
        try{
            var future=pool.submit(()->a.sender().send(context(),2,1,"exact"));
            assertTrue(requested.await(5,TimeUnit.SECONDS));
            a.binding().retiredWork().clean(new ConnectionLifecycle.Scope("FACEBOOK","a",1),"owner",System.currentTimeMillis());
            assertNull(a.binding().cleanup.firstDisconnect("a",1));
            release.countDown();assertEquals(CandidateReplyDispatcher.Outcome.BLOCKED,future.get(5,TimeUnit.SECONDS));
            assertEquals(0,sends.get());assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_drafts"));
        }finally{release.countDown();pool.shutdownNow();}
    }
    @Test public void afterHandoffCancellationAndLateSuccessKeepUnknownAndQuota() throws Exception {
        var handedOff=new CountDownLatch(1);var completion=new AtomicReference<CandidateReplyDispatcher.Completion>();
        var a=bind(p->callback->{completion.set(callback);handedOff.countDown();});approve(a);
        var pool=Executors.newSingleThreadExecutor();
        try{
            var future=pool.submit(()->a.sender().send(context(),2,1,"exact"));assertTrue(handedOff.await(5,TimeUnit.SECONDS));
            a.binding().retiredWork().clean(new ConnectionLifecycle.Scope("FACEBOOK","a",1),"owner",1234);
            completion.get().complete("late");completion.get().complete(null);
            assertEquals(CandidateReplyDispatcher.Outcome.UNKNOWN,future.get(5,TimeUnit.SECONDS));
            assertEquals(1,a.binding().stores.quota.held(bucket()));
            assertEquals("UNKNOWN",text(db,"SELECT state FROM quota_reservations"));
            assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_receipts"));
        }finally{pool.shutdownNow();}
    }
    @Test public void staleTimeAtQuotaAdmissionCannotHandoff(){
        var in=inputs(p->callback->{sends.incrementAndGet();callback.complete("unexpected");});
        var delayed=new ReplyRuntimeFactory.Inputs(in.namespace(),in.key(),in.utc(),in.highWater(),in.clockPolicy(),in.authority(),
                (same,c,t)->{elapsed.set(1_000_000_000L);return new ReplyRuntimeFactory.QuotaAdmission(bucket(),10);},
                in.transport(),in.readback(),in.disconnectTime(),in.cancelQueued(),in.history());
        var a=factory.bind(delayed);bound.set(a);approve(a);
        assertEquals(CandidateReplyDispatcher.Outcome.BLOCKED,a.sender().send(context(),2,1,"exact"));
        assertEquals(0,sends.get());assertEquals(0,a.binding().stores.quota.held(bucket()));
    }
    @Test public void missingHistoryAfterUnknownPurgeAndReconnectCannotReopenSend(){
        var a=bind(p->completion->{sends.incrementAndGet();completion.complete(null);});approve(a);
        assertEquals(CandidateReplyDispatcher.Outcome.UNKNOWN,a.sender().send(context(),2,1,"exact"));
        var first=NOW.minusSeconds(30L*86400);
        a.binding().cleanup.retire("a",1,first);
        assertEquals(1,a.binding().cleanup.purge(NOW,first));
        assertFalse(a.binding().cleanup.hasPending("a"));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_claims"));
        history.set(false);
        selected=new CommentContext("FACEBOOK","PAGE","owner","a",2,"local","native","comment","query","POST",null,
                CommentContext.Parent.ROOT,null,"MO_PHONG","v1","c1","t1","post","comment","friendly","en");
        approve(a);
        assertEquals(CandidateReplyDispatcher.Outcome.BLOCKED,a.sender().send(context(),2,1,"exact"));
        assertEquals(1,sends.get());assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_claims"));
        assertEquals(1,a.binding().stores.quota.held(bucket()));
    }
}
