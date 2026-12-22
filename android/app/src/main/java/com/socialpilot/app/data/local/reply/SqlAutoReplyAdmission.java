package com.socialpilot.app.data.local.reply;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.google.gson.Gson;
import com.socialpilot.app.domain.autoreply.*;
import com.socialpilot.app.domain.commentai.ReplyDispatchFence;
import java.util.Objects;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;

/** Atomic policy+claim+quota admission and final dispatch fence; no transport or live enablement. */
public final class SqlAutoReplyAdmission {
    public record Fresh(AutoReplyPolicy.Input input,QuotaProtocol.Bucket bucket) {}
    public interface Context { Fresh resolve(AutoReplyPolicy.Config config); }
    public static final String SCHEMA="CREATE TABLE auto_reply_attempts(attemptId TEXT NOT NULL PRIMARY KEY,channelId TEXT NOT NULL,connectionRevision INTEGER NOT NULL,configVersion INTEGER NOT NULL,decisionJson TEXT NOT NULL,FOREIGN KEY(attemptId) REFERENCES reply_attempts(attemptId))";
    private final SupportSQLiteDatabase db;private final SqlAutoReplyConfig configs;private final SqlQuotaStore quota;
    private final Context contexts;private final SqlReplyStore replies;private final AutoReplyPolicy policy=new AutoReplyPolicy();private final Gson gson=new Gson();
    private final Object scopeLock;
    public SqlAutoReplyAdmission(SupportSQLiteDatabase db,SqlAutoReplyConfig configs,SqlQuotaStore quota,Context contexts,SqlReplyStore replies,Object scopeLock){this.db=Objects.requireNonNull(db);this.configs=Objects.requireNonNull(configs);this.quota=Objects.requireNonNull(quota);this.contexts=Objects.requireNonNull(contexts);this.replies=Objects.requireNonNull(replies);this.scopeLock=Objects.requireNonNull(scopeLock);if(!configs.usesDatabase(db)||!replies.usesDatabase(db)||!quota.usesDatabase(db)||configs.scopeLock()!=scopeLock)throw new IllegalArgumentException("One shared SQLite connection and policy lock required");}
    public Object scopeLock(){return scopeLock;}
    public boolean usesDatabase(SupportSQLiteDatabase connection){return connection==db;}
    public static void createCandidateSchema(SupportSQLiteDatabase db){db.execSQL(SCHEMA);}
    public SqlReplyStore.Reservation reservation(String channel,long revision,AutoReplyPolicy.Decision proposed){return (connection,attempt)-> {
        if(connection!=db||!db.inTransaction())throw new IllegalStateException("Shared claim transaction required");
        String approvedContext=text(db,"SELECT a.contextJson FROM reply_attempt_payload p JOIN reply_approvals a ON p.draftId=a.draftId AND p.approvedVersion=a.approvedVersion WHERE p.attemptId=?",attempt);
        String exact=text(db,"SELECT a.exactText FROM reply_attempt_payload p JOIN reply_approvals a ON p.draftId=a.draftId AND p.approvedVersion=a.approvedVersion WHERE p.attemptId=?",attempt);
        if(proposed==null||approvedContext==null||!proposed.contextKey.equals(gson.fromJson(approvedContext,com.socialpilot.app.domain.commentai.CommentContext.class).key())||!proposed.content.equals(exact))return false;
        AutoReplyPolicy.Config config=configs.read(channel,revision);Fresh fresh=config==null?null:contexts.resolve(config);
        if(fresh==null||fresh.input()==null||fresh.bucket()==null||!config.zoneId.equals(fresh.bucket().owner().zoneId())||!policy.stillEligible(proposed,config,fresh.input()))return false;
        if(!quota.reservation(fresh.bucket(),config.dailyLimit).reserve(connection,attempt))return false;
        db.execSQL("INSERT INTO auto_reply_attempts VALUES(?,?,?,?,?)",new Object[]{attempt,channel,revision,config.version,gson.toJson(proposed)});return true;
    };}
    public SqlReplyStore.Ticket beginDispatch(SqlReplyStore.Ticket ticket){return transaction(db,()-> {
        String row=text(db,"SELECT decisionJson FROM auto_reply_attempts WHERE attemptId=?",ticket.attemptId());if(row==null)return null;
        String channel=text(db,"SELECT channelId FROM auto_reply_attempts WHERE attemptId=?",ticket.attemptId());
        long revision=number(db,"SELECT connectionRevision FROM auto_reply_attempts WHERE attemptId=?",ticket.attemptId());
        var config=configs.read(channel,revision);var fresh=config==null?null:contexts.resolve(config);
        if(fresh==null||fresh.bucket()==null||!quota.matchesReservation(ticket.attemptId(),fresh.bucket())||!policy.stillEligible(gson.fromJson(row,AutoReplyPolicy.Decision.class),config,fresh.input()))return null;
        return replies.transition(ticket,ReplyDispatchFence.Event.DISPATCH);
    });}
    /** Delete policy/context payload; quota holds and keyed claim metadata remain. */
    public void deleteRetired(String channel,long revision){synchronized(scopeLock){transaction(db,()-> {db.execSQL("DELETE FROM auto_reply_attempts WHERE channelId=? AND connectionRevision<=?",new Object[]{channel,revision});configs.deleteRetired(channel,revision);replies.deleteRetired(channel,revision);return null;});}}
}
