package com.socialpilot.app.feature;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.*;import org.junit.runner.RunWith;
import com.socialpilot.app.data.local.reply.SqlReplyStore;
import com.socialpilot.app.domain.commentai.*;
import com.socialpilot.app.domain.contract.social.*;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class ReplyStoreDeviceTest extends CandidateDatabaseTest {
    protected void featureSchema(SupportSQLiteDatabase db){SqlReplyStore.createCandidateSchema(db);}
    private CommentContext context(String channel,long revision){return new CommentContext("FACEBOOK","PAGE","account-"+channel,channel,revision,"local","native","comment","query","POST",null,CommentContext.Parent.ROOT,null,"MO_PHONG","v1","c1","t1","post","comment","friendly","en");}
    private SqlReplyStore store(){return new SqlReplyStore(db,c->true,id->new SqlReplyStore.ProtectedIdentity("synthetic-key-"+id.canonicalAccountId(),"synthetic-target-"+id.canonicalAccountId()));}
    private SqlReplyStore.Ticket reserve(String channel,String draft){var c=context(channel,1);var store=store();assertTrue(store.saveDraft(draft,c,0,10,"exact"));assertTrue(store.approve(draft,1,10,"exact"));
        var id=new ReplyActionIdentity("qa",Platform.FACEBOOK,AccountType.PAGE,c.accountId,"native",null,CommentContext.Parent.ROOT,null,"comment");
        return store.reserve(draft,1,"attempt-"+draft,id,(database,attempt)->true);}
    @Test public void sharedClaimRevokeWinsAndRestartNeverReopensUnknown(){
        var ticket=reserve("a","draft-a");assertNotNull(ticket);
        var revoked=store().transition(ticket,ReplyDispatchFence.Event.REVOKE);assertNotNull(revoked);assertNull(store().transition(ticket,ReplyDispatchFence.Event.DISPATCH));
        assertNull(reserve("a","other-draft"));
        var b=reserve("b","draft-b");assertNotNull(b);var dispatch=store().transition(b,ReplyDispatchFence.Event.DISPATCH);assertNotNull(dispatch);
        reopen();assertEquals(1,store().interruptPending(10));
        assertEquals("UNKNOWN",text(db,"SELECT state FROM reply_claims WHERE currentAttemptId=?",b.attemptId()));
        assertNull(store().transition(dispatch,ReplyDispatchFence.Event.DISPATCH));
        store().deleteRetired("a",1);assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_drafts WHERE channelId='b'"));assertEquals(2,number(db,"SELECT COUNT(*) FROM reply_claims"));
    }
    @Test public void editAfterReservationAndPermissionLossBlockDispatch(){
        var ticket=reserve("a","edit");assertNotNull(ticket);assertTrue(store().saveDraft("edit",context("a",1),1,11,"new text"));
        assertNull(store().transition(ticket,ReplyDispatchFence.Event.DISPATCH));
        var b=reserve("b","permission");var denied=new SqlReplyStore(db,c->false,id->null);assertNull(denied.transition(b,ReplyDispatchFence.Event.DISPATCH));
    }
    @Test public void quotaDenialRollsBackAttemptClaimAndEditingInvalidatesApproval(){
        var c=context("a",1);var store=store();assertTrue(store.saveDraft("draft",c,0,1,"first"));assertTrue(store.approve("draft",1,1,"first"));
        var id=new ReplyActionIdentity("qa",Platform.FACEBOOK,AccountType.PAGE,c.accountId,"native",null,CommentContext.Parent.ROOT,null,"comment");
        assertNull(store.reserve("draft",1,"attempt",id,(database,attempt)->false));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_attempts"));assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_claims"));
        assertTrue(store.saveDraft("draft",c,1,2,"edited"));assertNull(store.reserve("draft",1,"old-attempt",id,(database,attempt)->true));
        assertFalse(store.approve("draft",2,2,"first"));
    }
}
