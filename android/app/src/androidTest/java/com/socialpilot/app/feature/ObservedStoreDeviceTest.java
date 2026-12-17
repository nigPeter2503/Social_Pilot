package com.socialpilot.app.feature;
import android.content.ContentValues;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.*;import org.junit.runner.RunWith;import java.util.*;
import com.socialpilot.app.data.local.analytics.SqlObservedStore;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class ObservedStoreDeviceTest extends CandidateDatabaseTest {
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
    @Test public void latestAndLastGoodAreIndependentAndRestartDoesNotCollect(){
        var first=store().admit("first",scope(),10,1);assertEquals(1,first.order());assertEquals(first,store().admit("first",scope(),99,9));
        assertTrue(store().complete(first,List.of(good(List.of(input("s1")))),4,"AVAILABLE"));
        var second=store().admit("second",scope(),10,5);
        assertTrue(store().complete(second,List.of(new SqlObservedStore.Metric("rate",1,"PERCENT",null,"ZERO_DENOMINATOR","UNAVAILABLE",null,null,List.of())),6,"PARTIAL"));
        assertNull(store().latest(scope(),"rate",1,"PERCENT").value());assertEquals("ZERO_DENOMINATOR",store().latest(scope(),"rate",1,"PERCENT").nullReason());
        var good=store().lastGood(scope(),"rate",1,"PERCENT");assertEquals("150",good.value());assertTrue(good.stale());assertEquals(4,good.completedAt());
        store().admit("pending",scope(),10,7);reopen();assertEquals(1,store().interruptGeneration(10));assertEquals("INTERRUPTED",text(db,"SELECT state FROM observed_attempts WHERE attemptId='pending'"));
    }
    @Test public void lostAuthorityRejectsAdmissionCompletionAndRead(){
        var ticket=store().admit("retired",scope(),1,1);var denied=new SqlObservedStore(db,s->false);
        assertFalse(denied.complete(ticket,List.of(good(List.of(input("s1")))),4,"AVAILABLE"));
        assertNull(denied.latest(scope(),"rate",1,"PERCENT"));
        try{denied.admit("new",scope(),1,2);fail();}catch(com.socialpilot.app.data.local.feature.FeatureSql.Conflict expected){}
        assertEquals("PENDING",text(db,"SELECT state FROM observed_attempts WHERE attemptId='retired'"));
    }
    @Test public void newerAdmissionBlocksOldAndOrdinalTwoFailureRollsBack(){
        var old=store().admit("old",scope(),1,1);var current=store().admit("current",scope(),1,2);assertFalse(store().complete(old,List.of(good(List.of(input("s1")))),4,"AVAILABLE"));
        try{store().complete(current,List.of(good(List.of(input("s1"),input("missing")))),4,"AVAILABLE");fail();}catch(android.database.SQLException expected){}
        assertEquals("PENDING",text(db,"SELECT state FROM observed_attempts WHERE attemptId='current'"));assertEquals(0,number(db,"SELECT COUNT(*) FROM observed_metrics"));assertEquals(0,number(db,"SELECT COUNT(*) FROM observed_inputs"));
        assertTrue(store().complete(current,List.of(good(List.of(input("s1")))),4,"AVAILABLE"));
        try{db.execSQL("DELETE FROM metric_samples WHERE snapshotId='s1'");fail();}catch(android.database.SQLException expected){}
        store().deleteRetired("a",1);db.execSQL("DELETE FROM metric_samples WHERE snapshotId='s1'");assertEquals(1,number(db,"SELECT COUNT(*) FROM channels WHERE channelId='b'"));
    }
}
