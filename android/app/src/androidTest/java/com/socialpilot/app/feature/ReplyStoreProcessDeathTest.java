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
public class ReplyStoreProcessDeathTest extends ProcessDeathDatabaseTest {
    protected void featureSchema(SupportSQLiteDatabase db){SqlReplyStore.createCandidateSchema(db);}
    private CommentContext context(String channel,long revision){return new CommentContext("FACEBOOK","PAGE","account-"+channel,channel,revision,"local","native","comment","query","POST",null,CommentContext.Parent.ROOT,null,"MO_PHONG","v1","c1","t1","post","comment","friendly","en");}
    private SqlReplyStore store(){return new SqlReplyStore(db,c->true,id->new SqlReplyStore.ProtectedIdentity("synthetic-key-"+id.canonicalAccountId(),"synthetic-target-"+id.canonicalAccountId()));}
    private SqlReplyStore.Ticket reserve(String channel,String draft){var c=context(channel,1);var store=store();assertTrue(store.saveDraft(draft,c,0,10,"exact"));assertTrue(store.approve(draft,1,10,"exact"));
        var id=new ReplyActionIdentity("qa",Platform.FACEBOOK,AccountType.PAGE,c.accountId,"native",null,CommentContext.Parent.ROOT,null,"comment");
        return store.reserve(draft,1,"attempt-"+draft,id,(database,attempt)->true);}
    @Test public void seedAndRecoverInNewProcess(){
        var c=context("a",1);
        if(seed()){
            var opened=store().openDraft(c);assertNotNull(opened);assertTrue(opened.id().matches("draft-[0-9a-f-]{36}"));
            assertTrue(store().saveDraft(opened.id(),c,1,10,"Exact draft after death"));assertTrue(store().approve(opened.id(),2,10,"Exact draft after death"));
            reserve("b","b");var a2=context("a",2);assertTrue(store().saveDraft("a2",a2,0,20,"new connection"));
        }else{
            var opened=store().openDraft(c);assertNotNull(opened);assertEquals(2,opened.draft().revision());
            assertEquals("Exact draft after death",opened.draft().text());assertEquals(10,opened.draft().generation());
            assertEquals("Exact draft after death",text(db,"SELECT exactText FROM reply_approvals WHERE draftId=?",opened.id()));
            assertTrue(store().saveDraft(opened.id(),c,2,11,"Edited"));
            var id=new ReplyActionIdentity("qa",Platform.FACEBOOK,AccountType.PAGE,c.accountId,"native",null,CommentContext.Parent.ROOT,null,"comment");
            assertNull(store().reserve(opened.id(),2,"stale-approval",id,(d,a)->{fail("Old approval must not reserve/send");return true;}));
            var denied=new SqlReplyStore(db,x->false,x->null);assertNull(denied.openDraft(c));assertNull(denied.loadDraft(opened.id(),c));assertFalse(denied.approve(opened.id(),3,11,"Edited"));
            store().deleteRetired("a",1);assertNotNull(store().loadDraft("a2",context("a",2)));assertNotNull(store().loadDraft("b",context("b",1)));
        }
        receipt();
    }
}
