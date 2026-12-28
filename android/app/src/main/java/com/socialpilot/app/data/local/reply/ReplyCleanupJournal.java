package com.socialpilot.app.data.local.reply;

import androidx.sqlite.db.SupportSQLiteDatabase;
import com.socialpilot.app.data.remote.social.BackendReplyClock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Objects;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;

/** Durable private cleanup. Absence of this journal/marker is never resend authority. */
public final class ReplyCleanupJournal {
    private final SupportSQLiteDatabase db;
    private final ReplyStores stores;
    private final SqlAutoReplyAdmission gate;

    public ReplyCleanupJournal(SupportSQLiteDatabase db, ReplyStores stores, SqlAutoReplyAdmission gate) {
        this.db=Objects.requireNonNull(db);
        this.stores=Objects.requireNonNull(stores);
        this.gate=gate;
        if (!stores.replies.usesDatabase(db)||!stores.quota.usesDatabase(db)
                ||gate!=null&&(!gate.usesDatabase(db)||gate.scopeLock()!=stores.binding.scopeLock))
            throw new IllegalArgumentException("One shared database and scope lock required");
    }

    public Object authorityLock() { return stores.binding.scopeLock; }

    /** originalUtc is the trusted instant of the original event, never device wall time.
     * A missing instant stays missing, even if a retry/reconnect supplies a later one. */
    public void retire(String channel,long throughRevision,Instant originalUtc) {
        required(channel);
        if (throughRevision<0||originalUtc!=null&&originalUtc.toEpochMilli()<0)
            throw new IllegalArgumentException("Invalid retirement");
        stores.binding.atomic(()->{
            db.execSQL("INSERT OR IGNORE INTO reply_cleanup_pending VALUES(?,?,?,'INVALIDATED')",
                    new Object[]{channel,throughRevision,originalUtc==null?null:originalUtc.toEpochMilli()});
            db.execSQL("INSERT OR IGNORE INTO reply_cleanup_attempts "
                    +"SELECT ?,?,a.attemptId,a.actionKey FROM reply_attempts a JOIN reply_drafts d ON d.draftId=a.draftId "
                    +"WHERE d.channelId=? AND d.connectionRevision<=?",
                    new Object[]{channel,throughRevision,channel,throughRevision});
            Long first=firstDisconnect(channel,throughRevision);
            stores.retire(channel,throughRevision,first==null?null:Instant.ofEpochMilli(first),gate);
            // Privacy deletion is independent of clock availability. The journal keeps minimum
            // keyed linkage and explicitly blocks TTL cleanup when the first instant is unknown.
            if (gate==null) {
                db.execSQL("DELETE FROM auto_reply_attempts WHERE channelId=? AND connectionRevision<=?",new Object[]{channel,throughRevision});
                db.execSQL("DELETE FROM auto_reply_configs WHERE channelId=? AND connectionRevision<=?",new Object[]{channel,throughRevision});
                stores.replies.deleteRetired(channel,throughRevision);
            } else gate.deleteRetired(channel,throughRevision);
            db.execSQL("UPDATE reply_attempts SET approvedHash=NULL WHERE attemptId IN "
                    +"(SELECT attemptId FROM reply_cleanup_attempts WHERE channelId=? AND throughRevision=?)",
                    new Object[]{channel,throughRevision});
            db.execSQL("UPDATE reply_cleanup_pending SET phase=? WHERE channelId=? AND throughRevision=?",
                    new Object[]{first==null?"RECONCILE_REQUIRED":"TTL_PENDING",channel,throughRevision});
        });
    }

    private record Pending(String channel,long revision,Long first) {}

    /** Startup retry only reuses the recorded event. It neither obtains time nor sends requests. */
    public void recoverPrivateCleanup() {
        stores.binding.atomic(()->{
            for (var pending : pending()) retire(pending.channel(),pending.revision(),
                    pending.first()==null?null:Instant.ofEpochMilli(pending.first()));
        });
    }

    private ArrayList<Pending> pending() {
        var result=new ArrayList<Pending>();
        try (var rows=db.query("SELECT channelId,throughRevision,firstDisconnectUtcMs FROM reply_cleanup_pending")) {
            while(rows.moveToNext()) result.add(new Pending(rows.getString(0),rows.getLong(1),rows.isNull(2)?null:rows.getLong(2)));
        }
        return result;
    }

    public Long firstDisconnect(String channel,long revision) {
        try(var row=db.query("SELECT firstDisconnectUtcMs FROM reply_cleanup_pending WHERE channelId=? AND throughRevision=?",
                new Object[]{channel,revision})) {
            if(!row.moveToFirst()) throw new IllegalStateException("Retirement not journaled");
            return row.isNull(0)?null:row.getLong(0);
        }
    }

    /** This is a negative guard only. False does not establish provider history or permission. */
    public boolean hasPending(String channel) {
        synchronized(stores.binding.scopeLock) {
            return number(db,"SELECT COUNT(*) FROM reply_cleanup_pending WHERE channelId=?",channel)>0;
        }
    }

    /** Caller supplies a fresh VERIFIED result from the shared durable clock, after its continuity/
     * reconciliation policy and durable high-water commit. Bare timestamps are not time authority.
     * Purge deletes linkage, never settles/refunds quota or authorizes a later send. */
    public int purge(BackendReplyClock.Result proof,Instant previousTrusted) {
        Instant now=proof==null?null:proof.utc();
        if(now==null||previousTrusted==null||now.isBefore(previousTrusted)||previousTrusted.isBefore(Instant.EPOCH))
            throw new IllegalStateException("Trusted monotonic UTC required");
        long cutoff=now.minusSeconds(30L*86400).toEpochMilli();
        int[] completed={0};
        stores.binding.atomic(()->{
            // Waiting for the scope/Room lock must not turn an expired result into purge authority.
            if(!now.equals(proof.utc())) throw new IllegalStateException("Fresh trusted UTC required");
            for(var pending:pending()) {
                if(pending.first()==null||pending.first()>cutoff) continue;
                // A crash may have left an INVALIDATED journal before the first capture.
                retire(pending.channel(),pending.revision(),Instant.ofEpochMilli(pending.first()));
                var actions=new ArrayList<String>();
                var attempts=new ArrayList<String>();
                try(var rows=db.query("SELECT attemptId,actionKey FROM reply_cleanup_attempts WHERE channelId=? AND throughRevision=?",
                        new Object[]{pending.channel(),pending.revision()})) {
                    while(rows.moveToNext()){attempts.add(rows.getString(0));actions.add(rows.getString(1));}
                }
                for(String attempt:attempts) {
                    for(String table:new String[]{"auto_reply_attempts","reply_receipts","reply_attempt_payload","quota_reservations"})
                        db.execSQL("DELETE FROM "+table+" WHERE attemptId=?",new Object[]{attempt});
                    db.execSQL("DELETE FROM reply_claims WHERE currentAttemptId=?",new Object[]{attempt});
                    db.execSQL("DELETE FROM reply_attempts WHERE attemptId=?",new Object[]{attempt});
                }
                for(String action:actions) db.execSQL("DELETE FROM retired_reply_markers WHERE actionKey=? "
                        +"AND NOT EXISTS(SELECT 1 FROM reply_claims WHERE actionKey=?)",new Object[]{action,action});
                db.execSQL("DELETE FROM reply_cleanup_pending WHERE channelId=? AND throughRevision=?",
                        new Object[]{pending.channel(),pending.revision()});
                completed[0]++;
            }
            String today=now.atZone(ZoneId.of(ReplyBinding.ZONE)).toLocalDate().toString();
            db.execSQL("DELETE FROM quota_buckets WHERE zoneId=? AND localDate<? AND NOT EXISTS("
                    +"SELECT 1 FROM quota_reservations r WHERE r.namespace=quota_buckets.namespace "
                    +"AND r.platform=quota_buckets.platform AND r.accountType=quota_buckets.accountType "
                    +"AND r.accountId=quota_buckets.accountId AND r.localDate=quota_buckets.localDate AND r.zoneId=quota_buckets.zoneId)",
                    new Object[]{ReplyBinding.ZONE,today});
        });
        return completed[0];
    }
}
