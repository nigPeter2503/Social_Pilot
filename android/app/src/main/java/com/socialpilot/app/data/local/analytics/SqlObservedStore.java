package com.socialpilot.app.data.local.analytics;

import android.content.ContentValues;
import android.database.Cursor;
import androidx.sqlite.db.*;
import com.google.gson.Gson;
import com.socialpilot.app.data.local.feature.FeatureSql;
import java.util.*;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;

/** Observed M2 transaction adapter on the caller's connection; not registered in production Room. */
public final class SqlObservedStore {
    public record Scope(String source,String platform,String accountType,String accountId,String channelId,long revision,
                        String grantDigest,String apiVersion,String localPostId,String nativePostId,String contractVersion) {
        public Scope { for(String value:new String[]{source,platform,accountType,accountId,channelId,grantDigest,apiVersion,localPostId,nativePostId,contractVersion})required(value);
            if(revision<1||!source.equals("API_THAT")&&!source.equals("MO_PHONG"))throw new IllegalArgumentException("scope"); }
        public String key(){return new Gson().toJson(Arrays.asList(source,platform,accountType,accountId,channelId,revision,grantDigest,apiVersion,localPostId,nativePostId,contractVersion));}
    }
    public record Ticket(String attemptId,Scope scope,long generation,long order) {}
    public record Metric(String definition,int version,String unit,String value,String nullReason,String status,
                         Long start,Long end,List<ContentValues> inputs) {
        public Metric { required(definition);required(unit);required(status);if(version<1)throw new IllegalArgumentException("version");
            List<ContentValues> copied=new ArrayList<>();for(ContentValues row:inputs)copied.add(new ContentValues(row));inputs=Collections.unmodifiableList(copied); }
    }
    public record Read(String attemptId,long order,String value,String nullReason,String status,long completedAt,boolean stale) {}
    public record Key(String definition,int version,String unit) {public Key{required(definition);required(unit);if(version<1)throw new IllegalArgumentException("version");}}
    public record StoredMetric(Read reading,Long start,Long end,List<Map<String,Object>> inputs) {}
    public record Pair(StoredMetric latest,StoredMetric lastGood) {}
    public record Bundle(String attemptId,long order,String state,String error,Map<Key,Pair> metrics) {}
    public interface Authority { boolean current(Scope scope); }
    private final SupportSQLiteDatabase db;private final Authority authority;
    public SqlObservedStore(SupportSQLiteDatabase db,Authority authority){this.db=Objects.requireNonNull(db);this.authority=Objects.requireNonNull(authority);}
    public Ticket admit(String id,Scope scope,long generation,long startedAt) {
        required(id);if(generation<0||startedAt<0)throw new IllegalArgumentException("time/generation");
        return transaction(db,()-> {
            if(!authority.current(scope))throw new Conflict();
            try(Cursor replay=db.query(new SimpleSQLiteQuery("SELECT scopeKey,generation,attemptOrder FROM observed_attempts WHERE attemptId=?",new Object[]{id}))){
                if(replay.moveToFirst()){if(!scope.key().equals(replay.getString(0)))throw new Conflict();return new Ticket(id,scope,replay.getLong(1),replay.getLong(2));}
            }
            long previous=number(db,"SELECT COALESCE(MAX(attemptOrder),0) FROM observed_attempts WHERE scopeKey=?",scope.key());if(previous==Long.MAX_VALUE)throw new Conflict();long order=previous+1;
            db.execSQL("INSERT INTO observed_attempts(attemptId,scopeKey,source,platform,accountType,accountId,channelId,connectionRevision,grantDigest,providerApiVersion,localPostId,nativePostId,contractVersion,generation,attemptOrder,startedAt,state) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,'PENDING')",
                    new Object[]{id,scope.key(),scope.source(),scope.platform(),scope.accountType(),scope.accountId(),scope.channelId(),scope.revision(),scope.grantDigest(),scope.apiVersion(),scope.localPostId(),scope.nativePostId(),scope.contractVersion(),generation,order,startedAt});
            return new Ticket(id,scope,generation,order);
        });
    }
    public boolean complete(Ticket ticket,List<Metric> metrics,long completedAt,String aggregateState) {
        try{return transaction(db,()-> {
            Scope scope=ticket.scope();if(!authority.current(scope))throw new Conflict();
            if(update(db,"UPDATE observed_attempts SET state='COMPLETED',completedAt=?,aggregateState=? WHERE attemptId=? AND scopeKey=? AND generation=? AND attemptOrder=? AND state='PENDING' AND startedAt<=? AND attemptOrder=(SELECT MAX(attemptOrder) FROM observed_attempts WHERE scopeKey=?)",
                    completedAt,required(aggregateState),ticket.attemptId(),scope.key(),ticket.generation(),ticket.order(),completedAt,scope.key())!=1)throw new Conflict();
            for(Metric metric:metrics){
                if(metric.status().equals("AVAILABLE")&&metric.inputs().isEmpty())throw new IllegalArgumentException("Available metric without refs");
                db.execSQL("INSERT INTO observed_metrics VALUES(?,?,?,?,?,?,?,?,?)",new Object[]{ticket.attemptId(),metric.definition(),metric.version(),metric.unit(),metric.value(),metric.nullReason(),metric.status(),metric.start(),metric.end()});
                int ordinal=0;for(ContentValues original:metric.inputs()) {
                    ContentValues row=new ContentValues(original);
                    if(!scope.channelId().equals(row.getAsString("rawChannelId"))||!scope.source().equals(row.getAsString("source")))throw new IllegalArgumentException("Input scope mismatch");
                    if(number(db,"SELECT COUNT(*) FROM metric_collection_attempts WHERE source=? AND channelId=? AND subjectType=? AND subjectId=? AND collectionId=? AND attemptId=? AND connectionRevision=?",
                            row.getAsString("source"),row.getAsString("rawChannelId"),row.getAsString("subjectType"),row.getAsString("subjectId"),row.getAsString("collectionId"),row.getAsString("sourceAttemptId"),scope.revision())!=1)throw new IllegalArgumentException("Raw collection revision mismatch");
                    row.put("attemptId",ticket.attemptId());row.put("definitionId",metric.definition());row.put("definitionVersion",metric.version());row.put("ordinal",ordinal++);
                    db.insert("observed_inputs",android.database.sqlite.SQLiteDatabase.CONFLICT_ABORT,row);
                }
            }return true;
        });}catch(Conflict stale){return false;}
    }
    /** Called only for an epoch known to belong to a dead process. Does not schedule collection. */
    public int interruptGeneration(long deadGeneration){return transaction(db,()->update(db,"UPDATE observed_attempts SET state='INTERRUPTED',errorCode='PROCESS_INTERRUPTED' WHERE state='PENDING' AND generation=?",deadGeneration));}
    public Read latest(Scope scope,String definition,int version,String unit){return read(scope,definition,version,unit,false);}
    public Read lastGood(Scope scope,String definition,int version,String unit){return read(scope,definition,version,unit,true);}
    private Read read(Scope scope,String definition,int version,String unit,boolean good) {
        return transaction(db,()-> {
            if(!authority.current(scope))return null;long latest=number(db,"SELECT COALESCE(MAX(attemptOrder),0) FROM observed_attempts WHERE scopeKey=?",scope.key());
            String predicate=good?" AND m.leafStatus='AVAILABLE' AND EXISTS(SELECT 1 FROM observed_inputs i WHERE i.attemptId=m.attemptId AND i.definitionId=m.definitionId AND i.definitionVersion=m.definitionVersion)":" AND a.attemptOrder=?";
            Object[] args=good?new Object[]{scope.key(),definition,version,unit}:new Object[]{scope.key(),definition,version,unit,latest};
            try(Cursor row=db.query(new SimpleSQLiteQuery("SELECT a.attemptId,a.attemptOrder,m.valueText,m.nullReason,m.leafStatus,a.completedAt FROM observed_attempts a JOIN observed_metrics m ON a.attemptId=m.attemptId WHERE a.scopeKey=? AND m.definitionId=? AND m.definitionVersion=? AND m.unit=? AND a.state='COMPLETED'"+predicate+" ORDER BY a.attemptOrder DESC LIMIT 1",args))){
                return row.moveToFirst()?new Read(row.getString(0),row.getLong(1),row.isNull(2)?null:row.getString(2),row.isNull(3)?null:row.getString(3),row.getString(4),row.getLong(5),row.getLong(1)!=latest):null;
            }
        });
    }
    /** A single SQLite snapshot for all requested metrics, including absent/failed latest leaves. */
    public Bundle bundle(Scope scope,List<Key> keys){return transaction(db,()->{
        if(!authority.current(scope))return null;String attempt=null,state=null,error=null;long order=0;
        try(Cursor row=db.query(new SimpleSQLiteQuery("SELECT attemptId,attemptOrder,state,errorCode FROM observed_attempts WHERE scopeKey=? ORDER BY attemptOrder DESC LIMIT 1",new Object[]{scope.key()}))){if(row.moveToFirst()){attempt=row.getString(0);order=row.getLong(1);state=row.getString(2);error=row.isNull(3)?null:row.getString(3);}}
        Map<Key,Pair> values=new LinkedHashMap<>();for(Key key:keys){if(values.containsKey(key))throw new IllegalArgumentException("duplicate metric");values.put(key,new Pair(detail(read(scope,key.definition(),key.version(),key.unit(),false),key),detail(read(scope,key.definition(),key.version(),key.unit(),true),key)));}
        return authority.current(scope)?new Bundle(attempt,order,state,error,Collections.unmodifiableMap(values)):null;
    });}
    private StoredMetric detail(Read reading,Key key){if(reading==null)return null;
        Long start=null,end=null;try(Cursor row=db.query(new SimpleSQLiteQuery("SELECT windowStart,windowEnd FROM observed_metrics WHERE attemptId=? AND definitionId=? AND definitionVersion=? AND unit=?",new Object[]{reading.attemptId(),key.definition(),key.version(),key.unit()}))){if(row.moveToFirst()){start=row.isNull(0)?null:row.getLong(0);end=row.isNull(1)?null:row.getLong(1);}}
        List<Map<String,Object>> inputs=new ArrayList<>();try(Cursor row=db.query(new SimpleSQLiteQuery("SELECT * FROM observed_inputs WHERE attemptId=? AND definitionId=? AND definitionVersion=? ORDER BY ordinal",new Object[]{reading.attemptId(),key.definition(),key.version()}))){while(row.moveToNext()){ContentValues fields=new ContentValues();android.database.DatabaseUtils.cursorRowToContentValues(row,fields);Map<String,Object> values=new LinkedHashMap<>();for(var entry:fields.valueSet())values.put(entry.getKey(),entry.getValue());inputs.add(Collections.unmodifiableMap(values));}}
        return new StoredMetric(reading,start,end,Collections.unmodifiableList(inputs));
    }
    public void deleteRetired(String channel,long throughRevision){transaction(db,()-> {
        update(db,"UPDATE observed_attempts SET state='RETIRED' WHERE channelId=? AND connectionRevision<=?",channel,throughRevision);
        db.execSQL("DELETE FROM observed_attempts WHERE channelId=? AND connectionRevision<=?",new Object[]{channel,throughRevision});return null;
    });}
}
