package com.socialpilot.app.feature;
import static com.socialpilot.app.data.repository.commentai.ReplyTransportFixtures.*;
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
public class ManualAutoClaimRaceDeviceTest extends CandidateDatabaseTest {
    protected void featureSchema(SupportSQLiteDatabase db){SqlReplyStore.createCandidateSchema(db);SqlQuotaStore.createCandidateSchema(db);SqlAutoReplyConfig.createCandidateSchema(db);SqlAutoReplyAdmission.createCandidateSchema(db);}
    private SqlAutoReplyConfig configs(){return new SqlAutoReplyConfig(db,new SqlAutoReplyConfig.Authority(){public boolean current(AutoReplyPolicy.Config c){return true;}public boolean reviewed(AutoReplyPolicy.Config c){return true;}});}
    private QuotaProtocol.Bucket bucket(){return new QuotaProtocol.Bucket(new QuotaProtocol.Owner("qa",Platform.FACEBOOK,AccountType.PAGE,"owner","Asia/Ho_Chi_Minh"),"2026-12-17");}
    private CommentContext context(String id){return new CommentContext("FACEBOOK","PAGE","owner","a",1,"local","native",id,"query","POST",null,CommentContext.Parent.ROOT,null,"MO_PHONG","v1","c1","t1","post","comment","friendly","en");}
    private SqlReplyStore replies(SupportSQLiteDatabase database){return new SqlReplyStore(database,c->true,id->new SqlReplyStore.ProtectedIdentity("synthetic-action-"+id.nativeCommentId(),"synthetic-target-"+id.nativeCommentId()));}
    private ReplyActionIdentity identity(String id){return new ReplyActionIdentity("qa",Platform.FACEBOOK,AccountType.PAGE,"owner","native",null,CommentContext.Parent.ROOT,null,id);}
    private AutoReplyPolicy.Input input(AutoReplyPolicy.Config config,CommentContext context){return new AutoReplyPolicy.Input(context.key(),config.scope,1,config.version,AutoReplyPolicy.Label.PRAISE,AutoReplyPolicy.Prior.NEVER,true,true,true,false,false,"eval",true,null,null,"exact",0);}

 private SqlAutoReplyConfig configAt(SupportSQLiteDatabase connection){return new SqlAutoReplyConfig(connection,new SqlAutoReplyConfig.Authority(){public boolean current(AutoReplyPolicy.Config c){return true;}public boolean reviewed(AutoReplyPolicy.Config c){return true;}});}
 private AutoReplyPolicy.Input autoInput(AutoReplyPolicy.Config config,CommentContext context){return new AutoReplyPolicy.Input(context.key(),config.scope,1,config.version,AutoReplyPolicy.Label.PRAISE,AutoReplyPolicy.Prior.NEVER,true,true,true,false,false,"eval",true,null,null,"auto exact",0);}
 private record Winner(boolean manual,SupportSQLiteDatabase connection,SqlReplyStore.Ticket ticket){}
 @Test public void manualAndAutoCompeteForSameCommentAndOneSharedClaim()throws Exception{
  var off=configs().ensureDisabled("a","scope",1);assertFalse(off.enabled);var on=new AutoReplyPolicy.Config("a","scope",1,2,true,1,"eval",null,Map.of(),"Asia/Ho_Chi_Minh");assertTrue(configs().save(on,1));
  var c=context("same-comment");for(String draft:List.of("manual","auto")){assertTrue(replies(db).saveDraft(draft,c,0,10,draft+" exact"));assertTrue(replies(db).approve(draft,1,10,draft+" exact"));}
  var other=additionalConnection();var start=new CountDownLatch(1);var pool=Executors.newFixedThreadPool(2);var identity=identity("same-comment");
  try{
   var manual=pool.submit(()->{start.await();return new Winner(true,db,replies(db).reserve("manual",1,"manual-attempt",identity,new SqlQuotaStore(db,b->true).reservation(bucket(),1)));});
   var auto=pool.submit(()->{start.await();var quota=new SqlQuotaStore(other,b->true);var gate=new SqlAutoReplyAdmission(other,configAt(other),quota,cfg->new SqlAutoReplyAdmission.Fresh(autoInput(cfg,c),bucket()),replies(other),other);return new Winner(false,other,replies(other).reserve("auto",1,"auto-attempt",identity,gate.reservation("a",1,new AutoReplyPolicy().evaluate(on,autoInput(on,c)))));});
   start.countDown();var m=manual.get(10,TimeUnit.SECONDS);var a=auto.get(10,TimeUnit.SECONDS);assertEquals(1,(m.ticket()!=null?1:0)+(a.ticket()!=null?1:0));var winner=m.ticket()!=null?m:a;
   assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_claims"));assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_attempts"));assertEquals(1,number(db,"SELECT COUNT(*) FROM quota_reservations"));assertEquals(1,new SqlQuotaStore(db,b->true).held(bucket()));
   var connection=winner.connection();var reply=replies(connection);var quota=new SqlQuotaStore(connection,b->true);int[] sends={0};
   if(winner.manual()){
    var dispatched=reply.transition(winner.ticket(),ReplyDispatchFence.Event.DISPATCH);assertNotNull(dispatched);assertEquals("manual exact",reply.dispatchPayload(dispatched).exactText());sends[0]++;
    transaction(connection,()->{assertNotNull(reply.transition(dispatched,ReplyDispatchFence.Event.LOST_RESULT));assertTrue(quota.settle(dispatched.attemptId(),QuotaProtocol.Outcome.UNCERTAIN,false));return null;});
   }else{
    var gate=new SqlAutoReplyAdmission(connection,configAt(connection),quota,cfg->new SqlAutoReplyAdmission.Fresh(autoInput(cfg,c),bucket()),reply,connection);
    var executor=new SqlAutoReplyExecutor(connection,gate,reply,quota, auto((payload,callback)->{assertEquals("auto exact",payload.exactText());sends[0]++;callback.complete(null);}));
    assertTrue(executor.execute(winner.ticket(),result->assertEquals(SqlAutoReplyExecutor.Result.UNKNOWN,result)));assertFalse(executor.execute(winner.ticket(),result->{}));
   }
   assertEquals(1,sends[0]);assertEquals("UNKNOWN",text(db,"SELECT state FROM reply_claims"));assertEquals("UNKNOWN",text(db,"SELECT state FROM quota_reservations"));assertEquals(1,quota.held(bucket()));assertEquals(0,number(db,"SELECT used FROM quota_buckets"));
   assertNull(replies(db).reserve("manual",1,"manual-retry",identity,new SqlQuotaStore(db,b->true).reservation(bucket(),1)));assertNull(replies(other).reserve("auto",1,"auto-retry",identity,new SqlQuotaStore(other,b->true).reservation(bucket(),1)));
   assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_attempts"));
  }finally{pool.shutdownNow();}
 }
}
