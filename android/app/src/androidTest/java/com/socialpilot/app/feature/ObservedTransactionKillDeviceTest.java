package com.socialpilot.app.feature;
import android.content.ContentValues;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.*;import org.junit.runner.RunWith;import java.util.*;
import com.socialpilot.app.data.local.analytics.SqlObservedStore;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class ObservedTransactionKillDeviceTest extends ProcessDeathDatabaseTest {
    protected void featureSchema(SupportSQLiteDatabase db){try(var stream=InstrumentationRegistry.getInstrumentation().getContext().getAssets().open("sp046-observed-candidate.sql")){
        var bytes=new java.io.ByteArrayOutputStream();byte[] buffer=new byte[4096];int count;while((count=stream.read(buffer))!=-1)bytes.write(buffer,0,count);String sql=new String(bytes.toByteArray(),java.nio.charset.StandardCharsets.UTF_8).replaceAll("(?m)--.*$","");for(String statement:sql.split(";"))if(!statement.trim().isEmpty())db.execSQL(statement);
    }catch(java.io.IOException error){throw new IllegalStateException(error);}}
    private SqlObservedStore.Scope scope(){return new SqlObservedStore.Scope("MO_PHONG","FACEBOOK","PAGE","owner","a",1,"qa-not-authority","v1","local","native","0.2");}
    private SqlObservedStore store(){return new SqlObservedStore(db,s->true);}
    private ContentValues input(String snapshot){ContentValues v=new ContentValues();
        for(String[] pair:new String[][]{{"inputKind","RAW"},{"source","MO_PHONG"},{"rawChannelId","a"},{"subjectType","POST"},{"subjectId","native"},{"snapshotId",snapshot},{"rawDefinitionId","raw"},{"rawPeriodKey","period"},{"collectionId","collection"},{"sourceAttemptId","raw-attempt"},{"sourceRef","qa"},{"rawDefinitionJson","{}"},{"rawUnit","COUNT"},{"measurementKind","LEVEL"},{"observedAtBasis","QA"}})v.put(pair[0],pair[1]);
        v.put("valueInteger",1);v.put("observedAt",2);v.put("collectedAt",3);return v;
    }
    private SqlObservedStore.Metric good(List<ContentValues> refs){return new SqlObservedStore.Metric("rate",1,"PERCENT","150",null,"AVAILABLE",null,null,refs);}

 private void openMarker()throws Exception{var bundle=new android.os.Bundle();bundle.putString("qaTransactionOpen",String.valueOf(db.inTransaction()));androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().sendStatus(2,bundle);var context=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext();String run=androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("runId");try(var out=context.openFileOutput("qa-ready-"+run,0)){out.write(String.valueOf(android.os.Process.myPid()).getBytes(java.nio.charset.StandardCharsets.UTF_8));out.getFD().sync();}}
 @Test public void sigkillRollsBackAnOpenTransaction()throws Exception{
  if(seed()){var first=store().admit("good",scope(),9,1);assertTrue(store().complete(first,List.of(good(List.of(input("s1")))),4,"AVAILABLE"));store().admit("pending",scope(),10,5);var s=scope();store().admit("b",new SqlObservedStore.Scope(s.source(),s.platform(),s.accountType(),"b","b",1,s.grantDigest(),s.apiVersion(),s.localPostId(),s.nativePostId(),s.contractVersion()),20,6);store().admit("a2",new SqlObservedStore.Scope(s.source(),s.platform(),s.accountType(),s.accountId(),"a",2,s.grantDigest(),s.apiVersion(),s.localPostId(),s.nativePostId(),s.contractVersion()),20,6);receipt();db.beginTransaction();var ticket=store().admit("pending",scope(),10,5);assertTrue(store().complete(ticket,List.of(new SqlObservedStore.Metric("rate",1,"PERCENT","999",null,"AVAILABLE",null,null,List.of(input("s2")))),8,"AVAILABLE"));store().deleteRetired("b",1);assertTrue(db.inTransaction());openMarker();Thread.sleep(180000);fail("Host must kill while transaction is open");}
  else{assertEquals("PENDING",text(db,"SELECT state FROM observed_attempts WHERE attemptId='pending'"));assertEquals(1,store().interruptGeneration(10));assertEquals("150",store().lastGood(scope(),"rate",1,"PERCENT").value());assertEquals(4,store().lastGood(scope(),"rate",1,"PERCENT").completedAt());assertEquals(1,number(db,"SELECT COUNT(*) FROM observed_metrics"));assertEquals("s1",text(db,"SELECT snapshotId FROM observed_inputs WHERE attemptId='good'"));store().deleteRetired("a",1);assertEquals(2,number(db,"SELECT COUNT(*) FROM observed_attempts WHERE attemptId IN ('b','a2')"));assertEquals("ok",text(db,"PRAGMA integrity_check"));try(var rows=db.query("PRAGMA foreign_key_check")){assertEquals(0,rows.getCount());}receipt();}
 }
}
