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
import org.junit.*;

/** Synthetic owner inputs, memory-only fake clock authority and fake transport. No endpoint called. */
public final class ReplyRuntimeFactoryDeviceTest {
    private static final Instant NOW=Instant.parse("2026-12-27T00:00:00Z");
    private AppDatabase room;
    private String name;
    private final AtomicLong elapsed=new AtomicLong();
    private final AtomicInteger requests=new AtomicInteger(),sends=new AtomicInteger();
    private final AtomicBoolean continuity=new AtomicBoolean(true),authority=new AtomicBoolean(true),history=new AtomicBoolean(true);
    private final AtomicReference<ReplyRuntimeFactory.Access> bound=new AtomicReference<>();
    private final AtomicReference<BackendReplyClock.Transport> readings=new AtomicReference<>();
    private BackendReplyClock clock;
    private final Water water=new Water();
    private ReplyRuntimeFactory factory;
    private androidx.sqlite.db.SupportSQLiteDatabase db;
    private CommentContext selected;
    private final class Water implements BackendReplyClock.HighWater {
        Instant value=NOW; // Explicit synthetic prior committed proof; not first-install inference.
        public Instant load(){assertTrue("Shared clock must serialize owner store access",Thread.holdsLock(clock));
            if(!continuity.get())throw new IllegalStateException("QA continuity lost");return value;}
        public void save(Instant next){assertTrue(Thread.holdsLock(clock));value=next;}
    }
    @Before public void open() {
        name="reply-runtime-port-"+UUID.randomUUID()+".db";
        var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        room=AppDatabase.open(context,name);db=room.getOpenHelper().getWritableDatabase();
        readings.set(id->new BackendReplyClock.Reading(BackendReplyClock.PROPOSED_CONTRACT,id,NOW,elapsed.get()));
        clock=new BackendReplyClock(id->{
            var access=bound.get();
            if(access!=null)assertFalse(Thread.holdsLock(access.binding().stores.binding.scopeLock));
            assertFalse(db.inTransaction());requests.incrementAndGet();return readings.get().read(id);
        },water,()->UUID.randomUUID().toString(),elapsed::get,(previous,next)->true); // QA ONLY policy.
        factory=new ReplyRuntimeFactory(db);
    }
    @After public void close(){room.close();InstrumentationRegistry.getInstrumentation().getTargetContext().deleteDatabase(name);}
    private CommentContext context(){if(selected==null)selected=context("a",1);return selected;}
    private CommentContext context(String channel,long revision){return new CommentContext("FACEBOOK","PAGE","owner",channel,revision,"local","native",
            "comment","query","POST",null,CommentContext.Parent.ROOT,null,"MO_PHONG","v1","c1","t1","post","comment","friendly","en");}
    private QuotaProtocol.Bucket bucket(){return new QuotaProtocol.Bucket(new QuotaProtocol.Owner("MO_PHONG",Platform.FACEBOOK,AccountType.PAGE,"owner",ReplyBinding.ZONE),"2026-12-27");}
    private ReplyRuntimeFactory.Inputs inputs(CandidateReplyDispatcher.Transport transport){
        return new ReplyRuntimeFactory.Inputs("MO_PHONG",
                new ReplyKeyLifecycle.Result(ReplyKeyLifecycle.Status.AVAILABLE,new SecretKeySpec(new byte[32],"HmacSHA256")),
                new ReplyRuntimeFactory.ClockInputs(clock,water,"QA_ONLY_SYNTHETIC_NOT_PRODUCTION"),
                new ReplyRuntimeFactory.DaoAuthority(){
                    public boolean reply(androidx.sqlite.db.SupportSQLiteDatabase same,CommentContext c){assertSame(db,same);return authority.get();}
                    public boolean quota(androidx.sqlite.db.SupportSQLiteDatabase same,QuotaProtocol.Bucket b){assertSame(db,same);return authority.get();}
                },(same,c,time)->{assertSame(db,same);assertTrue(db.inTransaction());assertTrue(Thread.holdsLock(bound.get().binding().stores.binding.scopeLock));
                    return new ReplyRuntimeFactory.QuotaAdmission(bucket(),10);},transport,
                new ReplyReadbackVerifier((approved,id)->{assertFalse(Thread.holdsLock(bound.get().binding().stores.binding.scopeLock));
                    return new ReplyReadbackVerifier.Observation(approved.context().key(),id,approved.context().nativeCommentId,approved.exactText());}),
                (same,scope)->{assertSame(db,same);return null;},scope->{},
                (same,c)->{assertSame(db,same);assertTrue(Thread.holdsLock(bound.get().binding().stores.binding.scopeLock));return history.get();});
    }
    private ReplyRuntimeFactory.Inputs clockInputs(ReplyRuntimeFactory.Inputs in,ReplyRuntimeFactory.ClockInputs clockInput,ReplyKeyLifecycle.Result key){
        return new ReplyRuntimeFactory.Inputs(in.namespace(),key,clockInput,in.authority(),in.quotas(),in.transport(),in.readback(),in.disconnectTime(),in.cancelQueued(),in.history());
    }
    private ReplyRuntimeFactory.Access bind(CandidateReplyDispatcher.Transport transport){var access=factory.bind(inputs(transport));bound.set(access);return access;}
    private void approve(ReplyRuntimeFactory.Access access){var c=context();assertNotNull(access.drafts().load("selection",c));
        assertTrue(access.drafts().save("selection",c,1,1,"exact"));assertTrue(access.drafts().approve("selection",c,2,1,"exact"));}

    @Test public void missingInputsPolicyKeyOrContinuityCannotExposeAccess(){
        assertFalse(factory.bind(null).available());var in=inputs(p->done->{});
        assertEquals("CLOCK_POLICY_UNAPPROVED",factory.bind(clockInputs(in,new ReplyRuntimeFactory.ClockInputs(clock,water,null),in.key())).unavailable());
        assertEquals("KEY_CONTINUITY",factory.bind(clockInputs(in,in.clock(),new ReplyKeyLifecycle.Result(ReplyKeyLifecycle.Status.CONTINUITY_LOST,null))).unavailable());
        continuity.set(false);assertEquals("CLOCK_CONTINUITY",factory.bind(in).unavailable());
        continuity.set(true);water.value=null;assertEquals("CLOCK_CONTINUITY",factory.bind(in).unavailable());
        assertEquals(0,requests.get());assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_drafts"));
    }
    @Test public void singletonUsesExactSharedClockAndManualSettlementLock(){
        var in=inputs(p->{assertFalse(db.inTransaction());assertFalse(Thread.holdsLock(bound.get().binding().stores.binding.scopeLock));
            return done->{sends.incrementAndGet();done.complete("reply");};});
        var access=factory.bind(in);bound.set(access);assertSame(access,factory.bind(in));
        assertSame(clock,access.binding().clock);
        assertSame(access.binding().stores.binding.scopeLock,access.binding().retiredWork().authorityLock());
        approve(access);var result=access.sender().sendResult(context(),2,1,"exact");
        assertEquals(CandidateReplyDispatcher.Outcome.SUCCESS,result.outcome());assertEquals(1,sends.get());
        assertEquals(ReplyReadbackVerifier.Status.VERIFIED,result.verification());assertEquals(NOW,water.value);assertEquals(1,requests.get());
        assertThrows(IllegalStateException.class,()->factory.bind(inputs(p->done->{})));
    }
    @Test public void withdrawnDaoAuthorityCannotCreateDraftOrRequest(){
        var access=bind(p->done->{sends.incrementAndGet();done.complete("unexpected");});authority.set(false);
        assertFalse(access.drafts().current(context()));assertNull(access.drafts().load("selection",context()));
        assertEquals(CandidateReplyDispatcher.Outcome.BLOCKED,access.sender().send(context(),1,0,"exact"));
        assertEquals(0,requests.get());assertEquals(0,sends.get());assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_drafts"));
    }
    @Test public void retirementDuringUtcWaitDoesNotWaitOnScopeLockOrHandoff() throws Exception {
        var requested=new CountDownLatch(1);var release=new CountDownLatch(1);var pool=Executors.newSingleThreadExecutor();
        readings.set(id->{requested.countDown();assertTrue(release.await(5,TimeUnit.SECONDS));return new BackendReplyClock.Reading(BackendReplyClock.PROPOSED_CONTRACT,id,NOW,elapsed.get());});
        var access=bind(p->done->{sends.incrementAndGet();done.complete("unexpected");});approve(access);
        try {
            var future=pool.submit(()->access.sender().send(context(),2,1,"exact"));assertTrue(requested.await(5,TimeUnit.SECONDS));
            access.binding().retiredWork().clean(new ConnectionLifecycle.Scope("FACEBOOK","a",1),"owner",System.currentTimeMillis());
            assertNull(access.binding().cleanup.firstDisconnect("a",1));release.countDown();
            assertEquals(CandidateReplyDispatcher.Outcome.BLOCKED,future.get(5,TimeUnit.SECONDS));
            assertEquals(0,sends.get());assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_drafts"));
        } finally {release.countDown();pool.shutdownNow();}
    }
    @Test public void afterHandoffLateDuplicateSuccessKeepsUnknownAndHeldQuota() throws Exception {
        var handedOff=new CountDownLatch(1);var completion=new AtomicReference<CandidateReplyDispatcher.Completion>();
        var access=bind(p->done->{completion.set(done);handedOff.countDown();});approve(access);var pool=Executors.newSingleThreadExecutor();
        try {
            var future=pool.submit(()->access.sender().send(context(),2,1,"exact"));assertTrue(handedOff.await(5,TimeUnit.SECONDS));
            access.binding().retiredWork().clean(new ConnectionLifecycle.Scope("FACEBOOK","a",1),"owner",1234);
            completion.get().complete("late");completion.get().complete(null);
            assertEquals(CandidateReplyDispatcher.Outcome.UNKNOWN,future.get(5,TimeUnit.SECONDS));
            assertEquals(1,access.binding().stores.quota.held(bucket()));assertEquals("UNKNOWN",text(db,"SELECT state FROM quota_reservations"));
            assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_receipts"));
        } finally {pool.shutdownNow();}
    }
    @Test public void transportDenialAtLastCheckNeverStarts() {
        var access = bind(payload -> new CandidateReplyDispatcher.Prepared() {
            public boolean allowed() { return false; }
            public void start(CandidateReplyDispatcher.Completion done) {
                sends.incrementAndGet();
                done.complete("unexpected");
            }
        });
        approve(access);
        assertEquals(CandidateReplyDispatcher.Outcome.BLOCKED, access.sender().send(context(),2,1,"exact"));
        assertEquals(0, sends.get());
        assertEquals("RELEASED", text(db,"SELECT state FROM quota_reservations"));
    }

    @Test public void elapsedResetDuringFinalHistoryReadBlocksOldUtcProof() {
        elapsed.set(900);
        var in = inputs(p -> done -> { sends.incrementAndGet(); done.complete("unexpected"); });
        var access = factory.bind(new ReplyRuntimeFactory.Inputs(in.namespace(),in.key(),in.clock(),in.authority(),
                in.quotas(),in.transport(),in.readback(),in.disconnectTime(),in.cancelQueued(),(same,c) -> {
                    if (number(same,"SELECT COUNT(*) FROM reply_claims WHERE state='DISPATCHING'") > 0)
                        elapsed.set(0);
                    return true;
                }));
        bound.set(access);
        approve(access);
        assertEquals(CandidateReplyDispatcher.Outcome.BLOCKED, access.sender().send(context(),2,1,"exact"));
        assertEquals(0, sends.get());
        assertEquals("RELEASED", text(db,"SELECT state FROM quota_reservations"));
    }

    @Test public void prepareExceptionHasNoReservationOrHandoff() {
        var access = bind(p -> { throw new IllegalStateException("fixture preparation"); });
        approve(access);
        assertEquals(CandidateReplyDispatcher.Outcome.BLOCKED, access.sender().send(context(),2,1,"exact"));
        assertEquals(0, number(db,"SELECT COUNT(*) FROM quota_reservations"));
    }

    @Test public void failedFinalCheckRestoresEditableDraftAndAllowsFreshApproval() {
        var allow=new AtomicBoolean(false);
        var access=bind(payload -> new CandidateReplyDispatcher.Prepared() {
            public boolean allowed() {
                if(!allow.get())throw new IllegalStateException("fixture final history unavailable");
                return true;
            }
            public void start(CandidateReplyDispatcher.Completion done) {
                sends.incrementAndGet();
                done.complete("verified-reply");
            }
        });
        var original=context();
        approve(access);
        assertNull(access.sender().restored(original));
        assertEquals(CandidateReplyDispatcher.Outcome.BLOCKED,access.sender().send(original,2,1,"exact"));
        assertEquals(0,sends.get());
        assertEquals("REVOKED",text(db,"SELECT state FROM reply_attempts"));
        assertEquals("RELEASED",text(db,"SELECT state FROM quota_reservations"));
        assertEquals(0,access.binding().stores.quota.held(bucket()));
        assertNull(access.sender().restored(original));

        allow.set(true);
        assertEquals(CandidateReplyDispatcher.Outcome.BLOCKED,access.sender().send(original,2,1,"exact"));
        var reopened=access.drafts().load("selection",original);
        assertTrue(access.drafts().save("selection",original,reopened.revision(),1,"edited"));
        assertTrue(access.drafts().approve("selection",original,reopened.revision()+1,1,"edited"));
        assertEquals(CandidateReplyDispatcher.Outcome.SUCCESS,
                access.sender().send(original,reopened.revision()+1,1,"edited"));
        assertEquals(CandidateReplyDispatcher.Outcome.SUCCESS,access.sender().restored(original).outcome());
        assertEquals(1,sends.get());

        selected=new CommentContext("FACEBOOK","PAGE","owner","a",1,"local","native","other-comment",
                "query","POST",null,CommentContext.Parent.ROOT,null,"MO_PHONG","v1","c2","t1",
                "post","other comment","friendly","en");
        assertNull(access.sender().restored(selected));
    }

    @Test public void enqueueThrowsAfterHandoffAndLateSuccessCannotReopenAttempt() {
        var callback = new AtomicReference<CandidateReplyDispatcher.Completion>();
        var access = bind(p -> done -> {
            sends.incrementAndGet();
            callback.set(done);
            throw new IllegalStateException("fixture lost acknowledgement");
        });
        approve(access);
        assertEquals(CandidateReplyDispatcher.Outcome.UNKNOWN, access.sender().send(context(),2,1,"exact"));
        callback.get().complete("late");
        assertEquals("UNKNOWN", text(db,"SELECT state FROM quota_reservations"));
        assertEquals(1, access.binding().stores.quota.held(bucket()));
        assertEquals(CandidateReplyDispatcher.Outcome.UNKNOWN, access.sender().restored(context()).outcome());
        assertEquals(0, number(db,"SELECT COUNT(*) FROM reply_receipts"));
        assertEquals(1, sends.get());
    }

    @Test public void expiredProofAtQuotaAdmissionCannotHandoff(){
        var in=inputs(p->done->{sends.incrementAndGet();done.complete("unexpected");});
        var delayed=new ReplyRuntimeFactory.Inputs(in.namespace(),in.key(),in.clock(),in.authority(),
                (same,c,time)->{elapsed.set(1_000_000_000L);return new ReplyRuntimeFactory.QuotaAdmission(bucket(),10);},
                in.transport(),in.readback(),in.disconnectTime(),in.cancelQueued(),in.history());
        var access=factory.bind(delayed);bound.set(access);approve(access);
        assertEquals(CandidateReplyDispatcher.Outcome.BLOCKED,access.sender().send(context(),2,1,"exact"));
        assertEquals(0,sends.get());assertEquals(0,access.binding().stores.quota.held(bucket()));
    }
    @Test public void expiryAtFinalCheckReleasesReservation(){
        var in=inputs(p->done->{sends.incrementAndGet();done.complete("unexpected");});
        var delayed=new ReplyRuntimeFactory.Inputs(in.namespace(),in.key(),in.clock(),in.authority(),
                in.quotas(),in.transport(),in.readback(),in.disconnectTime(),in.cancelQueued(),(same,c)->{
                    if(number(same,"SELECT COUNT(*) FROM reply_claims WHERE state='DISPATCHING'")>0)
                        elapsed.set(1_000_000_000L);
                    return true;
                });
        var access=factory.bind(delayed);bound.set(access);approve(access);
        assertEquals(CandidateReplyDispatcher.Outcome.BLOCKED,access.sender().send(context(),2,1,"exact"));
        assertEquals("RELEASED",text(db,"SELECT state FROM quota_reservations"));assertEquals(0,sends.get());assertEquals(0,access.binding().stores.quota.held(bucket()));
        assertNull(access.sender().restored(context()));
    }
    @Test public void missingHistoryAfterUnknownPurgeAndReconnectCannotAuthorizeRetry(){
        var access=bind(p->done->{sends.incrementAndGet();done.complete(null);});approve(access);
        assertEquals(CandidateReplyDispatcher.Outcome.UNKNOWN,access.sender().send(context(),2,1,"exact"));
        access.binding().cleanup.retire("a",1,NOW.minusSeconds(30L*86400));
        assertEquals(BackendReplyClock.Status.VERIFIED,access.binding().prune());
        assertFalse(access.binding().cleanup.hasPending("a"));assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_claims"));
        history.set(false);selected=context("a",2);approve(access);
        assertEquals(CandidateReplyDispatcher.Outcome.BLOCKED,access.sender().send(context(),2,1,"exact"));
        assertEquals(1,sends.get());assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_claims"));
        assertEquals(1,access.binding().stores.quota.held(bucket()));
    }
    @Test public void oldRetirementDoesNotInvalidateDifferentChannelOrNewRevision(){
        var access=bind(p->done->{});var old=context();approve(access);
        access.binding().cleanup.retire("a",1,null);
        assertFalse(access.drafts().current(old));assertNull(access.drafts().load("old",old));
        selected=context("a",2);approve(access);assertTrue(access.drafts().current(selected));
        selected=context("b",1);approve(access);assertTrue(access.drafts().current(selected));
        assertTrue(access.binding().cleanup.hasPending("a")); // Negative per-revision guard, not history authority.
    }
    @Test public void replyRegistrationRemainsUsableAtHigherVersionWithSameTables(){
        db.setVersion(13); // Guard probe only. Production Room13 migration is tested separately in PR205.
        assertTrue(bind(p->done->{}).available());
    }
    @Test public void daoAuthorityInsideTransactionNeverAcquiresScopeLock() throws Exception {
        var access=bind(p->done->{});var pool=Executors.newSingleThreadExecutor();
        try {
            synchronized(access.binding().stores.binding.scopeLock) {
                // Initial payload checks can own Room's transaction before dispatcher takes scopeLock.
                // They must finish without acquiring scopeLock, or retirement's reverse wait deadlocks.
                var checked=pool.submit(()->{
                    db.beginTransaction();
                    try {return access.binding().stores.replies.current(context());}
                    finally {db.endTransaction();}
                });
                assertTrue(checked.get(2,TimeUnit.SECONDS));
            }
        } finally {pool.shutdownNow();}
    }
    @Test public void retiredWorkCleansReapprovedClaimAfterThreadChangeWithoutRequest(){
        var access=bind(p->done->{sends.incrementAndGet();done.complete("unexpected");});
        var stores=access.binding().stores;var first=context();
        var next=new CommentContext("FACEBOOK","PAGE","owner","a",1,"local","native","comment",
                "query","POST","changed-thread",CommentContext.Parent.ROOT,null,"MO_PHONG","v1","c2","t1","post","comment","friendly","en");
        stores.binding.atomic(()->{
            assertTrue(stores.replies.saveDraft("cancelled",first,0,1,"first text"));
            assertTrue(stores.replies.approve("cancelled",1,1,"first text"));
            var old=stores.replies.reserve("cancelled",1,"first-attempt",
                    new com.socialpilot.app.domain.commentai.ReplyActionIdentity("MO_PHONG",Platform.FACEBOOK,AccountType.PAGE,"owner","native",null,CommentContext.Parent.ROOT,null,"comment"),
                    stores.quota.reservation(bucket(),10));assertNotNull(old);stores.cancelBeforeDispatch(old);
            assertTrue(stores.replies.saveDraft("reapproved",next,0,2,"new text"));
            assertTrue(stores.replies.approve("reapproved",1,2,"new text"));
            assertNotNull(stores.replies.reserveAfterUserApproval("reapproved",1,"new-attempt",
                    new com.socialpilot.app.domain.commentai.ReplyActionIdentity("MO_PHONG",Platform.FACEBOOK,AccountType.PAGE,"owner","native","changed-thread",CommentContext.Parent.ROOT,null,"comment"),
                    stores.quota.reservation(bucket(),10)));
        });
        access.binding().retiredWork().clean(new ConnectionLifecycle.Scope("FACEBOOK","a",1),"owner",1234);
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_drafts"));
        assertEquals(2,number(db,"SELECT COUNT(*) FROM reply_attempts WHERE state='REVOKED' AND approvedHash IS NULL"));
        assertEquals(2,number(db,"SELECT COUNT(*) FROM reply_cleanup_attempts"));
        assertNull(access.binding().cleanup.firstDisconnect("a",1));
        assertEquals(0,stores.quota.held(bucket()));assertEquals(0,requests.get());assertEquals(0,sends.get());
    }
}
