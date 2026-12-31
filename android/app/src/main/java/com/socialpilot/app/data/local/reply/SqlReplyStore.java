package com.socialpilot.app.data.local.reply;

import android.database.Cursor;
import androidx.sqlite.db.*;
import com.google.gson.Gson;
import com.socialpilot.app.domain.commentai.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;

/** Shared manual/auto claim adapter. Retained markers contain keyed identities, never raw action tuples. */
public final class SqlReplyStore {
    public record ProtectedIdentity(String actionKey,String targetKey) {
        public ProtectedIdentity { required(actionKey);required(targetKey); }
    }
    public interface Protector { ProtectedIdentity protect(ReplyActionIdentity identity); }
    /** DAO-only on this SQLite connection; never acquire ChannelRepository or perform IO here. */
    public interface Authority { boolean permits(CommentContext context); }
    /** Participant uses THIS database transaction; false aborts draft/claim/attempt/quota together. */
    public interface Reservation { boolean reserve(SupportSQLiteDatabase database,String attemptId); }
    public record Ticket(String actionKey,String attemptId,long generation,long revision,String approvedHash,long casVersion) {}
    public static final String[] SCHEMA={
        "CREATE TABLE reply_receipts(attemptId TEXT NOT NULL PRIMARY KEY,draftId TEXT NOT NULL,replyId TEXT NOT NULL,verification TEXT NOT NULL,FOREIGN KEY(draftId) REFERENCES reply_drafts(draftId) ON DELETE CASCADE)",
        "CREATE TABLE reply_drafts(draftId TEXT NOT NULL PRIMARY KEY,channelId TEXT NOT NULL,connectionRevision INTEGER NOT NULL,contextJson TEXT NOT NULL,contentRevision INTEGER NOT NULL,generation INTEGER NOT NULL,text TEXT NOT NULL)",
        "CREATE TABLE reply_approvals(draftId TEXT NOT NULL,approvedVersion INTEGER NOT NULL,generation INTEGER NOT NULL,exactText TEXT NOT NULL,approvedHash TEXT NOT NULL,contextJson TEXT NOT NULL,PRIMARY KEY(draftId,approvedVersion),FOREIGN KEY(draftId) REFERENCES reply_drafts(draftId) ON DELETE CASCADE)",
        "CREATE TABLE reply_attempts(attemptId TEXT NOT NULL PRIMARY KEY,actionKey TEXT NOT NULL,targetKey TEXT NOT NULL,draftId TEXT NOT NULL,approvedVersion INTEGER NOT NULL,generation INTEGER NOT NULL,connectionRevision INTEGER NOT NULL,approvedHash TEXT,state TEXT NOT NULL CHECK(state IN ('RESERVED','DISPATCHING','REVOKED','UNKNOWN','SUCCESS')),UNIQUE(draftId,approvedVersion),UNIQUE(actionKey,attemptId))",
        "CREATE TABLE reply_attempt_payload(attemptId TEXT NOT NULL PRIMARY KEY,draftId TEXT NOT NULL,approvedVersion INTEGER NOT NULL,FOREIGN KEY(attemptId) REFERENCES reply_attempts(attemptId),FOREIGN KEY(draftId,approvedVersion) REFERENCES reply_approvals(draftId,approvedVersion) ON DELETE CASCADE)",
        "CREATE TABLE reply_claims(actionKey TEXT NOT NULL PRIMARY KEY,targetKey TEXT NOT NULL UNIQUE,currentAttemptId TEXT NOT NULL,casVersion INTEGER NOT NULL CHECK(casVersion>0),state TEXT NOT NULL CHECK(state IN ('RESERVED','DISPATCHING','REVOKED','UNKNOWN','SUCCESS')),FOREIGN KEY(actionKey,currentAttemptId) REFERENCES reply_attempts(actionKey,attemptId))"
    };
    private final SupportSQLiteDatabase db;private final Authority authority;private final Protector protector;private final Gson gson=new Gson();
    public SqlReplyStore(SupportSQLiteDatabase db,Authority authority,Protector protector){this.db=Objects.requireNonNull(db);this.authority=Objects.requireNonNull(authority);this.protector=Objects.requireNonNull(protector);}
    public static void createCandidateSchema(SupportSQLiteDatabase db){for(String sql:SCHEMA)db.execSQL(sql);}
    public boolean saveDraft(String id,CommentContext context,long expected,long generation,String text) {
        required(id);Objects.requireNonNull(text);if(expected<0||expected==Long.MAX_VALUE||generation<0)throw new IllegalArgumentException("revision");
        try{return transaction(db,()-> {
            if(!authority.permits(context))throw new Conflict();String payload=gson.toJson(context);
            if(expected==0){if(number(db,"SELECT COUNT(*) FROM reply_drafts WHERE draftId=?",id)>0)throw new Conflict();
                db.execSQL("INSERT INTO reply_drafts VALUES(?,?,?,?,?,?,?)",new Object[]{id,context.channelId,context.connectionRevision,payload,1,generation,text});}
            else if(update(db,"UPDATE reply_drafts SET contentRevision=contentRevision+1,generation=?,text=? WHERE draftId=? AND contentRevision=? AND contextJson=? AND generation<=?",generation,text,id,expected,payload,generation)!=1)throw new Conflict();
            return true;
        });}catch(Conflict conflict){return false;}
    }
    /** Exact context and current authority are checked in the same read transaction. */
    public record OpenedDraft(String id,com.socialpilot.app.data.repository.commentai.ReplyDraftAccess.Draft draft) {}
    /** Private context lookup never stores a native selection key in retained draft/attempt IDs. */
    public OpenedDraft openDraft(CommentContext context){
        if(context==null)return null;
        try{return transaction(db,()->{
            if(!authority.permits(context))return null;
            String id=text(db,"SELECT draftId FROM reply_drafts WHERE channelId=? AND connectionRevision=? AND contextJson=? ORDER BY contentRevision DESC,draftId LIMIT 1",context.channelId,context.connectionRevision,gson.toJson(context));
            if(id==null){id="draft-"+UUID.randomUUID();if(!saveDraft(id,context,0,0,""))throw new Conflict();}
            var draft=loadDraft(id,context);if(draft==null)throw new Conflict();return new OpenedDraft(id,draft);
        });}catch(Conflict unavailable){return null;}
    }
    public record ApprovedReply(CommentContext context,String exactText) {}
    /** Preparation read only. Dispatch rechecks the exact revision, hash and authority under scopeLock. */
    public ApprovedReply approvedPayload(String draftId,long approvedVersion){return transaction(db,()->{
        try(Cursor row=db.query(new SimpleSQLiteQuery("SELECT a.contextJson,a.exactText FROM reply_approvals a JOIN reply_drafts d ON d.draftId=a.draftId AND d.contentRevision=a.approvedVersion AND d.generation=a.generation AND d.text=a.exactText WHERE a.draftId=? AND a.approvedVersion=?",new Object[]{draftId,approvedVersion}))){
            if(!row.moveToFirst())return null;
            var context=gson.fromJson(row.getString(0),CommentContext.class);
            return authority.permits(context)?new ApprovedReply(context,row.getString(1)):null;
        }
    });}

    public boolean usesDatabase(SupportSQLiteDatabase connection){return connection==db;}
    /** Read the exact approved payload only for the committed, still-current dispatch ticket. */
    public ApprovedReply dispatchPayload(Ticket ticket){return payload(ticket,"DISPATCHING");}
    public ApprovedReply reservedPayload(Ticket ticket){return payload(ticket,"RESERVED");}
    private ApprovedReply payload(Ticket ticket,String state){return transaction(db,()->{
        if(number(db,"SELECT COUNT(*) FROM reply_claims WHERE actionKey=? AND currentAttemptId=? AND casVersion=? AND state=?",ticket.actionKey(),ticket.attemptId(),ticket.casVersion(),state)!=1)return null;
        try(Cursor row=db.query(new SimpleSQLiteQuery("SELECT a.contextJson,a.exactText,a.approvedHash FROM reply_attempt_payload p JOIN reply_approvals a ON p.draftId=a.draftId AND p.approvedVersion=a.approvedVersion JOIN reply_drafts d ON d.draftId=a.draftId AND d.contentRevision=a.approvedVersion AND d.generation=a.generation AND d.text=a.exactText WHERE p.attemptId=? AND a.generation=?",new Object[]{ticket.attemptId(),ticket.generation()}))){
            if(!row.moveToFirst()||!ticket.approvedHash().equals(row.getString(2)))return null;var context=gson.fromJson(row.getString(0),CommentContext.class);return authority.permits(context)?new ApprovedReply(context,row.getString(1)):null;
        }
    });}
    public boolean current(CommentContext context){return context!=null&&transaction(db,()->authority.permits(context));}
    /** Candidate schema only. ID and terminal claim commit atomically; private receipt follows draft cleanup. */
    public Ticket confirm(Ticket ticket,String replyId) {
        required(replyId);
        try { return transaction(db,()->{
            var payload=dispatchPayload(ticket);if(payload==null)throw new Conflict();
            var terminal=transition(ticket,ReplyDispatchFence.Event.CONFIRMED_SUCCESS);
            if(terminal==null)throw new Conflict();
            db.execSQL("INSERT INTO reply_receipts SELECT attemptId,draftId,?,'NOT_CHECKED' FROM reply_attempt_payload WHERE attemptId=?",
                    new Object[]{replyId,ticket.attemptId()});
            if(number(db,"SELECT COUNT(*) FROM reply_receipts WHERE attemptId=?",ticket.attemptId())!=1)throw new Conflict();
            return terminal;
        }); } catch(Conflict conflict) { return null; }
    }
    public void verification(Ticket ticket,String status) {
        com.socialpilot.app.data.repository.commentai.ReplyReadbackVerifier.Status.valueOf(status);
        transaction(db,()->{
            update(db,"UPDATE reply_receipts SET verification=? WHERE attemptId=? AND EXISTS (SELECT 1 FROM reply_claims WHERE currentAttemptId=? AND casVersion=? AND state='SUCCESS')",
                    status,ticket.attemptId(),ticket.attemptId(),ticket.casVersion());return null;
        });
    }
    public com.socialpilot.app.data.repository.commentai.ReplySendResult receipt(String draftId,CommentContext context) {
        return transaction(db,()->{
            if(context==null||!authority.permits(context))return null;
            try(Cursor row=db.query(new SimpleSQLiteQuery("SELECT r.replyId,r.verification,a.state FROM reply_attempts a JOIN reply_drafts d ON d.draftId=a.draftId LEFT JOIN reply_receipts r ON r.attemptId=a.attemptId WHERE d.draftId=? AND d.contextJson=? AND a.state<>'REVOKED' ORDER BY a.rowid DESC LIMIT 1",new Object[]{draftId,gson.toJson(context)}))){
                if(!row.moveToFirst())return null;
                var outcome="SUCCESS".equals(row.getString(2))?com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher.Outcome.SUCCESS:com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher.Outcome.UNKNOWN;
                return new com.socialpilot.app.data.repository.commentai.ReplySendResult(outcome,row.isNull(0)?null:row.getString(0),row.isNull(1)?com.socialpilot.app.data.repository.commentai.ReplyReadbackVerifier.Status.NOT_CHECKED:com.socialpilot.app.data.repository.commentai.ReplyReadbackVerifier.Status.valueOf(row.getString(1)));
            }
        });
    }
    public com.socialpilot.app.data.repository.commentai.ReplySendResult receipt(CommentContext context) {
        if(context==null)return null;
        return transaction(db,()->{
            if(!authority.permits(context))return null;
            String id=text(db,"SELECT draftId FROM reply_drafts WHERE contextJson=? ORDER BY contentRevision DESC,draftId LIMIT 1",gson.toJson(context));
            return id==null?null:receipt(id,context);
        });
    }
    public com.socialpilot.app.data.repository.commentai.ReplyDraftAccess.Draft loadDraft(String id,CommentContext expected){
        if(expected==null)return null;
        return transaction(db,()->{
            if(!authority.permits(expected))return null;
            try(Cursor row=db.query(new SimpleSQLiteQuery("SELECT contentRevision,generation,text FROM reply_drafts WHERE draftId=? AND contextJson=? AND channelId=? AND connectionRevision=?",new Object[]{id,gson.toJson(expected),expected.channelId,expected.connectionRevision}))){
                return row.moveToFirst()?new com.socialpilot.app.data.repository.commentai.ReplyDraftAccess.Draft(row.getLong(0),row.getLong(1),row.getString(2)):null;
            }
        });
    }
    public boolean approve(String draftId,long contentRevision,long generation,String exactText) {
        if(exactText==null||exactText.trim().isEmpty())return false;
        try{return transaction(db,()-> {
            String contextJson=text(db,"SELECT contextJson FROM reply_drafts WHERE draftId=? AND contentRevision=? AND generation=? AND text=?",draftId,contentRevision,generation,exactText);
            if(contextJson==null)throw new Conflict();CommentContext context=gson.fromJson(contextJson,CommentContext.class);
            if(!authority.permits(context))throw new Conflict();
            if(number(db,"SELECT COUNT(*) FROM reply_approvals WHERE draftId=? AND approvedVersion=? AND generation=? AND exactText=? AND contextJson=?",draftId,contentRevision,generation,exactText,contextJson)==1)return true;
            db.execSQL("INSERT INTO reply_approvals VALUES(?,?,?,?,?,?)",new Object[]{draftId,contentRevision,generation,exactText,hash(exactText),contextJson});return true;
        });}catch(Conflict conflict){return false;}
    }
    public Ticket reserve(String draftId,long approvedVersion,String attemptId,ReplyActionIdentity identity,Reservation quota) {
        return reserve(draftId,approvedVersion,attemptId,identity,quota,false);
    }
    /** Manual consumer only: a new durable user approval may replace a proven unsent cancellation. */
    public Ticket reserveAfterUserApproval(String draftId,long approvedVersion,String attemptId,ReplyActionIdentity identity,Reservation quota) {
        return reserve(draftId,approvedVersion,attemptId,identity,quota,true);
    }
    private Ticket reserve(String draftId,long approvedVersion,String attemptId,ReplyActionIdentity identity,Reservation quota,boolean manualApproval) {
        required(attemptId);Objects.requireNonNull(identity);Objects.requireNonNull(quota);
        try{return transaction(db,()-> {
            String contextJson;String approvedHash;long generation;
            try(Cursor row=db.query(new SimpleSQLiteQuery("SELECT a.contextJson,a.approvedHash,a.generation FROM reply_approvals a JOIN reply_drafts d ON d.draftId=a.draftId AND d.contentRevision=a.approvedVersion AND d.generation=a.generation AND d.text=a.exactText WHERE a.draftId=? AND a.approvedVersion=?",new Object[]{draftId,approvedVersion}))){
                if(!row.moveToFirst())throw new Conflict();contextJson=row.getString(0);approvedHash=row.getString(1);generation=row.getLong(2);
            }
            CommentContext context=gson.fromJson(contextJson,CommentContext.class);
            if(!authority.permits(context)||!sameTarget(identity,context))throw new Conflict();
            ProtectedIdentity protectedId=protector.protect(identity);if(protectedId==null)throw new Conflict();
            if(number(db,"SELECT COUNT(*) FROM reply_attempts WHERE draftId=? AND approvedVersion=?",draftId,approvedVersion)>0)throw new Conflict();
            String priorAction=null,priorAttempt=null;long priorCas=0;
            if(number(db,"SELECT COUNT(*) FROM reply_claims WHERE actionKey=? OR targetKey=?",protectedId.actionKey(),protectedId.targetKey())>0) {
                if(!manualApproval)throw new Conflict();
                if(number(db,"SELECT COUNT(*) FROM reply_claims WHERE targetKey=? AND state='REVOKED'",protectedId.targetKey())!=1
                        ||number(db,"SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name IN ('quota_reservations','retired_reply_markers')")!=2)throw new Conflict();
                try(Cursor prior=db.query(new SimpleSQLiteQuery("SELECT c.actionKey,c.currentAttemptId,c.casVersion FROM reply_claims c "
                        + "JOIN reply_attempts a ON a.attemptId=c.currentAttemptId AND a.actionKey=c.actionKey "
                        + "JOIN quota_reservations q ON q.attemptId=a.attemptId WHERE c.targetKey=? "
                        + "AND c.state='REVOKED' AND a.state='REVOKED' AND q.state='RELEASED' "
                        + "AND a.connectionRevision=? AND (a.draftId<>? OR a.approvedVersion<>?) "
                        + "AND NOT EXISTS(SELECT 1 FROM retired_reply_markers m WHERE m.actionKey=c.actionKey)",
                        new Object[]{protectedId.targetKey(),context.connectionRevision,draftId,approvedVersion}))) {
                    if(!prior.moveToFirst())throw new Conflict();priorAction=prior.getString(0);priorAttempt=prior.getString(1);priorCas=prior.getLong(2);
                    if(priorCas==Long.MAX_VALUE||prior.moveToNext())throw new Conflict();
                }
            }
            db.execSQL("INSERT INTO reply_attempts VALUES(?,?,?,?,?,?,?,?,'RESERVED')",new Object[]{attemptId,protectedId.actionKey(),protectedId.targetKey(),draftId,approvedVersion,generation,context.connectionRevision,approvedHash});
            db.execSQL("INSERT INTO reply_attempt_payload VALUES(?,?,?)",new Object[]{attemptId,draftId,approvedVersion});
            if(priorAction==null)db.execSQL("INSERT INTO reply_claims VALUES(?,?,?,1,'RESERVED')",new Object[]{protectedId.actionKey(),protectedId.targetKey(),attemptId});
            else if(update(db,"UPDATE reply_claims SET actionKey=?,currentAttemptId=?,casVersion=casVersion+1,state='RESERVED' "
                    + "WHERE actionKey=? AND currentAttemptId=? AND casVersion=? AND state='REVOKED'",
                    protectedId.actionKey(),attemptId,priorAction,priorAttempt,priorCas)!=1)throw new Conflict();
            if(!quota.reserve(db,attemptId))throw new Conflict();
            return new Ticket(protectedId.actionKey(),attemptId,generation,context.connectionRevision,approvedHash,priorCas+1);
        });}catch(Conflict conflict){return null;}
    }
    private static boolean sameTarget(ReplyActionIdentity identity,CommentContext context) {
        return identity.platform().name().equals(context.platform)&&identity.accountType().name().equals(context.accountType)
            &&identity.canonicalAccountId().equals(context.accountId)&&identity.nativePostId().equals(context.nativePostId)
            &&Objects.equals(identity.canonicalThreadId(),context.thread)&&identity.parent()==context.parent
            &&Objects.equals(identity.parentNativeId(),context.parentId)&&identity.nativeCommentId().equals(context.nativeCommentId);
    }
    /** Success means the dispatch state was committed. Caller may send once only after this method returns. */
    void revokeBeforeStart(com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher.BeforeStart proof) {
        Ticket ticket = proof.ticket;
        if (!db.inTransaction() || ticket.casVersion()==Long.MAX_VALUE ||
                update(db,"UPDATE reply_claims SET state='REVOKED',casVersion=casVersion+1 " +
                        "WHERE actionKey=? AND currentAttemptId=? AND casVersion=? AND state='DISPATCHING'",
                        ticket.actionKey(),ticket.attemptId(),ticket.casVersion())!=1 ||
                update(db,"UPDATE reply_attempts SET state='REVOKED' WHERE attemptId=? AND actionKey=? " +
                        "AND generation=? AND connectionRevision=? AND approvedHash=? AND state='DISPATCHING'",
                        ticket.attemptId(),ticket.actionKey(),ticket.generation(),ticket.revision(),ticket.approvedHash())!=1)
            throw new Conflict();
    }

    public Ticket transition(Ticket ticket,ReplyDispatchFence.Event event) {
        try{return transaction(db,()-> {
            ReplyDispatchFence.State state;
            try(Cursor row=db.query(new SimpleSQLiteQuery("SELECT state FROM reply_claims WHERE actionKey=? AND currentAttemptId=? AND casVersion=?",new Object[]{ticket.actionKey(),ticket.attemptId(),ticket.casVersion()}))){if(!row.moveToFirst())throw new Conflict();state=ReplyDispatchFence.State.valueOf(row.getString(0));}
            String payload=text(db,"SELECT a.contextJson FROM reply_attempt_payload p JOIN reply_approvals a ON p.draftId=a.draftId AND p.approvedVersion=a.approvedVersion JOIN reply_drafts d ON d.draftId=a.draftId AND d.contentRevision=a.approvedVersion AND d.generation=a.generation AND d.text=a.exactText WHERE p.attemptId=?",ticket.attemptId());
            boolean fresh=payload!=null&&authority.permits(gson.fromJson(payload,CommentContext.class));
            var pinned=new ReplyDispatchFence.Ticket(ticket.actionKey(),ticket.attemptId(),ticket.generation(),ticket.revision(),ticket.approvedHash());
            String stored=text(db,"SELECT approvedHash FROM reply_attempts WHERE attemptId=? AND actionKey=? AND generation=? AND connectionRevision=?",ticket.attemptId(),ticket.actionKey(),ticket.generation(),ticket.revision());
            if(!ticket.approvedHash().equals(stored))throw new Conflict();
            var plan=ReplyDispatchFence.plan(new ReplyDispatchFence.Stored(pinned,ticket.casVersion(),state),pinned,ticket.casVersion(),event,fresh);
            if(plan==null)throw new Conflict();
            if(update(db,"UPDATE reply_claims SET state=?,casVersion=? WHERE actionKey=? AND currentAttemptId=? AND casVersion=? AND state=?",plan.replacement().state().name(),plan.replacement().casVersion(),ticket.actionKey(),ticket.attemptId(),ticket.casVersion(),state.name())!=1)throw new Conflict();
            update(db,"UPDATE reply_attempts SET state=? WHERE attemptId=?",plan.replacement().state().name(),ticket.attemptId());
            return new Ticket(ticket.actionKey(),ticket.attemptId(),ticket.generation(),ticket.revision(),ticket.approvedHash(),ticket.casVersion()+1);
        });}catch(Conflict conflict){return null;}
    }
    /** Lost callbacks are never restored to RESERVED after process death. */
    public int interruptPending(long deadGeneration){return transaction(db,()-> {
        update(db,"UPDATE reply_attempts SET state='UNKNOWN' WHERE state IN ('RESERVED','DISPATCHING') AND generation=?",deadGeneration);
        return update(db,"UPDATE reply_claims SET state='UNKNOWN',casVersion=CASE WHEN casVersion<9223372036854775807 THEN casVersion+1 ELSE casVersion END WHERE state IN ('RESERVED','DISPATCHING') AND currentAttemptId IN (SELECT attemptId FROM reply_attempts WHERE generation=?)",deadGeneration);
    });}
    /** Scope invalidation and payload deletion share one transaction; retained keyed claims never cascade. */
    public void invalidateRetired(String channel,long throughRevision){transaction(db,()-> {
        update(db,"UPDATE reply_claims SET state=CASE WHEN state='RESERVED' THEN 'REVOKED' ELSE 'UNKNOWN' END,casVersion=CASE WHEN casVersion<9223372036854775807 THEN casVersion+1 ELSE casVersion END WHERE state IN ('RESERVED','DISPATCHING') AND currentAttemptId IN (SELECT p.attemptId FROM reply_attempt_payload p JOIN reply_drafts d ON d.draftId=p.draftId WHERE d.channelId=? AND d.connectionRevision<=?)",channel,throughRevision);
        // A fresh manual approval can move the claim to a new attempt/action. Old REVOKED
        // attempts retain their terminal state; a missing current claim is never a NULL state.
        update(db,"UPDATE reply_attempts SET state=(SELECT c.state FROM reply_claims c WHERE c.currentAttemptId=reply_attempts.attemptId AND c.actionKey=reply_attempts.actionKey) WHERE EXISTS(SELECT 1 FROM reply_claims c WHERE c.currentAttemptId=reply_attempts.attemptId AND c.actionKey=reply_attempts.actionKey) AND attemptId IN (SELECT p.attemptId FROM reply_attempt_payload p JOIN reply_drafts d ON p.draftId=d.draftId WHERE d.channelId=? AND d.connectionRevision<=?)",channel,throughRevision);
        return null;
    });}
    public void deleteRetired(String channel,long throughRevision){transaction(db,()-> {
        invalidateRetired(channel,throughRevision);
        update(db,"UPDATE reply_attempts SET approvedHash=NULL WHERE attemptId IN (SELECT p.attemptId FROM reply_attempt_payload p JOIN reply_drafts d ON p.draftId=d.draftId WHERE d.channelId=? AND d.connectionRevision<=?)",channel,throughRevision);
        db.execSQL("DELETE FROM reply_drafts WHERE channelId=? AND connectionRevision<=?",new Object[]{channel,throughRevision});return null;
    });}
    private static String hash(String value){try{return okio.ByteString.of(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))).hex();}catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}}
}
