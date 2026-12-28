package com.socialpilot.app.feature;
import android.content.ContentValues;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.*;import org.junit.runner.RunWith;import java.util.*;
import com.socialpilot.app.data.local.analytics.SqlObservedStore;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class ObservedStoreProcessDeathTest extends ProcessDeathDatabaseTest {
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
    @Test public void seedAndRecoverInNewProcess(){
        if(seed()){
            var first=store().admit("first",scope(),10,1);assertTrue(store().complete(first,List.of(good(List.of(input("s1")))),4,"AVAILABLE"));
            var second=store().admit("second",scope(),10,5);assertTrue(store().complete(second,List.of(new SqlObservedStore.Metric("rate",1,"PERCENT",null,"ZERO_DENOMINATOR","UNAVAILABLE",null,null,List.of())),6,"PARTIAL"));
            store().admit("pending",scope(),10,7);
            var s=scope();store().admit("b",new SqlObservedStore.Scope(s.source(),s.platform(),s.accountType(),"owner-b","b",1,s.grantDigest(),s.apiVersion(),s.localPostId(),s.nativePostId(),s.contractVersion()),20,8);
            store().admit("a2",new SqlObservedStore.Scope(s.source(),s.platform(),s.accountType(),s.accountId(),"a",2,s.grantDigest(),s.apiVersion(),s.localPostId(),s.nativePostId(),s.contractVersion()),20,8);
        }else{
            assertEquals(1,store().interruptGeneration(10));assertEquals(0,store().interruptGeneration(10));assertEquals("INTERRUPTED",text(db,"SELECT state FROM observed_attempts WHERE attemptId='pending'"));
            assertNull(store().latest(scope(),"rate",1,"PERCENT"));assertEquals("PROCESS_INTERRUPTED",store().bundle(scope(),List.of(new SqlObservedStore.Key("rate",1,"PERCENT"))).error());
            var last=store().lastGood(scope(),"rate",1,"PERCENT");assertEquals("150",last.value());assertEquals("first",last.attemptId());assertEquals(4,last.completedAt());assertTrue(last.stale());
            assertEquals("s1",text(db,"SELECT snapshotId FROM observed_inputs WHERE attemptId='first'"));assertEquals(5,number(db,"SELECT COUNT(*) FROM observed_attempts"));
            store().deleteRetired("a",1);assertEquals(2,number(db,"SELECT COUNT(*) FROM observed_attempts WHERE attemptId IN ('b','a2')"));
        }
        receipt();
    }
}
