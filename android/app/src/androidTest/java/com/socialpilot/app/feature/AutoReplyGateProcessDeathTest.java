package com.socialpilot.app.feature;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.*;import org.junit.runner.RunWith;
import com.socialpilot.app.data.local.reply.*;
import com.socialpilot.app.domain.autoreply.*;
import com.socialpilot.app.domain.commentai.*;
import com.socialpilot.app.domain.contract.social.*;
import java.util.*;import java.util.concurrent.*;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class AutoReplyGateProcessDeathTest extends ProcessDeathDatabaseTest {
    protected void featureSchema(SupportSQLiteDatabase db){SqlReplyStore.createCandidateSchema(db);SqlQuotaStore.createCandidateSchema(db);SqlAutoReplyConfig.createCandidateSchema(db);SqlAutoReplyAdmission.createCandidateSchema(db);}
    private SqlAutoReplyConfig configs(){return new SqlAutoReplyConfig(db,new SqlAutoReplyConfig.Authority(){public boolean current(AutoReplyPolicy.Config c){return true;}public boolean reviewed(AutoReplyPolicy.Config c){return true;}});}
    private QuotaProtocol.Bucket bucket(){return new QuotaProtocol.Bucket(new QuotaProtocol.Owner("qa",Platform.FACEBOOK,AccountType.PAGE,"owner","Asia/Ho_Chi_Minh"),"2026-12-17");}
    private CommentContext context(String id){return new CommentContext("FACEBOOK","PAGE","owner","a",1,"local","native",id,"query","POST",null,CommentContext.Parent.ROOT,null,"MO_PHONG","v1","c1","t1","post","comment","friendly","en");}
    private SqlReplyStore replies(SupportSQLiteDatabase database){return new SqlReplyStore(database,c->true,id->new SqlReplyStore.ProtectedIdentity("synthetic-action-"+id.nativeCommentId(),"synthetic-target-"+id.nativeCommentId()));}
    private ReplyActionIdentity identity(String id){return new ReplyActionIdentity("qa",Platform.FACEBOOK,AccountType.PAGE,"owner","native",null,CommentContext.Parent.ROOT,null,id);}
    private AutoReplyPolicy.Input input(AutoReplyPolicy.Config config,CommentContext context){return new AutoReplyPolicy.Input(context.key(),config.scope,1,config.version,AutoReplyPolicy.Label.PRAISE,AutoReplyPolicy.Prior.NEVER,true,true,true,false,false,"eval",true,null,null,"exact",0);}
    @Test public void seedAndRecoverInNewProcess(){
        var quota=new SqlQuotaStore(db,b->true);var replies=replies(db);var c=context("pending");
        if(seed()){
            assertFalse(configs().ensureDisabled("a","scope",1).enabled);
            assertTrue(replies.saveDraft("pending",c,0,10,"exact"));assertTrue(replies.approve("pending",1,10,"exact"));
            var ticket=replies.reserve("pending",1,"pending-attempt",identity("pending"),quota.reservation(bucket(),1));assertNotNull(ticket);assertNotNull(replies.transition(ticket,ReplyDispatchFence.Event.DISPATCH));
        }else{
            assertFalse(configs().read("a",1).enabled);assertEquals(1,replies.interruptPending(10));assertEquals(1,quota.recoverUnknown());assertEquals(0,replies.interruptPending(10));assertEquals(0,quota.recoverUnknown());
            assertEquals("UNKNOWN",text(db,"SELECT state FROM reply_claims"));assertEquals("UNKNOWN",text(db,"SELECT state FROM quota_reservations"));assertEquals(1,quota.held(bucket()));assertEquals(0,number(db,"SELECT used FROM quota_buckets"));
            assertNull(replies.reserve("pending",1,"retry",identity("pending"),quota.reservation(bucket(),1)));
            assertFalse(quota.settle("pending-attempt",QuotaProtocol.Outcome.UNCERTAIN,false));assertEquals(1,quota.held(bucket()));
            assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_attempts"));assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_claims"));
        }
        receipt();
    }
}
