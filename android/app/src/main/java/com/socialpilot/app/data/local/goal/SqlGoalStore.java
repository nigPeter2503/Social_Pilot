package com.socialpilot.app.data.local.goal;

import androidx.sqlite.db.SupportSQLiteDatabase;
import com.google.gson.Gson;
import com.socialpilot.app.data.local.feature.FeatureSql;
import com.socialpilot.app.domain.goal.*;
import java.util.*;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;

/** Guarded SQL persistence shared by production Room13 and labeled candidate fixtures. */
public final class SqlGoalStore implements GoalRevisionEditor.WritePort {
    public record Reference(String leafId,String snapshotId,String definitionId,String periodKey) {
        public Reference { required(leafId); if((snapshotId==null)!=(definitionId==null)||(snapshotId==null)!=(periodKey==null))throw new IllegalArgumentException("Partial raw reference"); }
    }
    public interface References { Reference resolve(String leafId,GoalDefinition goal); }
    private final SupportSQLiteDatabase db;
    private final Guard guard;
    private final References references;
    private final Gson json=new Gson();
    public SqlGoalStore(SupportSQLiteDatabase db,Guard guard,References references) {
        this.db=Objects.requireNonNull(db);this.guard=Objects.requireNonNull(guard);this.references=Objects.requireNonNull(references);
    }
    public static final String[] SCHEMA={
        "CREATE TABLE goal_revisions(goalId TEXT NOT NULL,revision INTEGER NOT NULL,scope TEXT NOT NULL,connectionRevision INTEGER NOT NULL,payload TEXT NOT NULL,PRIMARY KEY(goalId,revision))",
        "CREATE TABLE goal_heads(goalId TEXT NOT NULL PRIMARY KEY,revision INTEGER NOT NULL,scope TEXT NOT NULL,connectionRevision INTEGER NOT NULL,FOREIGN KEY(goalId,revision) REFERENCES goal_revisions(goalId,revision))",
        "CREATE TABLE goal_baseline_refs(goalId TEXT NOT NULL,revision INTEGER NOT NULL,ordinal INTEGER NOT NULL,leafId TEXT NOT NULL,snapshotId TEXT,definitionId TEXT,periodKey TEXT,PRIMARY KEY(goalId,revision,ordinal),UNIQUE(goalId,revision,leafId),CHECK((snapshotId IS NULL AND definitionId IS NULL AND periodKey IS NULL) OR (snapshotId IS NOT NULL AND definitionId IS NOT NULL AND periodKey IS NOT NULL)),FOREIGN KEY(goalId,revision) REFERENCES goal_revisions(goalId,revision) ON DELETE CASCADE,FOREIGN KEY(snapshotId,definitionId,periodKey) REFERENCES metric_samples(snapshotId,definitionId,periodKey))",
        "CREATE INDEX goal_baseline_raw ON goal_baseline_refs(snapshotId,definitionId,periodKey)",
        "CREATE TABLE goal_cache(goalId TEXT NOT NULL,revision INTEGER NOT NULL,queryKey TEXT NOT NULL,sourceSetHash TEXT NOT NULL,payload TEXT NOT NULL,PRIMARY KEY(goalId,revision,queryKey,sourceSetHash),FOREIGN KEY(goalId,revision) REFERENCES goal_revisions(goalId,revision) ON DELETE CASCADE)",
        "CREATE TABLE goal_cache_refs(goalId TEXT NOT NULL,revision INTEGER NOT NULL,queryKey TEXT NOT NULL,sourceSetHash TEXT NOT NULL,role TEXT NOT NULL,ordinal INTEGER NOT NULL,leafId TEXT NOT NULL,snapshotId TEXT,definitionId TEXT,periodKey TEXT,PRIMARY KEY(goalId,revision,queryKey,sourceSetHash,role,ordinal),UNIQUE(goalId,revision,queryKey,sourceSetHash,role,leafId),CHECK((snapshotId IS NULL AND definitionId IS NULL AND periodKey IS NULL) OR (snapshotId IS NOT NULL AND definitionId IS NOT NULL AND periodKey IS NOT NULL)),FOREIGN KEY(goalId,revision,queryKey,sourceSetHash) REFERENCES goal_cache(goalId,revision,queryKey,sourceSetHash) ON DELETE CASCADE,FOREIGN KEY(snapshotId,definitionId,periodKey) REFERENCES metric_samples(snapshotId,definitionId,periodKey))",
        "CREATE INDEX goal_cache_raw ON goal_cache_refs(snapshotId,definitionId,periodKey)"
    };
    public static void createCandidateSchema(SupportSQLiteDatabase db){for(String sql:SCHEMA)db.execSQL(sql);}
    @Override public GoalRevisionEditor.WriteOutcome saveRevision(GoalRevisionEditor.CountRevision revision,long expected,String scope,long connectionRevision) {
        try {return transaction(db,()-> {
            GoalDefinition goal=revision.goal;
            if(!goal.scope.equals(scope)||goal.connectionRevision!=connectionRevision||!guard.current(scope,connectionRevision))return GoalRevisionEditor.WriteOutcome.STALE_SCOPE;
            if(expected<0||expected==Long.MAX_VALUE||goal.revision!=expected+1)throw new Conflict();
            if(number(db,"SELECT COALESCE(MAX(revision),0) FROM goal_revisions WHERE goalId=?",goal.goalId)!=expected)throw new Conflict();
            String old=text(db,"SELECT payload FROM goal_revisions WHERE goalId=? ORDER BY revision DESC LIMIT 1",goal.goalId);
            if(old!=null&&!immutable(json.fromJson(old,GoalDefinition.class),goal))throw new Conflict();
            db.execSQL("INSERT INTO goal_revisions VALUES(?,?,?,?,?)",new Object[]{goal.goalId,goal.revision,scope,connectionRevision,json.toJson(goal)});
            int ordinal=0;
            for(String leaf:goal.baselineIds){Reference ref=references.resolve(leaf,goal);if(ref==null||!leaf.equals(ref.leafId()))throw new IllegalArgumentException("Baseline reference unavailable");
                db.execSQL("INSERT INTO goal_baseline_refs VALUES(?,?,?,?,?,?,?)",new Object[]{goal.goalId,goal.revision,ordinal++,leaf,ref.snapshotId(),ref.definitionId(),ref.periodKey()});}
            if(expected==0)db.execSQL("INSERT INTO goal_heads VALUES(?,?,?,?)",new Object[]{goal.goalId,goal.revision,scope,connectionRevision});
            else if(update(db,"UPDATE goal_heads SET revision=? WHERE goalId=? AND revision=? AND scope=? AND connectionRevision=?",goal.revision,goal.goalId,expected,scope,connectionRevision)!=1)throw new Conflict();
            return GoalRevisionEditor.WriteOutcome.SAVED;
        });}catch(Conflict conflict){return GoalRevisionEditor.WriteOutcome.CONFLICT;}
    }
    private static boolean immutable(GoalDefinition a,GoalDefinition b){return a.scope.equals(b.scope)&&a.connectionRevision==b.connectionRevision
            &&a.definition.equals(b.definition)&&a.definitionVersion.equals(b.definitionVersion)&&a.unit.equals(b.unit)&&a.kind==b.kind&&a.cohort.equals(b.cohort)&&a.zoneId.equals(b.zoneId);}
    public GoalDefinition current(String goalId) {return transaction(db,()-> {
        String payload=text(db,"SELECT r.payload FROM goal_revisions r JOIN goal_heads h ON r.goalId=h.goalId AND r.revision=h.revision WHERE h.goalId=?",goalId);
        if(payload==null)return null;GoalDefinition goal=json.fromJson(payload,GoalDefinition.class);
        return guard.current(goal.scope,goal.connectionRevision)?goal:null;
    });}
    /** Guarded persisted heads for a canonical scope. Null means authority became unavailable. */
    public List<GoalDefinition> currentInScope(String scope, long revision) {
        return transaction(db, () -> {
            if (!guard.current(scope, revision)) return null;
            var goals = new ArrayList<GoalDefinition>();
            try (var rows = db.query("SELECT r.payload FROM goal_heads h JOIN goal_revisions r "
                    + "ON h.goalId=r.goalId AND h.revision=r.revision "
                    + "WHERE h.scope=? AND h.connectionRevision=?", new Object[]{scope, revision})) {
                while (rows.moveToNext()) {
                    var goal = json.fromJson(rows.getString(0), GoalDefinition.class);
                    if (!Objects.equals(scope, goal.scope) || revision != goal.connectionRevision) return null;
                    goals.add(goal);
                }
            }
            if (!guard.current(scope, revision)) return null;
            goals.sort(Comparator.comparingLong((GoalDefinition g) -> g.createdAt).reversed()
                    .thenComparing(g -> g.goalId));
            return Collections.unmodifiableList(goals);
        });
    }

    /** Actual and baseline roles retain distinct ordinals even when they refer to the same raw leaf. */
    public void cache(GoalDefinition goal,String queryKey,String sourceSetHash,String envelopeJson,Map<String,List<String>> roles) {
        required(queryKey);required(sourceSetHash);required(envelopeJson);
        transaction(db,()-> {
            if(!guard.current(goal.scope,goal.connectionRevision)||number(db,"SELECT COUNT(*) FROM goal_heads WHERE goalId=? AND revision=? AND scope=? AND connectionRevision=?",goal.goalId,goal.revision,goal.scope,goal.connectionRevision)!=1)throw new Conflict();
            db.execSQL("DELETE FROM goal_cache WHERE goalId=? AND revision=? AND queryKey=? AND sourceSetHash=?",new Object[]{goal.goalId,goal.revision,queryKey,sourceSetHash});
            db.execSQL("INSERT INTO goal_cache VALUES(?,?,?,?,?)",new Object[]{goal.goalId,goal.revision,queryKey,sourceSetHash,envelopeJson});
            for(var role:roles.entrySet()){
                if(!role.getKey().equals("BASELINE")&&!role.getKey().equals("ACTUAL"))throw new IllegalArgumentException("role");int ordinal=0;
                for(String leaf:role.getValue()){Reference ref=references.resolve(leaf,goal);if(ref==null||!leaf.equals(ref.leafId()))throw new IllegalArgumentException("Reference unavailable");
                    db.execSQL("INSERT INTO goal_cache_refs VALUES(?,?,?,?,?,?,?,?,?,?)",new Object[]{goal.goalId,goal.revision,queryKey,sourceSetHash,role.getKey(),ordinal++,leaf,ref.snapshotId(),ref.definitionId(),ref.periodKey()});}
            }if(!guard.current(goal.scope,goal.connectionRevision))throw new Conflict();return null;
        });
    }
    /** Same source-set cache cannot move its calculated-at watermark backwards across readers. */
    public boolean cacheProgress(GoalDefinition goal,String queryKey,String sourceSetHash,GoalReadEnvelope.Result result,Map<String,List<String>> roles){return transaction(db,()->{
        if(result==null||result.value()==null)return false;
        String payload=json.toJson(result),previous=cached(goal,queryKey,sourceSetHash);
        if(previous!=null){
            GoalReadEnvelope.Result old=json.fromJson(previous,GoalReadEnvelope.Result.class);
            if(old==null||old.value()==null)return false;
            long before=old.value().progressExact.calculatedAt(),after=result.value().progressExact.calculatedAt();
            if(before>after||before==after&&!previous.equals(payload))return false;
            if(before==after)return true;
        }
        cache(goal,queryKey,sourceSetHash,payload,roles);return true;
    });}
    public String cached(GoalDefinition goal,String queryKey,String sourceSetHash){return transaction(db,()->{
        if(!guard.current(goal.scope,goal.connectionRevision)||number(db,"SELECT COUNT(*) FROM goal_heads WHERE goalId=? AND revision=? AND scope=? AND connectionRevision=?",goal.goalId,goal.revision,goal.scope,goal.connectionRevision)!=1)return null;
        return text(db,"SELECT payload FROM goal_cache WHERE goalId=? AND revision=? AND queryKey=? AND sourceSetHash=?",goal.goalId,goal.revision,queryKey,sourceSetHash);
    });}
    /** Caller invokes within its scope-invalidation transaction before deleting referenced raw rows. */
    public void deleteRetired(String scope,long throughRevision) {
        transaction(db,()-> {db.execSQL("DELETE FROM goal_heads WHERE goalId IN (SELECT goalId FROM goal_revisions WHERE scope=? AND connectionRevision<=?)",new Object[]{scope,throughRevision});
            db.execSQL("DELETE FROM goal_revisions WHERE scope=? AND connectionRevision<=?",new Object[]{scope,throughRevision});return null;});
    }
    /** Default container has the retired channel/revision, not the producer's opaque scope key.
     * Delete dependents of exactly the raw rows Snapshot retirement will delete. The caller must
     * run this immediately before Snapshot's retirement guard/delete in the same Room transaction;
     * any invalid scope or raw-delete failure rolls back Goal deletion too. */
    public static void deleteRetiredByRawChannel(SupportSQLiteDatabase db,String channel,long revision) {
        required(channel);
        if(revision<1||!db.inTransaction())throw new IllegalStateException("Shared retirement transaction required");
        var ids=new LinkedHashSet<String>();
        for(String table:new String[]{"goal_baseline_refs","goal_cache_refs"})
            try(var rows=db.query("SELECT DISTINCT ref.goalId FROM "+table+" ref "
                    +"JOIN snapshots s ON s.snapshotId=ref.snapshotId "
                    +"JOIN goal_revisions g ON g.goalId=ref.goalId AND g.revision=ref.revision "
                    +"WHERE s.channelId=? AND s.connectionRevision=? AND g.connectionRevision=?",
                    new Object[]{channel,revision,revision})) {
                while(rows.moveToNext())ids.add(rows.getString(0));
            }
        for(String id:ids) {
            db.execSQL("DELETE FROM goal_heads WHERE goalId=? AND connectionRevision=?",new Object[]{id,revision});
            db.execSQL("DELETE FROM goal_revisions WHERE goalId=? AND connectionRevision=?",new Object[]{id,revision});
        }
    }
}
