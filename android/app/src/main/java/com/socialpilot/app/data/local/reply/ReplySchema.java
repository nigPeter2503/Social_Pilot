package com.socialpilot.app.data.local.reply;

import androidx.sqlite.db.SupportSQLiteDatabase;

/** Production v12 registration using the existing SQL stores' canonical DDL. */
public final class ReplySchema {
    private ReplySchema() {}

    public static void migrate11To12(SupportSQLiteDatabase db) {
        db.execSQL("CREATE TABLE trusted_utc(id INTEGER NOT NULL PRIMARY KEY,utcMs INTEGER NOT NULL,"
                + "elapsedRealtimeMs INTEGER NOT NULL,rttMs INTEGER NOT NULL,bootCount INTEGER)");
        for (String sql : SqlReplyStore.SCHEMA) db.execSQL(sql);
        for (String sql : SqlQuotaStore.SCHEMA) db.execSQL(sql);
        db.execSQL(SqlAutoReplyConfig.SCHEMA);
        db.execSQL(SqlAutoReplyAdmission.SCHEMA);
        db.execSQL(ReplyBinding.MARKERS);
        db.execSQL("CREATE TABLE reply_cleanup_pending(channelId TEXT NOT NULL,throughRevision INTEGER NOT NULL,"
                + "firstDisconnectUtcMs INTEGER,phase TEXT NOT NULL,PRIMARY KEY(channelId,throughRevision))");
        db.execSQL("CREATE TABLE reply_cleanup_attempts(channelId TEXT NOT NULL,throughRevision INTEGER NOT NULL,"
                + "attemptId TEXT NOT NULL,actionKey TEXT NOT NULL,PRIMARY KEY(channelId,throughRevision,attemptId),"
                + "FOREIGN KEY(channelId,throughRevision) REFERENCES reply_cleanup_pending(channelId,throughRevision) ON DELETE CASCADE)");
        index(db,"reply_attempts","draftId,approvedVersion",true);
        index(db,"reply_attempts","actionKey,attemptId",true);
        index(db,"reply_attempt_payload","draftId,approvedVersion",false);
        index(db,"reply_claims","targetKey",true);
        index(db,"reply_claims","actionKey,currentAttemptId",false);
        index(db,"reply_receipts","draftId",false);
        index(db,"quota_reservations","namespace,platform,accountType,accountId,localDate,zoneId",false);
        installConstraints(db);
    }

    private static void index(SupportSQLiteDatabase db,String table,String columns,boolean unique) {
        db.execSQL("CREATE " + (unique ? "UNIQUE " : "") + "INDEX index_" + table + "_"
                + columns.replace(',','_') + " ON " + table + "(" + columns + ")");
    }

    /** Room annotations cannot express CHECK. Apply equivalent INSERT/UPDATE guards to
     * both fresh Room creation and upgrades, in addition to the original store DDL checks. */
    public static void installConstraints(SupportSQLiteDatabase db) {
        guard(db,"trusted_utc","NEW.id<>1 OR NEW.utcMs<0 OR NEW.elapsedRealtimeMs<0 OR NEW.rttMs<0 OR NEW.bootCount<0");
        String replyState="NEW.state NOT IN ('RESERVED','DISPATCHING','REVOKED','UNKNOWN','SUCCESS')";
        guard(db,"reply_attempts",replyState);
        guard(db,"reply_claims",replyState+" OR NEW.casVersion<=0");
        guard(db,"quota_reservations","NEW.state NOT IN ('RESERVED','USED','RELEASED','UNKNOWN')");
        guard(db,"quota_buckets","NEW.used<0 OR NEW.reserved<0");
        guard(db,"retired_reply_markers","NEW.state NOT IN ('REVOKED','UNKNOWN','SUCCESS') OR NEW.disconnectedAtMs<0");
        guard(db,"reply_cleanup_pending","NEW.throughRevision<0 OR NEW.firstDisconnectUtcMs<0 OR "
                + "NEW.phase NOT IN ('INVALIDATED','CONTENT_PENDING','TTL_PENDING','RECONCILE_REQUIRED')");
    }

    private static void guard(SupportSQLiteDatabase db,String table,String invalid) {
        for (String event : new String[]{"INSERT","UPDATE"}) {
            db.execSQL("CREATE TRIGGER IF NOT EXISTS guard_"+table+"_"+event+" BEFORE "+event+" ON "+table
                    +" WHEN "+invalid+" BEGIN SELECT RAISE(ABORT,'Invalid reply state'); END");
        }
    }
}
