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
    private final InvalidationTracker.Observer observer=new InvalidationTracker.Observer("channels") {
        @Override public void onInvalidated(Set<String> tables){io.execute(()->reconcile());}
    };
    public MetricScheduleLifecycle(AppDatabase db,ChannelRepository channels,MetricCollectionEntryPoints entries,
                                   MetricCollectionWork work,Executor io){
        this.db=db;this.channels=channels;this.entries=entries;this.work=work;this.io=io;
    }
    public void start(){db.getInvalidationTracker().addObserver(observer);io.execute(this::reconcile);}
    public synchronized void reconcile(){
        if(closed)return;
        for(var row:db.channels().list()) synchronized(channels){
            var channel=channels.find(row.channelId);
            if(channel==null)continue;
            if(channel.info.platform!=com.socialpilot.app.domain.contract.social.Platform.FACEBOOK
                    && channel.info.platform!=com.socialpilot.app.domain.contract.social.Platform.INSTAGRAM)continue;
            var scope=MetricCollectionEntryPoints.scopeOf(channel);
            if(!channel.connected()||entries.scheduleDailyFollower(scope)==null){
                if(channel.connected())work.cancelDailyFollower(row.channelId,channel.scope.connectionRevision);
                else work.cancel(row.channelId,channel.scope.connectionRevision);
                work.forgetDaily(row.channelId,channel.scope.connectionRevision);
            }
        }
    }
    @Override public synchronized void close(){closed=true;db.getInvalidationTracker().removeObserver(observer);}
}
