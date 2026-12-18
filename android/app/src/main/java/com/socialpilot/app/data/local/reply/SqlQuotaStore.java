package com.socialpilot.app.data.local.reply;

import android.database.Cursor;
import androidx.sqlite.db.*;
import com.socialpilot.app.domain.autoreply.QuotaProtocol;
import java.util.*;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;

/** Participates in SqlReplyStore's transaction. No separate claim or automatic transport exists. */
public final class SqlQuotaStore {
    public interface Authority { boolean permits(QuotaProtocol.Bucket bucket); }
    private final SupportSQLiteDatabase db;private final Authority authority;
    public static final String[] SCHEMA={
        "CREATE TABLE quota_buckets(namespace TEXT NOT NULL,platform TEXT NOT NULL,accountType TEXT NOT NULL,accountId TEXT NOT NULL,localDate TEXT NOT NULL,zoneId TEXT NOT NULL,used INTEGER NOT NULL DEFAULT 0 CHECK(used>=0),reserved INTEGER NOT NULL DEFAULT 0 CHECK(reserved>=0),PRIMARY KEY(namespace,platform,accountType,accountId,localDate,zoneId))",
        "CREATE TABLE quota_reservations(attemptId TEXT NOT NULL PRIMARY KEY,namespace TEXT NOT NULL,platform TEXT NOT NULL,accountType TEXT NOT NULL,accountId TEXT NOT NULL,localDate TEXT NOT NULL,zoneId TEXT NOT NULL,state TEXT NOT NULL CHECK(state IN ('RESERVED','USED','RELEASED','UNKNOWN')),FOREIGN KEY(attemptId) REFERENCES reply_attempts(attemptId),FOREIGN KEY(namespace,platform,accountType,accountId,localDate,zoneId) REFERENCES quota_buckets(namespace,platform,accountType,accountId,localDate,zoneId))"
    };
    private static final String WHERE="namespace=? AND platform=? AND accountType=? AND accountId=? AND localDate=? AND zoneId=?";
    public SqlQuotaStore(SupportSQLiteDatabase db,Authority authority){this.db=Objects.requireNonNull(db);this.authority=Objects.requireNonNull(authority);}
    public boolean usesDatabase(SupportSQLiteDatabase connection){return connection==db;}
    public static void createCandidateSchema(SupportSQLiteDatabase db){for(String sql:SCHEMA)db.execSQL(sql);}
    public SqlReplyStore.Reservation reservation(QuotaProtocol.Bucket bucket,int limit) {
        Objects.requireNonNull(bucket);
        return (connection,attemptId)-> {
            if(connection!=db||!db.inTransaction())throw new IllegalStateException("Shared claim transaction required");
            if(limit<0||limit>10||!authority.permits(bucket))return false;
            Object[] key=key(bucket);
            db.execSQL("INSERT OR IGNORE INTO quota_buckets(namespace,platform,accountType,accountId,localDate,zoneId) VALUES(?,?,?,?,?,?)",key);
            Object[] args=append(new Object[]{limit,limit},key);
            if(update(db,"UPDATE quota_buckets SET reserved=reserved+1 WHERE used<? AND reserved<?-used AND "+WHERE,args)!=1)return false;
            db.execSQL("INSERT INTO quota_reservations VALUES(?,?,?,?,?,?,?,'RESERVED')",append(new Object[]{required(attemptId)},key));
            return true;
        };
    }
    public boolean settle(String attemptId,QuotaProtocol.Outcome outcome,boolean authoritativeUndispatchedProof) {
        return transaction(db,()-> {
            Object[] key;QuotaProtocol.Reservation current;
            try(Cursor row=db.query(new SimpleSQLiteQuery("SELECT namespace,platform,accountType,accountId,localDate,zoneId,state FROM quota_reservations WHERE attemptId=?",new Object[]{attemptId}))){
                if(!row.moveToFirst())return false;key=new Object[6];for(int i=0;i<6;i++)key[i]=row.getString(i);current=QuotaProtocol.Reservation.valueOf(row.getString(6));
            }
            // A release proof must also be consistent with the persisted dispatch state.
            String claimState=text(db,"SELECT state FROM reply_attempts WHERE attemptId=?",attemptId);
            boolean neverDispatched=authoritativeUndispatchedProof&&"REVOKED".equals(claimState);
            if(outcome==QuotaProtocol.Outcome.SUCCESS&&!"SUCCESS".equals(claimState))return false;
            var plan=QuotaProtocol.settle(current,outcome,neverDispatched);if(plan==null)return false;
            if(update(db,"UPDATE quota_reservations SET state=? WHERE attemptId=? AND state=?",plan.replacement().name(),attemptId,plan.expected().name())!=1)throw new Conflict();
            if(update(db,"UPDATE quota_buckets SET reserved=reserved+?,used=used+? WHERE reserved>=? AND "+WHERE,
                    append(new Object[]{plan.reservedDelta(),plan.usedDelta(),-plan.reservedDelta()},key))!=1)throw new Conflict();
            return true;
        });
    }
    /** Unknown outcomes keep reserved counts; neither restart nor disconnect releases quota. */
    public int recoverUnknown(){return transaction(db,()->update(db,"UPDATE quota_reservations SET state='UNKNOWN' WHERE state='RESERVED' AND attemptId IN (SELECT attemptId FROM reply_attempts WHERE state='UNKNOWN')"));}
    public boolean matchesReservation(String attemptId,QuotaProtocol.Bucket bucket){return authority.permits(bucket)&&number(db,"SELECT COUNT(*) FROM quota_reservations WHERE attemptId=? AND state='RESERVED' AND "+WHERE,append(new Object[]{attemptId},key(bucket)))==1;}
    public long held(QuotaProtocol.Bucket bucket){return number(db,"SELECT reserved FROM quota_buckets WHERE "+WHERE,key(bucket));}
    private static Object[] key(QuotaProtocol.Bucket b){var o=b.owner();return new Object[]{o.namespace(),o.platform().name(),o.accountType().name(),o.canonicalAccountId(),b.localDate(),o.zoneId()};}
    private static Object[] append(Object[] prefix,Object[] suffix){Object[] args=Arrays.copyOf(prefix,prefix.length+suffix.length);System.arraycopy(suffix,0,args,prefix.length,suffix.length);return args;}
}
