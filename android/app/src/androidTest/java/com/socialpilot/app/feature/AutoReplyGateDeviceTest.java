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
public class AutoReplyGateDeviceTest extends CandidateDatabaseTest {
    protected void featureSchema(SupportSQLiteDatabase db){SqlReplyStore.createCandidateSchema(db);SqlQuotaStore.createCandidateSchema(db);SqlAutoReplyConfig.createCandidateSchema(db);SqlAutoReplyAdmission.createCandidateSchema(db);}
    private SqlAutoReplyConfig configs(){return new SqlAutoReplyConfig(db,new SqlAutoReplyConfig.Authority(){public boolean current(AutoReplyPolicy.Config c){return true;}public boolean reviewed(AutoReplyPolicy.Config c){return true;}});}
    private QuotaProtocol.Bucket bucket(){return new QuotaProtocol.Bucket(new QuotaProtocol.Owner("qa",Platform.FACEBOOK,AccountType.PAGE,"owner","Asia/Ho_Chi_Minh"),"2026-12-17");}
    private CommentContext context(String id){return new CommentContext("FACEBOOK","PAGE","owner","a",1,"local","native",id,"query","POST",null,CommentContext.Parent.ROOT,null,"MO_PHONG","v1","c1","t1","post","comment","friendly","en");}
    private SqlReplyStore replies(SupportSQLiteDatabase database){return new SqlReplyStore(database,c->true,id->new SqlReplyStore.ProtectedIdentity("synthetic-action-"+id.nativeCommentId(),"synthetic-target-"+id.nativeCommentId()));}
    private ReplyActionIdentity identity(String id){return new ReplyActionIdentity("qa",Platform.FACEBOOK,AccountType.PAGE,"owner","native",null,CommentContext.Parent.ROOT,null,id);}
    private AutoReplyPolicy.Input input(AutoReplyPolicy.Config config,CommentContext context){return new AutoReplyPolicy.Input(context.key(),config.scope,1,config.version,AutoReplyPolicy.Label.PRAISE,AutoReplyPolicy.Prior.NEVER,true,true,true,false,false,"eval",true,null,null,"exact",0);}
    @Test public void defaultOffPersistsAndOptOutBetweenReservationAndDispatchWins(){
        var configs=configs();var off=configs.ensureDisabled("a","scope",1);assertFalse(off.enabled);assertEquals(10,off.dailyLimit);reopen();configs=configs();assertFalse(configs.read("a",1).enabled);
        var on=new AutoReplyPolicy.Config("a","scope",1,2,true,1,"eval",null,Map.of(),"Asia/Ho_Chi_Minh");assertTrue(configs.save(on,1));
        var c=context("comment");var replies=replies(db);assertTrue(replies.saveDraft("draft",c,0,1,"exact"));assertTrue(replies.approve("draft",1,1,"exact"));
        var proposed=new AutoReplyPolicy().evaluate(on,input(on,c));assertTrue(proposed.eligible());
        var gate=new SqlAutoReplyAdmission(db,configs,new SqlQuotaStore(db,b->true),cfg->new SqlAutoReplyAdmission.Fresh(input(cfg,c),bucket()),replies,db);
        var ticket=replies.reserve("draft",1,"attempt",identity("comment"),gate.reservation("a",1,proposed));assertNotNull(ticket);
        assertTrue(configs.save(new AutoReplyPolicy.Config("a","scope",1,3,false,1,"eval",null,Map.of(),"Asia/Ho_Chi_Minh"),2));
        assertNull(gate.beginDispatch(ticket));assertEquals("RESERVED",text(db,"SELECT state FROM reply_claims"));assertEquals(1,new SqlQuotaStore(db,b->true).held(bucket()));
    }
    @Test public void candidatePolicyApprovalTransportAndSettlementAreOneShotAndUnknownStaysHeld(){
        var config=configs();config.ensureDisabled("a","scope",1);var on=new AutoReplyPolicy.Config("a","scope",1,2,true,2,"eval",null,Map.of(),"Asia/Ho_Chi_Minh");assertTrue(config.save(on,1));
        var quota=new SqlQuotaStore(db,b->true);var c=context("success");var replies=replies(db);assertTrue(replies.saveDraft("success",c,0,1,"exact"));assertTrue(replies.approve("success",1,1,"exact"));
        var decision=new AutoReplyPolicy().evaluate(on,input(on,c));var gate=new SqlAutoReplyAdmission(db,config,quota,cfg->new SqlAutoReplyAdmission.Fresh(input(cfg,c),bucket()),replies,db);var ticket=replies.reserve("success",1,"success-attempt",identity("success"),gate.reservation("a",1,decision));assertNotNull(ticket);
        int[] sends={0};var outcomes=new ArrayList<SqlAutoReplyExecutor.Result>();var executor=new SqlAutoReplyExecutor(db,gate,replies,quota, auto((payload,callback)->{sends[0]++;assertEquals("exact",payload.exactText());callback.complete("verified-reply");callback.complete(null);}));
        assertTrue(executor.execute(ticket,outcomes::add));assertEquals(List.of(SqlAutoReplyExecutor.Result.SUCCESS),outcomes);assertFalse(executor.execute(ticket,outcomes::add));assertEquals(1,sends[0]);assertEquals(1,number(db,"SELECT used FROM quota_buckets"));
        var u=context("uncertain");assertTrue(replies.saveDraft("uncertain",u,0,2,"exact"));assertTrue(replies.approve("uncertain",1,2,"exact"));var ud=new AutoReplyPolicy().evaluate(on,input(on,u));var ug=new SqlAutoReplyAdmission(db,config,quota,cfg->new SqlAutoReplyAdmission.Fresh(input(cfg,u),bucket()),replies,db);var ut=replies.reserve("uncertain",1,"uncertain-attempt",identity("uncertain"),ug.reservation("a",1,ud));assertNotNull(ut);
        var uncertain=new SqlAutoReplyExecutor(db,ug,replies,quota, auto((payload,callback)->{sends[0]++;throw new IllegalStateException("MO_PHONG lost transport result");}));assertFalse(uncertain.execute(ut,outcomes::add));assertEquals(SqlAutoReplyExecutor.Result.UNKNOWN,outcomes.get(outcomes.size()-1));reopen();assertEquals("UNKNOWN",text(db,"SELECT state FROM reply_claims WHERE currentAttemptId='uncertain-attempt'"));assertEquals(1,new SqlQuotaStore(db,b->true).held(bucket()));
    }
    @Test public void offRevokeAndReducedLimitDenyBeforeAnyFakeSend(){
        var config=configs();var off=config.ensureDisabled("a","scope",1);assertFalse(new AutoReplyPolicy().evaluate(off,input(off,context("off"))).eligible());
        var on=new AutoReplyPolicy.Config("a","scope",1,2,true,1,"eval",null,Map.of(),"Asia/Ho_Chi_Minh");assertTrue(config.save(on,1));var c=context("revoke");var replies=replies(db);replies.saveDraft("revoke",c,0,1,"exact");replies.approve("revoke",1,1,"exact");var quota=new SqlQuotaStore(db,b->true);var gate=new SqlAutoReplyAdmission(db,config,quota,cfg->new SqlAutoReplyAdmission.Fresh(input(cfg,c),bucket()),replies,db);var ticket=replies.reserve("revoke",1,"revoke-attempt",identity("revoke"),gate.reservation("a",1,new AutoReplyPolicy().evaluate(on,input(on,c))));assertNotNull(ticket);assertNotNull(replies.transition(ticket,ReplyDispatchFence.Event.REVOKE));
        int[] sends={0};var executor=new SqlAutoReplyExecutor(db,gate,replies,quota, auto((payload,callback)->sends[0]++));assertFalse(executor.execute(ticket,r->assertEquals(SqlAutoReplyExecutor.Result.BLOCKED,r)));assertEquals(0,sends[0]);assertTrue(config.save(new AutoReplyPolicy.Config("a","scope",1,3,true,0,"eval",null,Map.of(),"Asia/Ho_Chi_Minh"),2));assertNull(gate.beginDispatch(ticket));
    }
    @Test public void twoConnectionsRaceForLastQuotaSlotOnlyOneClaimCommits() throws Exception {
        SupportSQLiteDatabase other=additionalConnection();
        for(String id:List.of("one","two")){var r=replies(db);assertTrue(r.saveDraft(id,context(id),0,1,"exact"));assertTrue(r.approve(id,1,1,"exact"));}
        var start=new CountDownLatch(1);var pool=Executors.newFixedThreadPool(2);
        try{
            List<Future<SqlReplyStore.Ticket>> futures=new ArrayList<>();int i=0;
            for(String id:List.of("one","two")){var connection=i++==0?db:other;futures.add(pool.submit(()->{start.await();return replies(connection).reserve(id,1,"attempt-"+id,identity(id),new SqlQuotaStore(connection,b->true).reservation(bucket(),1));}));}
            start.countDown();int won=0;for(var future:futures)if(future.get(10,TimeUnit.SECONDS)!=null)won++;
            assertEquals(1,won);assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_claims"));assertEquals(1,number(db,"SELECT COUNT(*) FROM quota_reservations"));assertEquals(1,new SqlQuotaStore(db,b->true).held(bucket()));
        }finally{pool.shutdownNow();}
    }
}
