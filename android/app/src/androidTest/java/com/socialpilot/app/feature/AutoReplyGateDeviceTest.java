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
        var gate=new SqlAutoReplyAdmission(db,configs,new SqlQuotaStore(db,b->true),cfg->new SqlAutoReplyAdmission.Fresh(input(cfg,c),bucket()),replies);
        var ticket=replies.reserve("draft",1,"attempt",identity("comment"),gate.reservation("a",1,proposed));assertNotNull(ticket);
        assertTrue(configs.save(new AutoReplyPolicy.Config("a","scope",1,3,false,1,"eval",null,Map.of(),"Asia/Ho_Chi_Minh"),2));
        assertNull(gate.beginDispatch(ticket));assertEquals("RESERVED",text(db,"SELECT state FROM reply_claims"));assertEquals(1,new SqlQuotaStore(db,b->true).held(bucket()));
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
