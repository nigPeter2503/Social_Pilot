package com.socialpilot.app.core;

import androidx.room.InvalidationTracker;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.repository.ChannelRepository;
import java.util.Set;
import java.util.concurrent.Executor;

/** Local channel changes reconcile unique daily work; workers still verify authority on every read. */
public final class MetricScheduleLifecycle implements AutoCloseable {
    private final AppDatabase db;
    private final ChannelRepository channels;
    private final MetricCollectionEntryPoints entries;
    private final MetricCollectionWork work;
    private final Executor io;
    private volatile boolean closed;
    private boolean started;
    private final java.util.Map<String,com.socialpilot.app.domain.contract.Cancelable> probes=new java.util.HashMap<>();
    private volatile java.util.Map<String,String> unavailable=java.util.Map.of();
    private final InvalidationTracker.Observer observer=new InvalidationTracker.Observer("channels") {
        @Override public void onInvalidated(Set<String> tables){io.execute(()->reconcile());}
    };
    public MetricScheduleLifecycle(AppDatabase db,ChannelRepository channels,MetricCollectionEntryPoints entries,
                                   MetricCollectionWork work,Executor io){
        this.db=db;this.channels=channels;this.entries=entries;this.work=work;this.io=io;
    }
    public void start(){io.execute(()->{synchronized(this){
        if(closed||started)return;
        db.getInvalidationTracker().addObserver(observer);started=true;
    }reconcile();});}
    /** Codes only: never expose exception messages, credential references or provider payloads. */
    public java.util.Map<String,String> unavailable(){return unavailable;}
    public synchronized void reconcile(){
        if(closed)return;
        var failures=new java.util.HashMap<String,String>();
        for(var row:db.channels().list()) try {
            var channel=channels.find(row.channelId);
            if(channel==null)continue;
            if(channel.info.platform!=com.socialpilot.app.domain.contract.social.Platform.FACEBOOK
                    && channel.info.platform!=com.socialpilot.app.domain.contract.social.Platform.INSTAGRAM)continue;
            var scope=MetricCollectionEntryPoints.scopeOf(channel);
            if(!channel.connected()||entries.scheduleDailyFollower(scope)==null){
                if(channel.connected())work.cancelDailyFollower(row.channelId,channel.scope.connectionRevision);
                else work.cancel(row.channelId,channel.scope.connectionRevision);
                work.forgetDaily(row.channelId,channel.scope.connectionRevision);
                String probeKey=channel.verificationIdentity();
                if(channel.connected()&&!probes.containsKey(probeKey)){
                    var probe=entries.verifyInitialFollower(scope,()->io.execute(this::reconcile));
                    if(probe!=null)probes.put(probeKey,probe);
                }
            }
        } catch(RuntimeException unavailableChannel){
            failures.put(row.channelId,"METRIC_CHANNEL_UNAVAILABLE");
            android.util.Log.w("MetricScheduleLifecycle","METRIC_CHANNEL_UNAVAILABLE");
            // A malformed retained row must not keep work alive or prevent the next channel admission.
            try{work.cancel(row.channelId,row.connectionRevision);work.forgetDaily(row.channelId,row.connectionRevision);}
            catch(RuntimeException cleanupPending){failures.put(row.channelId,"METRIC_CLEANUP_PENDING");}
        }
        unavailable=java.util.Map.copyOf(failures);
    }
    @Override public void close(){
        java.util.List<com.socialpilot.app.domain.contract.Cancelable> pending;
        synchronized(this){closed=true;pending=java.util.List.copyOf(probes.values());probes.clear();}
        // Pending delivery may acquire Channel; never wait for cancellation while holding this monitor.
        for(var probe:pending)probe.cancel();
        io.execute(()->{synchronized(this){if(started){db.getInvalidationTracker().removeObserver(observer);started=false;}}});
    }
}
