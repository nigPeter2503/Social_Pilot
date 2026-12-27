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
    protected void featureSchema(SupportSQLiteDatabase db){com.socialpilot.app.data.local.report.ReportMigration.MIGRATION_13_14.migrate(db);}
    @Test public void conditionalFactoryPreservesTypedFrozenSourceAndHistoryWithWithdrawnAuthority(){
        var selection=new WeeklyReportController.Selection("a",1,1796576400000L,"Asia/Ho_Chi_Minh","vi");
        assertNull(com.socialpilot.app.data.report.WeeklyReportRuntimeFactory.bind(db,null).load(selection));
        var current=new java.util.concurrent.atomic.AtomicBoolean(true);
        var value=new java.util.concurrent.atomic.AtomicReference<>(source("a",1,"factory-full"));
        var producer=new com.socialpilot.app.data.report.PersistedWeeklyReportAccess.Producer(){
            public WeeklySource load(WeeklyReportController.Selection s){return value.get();}
            public boolean matches(WeeklySource s){return current.get()&&s==value.get();}
            public long reportRevision(WeeklySource s){return 1;}
            public long generation(WeeklySource s){return 1;}
            public String scope(WeeklyReportController.Selection s){return current.get()?value.get().query.scope:null;}
        };
        var inputs=new com.socialpilot.app.data.report.WeeklyReportRuntimeFactory.Inputs(producer,(s,r)->current.get(),
                sample->new SqlReportStore.RawRef("s1","raw","period"));
        assertFalse(com.socialpilot.app.data.report.WeeklyReportRuntimeFactory.bind(db,inputs).history(selection).available());
        // Candidate SQLite version field emulates the future factory admission only. This is not
        // a registered Room v14 DB, export validation, or production migration acceptance.
        db.setVersion(14);
        try{
            var access=com.socialpilot.app.data.report.WeeklyReportRuntimeFactory.bind(db,inputs);
            var frozen=access.load(selection);assertSame(value.get(),frozen);
            var ticket=access.admit(frozen);assertTrue(ticket.newlyAdmitted());
            assertFalse(access.admit(frozen).newlyAdmitted());
            assertTrue(access.complete(ticket,envelope(frozen)));assertEquals(1,access.history(selection).reports().size());
            current.set(false);assertNull(access.load(selection));assertFalse(access.matches(frozen));
            assertFalse(access.history(selection).available());
        }finally{db.setVersion(1);}
    }
    @Test public void conditionalFactoryStoresLabelledSparseRowsWithoutReplacingMissingValues(){
        var full=source("a",1,"factory-sparse");
        var sparse=WeeklySource.freeze(full.query,full.typedScope,full.rows.values().stream().map(row->row.metric).toList(),List.of());
        var producer=new com.socialpilot.app.data.report.PersistedWeeklyReportAccess.Producer(){
            public WeeklySource load(WeeklyReportController.Selection s){return sparse;}
            public boolean matches(WeeklySource s){return s==sparse;}
            public long reportRevision(WeeklySource s){return 1;}
            public long generation(WeeklySource s){return 1;}
            public String scope(WeeklyReportController.Selection s){return sparse.query.scope;}
        };
        db.setVersion(14);
        try{
            var access=com.socialpilot.app.data.report.WeeklyReportRuntimeFactory.bind(db,
                    new com.socialpilot.app.data.report.WeeklyReportRuntimeFactory.Inputs(producer,(s,r)->true,
                            sample->{throw new AssertionError("Sparse source has no raw samples");}));
            var ticket=access.admit(sparse);assertTrue(access.complete(ticket,envelope(sparse)));
            assertEquals(0,number(db,"SELECT COUNT(*) FROM report_sources"));
            var selection=new WeeklyReportController.Selection("a",1,sparse.query.start,sparse.query.zone,"vi");
            assertEquals(1,access.history(selection).reports().size());
            assertTrue(access.history(selection).reports().get(0).source.rows.values().stream().allMatch(row->row.value==null));
        }finally{db.setVersion(1);}
    }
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
            JsonObject interpretation=new JsonObject();interpretation.addProperty("code",row.value==null?"INSUFFICIENT_DATA":"OBSERVATION");interpretation.addProperty("rowId",id);interpretations.add(interpretation);
            JsonObject action=new JsonObject();action.addProperty("code",row.value==null?"COLLECT_MORE":"REVIEW_CONTENT");action.addProperty("rowId",id);actions.add(action);});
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
