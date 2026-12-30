package com.socialpilot.app.data.local;

import static org.junit.Assert.*;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import androidx.room.testing.MigrationTestHelper;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.local.goal.*;
import com.socialpilot.app.data.repository.goal.*;
import com.socialpilot.app.domain.goal.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.Rule;
import org.junit.Test;

/** Production builder/export checks. All source rows are synthetic MO_PHONG storage fixtures. */
public final class GoalMigrationDeviceTest {
    @Test public void reportUpgradeAndFreshEnforceStateAndRetireOnlyOldRevision() throws Exception {
        for(boolean upgrade:new boolean[]{true,false}) {
            String name="report-"+UUID.randomUUID();
            try {
                if(upgrade) {
                    helper.createDatabase(name,13).close();
                    helper.runMigrationsAndValidate(name,14,true,
                            com.socialpilot.app.data.local.report.ReportMigration.MIGRATION_13_14).close();
                }
                var room=AppDatabase.open(context,name);
                try {
                    var db=room.getOpenHelper().getWritableDatabase();
                    assertEquals(14,db.getVersion());
                    for(int i=1;i<=2;i++)
                        db.execSQL("INSERT INTO report_revisions(reportId,revision,scope,channelId,connectionRevision,logicalRequestId,sourceHash,manifestHash,generation,state,sourceJson) "
                                        + "VALUES(?,1,'scope','channel',?,?,'s','m',1,'PENDING','{}')",
                                new Object[]{"id"+i,i,"request"+i});
                    try {
                        db.execSQL("UPDATE report_revisions SET state='INVALID'");
                        fail("invalid report state");
                    } catch(android.database.sqlite.SQLiteConstraintException expected) {}
                    db.execSQL("INSERT INTO report_claims VALUES('id1',1,0,'row','{}')");
                    room.runInTransaction(() -> com.socialpilot.app.data.local.report.SqlReportStore
                            .deleteRetiredByRawChannel(db, "channel", 1));
                    assertEquals(0,scalar(db,"SELECT COUNT(*) FROM report_claims"));
                    assertTrue(room.reportRecords().revisions("scope",1).isEmpty());
                    assertEquals(1,room.reportRecords().revisions("scope",2).size());
                    integrity(db);
                } finally {room.close();}
            } finally {context.deleteDatabase(name);}
        }
    }

    @Test public void failedReportUpgradeRollsBackTables() throws Exception {
        String name="report-failure-"+UUID.randomUUID();
        try {
            var old=helper.createDatabase(name,13);
            old.execSQL("CREATE TABLE report_claims(marker TEXT)");
            old.close();
            var room=AppDatabase.open(context,name);
                try {
                room.getOpenHelper().getWritableDatabase();
                fail("expected schema collision");
            } catch(android.database.sqlite.SQLiteException expected) {
                assertTrue(expected.getMessage().contains("report_claims"));
            } finally {room.close();}
            try(var db=SQLiteDatabase.openDatabase(context.getDatabasePath(name).getPath(),null,SQLiteDatabase.OPEN_READONLY)) {
                assertEquals(13,db.getVersion());
                try(var rows=db.rawQuery("SELECT name FROM sqlite_master WHERE name='report_revisions'",null)){
                    assertFalse(rows.moveToFirst());
                }
            }
        } finally {context.deleteDatabase(name);}
    }

    @Rule public final MigrationTestHelper helper = new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(), AppDatabase.class);
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static final Migration[] CHAIN = {AppDatabase.MIGRATION_1_2,AppDatabase.MIGRATION_2_3,
            AppDatabase.MIGRATION_3_4,AppDatabase.MIGRATION_4_5,AppDatabase.MIGRATION_5_6,
            AppDatabase.MIGRATION_6_7,AppDatabase.MIGRATION_7_8,AppDatabase.MIGRATION_8_9,
            AppDatabase.MIGRATION_9_10,AppDatabase.MIGRATION_10_11,AppDatabase.MIGRATION_11_12,
            GoalMigration.MIGRATION_12_13};

    @Test public void everySupportedUpgradeValidatesExportAndProductionReopen() throws Exception {
        for(int from=1;from<=12;from++) for(boolean validate:new boolean[]{true,false}) {
            String name="goal-upgrade-"+from+"-"+UUID.randomUUID();
            try {
                var old=helper.createDatabase(name,from);
                old.execSQL("INSERT INTO drafts(id,topic,createdAt) VALUES(97,'legacy',1234)");
                if(from==12) seedReply(old);
                old.close();
                if(validate) helper.runMigrationsAndValidate(name,13,true,CHAIN).close();
                var room=AppDatabase.open(context,name);
                try {
                    var db=room.getOpenHelper().getWritableDatabase();
                    assertEquals(AppDatabase.VERSION,db.getVersion());
                    assertEquals(1,scalar(db,"SELECT COUNT(*) FROM drafts WHERE id=97 AND topic='legacy' AND createdAt=1234"));
                    if(from==12) verifyReply(db);
                    constraints(db); integrity(db);
                } finally {room.close();}
                room=AppDatabase.open(context,name);
                try {var db=room.getOpenHelper().getWritableDatabase();
                    assertEquals(1,scalar(db,"SELECT COUNT(*) FROM goal_heads")); integrity(db);
                } finally {room.close();}
            } finally {context.deleteDatabase(name);}
        }
    }

    @Test public void freshProductionHasEquivalentConstraintsAndNamedIndexes() {
        String name="goal-fresh-"+UUID.randomUUID();
        try {
            var room=AppDatabase.open(context,name);
            try {constraints(room.getOpenHelper().getWritableDatabase());}
            finally {room.close();}
            room=AppDatabase.open(context,name);
            try {
                assertEquals(1,room.goalRecords().heads("qa",1).size());
                assertNotNull(room.goalRecords().revision("g",1));
                integrity(room.getOpenHelper().getWritableDatabase());
            } finally {room.close();}
        } finally {context.deleteDatabase(name);}
    }

    @Test public void failedMigrationRollsBackDdlAndKeepsReplyQuotaAndTrustedUtc() throws Exception {
        String name="goal-rollback-"+UUID.randomUUID();
        try {
            var old=helper.createDatabase(name,12);seedReply(old);
            old.execSQL("INSERT INTO drafts(id,topic,createdAt) VALUES(97,'legacy',1234)");
            old.execSQL("CREATE TABLE goal_cache(collision TEXT)");old.close();
            var room=AppDatabase.open(context,name);
            try {assertThrows(RuntimeException.class,()->room.getOpenHelper().getWritableDatabase());}
            finally {room.close();}
            try(var raw=SQLiteDatabase.openDatabase(context.getDatabasePath(name).getPath(),null,SQLiteDatabase.OPEN_READWRITE)) {
                assertEquals(12,raw.getVersion());
                try(var row=raw.rawQuery("SELECT topic FROM drafts WHERE id=97",null)) {
                    assertTrue(row.moveToFirst());assertEquals("legacy",row.getString(0));
                }
                for(String table:new String[]{"reply_drafts","quota_buckets","trusted_utc"})
                    try(var row=raw.rawQuery("SELECT COUNT(*) FROM "+table,null)) {assertTrue(row.moveToFirst());assertEquals(1,row.getInt(0));}
                try(var row=raw.rawQuery("SELECT name FROM sqlite_master WHERE name='goal_revisions'",null)) {assertFalse(row.moveToFirst());}
            }
        } finally {context.deleteDatabase(name);}
    }

    @Test public void productionSqlCasCacheRawProtectionAndRetirementIsolationSurviveReopen() {
        String name="goal-cas-"+UUID.randomUUID();
        try {
            var room=AppDatabase.open(context,name);
            try {
                var db=room.getOpenHelper().getWritableDatabase();seedRaw(room);
                var store=store(db);var a=revision("a1","a",1);
                assertEquals(GoalRevisionEditor.WriteOutcome.SAVED,store.saveRevision(a,0,"a",1));
                assertEquals(GoalRevisionEditor.WriteOutcome.CONFLICT,store.saveRevision(a,0,"a",1));
                assertEquals(GoalRevisionEditor.WriteOutcome.STALE_SCOPE,store.saveRevision(a,0,"b",1));
                assertEquals(GoalRevisionEditor.WriteOutcome.SAVED,store.saveRevision(revision("b1","b",1),0,"b",1));
                assertEquals(GoalRevisionEditor.WriteOutcome.SAVED,store.saveRevision(revision("a2","a",2),0,"a",2));
                store.cache(a.goal,"query","source-set","synthetic",Map.of("BASELINE",List.of("leaf"),"ACTUAL",List.of("leaf")));
                assertEquals(2,scalar(db,"SELECT COUNT(*) FROM goal_cache_refs"));
                assertThrows(RuntimeException.class,()->db.execSQL("DELETE FROM metric_samples"));
                assertThrows(RuntimeException.class,()->store.cache(a.goal,"query","source-set","bad",Map.of("BASELINE",List.of("leaf","leaf")))) ;
                assertEquals("synthetic",store.cached(a.goal,"query","source-set"));
                store.deleteRetired("a",1);
                assertNull(store.current("a1"));assertNotNull(store.current("a2"));assertNotNull(store.current("b1"));
                assertEquals(0,scalar(db,"SELECT COUNT(*) FROM goal_cache_refs"));integrity(db);
            } finally {room.close();}
            room=AppDatabase.open(context,name);
            try {
                var db=room.getOpenHelper().getWritableDatabase();var store=store(db);
                assertNull(store.current("a1"));assertNotNull(store.current("a2"));assertNotNull(store.current("b1"));
                store.deleteRetired("a",2);store.deleteRetired("b",1);
                db.execSQL("DELETE FROM metric_samples");integrity(db);
            } finally {room.close();}
        } finally {context.deleteDatabase(name);}
    }

    @Test public void registeredSchemaDoesNotCreateMissingProducerAuthorityOrProgress() {
        String name="goal-closed-"+UUID.randomUUID();
        try {var room=AppDatabase.open(context,name);
            try {var db=room.getOpenHelper().getWritableDatabase();seedRaw(room);
                assertEquals("REQUIRED_PRODUCER_INPUT",GoalRuntimeFactory.bind(db,null).unavailable());
                var store=store(db);assertEquals(GoalRevisionEditor.WriteOutcome.SAVED,store.saveRevision(revision("closed","a",1),0,"a",1));
                var reader=new PersistedGoalReader(store,goal->null);reader.select("closed");
                var request=reader.prepare();assertNull(request);
                assertEquals(GoalReadEnvelope.Unavailable.MISSING_METADATA,reader.calculate(request,"a",1,1796576401000L).result().unavailable());
                assertEquals(0,scalar(db,"SELECT COUNT(*) FROM goal_cache"));
            } finally {room.close();}
        } finally {context.deleteDatabase(name);}
    }

    @Test public void appContainerDisconnectDeletesGoalBeforeRawAndReconnectsKeepingOtherScopes(){
        disconnectFixture(false,false);
    }
    @Test public void appContainerDisconnectFindsCacheOnlyRawLink(){
        disconnectFixture(true,false);
    }
    @Test public void snapshotFailureRollsBackGoalCleanupAndReconnectRetriesAtomically(){
        disconnectFixture(false,true);
    }
    @Test public void productionFactoryRejectsLogicalReferencesWithoutPersistedRawTuple(){
        String name="goal-no-raw-"+UUID.randomUUID();
        try {var room=AppDatabase.open(context,name);
            try {var db=room.getOpenHelper().getWritableDatabase();
                var inputs=new GoalRuntimeFactory.Inputs((s,r)->true,
                        (leaf,goal)->new SqlGoalStore.Reference(leaf,null,null,null),goal->null,
                        ()->new GoalProgressSubscription.Current("a",1,1796576401000L),changed->()->{},Runnable::run,Runnable::run);
                var access=GoalRuntimeFactory.bind(db,inputs);assertTrue(access.available());
                assertThrows(IllegalStateException.class,()->access.store().saveRevision(revision("no-raw","a",1),0,"a",1));
                assertEquals(0,scalar(db,"SELECT COUNT(*) FROM goal_revisions"));
            } finally {room.close();}
        } finally {context.deleteDatabase(name);}
    }

    /** Real default container lifecycle with synthetic local grants/raw storage, never provider IO.
     * The cache-only case deliberately uses the low-level store's logical-null baseline support;
     * production factory must reject such new writes, as tested above. */
    private void disconnectFixture(boolean cacheOnly,boolean forceRollback){
        var app=((com.socialpilot.app.SocialPilotApplication)context.getApplicationContext()).container();
        var db=app.database.getOpenHelper().getWritableDatabase();
        String run=UUID.randomUUID().toString(),definition="qa-definition-"+run;
        String aGoal="qa-goal-a-"+run,bGoal="qa-goal-b-"+run,newGoal="qa-goal-new-"+run;
        String aScope="SYNTHETIC_SCOPE_A_"+run,bScope="SYNTHETIC_SCOPE_B_"+run,newScope="SYNTHETIC_SCOPE_A2_"+run;
        String aRaw="qa-raw-a-"+run,bRaw="qa-raw-b-"+run,newRaw="qa-raw-new-"+run;
        String trigger="goal_retire_fault_"+run.replace("-","");
        var aResponse=new com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse(
                "qa-session-a-"+run,"FACEBOOK","synthetic-goal-owner-a-"+run,"PAGE","SYNTHETIC Goal A",
                "synthetic-not-a-provider-token",null,"bearer",null);
        var bResponse=new com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse(
                "qa-session-b-"+run,"FACEBOOK","synthetic-goal-owner-b-"+run,"PAGE","SYNTHETIC Goal B",
                "synthetic-not-a-provider-token",null,"bearer",null);
        var a=app.channels.save(aResponse);var b=app.channels.save(bResponse);
        try {
            db.execSQL("INSERT INTO metric_definitions VALUES(?,?)",new Object[]{definition,"{}"});
            seedLifecycleRaw(db,aRaw,a.scope.channelId,1,definition);
            seedLifecycleRaw(db,bRaw,b.scope.channelId,1,definition);
            seedLifecycleRaw(db,newRaw,a.scope.channelId,2,definition);
            var store=new SqlGoalStore(db,(s,r)->true,(leaf,goal)->{
                if(cacheOnly&&goal.goalId.equals(aGoal)&&leaf.equals("leaf"))return new SqlGoalStore.Reference(leaf,null,null,null);
                String snapshot=goal.scope.equals(bScope)?bRaw:goal.connectionRevision==2?newRaw:aRaw;
                return new SqlGoalStore.Reference(leaf,snapshot,definition,"NONE");
            });
            db.execSQL("INSERT INTO report_revisions(reportId,revision,scope,channelId,connectionRevision,logicalRequestId,sourceHash,manifestHash,generation,state,sourceJson) "
                            + "VALUES(?,1,?,?,1,?,'s','m',1,'PENDING','{}')",
                    new Object[]{aGoal,aScope,a.scope.channelId,aGoal});
            db.execSQL("INSERT INTO report_sources VALUES(?,1,0,'leaf',?,?,'NONE','{}')",
                    new Object[]{aGoal,aRaw,definition});
            var aRevision=revision(aGoal,aScope,1);
            assertEquals(GoalRevisionEditor.WriteOutcome.SAVED,store.saveRevision(aRevision,0,aScope,1));
            assertEquals(GoalRevisionEditor.WriteOutcome.SAVED,store.saveRevision(revision(bGoal,bScope,1),0,bScope,1));
            assertEquals(GoalRevisionEditor.WriteOutcome.SAVED,store.saveRevision(revision(newGoal,newScope,2),0,newScope,2));
            store.cache(aRevision.goal,"qa-query","qa-source-set","synthetic storage envelope",Map.of("ACTUAL",List.of("actual")));
            if(forceRollback)db.execSQL("CREATE TRIGGER "+trigger+" BEFORE DELETE ON snapshots WHEN OLD.snapshotId='"+aRaw+"' BEGIN SELECT RAISE(ABORT,'QA forced snapshot rollback'); END");
            var outcome=app.channels.disconnect(a.scope);
            if(forceRollback){
                assertEquals(com.socialpilot.app.data.repository.ChannelRepository.DisconnectResult.CLEANUP_PENDING,outcome);
                assertNotNull(store.current(aGoal));
                assertEquals(1,countId(db,"report_sources","reportId",aGoal));
                assertEquals(1,countId(db,"snapshots","snapshotId",aRaw));
                assertEquals(1,countId(db,"goal_cache_refs","goalId",aGoal));
                db.execSQL("DROP TRIGGER "+trigger);
            }else assertEquals(com.socialpilot.app.data.repository.ChannelRepository.DisconnectResult.DISCONNECTED,outcome);
            // save retries a pending retirement before reconnecting the same external account.
            var reconnected=app.channels.save(aResponse);
            assertEquals(a.scope.channelId,reconnected.scope.channelId);assertEquals(2,reconnected.scope.connectionRevision);
            assertNull(store.current(aGoal));assertNotNull(store.current(bGoal));assertNotNull(store.current(newGoal));
            assertEquals(0,countId(db,"report_revisions","reportId",aGoal));
            assertEquals(0,countId(db,"snapshots","snapshotId",aRaw));
            assertEquals(0,countId(db,"goal_baseline_refs","goalId",aGoal));
            assertEquals(0,countId(db,"goal_cache_refs","goalId",aGoal));
            assertEquals(1,countId(db,"snapshots","snapshotId",bRaw));
            assertEquals(1,countId(db,"snapshots","snapshotId",newRaw));integrity(db);
        } finally {
            db.execSQL("DROP TRIGGER IF EXISTS "+trigger);
            app.database.runInTransaction(()->{
                for(String id:List.of(aGoal,bGoal,newGoal)){
                    db.execSQL("DELETE FROM goal_heads WHERE goalId=?",new Object[]{id});
                    db.execSQL("DELETE FROM goal_revisions WHERE goalId=?",new Object[]{id});
                }
                for(String id:List.of(aRaw,bRaw,newRaw))db.execSQL("DELETE FROM snapshots WHERE snapshotId=?",new Object[]{id});
            });
            for(String channel:List.of(a.scope.channelId,b.scope.channelId)){
                var row=app.database.channels().find(channel);
                if(row!=null&&!row.status.equals("DISCONNECTED"))app.channels.disconnect(
                        new com.socialpilot.app.domain.contract.social.ConnectionLifecycle.Scope(row.platform,channel,row.connectionRevision));
                db.execSQL("DELETE FROM channels WHERE channelId=?",new Object[]{channel});
            }
            db.execSQL("DELETE FROM metric_definitions WHERE definitionId=?",new Object[]{definition});
        }
    }
    private static void seedLifecycleRaw(SupportSQLiteDatabase db,String snapshot,String channel,long revision,String definition){
        db.execSQL("INSERT INTO snapshots VALUES(?,?,?,'MO_PHONG','CHANNEL',?,?,'{}')",new Object[]{snapshot,channel,revision,channel,"qa-collection-"+snapshot});
        db.execSQL("INSERT INTO metric_samples VALUES(?,?,'NONE',1796576400000,'{}')",new Object[]{snapshot,definition});
    }
    private static long countId(SupportSQLiteDatabase db,String table,String column,String id){
        try(var row=db.query("SELECT COUNT(*) FROM "+table+" WHERE "+column+"=?",new Object[]{id})){assertTrue(row.moveToFirst());return row.getLong(0);}
    }

    @Test public void processRestartPhase() {
        String phase=InstrumentationRegistry.getArguments().getString("goalPhase");
        org.junit.Assume.assumeTrue("Requires explicit seed/force-stop/recover protocol",phase!=null);
        String name="goal-process-restart.db";var prefs=context.getSharedPreferences("goal-process-proof",0);
        if("seed".equals(phase)) {
            context.deleteDatabase(name);var room=AppDatabase.open(context,name);
            try {seedRaw(room);assertEquals(GoalRevisionEditor.WriteOutcome.SAVED,store(room.getOpenHelper().getWritableDatabase()).saveRevision(revision("restart","a",1),0,"a",1));}
            finally {room.close();}
            assertTrue(prefs.edit().putInt("pid",android.os.Process.myPid()).commit());
        } else if("recover".equals(phase)) {
            assertNotEquals(prefs.getInt("pid",-1),android.os.Process.myPid());
            assertTrue(prefs.contains("pid"));var room=AppDatabase.open(context,name);
            try {assertNotNull(store(room.getOpenHelper().getWritableDatabase()).current("restart"));assertEquals(1,room.goalRecords().heads("a",1).size());integrity(room.getOpenHelper().getWritableDatabase());}
            finally {room.close();context.deleteDatabase(name);prefs.edit().clear().commit();}
        } else fail("Unknown goalPhase");
    }

    private static void constraints(SupportSQLiteDatabase db) {
        db.execSQL("INSERT INTO goal_revisions VALUES('g',1,'qa',1,'{}')");
        assertThrows(RuntimeException.class,()->db.execSQL("INSERT INTO goal_heads VALUES('absent',1,'qa',1)"));
        db.execSQL("INSERT INTO goal_heads VALUES('g',1,'qa',1)");
        db.execSQL("INSERT INTO goal_baseline_refs VALUES('g',1,0,'leaf',NULL,NULL,NULL)");
        assertThrows(RuntimeException.class,()->db.execSQL("INSERT INTO goal_baseline_refs VALUES('g',1,1,'leaf',NULL,NULL,NULL)"));
        assertThrows(RuntimeException.class,()->db.execSQL("INSERT INTO goal_baseline_refs VALUES('g',1,1,'partial','s',NULL,NULL)"));
        assertThrows(RuntimeException.class,()->db.execSQL("UPDATE goal_baseline_refs SET snapshotId='partial'"));
        assertThrows(RuntimeException.class,()->db.execSQL("INSERT INTO goal_baseline_refs VALUES('g',1,1,'orphan','s','d','p')"));
        db.execSQL("INSERT INTO goal_cache VALUES('g',1,'q','h','{}')");
        db.execSQL("INSERT INTO goal_cache_refs VALUES('g',1,'q','h','BASELINE',0,'leaf',NULL,NULL,NULL)");
        db.execSQL("INSERT INTO goal_cache_refs VALUES('g',1,'q','h','ACTUAL',0,'leaf',NULL,NULL,NULL)");
        assertThrows(RuntimeException.class,()->db.execSQL("INSERT INTO goal_cache_refs VALUES('g',1,'q','h','BASELINE',1,'leaf',NULL,NULL,NULL)"));
        assertThrows(RuntimeException.class,()->db.execSQL("INSERT INTO goal_cache_refs VALUES('g',1,'q','h','BASELINE',1,'partial',NULL,'d',NULL)"));
        assertThrows(RuntimeException.class,()->db.execSQL("UPDATE goal_cache_refs SET definitionId='partial'"));
        for(String index:new String[]{"goal_baseline_raw","goal_cache_raw","index_goal_baseline_refs_goalId_revision_leafId","index_goal_cache_refs_goalId_revision_queryKey_sourceSetHash_role_leafId"})
            assertEquals(1,scalar(db,"SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name='"+index+"'"));
        db.execSQL("DELETE FROM goal_cache");assertEquals(0,scalar(db,"SELECT COUNT(*) FROM goal_cache_refs"));
    }
    private static void seedRaw(AppDatabase room) {
        var channel=new ChannelEntity();channel.channelId="qa-raw";channel.externalAccountId="qa-raw";channel.platform="FACEBOOK";channel.accountType="PAGE";
        room.channels().save(channel);
        var db=room.getOpenHelper().getWritableDatabase();
        db.execSQL("INSERT INTO metric_definitions VALUES('raw','{}')");
        db.execSQL("INSERT INTO snapshots VALUES('s1','qa-raw',1,'MO_PHONG','CHANNEL','qa-raw','qa-collection','{}')");
        db.execSQL("INSERT INTO metric_samples VALUES('s1','raw','NONE',1796576400000,'{}')");
    }
    private static SqlGoalStore store(SupportSQLiteDatabase db) {
        return new SqlGoalStore(db,(scope,revision)->true,(leaf,goal)->"leaf".equals(leaf)?new SqlGoalStore.Reference(leaf,"s1","raw","NONE"):null);
    }
    private static GoalRevisionEditor.CountRevision revision(String id,String scope,long connection) {
        long start=1796576400000L;
        var goal=new GoalDefinition(id,1,scope,connection,"follower","v1","COUNT",GoalDefinition.Kind.FOLLOWER_LEVEL,null,List.of("leaf"),null,start,start+604800000,"Asia/Ho_Chi_Minh",List.of(),start);
        var sample=new GoalSample("leaf",scope,connection,"follower","v1","COUNT",goal.kind,new BigDecimal("100"),start,start,start,true,false,false,List.of());
        var result=new GoalRevisionEditor((r,e,s,c)->GoalRevisionEditor.WriteOutcome.SAVED).saveRevision(new GoalRevisionEditor.Input(goal,"100","101"),0,scope,connection,Map.of("leaf",sample),start+1000);
        assertEquals(GoalRevisionEditor.Status.SAVED,result.status());return result.revision();
    }
    private static void seedReply(SupportSQLiteDatabase db) {
        db.execSQL("INSERT INTO trusted_utc VALUES(1,1000,2000,12,NULL)");
        db.execSQL("INSERT INTO reply_drafts VALUES('keep','a',1,'{}',1,1,'private')");
        db.execSQL("INSERT INTO quota_buckets VALUES('qa','FACEBOOK','PAGE','owner','2026-12-27','Asia/Ho_Chi_Minh',0,1)");
    }
    private static void verifyReply(SupportSQLiteDatabase db) {
        assertEquals(1,scalar(db,"SELECT COUNT(*) FROM trusted_utc WHERE id=1 AND utcMs=1000 AND elapsedRealtimeMs=2000 AND rttMs=12 AND bootCount IS NULL"));
        assertEquals(1,scalar(db,"SELECT COUNT(*) FROM reply_drafts WHERE draftId='keep' AND text='private'"));
        assertEquals(1,scalar(db,"SELECT COUNT(*) FROM quota_buckets WHERE reserved=1 AND used=0"));
    }
    private static long scalar(SupportSQLiteDatabase db,String sql) {try(var row=db.query(sql)){assertTrue(row.moveToFirst());return row.getLong(0);}}
    private static void integrity(SupportSQLiteDatabase db) {
        try(var row=db.query("PRAGMA foreign_key_check")){assertFalse(row.moveToFirst());}
        try(var row=db.query("PRAGMA integrity_check")){assertTrue(row.moveToFirst());assertEquals("ok",row.getString(0));}
    }
}
