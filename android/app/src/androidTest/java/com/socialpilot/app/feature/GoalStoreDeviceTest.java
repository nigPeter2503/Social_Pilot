package com.socialpilot.app.feature;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.*;import org.junit.runner.RunWith;
import java.math.BigDecimal;import java.util.*;
import com.socialpilot.app.data.local.goal.SqlGoalStore;
import com.socialpilot.app.domain.goal.*;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class GoalStoreDeviceTest extends CandidateDatabaseTest {
    @Test public void subscriptionCancelAndCommitGenerationRejectQueuedCallbacks(){
        var g=revision("subscription","a",1,1).goal;
        store().saveRevision(revision("subscription","a",1,1),0,"a",1);
        var reader=new com.socialpilot.app.data.repository.goal.PersistedGoalReader(store(),goal->null);
        var io=new ArrayDeque<Runnable>();var ui=new ArrayDeque<Runnable>();
        var changed=new java.util.concurrent.atomic.AtomicReference<Runnable>();int[] cancelled={0};
        var results=new ArrayList<GoalReadEnvelope.Result>();
        var subscription=new com.socialpilot.app.data.repository.goal.GoalProgressSubscription(reader,
                ()->new com.socialpilot.app.data.repository.goal.GoalProgressSubscription.Current("a",1,g.start+2000),
                callback->{changed.set(callback);return ()->cancelled[0]++;},io::add,ui::add);
        subscription.observeProgress(g.goalId,results::add);subscription.cancel();
        while(!io.isEmpty())io.remove().run();while(!ui.isEmpty())ui.remove().run();
        assertTrue(results.isEmpty());assertEquals(1,cancelled[0]);
        subscription.observeProgress(g.goalId,results::add);changed.get().run();
        while(!io.isEmpty())io.remove().run();while(!ui.isEmpty())ui.remove().run();
        assertFalse(results.isEmpty());assertNull(results.get(results.size()-1).value());
        assertEquals(GoalReadEnvelope.Unavailable.MISSING_METADATA,results.get(results.size()-1).unavailable());
        int delivered=results.size();subscription.cancel();changed.get().run();
        while(!io.isEmpty())io.remove().run();while(!ui.isEmpty())ui.remove().run();
        assertEquals(delivered,results.size());assertEquals(2,cancelled[0]);
        reopen();assertNotNull(store().current(g.goalId));
    }
    @Test public void goalSwitchRejectsAlreadyCalculatedQueuedUiAndUnreleasedFactoryStaysClosed(){
        store().saveRevision(revision("first","a",1,1),0,"a",1);
        store().saveRevision(revision("second","b",1,1),0,"b",1);
        var reader=new com.socialpilot.app.data.repository.goal.PersistedGoalReader(store(),goal->
                new com.socialpilot.app.data.repository.goal.PersistedGoalReader.Sources(null,Map.of(),List.of(),Map.of()));
        var io=new ArrayDeque<Runnable>();var ui=new ArrayDeque<Runnable>();
        var first=new ArrayList<GoalReadEnvelope.Result>();var second=new ArrayList<GoalReadEnvelope.Result>();
        var subscription=new com.socialpilot.app.data.repository.goal.GoalProgressSubscription(reader,
                ()->new com.socialpilot.app.data.repository.goal.GoalProgressSubscription.Current("a",1,1796576402000L),
                callback->()->{},io::add,ui::add);
        subscription.observeProgress("first",first::add);while(!io.isEmpty())io.remove().run();
        subscription.observeProgress("second",second::add);while(!io.isEmpty())io.remove().run();
        while(!ui.isEmpty())ui.remove().run();assertTrue(first.isEmpty());assertFalse(second.isEmpty());
        subscription.cancel();
        assertFalse(com.socialpilot.app.data.repository.goal.GoalRuntimeFactory.bind(db,null).available());
        var in=new com.socialpilot.app.data.repository.goal.GoalRuntimeFactory.Inputs((s,r)->true,
                (leaf,goal)->new SqlGoalStore.Reference(leaf,"s1","raw","period"),goal->null,
                ()->new com.socialpilot.app.data.repository.goal.GoalProgressSubscription.Current("a",1,0),
                callback->()->{},Runnable::run,Runnable::run);
        assertFalse(com.socialpilot.app.data.repository.goal.GoalRuntimeFactory.bind(db,in).available());
    }
    protected void featureSchema(SupportSQLiteDatabase db){com.socialpilot.app.data.local.goal.GoalMigration.MIGRATION_12_13.migrate(db);}
    private GoalRevisionEditor.CountRevision revision(String id,String scope,long connection,long revision){
        long start=1796576400000L;var g=new GoalDefinition(id,revision,scope,connection,"follower","v1","COUNT",GoalDefinition.Kind.FOLLOWER_LEVEL,null,List.of("leaf"),null,start,start+604800000,"Asia/Ho_Chi_Minh",List.of(),start);
        var sample=new GoalSample("leaf",scope,connection,"follower","v1","COUNT",g.kind,new BigDecimal("100"),start,start,start,true,false,false,List.of());
        var editor=new GoalRevisionEditor((r,e,s,c)->GoalRevisionEditor.WriteOutcome.SAVED);
        var result=editor.saveRevision(new GoalRevisionEditor.Input(g,"100","120"),revision-1,scope,connection,Map.of("leaf",sample),start+1000);
        assertEquals(GoalRevisionEditor.Status.SAVED,result.status());return result.revision();
    }
    private SqlGoalStore store(){return new SqlGoalStore(db,(s,r)->true,(leaf,g)->new SqlGoalStore.Reference(leaf,"s1","raw","period"));}
    @Test public void casRollbackRestartAndRawProtection(){
        var a=revision("goal-a","a",1,1);assertEquals(GoalRevisionEditor.WriteOutcome.SAVED,store().saveRevision(a,0,"a",1));
        assertEquals(GoalRevisionEditor.WriteOutcome.CONFLICT,store().saveRevision(a,0,"a",1));assertEquals(1,number(db,"SELECT COUNT(*) FROM goal_revisions"));
        try{db.execSQL("DELETE FROM metric_samples WHERE snapshotId='s1'");fail();}catch(android.database.SQLException expected){}
        reopen();assertEquals(120,store().current("goal-a").target.longValueExact());
        assertEquals(GoalRevisionEditor.WriteOutcome.SAVED,store().saveRevision(revision("goal-b","b",1,1),0,"b",1));
        store().deleteRetired("a",1);assertNull(store().current("goal-a"));assertNotNull(store().current("goal-b"));
    }
    @Test public void persistedGoalRefreshUsesExactEnvelopeAndDropsOldSelection(){
        var revision=revision("observed","a",1,1);store().saveRevision(revision,0,"a",1);var g=revision.goal;
        long[] observed={110};
        com.socialpilot.app.data.repository.goal.PersistedGoalReader.Producer producer=goal->{
            var scope=new GoalReadEnvelope.Scope(goal.scope,new com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope(com.socialpilot.app.domain.contract.social.Platform.FACEBOOK,"a",1),com.socialpilot.app.domain.contract.social.AccountType.PAGE,"owner");
            var metadata=new GoalReadEnvelope.Metadata(goal.goalId,goal.revision,goal.definition,goal.definitionVersion,goal.unit,scope);
            var baseline=new GoalSample("leaf",goal.scope,1,goal.definition,goal.definitionVersion,goal.unit,goal.kind,new BigDecimal("100"),goal.start,goal.start,goal.start,true,false,false,List.of());
            String actualId=observed[0]==110?"actual-s1":"actual-s2";
            var actual=new GoalSample(actualId,goal.scope,1,goal.definition,goal.definitionVersion,goal.unit,goal.kind,BigDecimal.valueOf(observed[0]),goal.start+1000,goal.start+1000,goal.start+1000,true,false,false,List.of());
            return new com.socialpilot.app.data.repository.goal.PersistedGoalReader.Sources(metadata,Map.of("leaf",baseline),List.of(actual),Map.of("leaf",new GoalReadEnvelope.Source(baseline,scope,"qa","s1","collection","qa-source",goal.start),actualId,new GoalReadEnvelope.Source(actual,scope,"qa","s2","collection-"+actualId,"qa-source",goal.start+1000)));
        };
        var reader=new com.socialpilot.app.data.repository.goal.PersistedGoalReader(store(),producer);
        reader.select("observed");var request=reader.prepare();var result=reader.calculate(request,"a",1,g.start+2000);assertEquals("50",result.result().value().progressExact.rawProgressDecimal());assertTrue(reader.deliver(request,result));
        observed[0]=125;var refreshed=reader.prepare();var updated=reader.calculate(refreshed,"a",1,g.start+2000);
        String query=com.socialpilot.app.data.repository.goal.PersistedGoalReader.queryKey(refreshed);
        String set=com.socialpilot.app.data.repository.goal.PersistedGoalReader.sourceSetHash(refreshed);
        assertNotEquals(com.socialpilot.app.data.repository.goal.PersistedGoalReader.sourceSetHash(request),set);
        var deliveredS1=reader.value();
        assertNull(store().cached(g,query,set));
        assertEquals(1,number(db,"SELECT COUNT(*) FROM goal_cache"));
        assertEquals(2,number(db,"SELECT COUNT(*) FROM goal_cache_refs"));
        assertFalse("S1 result must be rejected for current S2 request",reader.deliver(refreshed,result));
        assertSame(deliveredS1,reader.value());
        assertNull(store().cached(g,query,set));
        assertEquals(1,number(db,"SELECT COUNT(*) FROM goal_cache"));
        assertEquals(2,number(db,"SELECT COUNT(*) FROM goal_cache_refs"));
        assertTrue(reader.deliver(refreshed,updated));assertEquals("125",reader.value().value().progressExact.rawProgressDecimal());
        String cachedS2=store().cached(g,query,set);
        assertNotNull(cachedS2);
        var deliveredS2=reader.value();
        assertFalse(reader.deliver(refreshed,result));
        assertFalse("previous refresh cannot overwrite a newer one",reader.deliver(request,result));
        assertSame(deliveredS2,reader.value());
        assertEquals(cachedS2,store().cached(g,query,set));
        assertEquals(2,number(db,"SELECT COUNT(*) FROM goal_cache"));
        assertEquals(4,number(db,"SELECT COUNT(*) FROM goal_cache_refs"));
        reopen();var restored=new com.socialpilot.app.data.repository.goal.PersistedGoalReader(store(),producer);
        restored.select("observed");var cachedRequest=restored.prepare();assertTrue(restored.restore(cachedRequest));assertEquals("125",restored.value().value().progressExact.rawProgressDecimal());
        assertEquals("leaf",restored.value().value().baselineSources.get(0).sample().id);
        assertEquals("actual-s2",restored.value().value().actualSources.get(0).sample().id);
        var missing=new com.socialpilot.app.data.repository.goal.PersistedGoalReader(store(),goal->{
            var sources=producer.read(goal);
            return new com.socialpilot.app.data.repository.goal.PersistedGoalReader.Sources(
                    sources.metadata(),sources.baselines(),sources.observations(),Map.of());
        });
        missing.select("observed");
        var missingRequest=missing.prepare();
        var unavailable=missing.calculate(missingRequest,"a",1,g.start+2000);
        assertTrue(missing.deliver(missingRequest,unavailable));
        assertNull(missing.value().value());
        assertEquals(GoalReadEnvelope.Unavailable.MISSING_SOURCE,missing.value().unavailable());
        assertEquals(2,number(db,"SELECT COUNT(*) FROM goal_cache"));
        assertEquals(4,number(db,"SELECT COUNT(*) FROM goal_cache_refs"));
        var permitted=new java.util.concurrent.atomic.AtomicBoolean(true);var guarded=new SqlGoalStore(db,(scope,rev)->permitted.get(),(leaf,goal)->new SqlGoalStore.Reference(leaf,"s1","raw","period"));
        var late=new com.socialpilot.app.data.repository.goal.PersistedGoalReader(guarded,producer);late.select("observed");var lateRequest=late.prepare();var lateResult=late.calculate(lateRequest,"a",1,g.start+2000);permitted.set(false);assertFalse(late.deliver(lateRequest,lateResult));assertFalse(late.restore(lateRequest));
        var older=new com.socialpilot.app.data.repository.goal.PersistedGoalReader(store(),producer);var newer=new com.socialpilot.app.data.repository.goal.PersistedGoalReader(store(),producer);older.select("observed");newer.select("observed");var oldRequest=older.prepare();var newRequest=newer.prepare();assertTrue(newer.deliver(newRequest,newer.calculate(newRequest,"a",1,g.start+4000)));assertFalse(older.deliver(oldRequest,older.calculate(oldRequest,"a",1,g.start+3000)));
        reader.cancel();assertFalse(reader.deliver(request,result));assertNull(reader.value().value());
    }
    @Test public void independentWritersHaveOneWinnerAndZeroRowHeadCasRollsBack()throws Exception{
        var other=additionalConnection();var proposed=revision("race","a",1,1);var start=new java.util.concurrent.CountDownLatch(1);var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        try{var one=pool.submit(()->{start.await();return store().saveRevision(proposed,0,"a",1);});var two=pool.submit(()->{start.await();return new SqlGoalStore(other,(scope,rev)->true,(leaf,g)->new SqlGoalStore.Reference(leaf,"s1","raw","period")).saveRevision(proposed,0,"a",1);});start.countDown();var a=one.get(10,java.util.concurrent.TimeUnit.SECONDS);var b=two.get(10,java.util.concurrent.TimeUnit.SECONDS);assertEquals(1,(a==GoalRevisionEditor.WriteOutcome.SAVED?1:0)+(b==GoalRevisionEditor.WriteOutcome.SAVED?1:0));assertEquals(1,number(db,"SELECT COUNT(*) FROM goal_revisions"));}finally{pool.shutdownNow();}
        db.execSQL("DELETE FROM goal_heads WHERE goalId='race'");assertEquals(GoalRevisionEditor.WriteOutcome.CONFLICT,store().saveRevision(revision("race","a",1,2),1,"a",1));assertEquals(1,number(db,"SELECT COUNT(*) FROM goal_revisions"));assertEquals(1,number(db,"SELECT COUNT(*) FROM goal_baseline_refs"));
    }
    @Test public void cleanupPreservesOtherAccountAndReconnectedRevision(){
        store().saveRevision(revision("a1","a",1,1),0,"a",1);store().saveRevision(revision("a2","a",2,1),0,"a",2);store().saveRevision(revision("b1","b",1,1),0,"b",1);
        store().deleteRetired("a",1);assertNull(store().current("a1"));assertNotNull(store().current("a2"));assertNotNull(store().current("b1"));
    }
    @Test public void lostAuthorityWritesNothingAndHidesCurrentGoal(){
        var r=revision("retired","a",1,1);var denied=new SqlGoalStore(db,(s,c)->false,(leaf,g)->null);
        assertEquals(GoalRevisionEditor.WriteOutcome.STALE_SCOPE,denied.saveRevision(r,0,"a",1));assertEquals(0,number(db,"SELECT COUNT(*) FROM goal_revisions"));
        store().saveRevision(r,0,"a",1);assertNull(denied.current("retired"));
    }
    @Test public void referenceFailureAndCacheOrdinalFailureRollbackEverything(){
        var broken=new SqlGoalStore(db,(s,r)->true,(leaf,g)->new SqlGoalStore.Reference(leaf,"missing","raw","period"));
        try{broken.saveRevision(revision("bad","a",1,1),0,"a",1);fail();}catch(android.database.SQLException expected){}
        assertEquals(0,number(db,"SELECT COUNT(*) FROM goal_revisions"));
        var r=revision("good","a",1,1);store().saveRevision(r,0,"a",1);
        var cacheStore=new SqlGoalStore(db,(s,c)->true,(leaf,g)->new SqlGoalStore.Reference(leaf,leaf.equals("bad")?"missing":"s1","raw","period"));
        try{cacheStore.cache(r.goal,"query","hash","{}",Map.of("ACTUAL",List.of("leaf","bad")));fail();}catch(android.database.SQLException expected){}
        assertEquals(0,number(db,"SELECT COUNT(*) FROM goal_cache"));assertEquals(0,number(db,"SELECT COUNT(*) FROM goal_cache_refs"));
        cacheStore.cache(r.goal,"query","hash","{}",Map.of("BASELINE",List.of("leaf"),"ACTUAL",List.of("leaf")));
        assertEquals(2,number(db,"SELECT COUNT(*) FROM goal_cache_refs"));
    }
}
