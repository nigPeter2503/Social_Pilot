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
    @Test public void persistedOptInReadbackKeepsLatestAndLastGoodProvenanceSeparate(){
        var scoped=new SqlObservedStore.Scope("MO_PHONG","FACEBOOK","PAGE","owner","a",1,"qa-not-authority","v1","local","native","0.2.0");
        var u1=store().admit("u1",scoped,1,1);assertTrue(store().complete(u1,List.of(new SqlObservedStore.Metric("engagement",1,"COUNT","10",null,"AVAILABLE",2L,3L,List.of(input("s1"))),good(List.of(input("s1")))),4,"AVAILABLE"));
        var u2=store().admit("u2",scoped,1,5);assertTrue(store().complete(u2,List.of(new SqlObservedStore.Metric("engagement",1,"COUNT","10",null,"AVAILABLE",5L,6L,List.of(input("s2"))),new SqlObservedStore.Metric("rate",1,"PERCENT",null,"ZERO_DENOMINATOR","UNAVAILABLE",5L,6L,List.of())),7,"PARTIAL"));
        var adapter=new com.socialpilot.app.data.repository.analytics.ObservedReadback(store());
        var specs=List.of(new com.socialpilot.app.data.repository.analytics.ObservedReadback.Spec("engagement",1,"COUNT","Tương tác","Engagement"),new com.socialpilot.app.data.repository.analytics.ObservedReadback.Spec("rate",1,"PERCENT","Tỷ lệ","Rate"),new com.socialpilot.app.data.repository.analytics.ObservedReadback.Spec("missing",1,"COUNT","Thiếu","Missing"));
        assertFalse(adapter.read(false,scoped,specs).isPresent());var result=adapter.read(true,scoped,specs).orElseThrow();assertEquals("PARTIAL",result.status());
        var e=result.metrics().get(0);assertEquals("10",e.latest().value());assertEquals("u2",e.latest().attemptId());
        var r=result.metrics().get(1);assertNull(r.latest().value());assertEquals("ZERO_DENOMINATOR",r.latest().reason());assertEquals("150",r.lastGood().value());assertEquals("u1",r.lastGood().attemptId());assertEquals(Long.valueOf(4),r.lastGood().completedAt());assertTrue(r.lastGood().stale());assertFalse(r.lastGood().provenance().isEmpty());assertTrue(result.metrics().get(2).latest().provenance().isEmpty());
        store().admit("pending",scoped,10,8);reopen();store().interruptGeneration(10);var recovered=new com.socialpilot.app.data.repository.analytics.ObservedReadback(store()).read(true,scoped,specs).orElseThrow();assertEquals("INTERRUPTED",recovered.attemptState());assertEquals("PROCESS_INTERRUPTED",recovered.metrics().get(1).latest().reason());assertEquals("u1",recovered.metrics().get(1).lastGood().attemptId());
    }
    @Test public void admissionOrderOverflowDoesNotInsertOrReuseAnOrder(){
        store().admit("max",scope(),1,1);db.execSQL("UPDATE observed_attempts SET attemptOrder=?",new Object[]{Long.MAX_VALUE});
        try{store().admit("overflow",scope(),1,2);fail();}catch(com.socialpilot.app.data.local.feature.FeatureSql.Conflict expected){}
        assertEquals(1,number(db,"SELECT COUNT(*) FROM observed_attempts"));
    }
    @Test public void twoConnectionAdmissionOrdersAreUniqueAndOlderCompletionLoses()throws Exception{
        var other=additionalConnection();var start=new java.util.concurrent.CountDownLatch(1);var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        try{var one=pool.submit(()->{start.await();return store().admit("race1",scope(),1,1);});var two=pool.submit(()->{start.await();return new SqlObservedStore(other,x->true).admit("race2",scope(),1,1);});start.countDown();var a=one.get(10,java.util.concurrent.TimeUnit.SECONDS);var b=two.get(10,java.util.concurrent.TimeUnit.SECONDS);assertNotEquals(a.order(),b.order());assertEquals(3,a.order()+b.order());var old=a.order()<b.order()?a:b;var newest=a.order()>b.order()?a:b;assertFalse(store().complete(old,List.of(good(List.of(input("s1")))),4,"AVAILABLE"));assertTrue(store().complete(newest,List.of(good(List.of(input("s1")))),4,"AVAILABLE"));assertEquals(newest.attemptId(),store().lastGood(scope(),"rate",1,"PERCENT").attemptId());}finally{pool.shutdownNow();}
    }
    @Test public void cleanupDoesNotRetireOtherAccountOrReconnectedRevision(){
        var original=scope();var next=new SqlObservedStore.Scope(original.source(),original.platform(),original.accountType(),original.accountId(),"a",2,original.grantDigest(),original.apiVersion(),original.localPostId(),original.nativePostId(),original.contractVersion());var other=new SqlObservedStore.Scope(original.source(),original.platform(),original.accountType(),"other-owner","b",1,original.grantDigest(),original.apiVersion(),original.localPostId(),original.nativePostId(),original.contractVersion());
        store().admit("a1",original,1,1);store().admit("a2",next,2,2);store().admit("b1",other,1,1);store().deleteRetired("a",1);assertEquals(0,number(db,"SELECT COUNT(*) FROM observed_attempts WHERE attemptId='a1'"));assertEquals(1,number(db,"SELECT COUNT(*) FROM observed_attempts WHERE attemptId='a2'"));assertEquals(1,number(db,"SELECT COUNT(*) FROM observed_attempts WHERE attemptId='b1'"));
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
