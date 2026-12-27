package com.socialpilot.app.data.local.reply;

import static org.junit.Assert.*;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.local.AppDatabase;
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
    @Before public void open(){name="cleanup-"+UUID.randomUUID()+".db";connect();}
    private void connect(){
        room=AppDatabase.open(InstrumentationRegistry.getInstrumentation().getTargetContext(),name);
        db=room.getOpenHelper().getWritableDatabase();
        stores=new ReplyStores(db,new SecretKeySpec(new byte[32],"HmacSHA256"),c->true,b->true);
        journal=new ReplyCleanupJournal(db,stores,null);
    }
    private void reopen(){room.close();connect();}
    @After public void close(){if(room!=null)room.close();InstrumentationRegistry.getInstrumentation().getTargetContext().deleteDatabase(name);}
    private QuotaProtocol.Bucket bucket(){
        return new QuotaProtocol.Bucket(new QuotaProtocol.Owner("MO_PHONG",Platform.FACEBOOK,AccountType.PAGE,"owner",ReplyBinding.ZONE),"2026-12-01");
    }
    private SqlReplyStore.Ticket reserve(String id,String channel,long revision,boolean dispatch){
        var context=new CommentContext("FACEBOOK","PAGE","owner",channel,revision,"local","native",id,
                "query","POST",null,CommentContext.Parent.ROOT,null,"MO_PHONG","v1","c1","t1","post","comment","friendly","en");
        assertTrue(stores.replies.saveDraft(id,context,0,10,"private "+id));
        assertTrue(stores.replies.approve(id,1,10,"private "+id));
        var identity=new ReplyActionIdentity("MO_PHONG",Platform.FACEBOOK,AccountType.PAGE,"owner","native",null,CommentContext.Parent.ROOT,null,id);
        var ticket=stores.replies.reserve(id,1,"attempt-"+id,identity,stores.quota.reservation(bucket(),10));
        assertNotNull(ticket);
        return dispatch?stores.replies.transition(ticket,ReplyDispatchFence.Event.DISPATCH):ticket;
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
        assertEquals(0,journal.purge(FIRST.plusSeconds(29*86400L),FIRST));
        assertEquals(1,journal.purge(FIRST.plusSeconds(30*86400L),FIRST.plusSeconds(29*86400L)));
        assertEquals(3,stores.quota.held(bucket())); // private deletion is not quota settlement
        assertEquals(2,number(db,"SELECT COUNT(*) FROM reply_drafts"));
        assertEquals(2,number(db,"SELECT COUNT(*) FROM reply_attempts"));
        assertEquals(2,number(db,"SELECT COUNT(*) FROM quota_reservations"));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM retired_reply_markers"));
        assertThrows(RuntimeException.class,()->stores.settleDispatched(old,"late"));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_receipts"));
        assertEquals(0,journal.purge(FIRST.plusSeconds(31*86400L),FIRST.plusSeconds(30*86400L)));
    }

    @Test public void missingClockDeletesPrivatePayloadButCannotBeFilledByRetryOrPruned(){
        reserve("untimed","a",1,false);journal.retire("a",1,null);
        assertNull(journal.firstDisconnect("a",1));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_drafts"));
        assertEquals("REVOKED",text(db,"SELECT state FROM reply_claims"));
        assertEquals(0,stores.quota.held(bucket()));
        reopen();journal.retire("a",1,FIRST);journal.recoverPrivateCleanup();
        assertNull(journal.firstDisconnect("a",1));
        assertEquals(0,journal.purge(FIRST.plusSeconds(60*86400L),FIRST));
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
        assertThrows(RuntimeException.class,()->journal.purge(FIRST.plusSeconds(30*86400L),FIRST));
        assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_cleanup_attempts"));
        assertEquals(1,number(db,"SELECT COUNT(*) FROM quota_reservations"));
        assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_claims"));
        assertEquals(1,number(db,"SELECT COUNT(*) FROM retired_reply_markers"));
        assertEquals(1,stores.quota.held(bucket()));
        db.execSQL("DROP TRIGGER fail_purge");reopen();journal.recoverPrivateCleanup();
        assertEquals(1,journal.purge(FIRST.plusSeconds(30*86400L),FIRST));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM quota_buckets")); // expired and now unreferenced only
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_cleanup_attempts"));
    }

    @Test public void interruptedJournalBeforeCaptureIsRecoveredBeforePurge(){
        reserve("interrupted","a",1,true);
        db.execSQL("INSERT INTO reply_cleanup_pending VALUES('a',1,?,'INVALIDATED')",new Object[]{FIRST.toEpochMilli()});
        reopen();
        assertEquals(1,journal.purge(FIRST.plusSeconds(30*86400L),FIRST));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_attempts"));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_drafts"));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_cleanup_pending"));
    }

    @Test public void missingOrRollbackClockNeverPrunes(){
        reserve("clock","a",1,true);journal.retire("a",1,FIRST);
        assertThrows(IllegalStateException.class,()->journal.purge(null,FIRST));
        assertThrows(IllegalStateException.class,()->journal.purge(FIRST,null));
        assertThrows(IllegalStateException.class,()->journal.purge(FIRST.minusSeconds(1),FIRST));
        assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_cleanup_pending"));
        assertEquals(1,stores.quota.held(bucket()));
    }

    @Test public void onlyExpiredUnreferencedBucketsAreDeleted(){
        reserve("b","b",1,false);
        db.execSQL("INSERT INTO quota_buckets VALUES('MO_PHONG','FACEBOOK','PAGE','other','2026-12-01','Asia/Ho_Chi_Minh',2,3)");
        db.execSQL("INSERT INTO quota_buckets VALUES('MO_PHONG','FACEBOOK','PAGE','other','2026-12-02','Asia/Ho_Chi_Minh',2,3)");
        assertEquals(0,journal.purge(FIRST.plusSeconds(86400),FIRST));
        assertEquals(2,number(db,"SELECT COUNT(*) FROM quota_buckets"));
        assertEquals(3,number(db,"SELECT reserved FROM quota_buckets WHERE accountId='other'"));
        assertEquals(1,stores.quota.held(bucket()));
    }
}
