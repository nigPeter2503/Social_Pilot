package com.socialpilot.app.data.local.report;

import android.database.Cursor;
import androidx.sqlite.db.*;
import com.google.gson.*;
import com.socialpilot.app.domain.report.*;
import com.socialpilot.app.data.local.feature.FeatureSql.Guard;
import java.util.*;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;

/** Room 14 persistence on the caller's connection. */
public final class SqlReportStore {
    public record Ticket(String reportId,long revision,long generation,String scope,long connectionRevision,String sourceHash,String manifestHash,boolean newlyAdmitted) {}
    public record RawRef(String snapshotId,String definitionId,String periodKey) {
        public RawRef {required(snapshotId);required(definitionId);required(periodKey);}
    }
    public interface References { RawRef resolve(WeeklySource.Sample sample); }
    public static final String[] SCHEMA={
        "CREATE TABLE report_revisions(reportId TEXT NOT NULL,revision INTEGER NOT NULL,scope TEXT NOT NULL,channelId TEXT NOT NULL,connectionRevision INTEGER NOT NULL,logicalRequestId TEXT NOT NULL,sourceHash TEXT NOT NULL,manifestHash TEXT NOT NULL,generation INTEGER NOT NULL,state TEXT NOT NULL CHECK(state IN ('PENDING','COMPLETED','CANCELLED','RETIRED')),sourceJson TEXT NOT NULL,validatedJson TEXT,gatewayRequestId TEXT,PRIMARY KEY(reportId,revision),UNIQUE(scope,logicalRequestId))",
        "CREATE TABLE report_sources(reportId TEXT NOT NULL,revision INTEGER NOT NULL,ordinal INTEGER NOT NULL,leafId TEXT NOT NULL,snapshotId TEXT NOT NULL,definitionId TEXT NOT NULL,periodKey TEXT NOT NULL,payload TEXT NOT NULL,PRIMARY KEY(reportId,revision,ordinal),UNIQUE(reportId,revision,leafId),FOREIGN KEY(reportId,revision) REFERENCES report_revisions(reportId,revision) ON DELETE CASCADE,FOREIGN KEY(snapshotId,definitionId,periodKey) REFERENCES metric_samples(snapshotId,definitionId,periodKey))",
        "CREATE INDEX report_sources_raw ON report_sources(snapshotId,definitionId,periodKey)",
        "CREATE TABLE report_claims(reportId TEXT NOT NULL,revision INTEGER NOT NULL,ordinal INTEGER NOT NULL,rowId TEXT NOT NULL,payload TEXT NOT NULL,PRIMARY KEY(reportId,revision,ordinal),UNIQUE(reportId,revision,rowId),FOREIGN KEY(reportId,revision) REFERENCES report_revisions(reportId,revision) ON DELETE CASCADE)",
        "CREATE TABLE report_claim_sources(reportId TEXT NOT NULL,revision INTEGER NOT NULL,claimOrdinal INTEGER NOT NULL,sourceOrdinal INTEGER NOT NULL,PRIMARY KEY(reportId,revision,claimOrdinal,sourceOrdinal),FOREIGN KEY(reportId,revision,claimOrdinal) REFERENCES report_claims(reportId,revision,ordinal) ON DELETE CASCADE,FOREIGN KEY(reportId,revision,sourceOrdinal) REFERENCES report_sources(reportId,revision,ordinal))"
    };
    private final SupportSQLiteDatabase db;private final Guard guard;private final References references;private final Gson gson=new Gson();
    public SqlReportStore(SupportSQLiteDatabase db,Guard guard,References references){this.db=Objects.requireNonNull(db);this.guard=Objects.requireNonNull(guard);this.references=Objects.requireNonNull(references);}
    public static void createCandidateSchema(SupportSQLiteDatabase db){for(String sql:SCHEMA)db.execSQL(sql);}
    public Ticket admit(WeeklySource source,long revision,long generation) {
        WeeklyReportEnvelope.requireTyped(source);if(revision<1||generation<0)throw new IllegalArgumentException("revision/generation");
        return transaction(db,()-> {
            var q=source.query;if(!guard.current(q.scope,q.revision))throw new Conflict();
            try(Cursor replay=db.query(new SimpleSQLiteQuery("SELECT reportId,revision,generation,connectionRevision,sourceHash,state,manifestHash FROM report_revisions WHERE scope=? AND logicalRequestId=?",new Object[]{q.scope,q.requestId}))){
                if(replay.moveToFirst()){
                    if(!q.reportId.equals(replay.getString(0))||revision!=replay.getLong(1)||q.revision!=replay.getLong(3)||!source.key().equals(replay.getString(4)))throw new Conflict();
                    // Replay identifies the existing request; it never creates a fresh AI admission.
                    return new Ticket(replay.getString(0),replay.getLong(1),replay.getLong(2),q.scope,q.revision,replay.getString(4),replay.getString(6),false);
                }
            }
            if(number(db,"SELECT COUNT(*) FROM report_revisions WHERE reportId=? AND (scope<>? OR channelId<>? OR connectionRevision<>?)",q.reportId,q.scope,q.channelId,q.revision)>0)throw new Conflict();
            if(revision!=number(db,"SELECT COALESCE(MAX(revision),0)+1 FROM report_revisions WHERE reportId=?",q.reportId))throw new Conflict();
            db.execSQL("INSERT INTO report_revisions(reportId,revision,scope,channelId,connectionRevision,logicalRequestId,sourceHash,manifestHash,generation,state,sourceJson) "
                    + "VALUES(?,?,?,?,?,?,?,?,?,'PENDING',?)",
                    new Object[]{q.reportId,revision,q.scope,q.channelId,q.revision,q.requestId,source.key(),WeeklySourceManifest.hash(source),generation,gson.toJson(source)});
            List<WeeklySource.Sample> ordered=new ArrayList<>(source.included);ordered.sort(Comparator.comparing(sample->sample.id));int ordinal=0;
            for(var sample:ordered){RawRef ref=references.resolve(sample);if(ref==null||sample.identity==null||!sample.identity.snapshotId().equals(ref.snapshotId()))throw new IllegalArgumentException("Source reference unavailable");
                db.execSQL("INSERT INTO report_sources VALUES(?,?,?,?,?,?,?,?)",new Object[]{q.reportId,revision,ordinal++,sample.id,ref.snapshotId(),ref.definitionId(),ref.periodKey(),gson.toJson(sample)});}
            return new Ticket(q.reportId,revision,generation,q.scope,q.revision,source.key(),WeeklySourceManifest.hash(source),true);
        });
    }
    public boolean complete(Ticket ticket,WeeklyReportEnvelope report) {
        WeeklyReportValidator.validate(report.validatedJson,report.source);
        if(!ticket.manifestHash().equals(WeeklySourceManifest.hash(report.source))||!ticket.sourceHash().equals(report.source.key())||!ticket.reportId().equals(report.source.query.reportId)
                ||!report.trace.logicalRequestId().equals(report.source.query.requestId))return false;
        try{return transaction(db,()-> {
            if(!guard.current(ticket.scope(),ticket.connectionRevision()))throw new Conflict();
            if(update(db,"UPDATE report_revisions SET state='COMPLETED',validatedJson=?,gatewayRequestId=? WHERE reportId=? AND revision=? AND generation=? AND scope=? AND connectionRevision=? AND sourceHash=? AND manifestHash=? AND state='PENDING' AND revision=(SELECT MAX(revision) FROM report_revisions WHERE reportId=?)",
                    report.validatedJson,report.trace.gatewayRequestId(),ticket.reportId(),ticket.revision(),ticket.generation(),ticket.scope(),ticket.connectionRevision(),ticket.sourceHash(),ticket.manifestHash(),ticket.reportId())!=1)throw new Conflict();
            JsonArray claims=JsonParser.parseString(report.validatedJson).getAsJsonObject().getAsJsonArray("claims");int ordinal=0;
            for(JsonElement claim:claims){JsonObject object=claim.getAsJsonObject();
                db.execSQL("INSERT INTO report_claims VALUES(?,?,?,?,?)",new Object[]{ticket.reportId(),ticket.revision(),ordinal,object.get("rowId").getAsString(),object.toString()});
                for(JsonElement id:object.getAsJsonArray("sourceIds")){
                    String sourceOrdinal=text(db,"SELECT ordinal FROM report_sources WHERE reportId=? AND revision=? AND leafId=?",ticket.reportId(),ticket.revision(),id.getAsString());
                    if(sourceOrdinal==null)throw new IllegalArgumentException("Missing claim source");
                    db.execSQL("INSERT INTO report_claim_sources VALUES(?,?,?,?)",new Object[]{ticket.reportId(),ticket.revision(),ordinal,Integer.parseInt(sourceOrdinal)});
                }ordinal++;
            }return true;
        });}catch(Conflict stale){return false;}
    }
    public void cancel(Ticket ticket){transaction(db,()-> {update(db,"UPDATE report_revisions SET state='CANCELLED' WHERE reportId=? AND revision=? AND generation=? AND state='PENDING'",ticket.reportId(),ticket.revision(),ticket.generation());return null;});}
    public List<WeeklyReportEnvelope> history(String scope,long connectionRevision) {
        return transaction(db,()-> {
            if(!guard.current(scope,connectionRevision))return Collections.emptyList();List<WeeklyReportEnvelope> result=new ArrayList<>();
            try(Cursor rows=db.query(new SimpleSQLiteQuery("SELECT sourceJson,validatedJson,logicalRequestId,gatewayRequestId FROM report_revisions WHERE scope=? AND connectionRevision=? AND state='COMPLETED' ORDER BY reportId,revision DESC",new Object[]{scope,connectionRevision}))){
                while(rows.moveToNext()){WeeklySource source=gson.fromJson(rows.getString(0),WeeklySource.class);
                    result.add(WeeklyReportEnvelope.map(source,new WeeklyReportEnvelope.Trace(source.query.reportId,rows.getString(2),rows.isNull(3)?null:rows.getString(3)),rows.getString(1),null));}
            }return Collections.unmodifiableList(result);
        });
    }
    public static void deleteRetiredByRawChannel(SupportSQLiteDatabase db,String channel,long revision) {
        required(channel);
        if(revision<1 || !db.inTransaction()) throw new IllegalStateException("Shared retirement transaction required");
        // A sparse report still belongs to its channel even when it has no raw references.
        db.execSQL("DELETE FROM report_revisions WHERE connectionRevision=? AND (channelId=? OR EXISTS (" +
                "SELECT 1 FROM report_sources ref JOIN snapshots s ON s.snapshotId=ref.snapshotId " +
                "WHERE ref.reportId=report_revisions.reportId AND ref.revision=report_revisions.revision " +
                "AND s.channelId=? AND s.connectionRevision=?))",new Object[]{revision,channel,channel,revision});
    }

    public void deleteRetired(String scope,long throughRevision) {
        transaction(db,()-> {update(db,"UPDATE report_revisions SET state='RETIRED' WHERE scope=? AND connectionRevision<=?",scope,throughRevision);
            db.execSQL("DELETE FROM report_revisions WHERE scope=? AND connectionRevision<=?",new Object[]{scope,throughRevision});return null;});
    }
}
