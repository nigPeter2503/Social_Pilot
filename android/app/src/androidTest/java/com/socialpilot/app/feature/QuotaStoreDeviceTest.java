package com.socialpilot.app.feature;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.*;import org.junit.runner.RunWith;
import com.socialpilot.app.data.local.reply.*;
import com.socialpilot.app.domain.autoreply.*;
import com.socialpilot.app.domain.commentai.*;
import com.socialpilot.app.domain.contract.social.*;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class QuotaStoreDeviceTest extends CandidateDatabaseTest {
    protected void featureSchema(SupportSQLiteDatabase db){SqlReplyStore.createCandidateSchema(db);SqlQuotaStore.createCandidateSchema(db);}
    private QuotaProtocol.Bucket bucket(){return new QuotaProtocol.Bucket(new QuotaProtocol.Owner("qa",Platform.FACEBOOK,AccountType.PAGE,"owner","Asia/Ho_Chi_Minh"),"2026-12-17");}
    private SqlReplyStore replies(){return new SqlReplyStore(db,c->true,id->new SqlReplyStore.ProtectedIdentity("synthetic-action-"+id.nativeCommentId(),"synthetic-target-"+id.nativeCommentId()));}
    private SqlReplyStore.Ticket reserve(String draft,int limit){var c=new CommentContext("FACEBOOK","PAGE","owner","a",1,"local","native",draft,"query","POST",null,CommentContext.Parent.ROOT,null,"MO_PHONG","v1","c1","t1","post","comment","friendly","en");
        var r=replies();assertTrue(r.saveDraft(draft,c,0,10,"exact"));assertTrue(r.approve(draft,1,10,"exact"));
        var id=new ReplyActionIdentity("qa",Platform.FACEBOOK,AccountType.PAGE,"owner","native",null,CommentContext.Parent.ROOT,null,draft);
        return r.reserve(draft,1,"attempt-"+draft,id,new SqlQuotaStore(db,b->true).reservation(bucket(),limit));}
    @Test public void lastSlotSuccessOnceAndUnknownSurvivesReopen(){
        var first=reserve("first",1);assertNotNull(first);assertNull(reserve("over",1));assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_claims"));
        var dispatch=replies().transition(first,ReplyDispatchFence.Event.DISPATCH);assertNotNull(dispatch);assertNotNull(replies().transition(dispatch,ReplyDispatchFence.Event.CONFIRMED_SUCCESS));
        var quota=new SqlQuotaStore(db,b->true);assertTrue(quota.settle(first.attemptId(),QuotaProtocol.Outcome.SUCCESS,false));assertFalse(quota.settle(first.attemptId(),QuotaProtocol.Outcome.SUCCESS,false));
        assertEquals(1,number(db,"SELECT used FROM quota_buckets"));assertEquals(0,quota.held(bucket()));
        var pending=reserve("unknown",2);assertNotNull(pending);reopen();replies().interruptPending(10);quota=new SqlQuotaStore(db,b->true);quota.recoverUnknown();
        assertEquals(1,quota.held(bucket()));assertFalse(quota.settle(pending.attemptId(),QuotaProtocol.Outcome.DEFINITELY_NOT_DISPATCHED,true));
        replies().deleteRetired("a",1);assertEquals(1,quota.held(bucket()));
    }
    @Test public void refundRequiresRevokedStateAndAuthoritativeProof(){
        var ticket=reserve("refund",1);assertNotNull(ticket);assertNotNull(replies().transition(ticket,ReplyDispatchFence.Event.REVOKE));
        var quota=new SqlQuotaStore(db,b->true);assertTrue(quota.settle(ticket.attemptId(),QuotaProtocol.Outcome.DEFINITELY_NOT_DISPATCHED,true));assertEquals(0,quota.held(bucket()));
    }
}
