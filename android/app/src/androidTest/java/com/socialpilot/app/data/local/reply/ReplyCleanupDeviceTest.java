package com.socialpilot.app.data.local.reply;

import static org.junit.Assert.*;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.remote.social.BackendReplyClock;
import com.socialpilot.app.domain.autoreply.QuotaProtocol;
import com.socialpilot.app.domain.commentai.*;
import com.socialpilot.app.domain.contract.social.*;
import androidx.sqlite.db.SupportSQLiteDatabase;
import java.time.Instant;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.junit.*;

/** Production Room file, synthetic scope/key/authority. No provider calls. */
public final class ReplyCleanupDeviceTest {
    private static final Instant FIRST=Instant.parse("2026-12-01T00:00:00Z");
    private AppDatabase room;
    private SupportSQLiteDatabase db;
    private String name;
    private ReplyStores stores;
    private ReplyCleanupJournal journal;
    private String phase;
    private final java.util.concurrent.atomic.AtomicLong elapsed=new java.util.concurrent.atomic.AtomicLong(1);
    @Before public void open(){
        phase=InstrumentationRegistry.getArguments().getString("cleanupPhase");
        name=phase==null?"cleanup-"+UUID.randomUUID()+".db":"reply-cleanup-restart.db";connect();
    }
    private void connect(){
        room=AppDatabase.open(InstrumentationRegistry.getInstrumentation().getTargetContext(),name);
        db=room.getOpenHelper().getWritableDatabase();
        stores=new ReplyStores(db,new SecretKeySpec(new byte[32],"HmacSHA256"),c->true,b->true);
        journal=new ReplyCleanupJournal(db,stores,null);
    }
    private void reopen(){room.close();connect();}
    @After public void close(){if(room!=null)room.close();if(!"seed".equals(phase))InstrumentationRegistry.getInstrumentation().getTargetContext().deleteDatabase(name);}
    /** Synthetic clock proof only. Production must use the one durable owner-policy clock. */
    private BackendReplyClock.Result proof(Instant now,Instant previous,boolean continuity) {
        var highWater=new BackendReplyClock.HighWater(){
            public Instant load(){return previous;}
            public void save(Instant value){}
        };
        var clock=new BackendReplyClock(id->new BackendReplyClock.Reading(BackendReplyClock.PROPOSED_CONTRACT,
                id,now,elapsed.get()),highWater,()->"synthetic-cleanup-clock",elapsed::get,(old,next)->continuity);
        return clock.refresh();
    }
    private int purge(Instant now,Instant previous){return journal.purge(proof(now,previous,true),previous);}
    private QuotaProtocol.Bucket bucket(){
        return new QuotaProtocol.Bucket(new QuotaProtocol.Owner("MO_PHONG",Platform.FACEBOOK,AccountType.PAGE,"owner",ReplyBinding.ZONE),"2026-12-01");
    }
    private SqlReplyStore.Ticket reserve(String id,String channel,long revision,boolean dispatch){
        var context=context(id,channel,revision);
        assertTrue(stores.replies.saveDraft(id,context,0,10,"private "+id));
        assertTrue(stores.replies.approve(id,1,10,"private "+id));
        var identity=new ReplyActionIdentity("MO_PHONG",Platform.FACEBOOK,AccountType.PAGE,"owner","native",null,CommentContext.Parent.ROOT,null,id);
        var ticket=stores.replies.reserve(id,1,"attempt-"+id,identity,stores.quota.reservation(bucket(),10));
        assertNotNull(ticket);
        return dispatch?stores.replies.transition(ticket,ReplyDispatchFence.Event.DISPATCH):ticket;
    }
    private CommentContext context(String comment,String channel,long revision){
        return new CommentContext("FACEBOOK","PAGE","owner",channel,revision,"local","native",comment,
                "query","POST",null,CommentContext.Parent.ROOT,null,"MO_PHONG","v1","c1","t1","post","comment","friendly","en");
    }

    @Test public void cancelledThenReapprovedReservedAttemptRetiresWithTrustedTime(){cancelledThenReapproved(false,false,false);}
    @Test public void cancelledThenReapprovedReservedAttemptRetiresWithoutTime(){cancelledThenReapproved(true,false,false);}
    @Test public void cancelledThenReapprovedSuccessfulAttemptRetires(){cancelledThenReapproved(false,false,true);}
    @Test public void changedThreadAfterCancellationRetiresCurrentClaimOnly(){cancelledThenReapproved(false,true,false);}
    @Test public void changedThreadSuccessfulReapprovalRetiresWithoutLosingQuota(){cancelledThenReapproved(false,true,true);}

    private void cancelledThenReapproved(boolean missingTime,boolean changedThread,boolean success){
        var old=reserve("retry","a",1,false);stores.cancelBeforeDispatch(old);
        String thread=changedThread?"new-thread":null;
        var selected=new CommentContext("FACEBOOK","PAGE","owner","a",1,"local","native","retry",
                "query","POST",thread,CommentContext.Parent.ROOT,null,"MO_PHONG","v1","c2","t1","post","comment","friendly","en");
        assertTrue(stores.replies.saveDraft("retry-new",selected,0,11,"new private text"));
        assertTrue(stores.replies.approve("retry-new",1,11,"new private text"));
        var identity=new ReplyActionIdentity("MO_PHONG",Platform.FACEBOOK,AccountType.PAGE,"owner","native",thread,CommentContext.Parent.ROOT,null,"retry");
        var next=stores.replies.reserveAfterUserApproval("retry-new",1,"attempt-retry-new",identity,stores.quota.reservation(bucket(),10));
        assertNotNull(next);
        if(success){next=stores.replies.transition(next,ReplyDispatchFence.Event.DISPATCH);assertNotNull(next);stores.settleDispatched(next,"confirmed");}
        reserve("keep-b","b",1,false);reserve("keep-new","a",2,false);
        journal.retire("a",1,missingTime?null:FIRST);
        assertEquals("REVOKED",text(db,"SELECT state FROM reply_attempts WHERE attemptId=?",old.attemptId()));
        assertEquals(success?"SUCCESS":"REVOKED",text(db,"SELECT state FROM reply_attempts WHERE attemptId='attempt-retry-new'"));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_drafts WHERE channelId='a' AND connectionRevision=1"));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_attempts WHERE attemptId IN ('attempt-retry','attempt-retry-new') AND approvedHash IS NOT NULL"));
        assertEquals(2,number(db,"SELECT COUNT(*) FROM reply_cleanup_attempts WHERE channelId='a' AND throughRevision=1"));
        assertEquals(missingTime?0:1,number(db,"SELECT COUNT(*) FROM retired_reply_markers"));
        assertEquals(2,stores.quota.held(bucket()));
        assertEquals(success?1:0,number(db,"SELECT used FROM quota_buckets"));
        assertEquals(success?"USED":"RELEASED",text(db,"SELECT state FROM quota_reservations WHERE attemptId='attempt-retry-new'"));
        reopen();journal.recoverPrivateCleanup();journal.retire("a",1,FIRST.plusSeconds(86400));
        assertEquals(missingTime?null:Long.valueOf(FIRST.toEpochMilli()),journal.firstDisconnect("a",1));
        assertEquals(2,number(db,"SELECT COUNT(*) FROM reply_drafts"));
        assertEquals(2,stores.quota.held(bucket()));
        try(var rows=db.query("PRAGMA foreign_key_check")){assertFalse(rows.moveToFirst());}
    }

    @Test public void firstDisconnectIsStableAndDay29Then30PurgesWithoutRefundKeepingBAndNewRevision(){
        var old=reserve("old","a",1,true);
        reserve("b","b",1,false);reserve("new","a",2,false);
        assertSame(stores.binding.scopeLock,journal.authorityLock());
        journal.retire("a",1,FIRST);
        assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_cleanup_attempts"));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_drafts WHERE draftId='old'"));
        assertNull(text(db,"SELECT approvedHash FROM reply_attempts WHERE attemptId=?",old.attemptId()));
        assertEquals("UNKNOWN",text(db,"SELECT state FROM quota_reservations WHERE attemptId=?",old.attemptId()));
        assertEquals(3,stores.quota.held(bucket()));
        reopen();journal.recoverPrivateCleanup();journal.retire("a",1,FIRST.plusSeconds(86400));
        assertEquals(Long.valueOf(FIRST.toEpochMilli()),journal.firstDisconnect("a",1));
        assertEquals(0,purge(FIRST.plusSeconds(29*86400L),FIRST));
        assertEquals(1,purge(FIRST.plusSeconds(30*86400L),FIRST.plusSeconds(29*86400L)));
        assertEquals(3,stores.quota.held(bucket())); // private deletion is not quota settlement
        assertEquals(2,number(db,"SELECT COUNT(*) FROM reply_drafts"));
        assertEquals(2,number(db,"SELECT COUNT(*) FROM reply_attempts"));
        assertEquals(2,number(db,"SELECT COUNT(*) FROM quota_reservations"));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM retired_reply_markers"));
        assertThrows(RuntimeException.class,()->stores.settleDispatched(old,"late"));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_receipts"));
        assertEquals(0,purge(FIRST.plusSeconds(31*86400L),FIRST.plusSeconds(30*86400L)));
    }

    @Test public void missingClockDeletesPrivatePayloadButCannotBeFilledByRetryOrPruned(){
        reserve("untimed","a",1,false);journal.retire("a",1,null);
        assertNull(journal.firstDisconnect("a",1));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_drafts"));
        assertEquals("REVOKED",text(db,"SELECT state FROM reply_claims"));
        assertEquals(0,stores.quota.held(bucket()));
        reopen();journal.retire("a",1,FIRST);journal.recoverPrivateCleanup();
        assertNull(journal.firstDisconnect("a",1));
        assertEquals(0,purge(FIRST.plusSeconds(60*86400L),FIRST));
        assertTrue(journal.hasPending("a"));
        assertEquals("RECONCILE_REQUIRED",text(db,"SELECT phase FROM reply_cleanup_pending"));
    }

    @Test public void payloadCleanupFailureRollsBackJournalAndQuotaThenRetrySucceeds(){
        reserve("failure","a",1,false);
        db.execSQL("CREATE TRIGGER fail_private BEFORE DELETE ON reply_drafts BEGIN SELECT RAISE(ABORT,'fixture'); END");
        assertThrows(RuntimeException.class,()->journal.retire("a",1,FIRST));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_cleanup_pending"));
        assertEquals("RESERVED",text(db,"SELECT state FROM reply_claims"));
        assertEquals(1,stores.quota.held(bucket()));
        db.execSQL("DROP TRIGGER fail_private");reopen();journal.retire("a",1,FIRST);
        assertEquals(0,stores.quota.held(bucket()));
        assertTrue(journal.hasPending("a"));
    }

    @Test public void purgeFailureKeepsAllLinkageForRestartAndDoesNotRefund(){
        reserve("failure","a",1,true);journal.retire("a",1,FIRST);
        db.execSQL("CREATE TRIGGER fail_purge BEFORE DELETE ON reply_attempts BEGIN SELECT RAISE(ABORT,'fixture'); END");
        assertThrows(RuntimeException.class,()->purge(FIRST.plusSeconds(30*86400L),FIRST));
        assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_cleanup_attempts"));
        assertEquals(1,number(db,"SELECT COUNT(*) FROM quota_reservations"));
        assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_claims"));
        assertEquals(1,number(db,"SELECT COUNT(*) FROM retired_reply_markers"));
        assertEquals(1,stores.quota.held(bucket()));
        db.execSQL("DROP TRIGGER fail_purge");reopen();journal.recoverPrivateCleanup();
        assertEquals(1,purge(FIRST.plusSeconds(30*86400L),FIRST));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM quota_buckets")); // expired and now unreferenced only
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_cleanup_attempts"));
    }

    @Test public void interruptedJournalBeforeCaptureIsRecoveredBeforePurge(){
        reserve("interrupted","a",1,true);
        db.execSQL("INSERT INTO reply_cleanup_pending VALUES('a',1,?,'INVALIDATED')",new Object[]{FIRST.toEpochMilli()});
        reopen();
        assertEquals(1,purge(FIRST.plusSeconds(30*86400L),FIRST));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_attempts"));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_drafts"));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_cleanup_pending"));
    }

    @Test public void missingOrRollbackClockNeverPrunes(){
        reserve("clock","a",1,true);journal.retire("a",1,FIRST);
        assertThrows(IllegalStateException.class,()->purge(null,FIRST));
        assertThrows(IllegalStateException.class,()->purge(FIRST,null));
        assertThrows(IllegalStateException.class,()->purge(FIRST.minusSeconds(1),FIRST));
        assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_cleanup_pending"));
        assertEquals(1,stores.quota.held(bucket()));
    }

    @Test public void onlyExpiredUnreferencedBucketsAreDeleted(){
        reserve("b","b",1,false);
        db.execSQL("INSERT INTO quota_buckets VALUES('MO_PHONG','FACEBOOK','PAGE','other','2026-12-01','Asia/Ho_Chi_Minh',2,3)");
        db.execSQL("INSERT INTO quota_buckets VALUES('MO_PHONG','FACEBOOK','PAGE','other','2026-12-02','Asia/Ho_Chi_Minh',2,3)");
        assertEquals(0,purge(FIRST.plusSeconds(86400),FIRST));
        assertEquals(2,number(db,"SELECT COUNT(*) FROM quota_buckets"));
        assertEquals(3,number(db,"SELECT reserved FROM quota_buckets WHERE accountId='other'"));
        assertEquals(1,stores.quota.held(bucket()));
    }

    @Test public void rejectedStaleOrMissingClockProofCannotPurge(){
        reserve("proof","a",1,true);journal.retire("a",1,FIRST);
        var now=FIRST.plusSeconds(31*86400L);
        assertThrows(IllegalStateException.class,()->journal.purge(proof(now,FIRST,false),FIRST));
        var stale=proof(now,FIRST,true);elapsed.addAndGet(1_000_000_000L);
        assertThrows(IllegalStateException.class,()->journal.purge(stale,FIRST));
        assertThrows(IllegalStateException.class,()->purge(null,FIRST));
        assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_cleanup_pending"));
        assertEquals(1,stores.quota.held(bucket()));
    }

    @Test public void unknownClaimWithMissingMarkerDoesNotAdmitFreshManualApproval(){
        reserve("unknown","a",1,true);journal.retire("a",1,null);
        assertEquals("UNKNOWN",text(db,"SELECT state FROM reply_claims"));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM retired_reply_markers"));
        assertTrue(stores.replies.saveDraft("retry",context("unknown","a",2),0,11,"new private"));
        assertTrue(stores.replies.approve("retry",1,11,"new private"));
        var identity=new ReplyActionIdentity("MO_PHONG",Platform.FACEBOOK,AccountType.PAGE,"owner","native",null,
                CommentContext.Parent.ROOT,null,"unknown");
        assertNull(stores.replies.reserveAfterUserApproval("retry",1,"retry-attempt",identity,stores.quota.reservation(bucket(),10)));
        assertEquals(1,stores.quota.held(bucket()));
    }

    @Test public void proofExpiringWhileWaitingForScopeLockCannotPurge() throws Exception {
        reserve("waiting-proof","a",1,true);journal.retire("a",1,FIRST);
        var fresh=proof(FIRST.plusSeconds(31*86400L),FIRST,true);
        var executor=java.util.concurrent.Executors.newSingleThreadExecutor();
        var worker=new java.util.concurrent.atomic.AtomicReference<Thread>();
        try {
            java.util.concurrent.Future<Integer> pending;
            synchronized(stores.binding.scopeLock){
                pending=executor.submit(()->{worker.set(Thread.currentThread());return journal.purge(fresh,FIRST);});
                long deadline=android.os.SystemClock.elapsedRealtime()+5000;
                while((worker.get()==null||worker.get().getState()!=Thread.State.BLOCKED)
                        &&android.os.SystemClock.elapsedRealtime()<deadline)Thread.sleep(5);
                assertNotNull(worker.get());assertEquals(Thread.State.BLOCKED,worker.get().getState());
                elapsed.addAndGet(1_000_000_000L);
            }
            var failure=assertThrows(java.util.concurrent.ExecutionException.class,
                    ()->pending.get(10,java.util.concurrent.TimeUnit.SECONDS));
            assertTrue(failure.getCause() instanceof IllegalStateException);
            assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_cleanup_pending"));
            assertEquals(1,stores.quota.held(bucket()));
        } finally {
            executor.shutdownNow();assertTrue(executor.awaitTermination(10,java.util.concurrent.TimeUnit.SECONDS));
        }
    }

    @Test public void processRestartRecoversPrivateCleanupWithoutExtendingFirstDisconnect(){
        var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        if(!"recover".equals(phase)){
            reserve("process","a",1,true);journal.retire("a",1,FIRST);
            if("seed".equals(phase)){
                assertTrue(context.getSharedPreferences("reply-cleanup-process",0).edit().putInt("pid",android.os.Process.myPid()).commit());return;
            }
            reopen();
        }else assertNotEquals(context.getSharedPreferences("reply-cleanup-process",0).getInt("pid",0),android.os.Process.myPid());
        journal.recoverPrivateCleanup();journal.retire("a",1,FIRST.plusSeconds(86400));
        assertEquals(Long.valueOf(FIRST.toEpochMilli()),journal.firstDisconnect("a",1));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_drafts"));
        assertEquals(1,purge(FIRST.plusSeconds(30*86400L),FIRST));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_cleanup_pending"));
    }
}
