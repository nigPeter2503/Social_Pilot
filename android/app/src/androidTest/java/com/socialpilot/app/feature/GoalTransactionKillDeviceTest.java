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
public class GoalTransactionKillDeviceTest extends ProcessDeathDatabaseTest {
    protected void featureSchema(SupportSQLiteDatabase db){SqlGoalStore.createCandidateSchema(db);}
    private GoalRevisionEditor.CountRevision revision(String id,String scope,long connection,long revision){
        long start=1796576400000L;var g=new GoalDefinition(id,revision,scope,connection,"follower","v1","COUNT",GoalDefinition.Kind.FOLLOWER_LEVEL,null,List.of("leaf"),null,start,start+604800000,"Asia/Ho_Chi_Minh",List.of(),start);
        var sample=new GoalSample("leaf",scope,connection,"follower","v1","COUNT",g.kind,new BigDecimal("100"),start,start,start,true,false,false,List.of());
        var editor=new GoalRevisionEditor((r,e,s,c)->GoalRevisionEditor.WriteOutcome.SAVED);
        var result=editor.saveRevision(new GoalRevisionEditor.Input(g,"100","120"),revision-1,scope,connection,Map.of("leaf",sample),start+1000);
        assertEquals(GoalRevisionEditor.Status.SAVED,result.status());return result.revision();
    }
    private SqlGoalStore store(){return new SqlGoalStore(db,(s,r)->true,(leaf,g)->new SqlGoalStore.Reference(leaf,"s1","raw","period"));}

 private void openMarker()throws Exception{var bundle=new android.os.Bundle();bundle.putString("qaTransactionOpen",String.valueOf(db.inTransaction()));androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().sendStatus(2,bundle);var context=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext();String run=androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("runId");try(var out=context.openFileOutput("qa-ready-"+run,0)){out.write(String.valueOf(android.os.Process.myPid()).getBytes(java.nio.charset.StandardCharsets.UTF_8));out.getFD().sync();}}
 @Test public void sigkillRollsBackAnOpenTransaction()throws Exception{
  if(seed()){store().saveRevision(revision("a1","a",1,1),0,"a",1);store().saveRevision(revision("a2","a",2,1),0,"a",2);store().saveRevision(revision("b1","b",1,1),0,"b",1);receipt();db.beginTransaction();assertEquals(GoalRevisionEditor.WriteOutcome.SAVED,store().saveRevision(revision("a1","a",1,2),1,"a",1));store().deleteRetired("b",1);assertNull(store().current("b1"));assertTrue(db.inTransaction());openMarker();Thread.sleep(180000);fail("Host must kill while transaction is open");}
  else{assertEquals(1,store().current("a1").revision);assertNotNull(store().current("a2"));assertNotNull(store().current("b1"));assertEquals(3,number(db,"SELECT COUNT(*) FROM goal_revisions"));store().deleteRetired("a",1);assertNotNull(store().current("a2"));assertNotNull(store().current("b1"));assertEquals("ok",text(db,"PRAGMA integrity_check"));try(var rows=db.query("PRAGMA foreign_key_check")){assertEquals(0,rows.getCount());}receipt();}
 }
}
