package com.socialpilot.app.core;
import static org.junit.Assert.*;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.work.*;
import androidx.work.testing.*;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.remote.social.DeviceMetricFixture;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.repository.metrics.ChannelMetricProvider;
import com.socialpilot.app.domain.contract.secret.*;
import com.socialpilot.app.domain.contract.social.*;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.Test;

public final class MetricScheduleLifecycleDeviceTest {
    @Test public void permissionAdmissionSchedulesOnceAndDisconnectCancels() throws Exception {
        var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        WorkManagerTestInitHelper.initializeTestWorkManager(context,new Configuration.Builder().setExecutor(new SynchronousExecutor()).build());
        var db=AppDatabase.open(context,"n2-"+UUID.randomUUID());
        var fixture=new DeviceMetricFixture(System::currentTimeMillis);
        var work=new MetricCollectionWork(context,fixture.coordinator,System::currentTimeMillis);
        var secrets=new HashMap<SecretRef,SecretRead>();
        SecretStore secretStore=new SecretStore(){
            public SecretNamespace namespace(){return SecretNamespace.SOCIAL_TOKEN;}
            public String write(SecretRef ref,String value){String revision=UUID.randomUUID().toString();secrets.put(ref,SecretRead.success(value,revision));return revision;}
            public SecretRead read(SecretRef ref){return secrets.getOrDefault(ref,SecretRead.missing());}
            public void delete(SecretRef ref){secrets.remove(ref);}
        };
        var channels=new ChannelRepository(db,secretStore,(scope,account,at)->{
            try{work.cancel(scope.channelId,scope.connectionRevision).getResult().get(10,TimeUnit.SECONDS);}
            catch(Exception e){throw new IllegalStateException(e);}
        });
        var entries=new MetricCollectionEntryPoints(channels,new ChannelMetricProvider(channels),work);
        var lifecycle=new MetricScheduleLifecycle(db,channels,entries,work,Runnable::run);
        try{
            lifecycle.start();
            var channel=channels.save(new OAuthExchangeResponse("n2","FACEBOOK","123456","PAGE","Fixture","synthetic",null,"bearer",null));
            var scope=MetricCollectionEntryPoints.scopeOf(channel);
            String name="daily/sp045/"+scope.connectionRevision()+"/"+scope.channelId();
            lifecycle.reconcile();assertTrue(WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get().isEmpty());
            channels.recordCapability(channel.scope,new ChannelCapability(SocialOperation.READ_FOLLOWER_COUNT,CapabilityAvailability.AVAILABLE,null,"2026-12-28T00:00:00Z"));
            long deadline=android.os.SystemClock.elapsedRealtime()+5000;
            while(WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get().isEmpty()
                    &&android.os.SystemClock.elapsedRealtime()<deadline)Thread.sleep(20);
            assertEquals("Room channel event must actually schedule work",1,WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get().size());
            lifecycle.reconcile();lifecycle.reconcile();
            var infos=WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get();assertEquals(1,infos.size());
            var id=infos.get(0).getId();assertFalse(infos.get(0).getState().isFinished());
            channels.disconnect(channel.scope);
            assertEquals(WorkInfo.State.CANCELLED,WorkManager.getInstance(context).getWorkInfoById(id).get().getState());
            assertNull(entries.manualRefresh(scope,true,List.of()));
        } finally {lifecycle.close();db.close();WorkManagerTestInitHelper.closeWorkDatabase();}
    }
}
