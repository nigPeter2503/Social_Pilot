package com.socialpilot.app.feature;
import static com.socialpilot.app.data.repository.commentai.ReplyTransportFixtures.*;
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
    @Test public void replyReceiptSurvivesReopenAndIsRemovedWithPrivatePayload() {
        var c=context("receipt",1);var s=store();
        assertTrue(s.saveDraft("receipt",c,0,1,"exact"));assertTrue(s.approve("receipt",1,1,"exact"));
        var id=new ReplyActionIdentity("qa",Platform.FACEBOOK,AccountType.PAGE,c.accountId,"native",null,CommentContext.Parent.ROOT,null,"comment");
        var verifier=new com.socialpilot.app.data.repository.commentai.ReplyReadbackVerifier((p,r)->new com.socialpilot.app.data.repository.commentai.ReplyReadbackVerifier.Observation(c.key(),r,"comment","exact"));
        var dispatcher=new com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher(s,new Object(), immediate(p->"123"),verifier);
        var result=dispatcher.sendResult("receipt",1,"receipt-attempt",id,(database,a)->true);
        assertEquals("123",result.replyId());assertEquals(com.socialpilot.app.data.repository.commentai.ReplyReadbackVerifier.Status.VERIFIED,result.verification());
        reopen();assertEquals(result,store().receipt("receipt",c));
        var reopenedStore=store();
        var restoredPort=new com.socialpilot.app.data.repository.commentai.SqlReplyDraftAccess(reopenedStore).sender(
            new com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher(reopenedStore,new Object(), immediate(p->{throw new AssertionError("restore must not send");})),"qa",(database,a)->true);
        assertEquals(result,restoredPort.restored(c));
        assertNull(new SqlReplyStore(db,x->false,x->null).receipt("receipt",c));
        assertNull(store().receipt("receipt",context("other",1)));
        store().deleteRetired(c.channelId,1);assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_receipts"));
        assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_claims"));
    }
    @Test public void receiptWriteFailureRollsBackSuccessAndDoesNotReopenSend() {
        var t=reserve("failure","failure");var s=store();var d=s.transition(t,ReplyDispatchFence.Event.DISPATCH);
        db.execSQL("CREATE TRIGGER reject_receipt BEFORE INSERT ON reply_receipts BEGIN SELECT RAISE(ABORT,'fixture'); END");
        try{s.confirm(d,"123");fail("receipt must fail");}catch(android.database.sqlite.SQLiteException expected){}
        assertEquals("DISPATCHING",text(db,"SELECT state FROM reply_claims WHERE currentAttemptId=?",d.attemptId()));
        reopen();assertEquals(com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher.Outcome.UNKNOWN,store().receipt("failure",context("failure",1)).outcome());
        assertNull(reserve("failure","next"));
    }
    @Test public void readbackMismatchKeepsProviderIdAndBlocksSecondDispatch() {
        var c=context("mismatch",1);var s=store();s.saveDraft("mismatch",c,0,1,"exact");s.approve("mismatch",1,1,"exact");
        var id=new ReplyActionIdentity("qa",Platform.FACEBOOK,AccountType.PAGE,c.accountId,"native",null,CommentContext.Parent.ROOT,null,"comment");
        var calls=new java.util.concurrent.atomic.AtomicInteger();
        var dispatcher=new com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher(s,new Object(), immediate(p->{calls.incrementAndGet();return "123";}),
            new com.socialpilot.app.data.repository.commentai.ReplyReadbackVerifier((p,r)->new com.socialpilot.app.data.repository.commentai.ReplyReadbackVerifier.Observation(c.key(),r,"wrong","exact")));
        var result=dispatcher.sendResult("mismatch",1,"mismatch-attempt",id,(database,a)->true);
        assertEquals("123",result.replyId());assertEquals(com.socialpilot.app.data.repository.commentai.ReplyReadbackVerifier.Status.MISMATCH,result.verification());
        assertEquals(com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher.Outcome.BLOCKED,dispatcher.send("mismatch",1,"again",id,(database,a)->true));assertEquals(1,calls.get());
    }
    @Test public void composerApprovalCanSendThroughSqlAccessAndCandidateDispatcher() {
        var store=store();var c=context("a",1);
        var access=new com.socialpilot.app.data.repository.commentai.SqlReplyDraftAccess(store);
        var calls=new java.util.concurrent.atomic.AtomicInteger();
        var dispatcher=new com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher(store,new Object(), immediate(payload->{
            assertEquals("exact manual text",payload.exactText());calls.incrementAndGet();return "123";
        }));
        var suggestions=new ReplyComposer.Suggestions(){public void start(CommentContext x,ReplyComposer.Callback cb){}public void cancel(){}};
        var composer=new com.socialpilot.app.data.repository.commentai.DurableReplyComposer(access,suggestions,s->{},Runnable::run,Runnable::run);
        composer.select("selected",c);composer.edit("exact manual text");composer.approve("exact manual text");
        assertEquals(ReplyComposer.Status.APPROVED,composer.state().status());
        var sender=access.sender(dispatcher,"qa",(database,attempt)->true);
        var result=new java.util.concurrent.atomic.AtomicReference<com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher.Outcome>();
        composer.send(sender,result::set);
        assertEquals(com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher.Outcome.SUCCESS,result.get());
        composer.send(sender,result::set);
        assertEquals(com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher.Outcome.BLOCKED,result.get());
        assertEquals(1,calls.get());composer.close();
    }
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

    @Test public void candidateDispatchUsesApprovedBytesAndBlocksDoubleClick() {
        var store=store();var c=context("a",1);
        assertTrue(store.saveDraft("send",c,0,10,"Edited exact bytes"));
        assertTrue(store.approve("send",1,10,"Edited exact bytes"));
        var id=new ReplyActionIdentity("qa",Platform.FACEBOOK,AccountType.PAGE,c.accountId,"native",null,CommentContext.Parent.ROOT,null,"comment");
        var calls=new java.util.concurrent.atomic.AtomicInteger();
        var dispatcher=new com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher(store,new Object(), immediate(payload->{
            calls.incrementAndGet();assertEquals("Edited exact bytes",payload.exactText());
            assertEquals("comment",payload.context().nativeCommentId);return "fake-reply";
        }));
        var expected=com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher.Outcome.SUCCESS;
        assertEquals(expected,dispatcher.send("send",1,"send-1",id,(database,attempt)->true));
        assertEquals(com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher.Outcome.BLOCKED,
                dispatcher.send("send",1,"send-2",id,(database,attempt)->true));
        assertEquals(1,calls.get());
        assertEquals("SUCCESS",text(db,"SELECT state FROM reply_claims WHERE currentAttemptId='send-1'"));
    }

    @Test public void missingReplyIdHoldsUnknownAcrossReopenAndBlocksRetry() {
        var store=store();var c=context("a",1);
        assertTrue(store.saveDraft("lost",c,0,10,"Approved"));
        assertTrue(store.approve("lost",1,10,"Approved"));
        var id=new ReplyActionIdentity("qa",Platform.FACEBOOK,AccountType.PAGE,c.accountId,"native",null,CommentContext.Parent.ROOT,null,"comment");
        var dispatcher=new com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher(store,new Object(), immediate(payload->null));
        assertEquals(com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher.Outcome.UNKNOWN,
                dispatcher.send("lost",1,"lost-1",id,(database,attempt)->true));
        reopen();
        assertEquals("UNKNOWN",text(db,"SELECT state FROM reply_claims WHERE currentAttemptId='lost-1'"));
        assertNull(store().reserve("lost",1,"lost-2",id,(database,attempt)->true));
    }
}
