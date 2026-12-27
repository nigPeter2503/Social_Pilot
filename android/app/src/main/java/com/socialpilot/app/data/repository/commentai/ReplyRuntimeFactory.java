package com.socialpilot.app.data.repository.commentai;

import androidx.sqlite.db.SupportSQLiteDatabase;
import com.socialpilot.app.data.local.reply.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.security.ReplyKeyLifecycle;
import com.socialpilot.app.domain.autoreply.QuotaProtocol;
import com.socialpilot.app.domain.commentai.CommentContext;
import com.socialpilot.app.domain.contract.social.ConnectionLifecycle.Scope;
import java.time.Instant;
import java.util.Objects;
import java.util.function.Consumer;

/** One IO-owned factory per released shared DB. Not installed by default AppContainer.
 * All owner inputs are mandatory; this class grants no authority or clock policy. */
public final class ReplyRuntimeFactory {
    public static final String KEY_ALIAS="socialpilot.reply.action.v1";
    public static final String KEY_CONTINUITY_PREFERENCES="reply_key_continuity_v1";
    /** Lookup only. expectedContinuity includes DB/history/restore evidence from the owner. */
    public static ReplyKeyLifecycle.Result lookupExistingKey(android.content.Context context,boolean expectedContinuity) {
        return new ReplyKeyLifecycle(new com.socialpilot.app.data.security.AndroidReplyKeyStore(KEY_ALIAS,
                context.getApplicationContext().getSharedPreferences(KEY_CONTINUITY_PREFERENCES,android.content.Context.MODE_PRIVATE)))
                .lookupExisting(expectedContinuity);
    }
    /** Implementations MUST only read DAOs on the supplied DB; no ChannelRepository calls or IO. */
    public interface DaoAuthority {
        boolean reply(SupportSQLiteDatabase db,CommentContext context);
        boolean quota(SupportSQLiteDatabase db,QuotaProtocol.Bucket bucket);
    }
    public record QuotaAdmission(QuotaProtocol.Bucket bucket,int limit) {}
    /** Same DAO-only rule, called inside the shared claim transaction. Null denies admission. */
    public interface Quotas { QuotaAdmission admit(SupportSQLiteDatabase db,CommentContext context,Instant utc); }
    /** Original event attestation via local DAO only. Null stays unknown; never use retiredAtMillis. */
    public interface DisconnectTime { Instant original(SupportSQLiteDatabase db,Scope scope); }
    /** DAO-only strong provider-history/reconciliation proof for this exact action/revision.
     * No marker/journal row, timeout, reconnect or elapsed TTL can supply this proof. */
    public interface HistoryAuthority { boolean permits(SupportSQLiteDatabase db,CommentContext context); }
    public record Inputs(String namespace,ReplyKeyLifecycle.Result key,BackendUtcTransport utc,
            BackendReplyClock.HighWater highWater,BackendReplyClock.AcceptancePolicy clockPolicy,
            DaoAuthority authority,Quotas quotas,CandidateReplyDispatcher.Transport transport,
            ReplyReadbackVerifier readback,DisconnectTime disconnectTime,Consumer<Scope> cancelQueued,HistoryAuthority history) {}
    public record Access(Binding binding,ReplyDraftAccess drafts,ReplySendAccess sender,String unavailable) {
        public boolean available(){return binding!=null;}
    }
    private record Admission(CommentContext context,BackendReplyClock.Result reading) {}
    private final SupportSQLiteDatabase db;
    private Inputs installed;
    private Access access;

    public ReplyRuntimeFactory(SupportSQLiteDatabase sharedDatabase) { db=Objects.requireNonNull(sharedDatabase); }

    public synchronized Access bind(Inputs in) {
        if(access!=null){if(in!=installed)throw new IllegalStateException("Runtime already bound; update authority through its DAO");return access;}
        if(in==null||in.namespace()==null||in.namespace().isBlank()||in.utc()==null||in.highWater()==null
                ||in.clockPolicy()==null||in.authority()==null||in.quotas()==null||in.transport()==null
                ||in.readback()==null||in.disconnectTime()==null||in.cancelQueued()==null||in.history()==null)return closed("REQUIRED_OWNER_INPUT");
        if(in.key()==null||in.key().status()!=ReplyKeyLifecycle.Status.AVAILABLE||in.key().key()==null)return closed("KEY_CONTINUITY");
        if(db.getVersion()!=12)return closed("RELEASED_REPLY_SCHEMA");
        try { in.highWater().load(); }
        catch(Exception unavailable){return closed("CLOCK_CONTINUITY");}
        var clock=in.utc().clock(in.highWater(),in.clockPolicy());
        var journal=new ReplyCleanupJournal[1];
        var stores=new ReplyStores(db,in.key().key(),c->c!=null&&journal[0]!=null
                &&!journal[0].hasPending(c.channelId)&&in.authority().reply(db,c),b->in.authority().quota(db,b));
        journal[0]=new ReplyCleanupJournal(db,stores,null);
        journal[0].recoverPrivateCleanup();
        var sample=new ThreadLocal<Admission>();
        var dispatcher=stores.manualDispatcher(payload->{
            // Credential preparation and the one-shot UTC network request happen outside locks.
            var prepared=in.transport().prepare(payload);
            if(prepared==null)return null;
            var reading=clock.refresh();
            if(reading.utc()==null)return null;
            sample.set(new Admission(payload.context(),reading));
            return completion->{
                if(reading.utc()==null||!in.history().permits(db,payload.context()))
                    throw new IllegalStateException("UTC/history unavailable before handoff");
                prepared.start(completion);
            };
        },in.readback());
        var drafts=new SqlReplyDraftAccess(stores.replies);
        SqlReplyStore.Reservation reservation=(connection,attempt)->{
            if(connection!=db||!db.inTransaction())throw new IllegalStateException("Shared transaction required");
            var admission=sample.get();
            Instant utc=admission==null?null:admission.reading().utc();
            if(utc==null||!in.history().permits(db,admission.context()))return false;
            var quota=in.quotas().admit(db,admission.context(),utc);
            return quota!=null&&quota.bucket()!=null&&admission.reading().utc()!=null
                    &&stores.quota.reservation(quota.bucket(),quota.limit()).reserve(db,attempt);
        };
        var delegate=drafts.sender(dispatcher,in.namespace(),reservation);
        var sender=new ReplySendAccess(){
            public CandidateReplyDispatcher.Outcome send(CommentContext c,long r,long g,String text){return sendResult(c,r,g,text).outcome();}
            public ReplySendResult restored(CommentContext c){synchronized(stores.binding.scopeLock){return delegate.restored(c);}}
            public ReplySendResult sendResult(CommentContext c,long r,long g,String text){
                try{return delegate.sendResult(c,r,g,text);}finally{sample.remove();}
            }
        };
        var guarded=new ReplyDraftAccess(){
            public boolean current(CommentContext c){synchronized(stores.binding.scopeLock){return drafts.current(c);}}
            public Draft load(String key,CommentContext c){synchronized(stores.binding.scopeLock){return drafts.load(key,c);}}
            public boolean save(String key,CommentContext c,long r,long g,String text){synchronized(stores.binding.scopeLock){return drafts.save(key,c,r,g,text);}}
            public boolean approve(String key,CommentContext c,long r,long g,String text){synchronized(stores.binding.scopeLock){return drafts.approve(key,c,r,g,text);}}
        };
        var binding=new Binding(stores,journal[0],clock,in.highWater(),in.disconnectTime(),in.cancelQueued());
        installed=in;access=new Access(binding,guarded,sender,null);return access;
    }

    private static Access closed(String reason){return new Access(null,ReplyDraftAccess.unavailable(),ReplySendAccess.unavailable(),reason);}

    public final class Binding {
        public final ReplyStores stores;
        public final ReplyCleanupJournal cleanup;
        public final BackendReplyClock clock;
        private final BackendReplyClock.HighWater water;
        private final DisconnectTime times;
        private final Consumer<Scope> cancel;
        private Binding(ReplyStores stores,ReplyCleanupJournal cleanup,BackendReplyClock clock,
                BackendReplyClock.HighWater water,DisconnectTime times,Consumer<Scope> cancel){
            this.stores=stores;this.cleanup=cleanup;this.clock=clock;this.water=water;this.times=times;this.cancel=cancel;
        }
        public ChannelRepository.RetiredWork retiredWork(){return new ChannelRepository.RetiredWork(){
            public Object authorityLock(){return stores.binding.scopeLock;}
            public void clean(Scope scope,String account,long untrustedDeviceTime){
                cleanup.retire(scope.channelId,scope.connectionRevision,times.original(db,scope));
                cancel.accept(scope); // best effort cancellation never proves NOT_DISPATCHED
            }
        };}
        public BackendReplyClock.Status prune(){
            final Instant previous;
            try{previous=water.load();}catch(Exception failure){return BackendReplyClock.Status.STORAGE_UNAVAILABLE;}
            if(previous==null)return BackendReplyClock.Status.RECONCILIATION_REQUIRED;
            return clock.withTrustedTime(now->cleanup.purge(now,previous));
        }
    }
}
