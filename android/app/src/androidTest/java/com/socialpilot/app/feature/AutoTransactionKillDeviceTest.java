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
public class AutoTransactionKillDeviceTest extends ProcessDeathDatabaseTest {
    protected void featureSchema(SupportSQLiteDatabase db){SqlReplyStore.createCandidateSchema(db);SqlQuotaStore.createCandidateSchema(db);SqlAutoReplyConfig.createCandidateSchema(db);SqlAutoReplyAdmission.createCandidateSchema(db);}
    private SqlAutoReplyConfig configs(){return new SqlAutoReplyConfig(db,new SqlAutoReplyConfig.Authority(){public boolean current(AutoReplyPolicy.Config c){return true;}public boolean reviewed(AutoReplyPolicy.Config c){return true;}});}
    private QuotaProtocol.Bucket bucket(){return new QuotaProtocol.Bucket(new QuotaProtocol.Owner("qa",Platform.FACEBOOK,AccountType.PAGE,"owner","Asia/Ho_Chi_Minh"),"2026-12-17");}
    private CommentContext context(String id){return new CommentContext("FACEBOOK","PAGE","owner","a",1,"local","native",id,"query","POST",null,CommentContext.Parent.ROOT,null,"MO_PHONG","v1","c1","t1","post","comment","friendly","en");}
    private SqlReplyStore replies(SupportSQLiteDatabase database){return new SqlReplyStore(database,c->true,id->new SqlReplyStore.ProtectedIdentity("synthetic-action-"+id.nativeCommentId(),"synthetic-target-"+id.nativeCommentId()));}
    private ReplyActionIdentity identity(String id){return new ReplyActionIdentity("qa",Platform.FACEBOOK,AccountType.PAGE,"owner","native",null,CommentContext.Parent.ROOT,null,id);}
    private AutoReplyPolicy.Input input(AutoReplyPolicy.Config config,CommentContext context){return new AutoReplyPolicy.Input(context.key(),config.scope,1,config.version,AutoReplyPolicy.Label.PRAISE,AutoReplyPolicy.Prior.NEVER,true,true,true,false,false,"eval",true,null,null,"exact",0);}

 private void openMarker()throws Exception{var bundle=new android.os.Bundle();bundle.putString("qaTransactionOpen",String.valueOf(db.inTransaction()));androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().sendStatus(2,bundle);var context=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext();String run=androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("runId");try(var out=context.openFileOutput("qa-ready-"+run,0)){out.write(String.valueOf(android.os.Process.myPid()).getBytes(java.nio.charset.StandardCharsets.UTF_8));out.getFD().sync();}}
 @Test public void sigkillRollsBackAnOpenTransaction()throws Exception{
  if(seed()){configs().ensureDisabled("a","scope",1);var replies=replies(db);assertTrue(replies.saveDraft("pending",context("pending"),0,10,"exact"));assertTrue(replies.approve("pending",1,10,"exact"));var quota=new SqlQuotaStore(db,b->true);var t=replies.reserve("pending",1,"pending-attempt",identity("pending"),quota.reservation(bucket(),1));assertNotNull(t);assertNotNull(replies.transition(t,ReplyDispatchFence.Event.DISPATCH));receipt();db.beginTransaction();var settling=new SqlReplyStore.Ticket(text(db,"SELECT actionKey FROM reply_claims"),"pending-attempt",10,1,text(db,"SELECT approvedHash FROM reply_attempts"),number(db,"SELECT casVersion FROM reply_claims"));assertNotNull(replies(db).transition(settling,ReplyDispatchFence.Event.CONFIRMED_SUCCESS));assertTrue(new SqlQuotaStore(db,b->true).settle("pending-attempt",QuotaProtocol.Outcome.SUCCESS,false));assertEquals(1,number(db,"SELECT used FROM quota_buckets"));assertTrue(db.inTransaction());openMarker();Thread.sleep(180000);fail("Host must kill while transaction is open");}
  else{assertEquals("DISPATCHING",text(db,"SELECT state FROM reply_claims"));assertEquals("RESERVED",text(db,"SELECT state FROM quota_reservations"));assertEquals(0,number(db,"SELECT used FROM quota_buckets"));assertEquals(1,new SqlQuotaStore(db,b->true).held(bucket()));assertEquals(1,replies(db).interruptPending(10));assertEquals(1,new SqlQuotaStore(db,b->true).recoverUnknown());assertEquals("UNKNOWN",text(db,"SELECT state FROM reply_claims"));assertEquals(1,new SqlQuotaStore(db,b->true).held(bucket()));assertFalse(configs().read("a",1).enabled);assertEquals("ok",text(db,"PRAGMA integrity_check"));try(var rows=db.query("PRAGMA foreign_key_check")){assertEquals(0,rows.getCount());}receipt();}
 }
}
