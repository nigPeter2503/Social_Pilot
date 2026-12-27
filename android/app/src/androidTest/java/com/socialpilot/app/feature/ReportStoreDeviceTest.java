package com.socialpilot.app.feature;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.*;import org.junit.runner.RunWith;
import com.google.gson.*;import java.math.BigDecimal;import java.util.*;
import com.socialpilot.app.data.local.report.SqlReportStore;
import com.socialpilot.app.domain.report.*;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope;
import com.socialpilot.app.domain.contract.social.*;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class ReportStoreDeviceTest extends CandidateDatabaseTest {
    protected void featureSchema(SupportSQLiteDatabase db){SqlReportStore.createCandidateSchema(db);}
    public static WeeklySource source(String channel,long revision,String request){
        var q=new WeeklySource.Query("report-"+channel+revision,request,"scope-"+channel+revision,channel,revision,"vi",1796576400000L,"Asia/Ho_Chi_Minh");
        var scope=new WeeklyLeafIdentity.Scope(q.scope,new ChannelScope(Platform.FACEBOOK,channel,revision),AccountType.PAGE,"owner-"+channel);
        var metric=new WeeklySource.Metric("engagement","definition","v1","COUNT",WeeklySource.Kind.DELTA,null,null);
        var leaf=new WeeklyLeafIdentity("qa",scope,"s1","collection","POST","local","native","definition","v1","COUNT",WeeklySource.Kind.DELTA);
        return WeeklySource.freeze(q,scope,List.of(metric),List.of(new WeeklySource.Reading(leaf,metric,new BigDecimal("30"),q.end-1,q.start,q.end,q.end,false,true)));
    }
    public static String output(WeeklySource source){
        JsonObject root=new JsonObject();root.addProperty("sourceKey",source.key());root.addProperty("language",source.query.language);
        JsonArray claims=new JsonArray(),interpretations=new JsonArray(),actions=new JsonArray();
        source.rows.forEach((id,row)->{JsonObject claim=new JsonObject();claim.addProperty("rowId",id);claim.addProperty("value",row.value);claim.addProperty("reason",row.reason);claim.addProperty("definition",row.metric.definition);claim.addProperty("version",row.metric.version);claim.addProperty("unit",row.metric.unit);claim.addProperty("start",row.actualStart);claim.addProperty("end",row.actualEnd);claim.addProperty("zone",source.query.zone);claim.add("sourceIds",new Gson().toJsonTree(row.sourceIds));claims.add(claim);
            JsonObject interpretation=new JsonObject();interpretation.addProperty("code","OBSERVATION");interpretation.addProperty("rowId",id);interpretations.add(interpretation);
            JsonObject action=new JsonObject();action.addProperty("code","REVIEW_CONTENT");action.addProperty("rowId",id);actions.add(action);});
        root.add("claims",claims);root.add("interpretations",interpretations);root.add("hypotheses",new JsonArray());root.add("actions",actions);return root.toString();
    }
    private SqlReportStore store(){return new SqlReportStore(db,(s,r)->true,sample->new SqlReportStore.RawRef("s1","raw","period"));}
    public static WeeklyReportEnvelope envelope(WeeklySource source){return WeeklyReportEnvelope.map(source,new WeeklyReportEnvelope.Trace(source.query.reportId,source.query.requestId,"gateway-qa"),output(source),null);}
    @Test public void atomicReportReplayCancelAndRestartHistory(){
        var source=source("a",1,"request");var ticket=store().admit(source,1,1);assertTrue(ticket.newlyAdmitted());assertFalse(store().admit(source,1,1).newlyAdmitted());
        assertTrue(store().complete(ticket,envelope(source)));assertFalse(store().complete(ticket,envelope(source)));
        assertEquals(1,number(db,"SELECT COUNT(*) FROM report_claims"));assertEquals(1,number(db,"SELECT COUNT(*) FROM report_claim_sources"));
        reopen();var reports=store().history(source.query.scope,1);assertEquals(1,reports.size());assertEquals("30",WeeklyReportPresentation.from(reports.get(0)).claims.get(0).value());
        try{db.execSQL("DELETE FROM metric_samples WHERE snapshotId='s1'");fail();}catch(android.database.SQLException expected){}
        var next=source("a",1,"next-request");var cancelled=store().admit(next,2,2);store().cancel(cancelled);assertFalse(store().complete(cancelled,envelope(next)));
        assertEquals(1,store().history(source.query.scope,1).size());
    }
    @Test public void stableSourceManifestExcludesLogicalRequestAndLostAuthorityBlocksCompletion(){
        var first=source("a",1,"first");var next=source("a",1,"next");
        assertEquals(WeeklySourceManifest.hash(first),WeeklySourceManifest.hash(next));assertNotEquals(first.key(),next.key());
        var ticket=store().admit(first,1,1);var denied=new SqlReportStore(db,(s,r)->false,sample->null);
        assertFalse(denied.complete(ticket,envelope(first)));assertTrue(denied.history(first.query.scope,1).isEmpty());
        assertEquals("PENDING",text(db,"SELECT state FROM report_revisions"));
    }
    @Test public void sourceFailureRollsBackAndDeleteKeepsOtherScope(){
        var broken=new SqlReportStore(db,(s,r)->true,sample->new SqlReportStore.RawRef("s1","raw","missing-period"));
        try{broken.admit(source("a",1,"broken"),1,1);fail();}catch(android.database.SQLException expected){}
        assertEquals(0,number(db,"SELECT COUNT(*) FROM report_revisions"));
        for(String c:List.of("a","b")){var source=source(c,1,"request-"+c);var ticket=store().admit(source,1,1);assertTrue(store().complete(ticket,envelope(source)));}
        var newer=source("a",2,"new-revision");assertTrue(store().complete(store().admit(newer,1,1),envelope(newer)));
        store().deleteRetired("scope-a1",1);assertTrue(store().history("scope-a1",1).isEmpty());assertEquals(1,store().history("scope-b1",1).size());assertEquals(1,store().history("scope-a2",2).size());
    }
}
