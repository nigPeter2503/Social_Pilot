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
public class GoalStoreProcessDeathTest extends ProcessDeathDatabaseTest {
    protected void featureSchema(SupportSQLiteDatabase db){SqlGoalStore.createCandidateSchema(db);}
    private GoalRevisionEditor.CountRevision revision(String id,String scope,long connection,long revision){
        long start=1796576400000L;var g=new GoalDefinition(id,revision,scope,connection,"follower","v1","COUNT",GoalDefinition.Kind.FOLLOWER_LEVEL,null,List.of("leaf"),null,start,start+604800000,"Asia/Ho_Chi_Minh",List.of(),start);
        var sample=new GoalSample("leaf",scope,connection,"follower","v1","COUNT",g.kind,new BigDecimal("100"),start,start,start,true,false,false,List.of());
        var editor=new GoalRevisionEditor((r,e,s,c)->GoalRevisionEditor.WriteOutcome.SAVED);
        var result=editor.saveRevision(new GoalRevisionEditor.Input(g,"100","120"),revision-1,scope,connection,Map.of("leaf",sample),start+1000);
        assertEquals(GoalRevisionEditor.Status.SAVED,result.status());return result.revision();
    }
    private SqlGoalStore store(){return new SqlGoalStore(db,(s,r)->true,(leaf,g)->new SqlGoalStore.Reference(leaf,"s1","raw","period"));}
    @Test public void seedAndRecoverInNewProcess(){
        var r=revision("observed","a",1,1);var g=r.goal;long[] observed={110};com.socialpilot.app.data.repository.goal.PersistedGoalReader.Producer producer=goal->{
            var scope=new GoalReadEnvelope.Scope(goal.scope,new com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope(com.socialpilot.app.domain.contract.social.Platform.FACEBOOK,"a",1),com.socialpilot.app.domain.contract.social.AccountType.PAGE,"owner");
            var metadata=new GoalReadEnvelope.Metadata(goal.goalId,goal.revision,goal.definition,goal.definitionVersion,goal.unit,scope);
            var baseline=new GoalSample("leaf",goal.scope,1,goal.definition,goal.definitionVersion,goal.unit,goal.kind,new BigDecimal("100"),goal.start,goal.start,goal.start,true,false,false,List.of());
            var actual=new GoalSample("actual",goal.scope,1,goal.definition,goal.definitionVersion,goal.unit,goal.kind,BigDecimal.valueOf(observed[0]),goal.start+1000,goal.start+1000,goal.start+1000,true,false,false,List.of());
            return new com.socialpilot.app.data.repository.goal.PersistedGoalReader.Sources(metadata,Map.of("leaf",baseline),List.of(actual),Map.of("leaf",new GoalReadEnvelope.Source(baseline,scope,"qa","s1","collection","qa-source",goal.start),"actual",new GoalReadEnvelope.Source(actual,scope,"qa","s2","collection","qa-source",goal.start+1000)));
        };

        var reader=new com.socialpilot.app.data.repository.goal.PersistedGoalReader(store(),producer);reader.select("observed");
        if(seed()){
            assertEquals(GoalRevisionEditor.WriteOutcome.SAVED,store().saveRevision(r,0,"a",1));
            var request=reader.prepare();var result=reader.calculate(request,"a",1,g.start+2000);assertTrue(reader.deliver(request,result));
            store().saveRevision(revision("b","b",1,1),0,"b",1);store().saveRevision(revision("a2","a",2,1),0,"a",2);
        }else{
            var request=reader.prepare();assertTrue(reader.restore(request));assertEquals("50",reader.value().value().progressExact.rawProgressDecimal());
            assertEquals(g.start+2000,reader.value().value().progressExact.calculatedAt());assertEquals(1,number(db,"SELECT COUNT(*) FROM goal_cache"));
            var denied=new com.socialpilot.app.data.repository.goal.PersistedGoalReader(new SqlGoalStore(db,(s,v)->false,(l,v)->null),producer);denied.select("observed");assertFalse(denied.restore(denied.prepare()));
            store().deleteRetired("a",1);assertNotNull(store().current("b"));assertNotNull(store().current("a2"));
        }
        receipt();
    }
}
