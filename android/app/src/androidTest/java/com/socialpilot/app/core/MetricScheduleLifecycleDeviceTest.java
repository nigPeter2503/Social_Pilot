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
    @Test public void startupVerifiesOnceBeforeSchedulingAndFailureDoesNotRepeatAfterRestart() throws Exception {
        var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        WorkManagerTestInitHelper.initializeTestWorkManager(context,new Configuration.Builder().setExecutor(new SynchronousExecutor()).build());
        var db=AppDatabase.open(context,"initial-"+UUID.randomUUID());
        var fixture=new DeviceMetricFixture(System::currentTimeMillis);var work=new MetricCollectionWork(context,fixture.coordinator,System::currentTimeMillis);
        var values=new java.util.concurrent.ConcurrentHashMap<SecretRef,SecretRead>();
        SecretStore secrets=new SecretStore(){
            public SecretNamespace namespace(){return SecretNamespace.SOCIAL_TOKEN;}
            public String write(SecretRef ref,String value){String id=UUID.randomUUID().toString();values.put(ref,SecretRead.success(value,id));return id;}
            public SecretRead read(SecretRef ref){return values.getOrDefault(ref,SecretRead.missing());}
            public void delete(SecretRef ref){values.remove(ref);}
        };
        var channels=new ChannelRepository(db,secrets);var reads=new java.util.concurrent.atomic.AtomicInteger();
        var client=new okhttp3.OkHttpClient.Builder().addInterceptor(chain->{
            reads.incrementAndGet();assertFalse(db.inTransaction());
            boolean fail=chain.request().url().encodedPath().contains("fail-page");
            return new okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1)
                    .code(fail?403:200).message("MO_PHONG").body(okhttp3.ResponseBody.create(
                            fail?"{\"error\":{\"code\":10}}":"{\"id\":\"ok-page\",\"followers_count\":0}",okhttp3.MediaType.get("application/json"))).build();
        }).build();
        var entries=new MetricCollectionEntryPoints(channels,new ChannelMetricProvider(channels,client),work);
        var executor=java.util.concurrent.Executors.newSingleThreadExecutor();
        var lifecycle=new MetricScheduleLifecycle(db,channels,entries,work,executor);
        try {
            var ok=channels.save(new OAuthExchangeResponse("initial-ok","FACEBOOK","ok-page","PAGE","MO_PHONG","fake",null,"bearer",null,null,List.of("pages_read_engagement"),"v27.0"));
            var bad=channels.save(new OAuthExchangeResponse("initial-fail","FACEBOOK","fail-page","PAGE","MO_PHONG","fake",null,"bearer",null,null,List.of("pages_read_engagement"),"v27.0"));
            lifecycle.start();
            long deadline=android.os.SystemClock.elapsedRealtime()+10000;
            while(android.os.SystemClock.elapsedRealtime()<deadline){
                if(channels.find(ok.info.channelId).capability(SocialOperation.READ_FOLLOWER_COUNT).availability==CapabilityAvailability.AVAILABLE
                        &&"SP046_INITIAL_PROBE_FAILED".equals(channels.find(bad.info.channelId).capability(SocialOperation.READ_FOLLOWER_COUNT).reasonCode)
                        &&WorkManager.getInstance(context).getWorkInfosForUniqueWork("daily/sp045/1/"+ok.info.channelId).get().size()==1)break;
                Thread.sleep(20);
            }
            lifecycle.reconcile();assertEquals(2,reads.get());
            assertEquals(CapabilityAvailability.AVAILABLE,channels.find(ok.info.channelId).capability(SocialOperation.READ_FOLLOWER_COUNT).availability);
            assertEquals(1,WorkManager.getInstance(context).getWorkInfosForUniqueWork("daily/sp045/1/"+ok.info.channelId).get().size());
            assertTrue(WorkManager.getInstance(context).getWorkInfosForUniqueWork("daily/sp045/1/"+bad.info.channelId).get().isEmpty());
            lifecycle.close();executor.submit(()->{}).get(10,TimeUnit.SECONDS);
            lifecycle=new MetricScheduleLifecycle(db,channels,entries,work,executor);lifecycle.start();
            executor.submit(()->{}).get(10,TimeUnit.SECONDS);lifecycle.reconcile();assertEquals(2,reads.get());
            work.cancel(ok.info.channelId,1).getResult().get(10,TimeUnit.SECONDS);
        } finally {lifecycle.close();executor.submit(()->{}).get(10,TimeUnit.SECONDS);executor.shutdown();
            assertTrue(executor.awaitTermination(10,TimeUnit.SECONDS));client.dispatcher().executorService().shutdownNow();db.close();WorkManagerTestInitHelper.closeWorkDatabase();}
    }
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
            var malformed=new com.socialpilot.app.data.local.ChannelEntity();
            malformed.channelId="malformed-fixture";malformed.platform="FACEBOOK";malformed.externalAccountId="bad";
            malformed.accountType="PAGE";malformed.displayName="MO_PHONG";malformed.status="CONNECTED";
            malformed.connectionRevision=1;malformed.sessionId="fixture";malformed.tokenType="bearer";
            db.channels().save(malformed);
            var channel=channels.save(new OAuthExchangeResponse("n2","FACEBOOK","123456","PAGE","Fixture","synthetic",null,"bearer",null));
            var scope=MetricCollectionEntryPoints.scopeOf(channel);
            String name="daily/sp045/"+scope.connectionRevision()+"/"+scope.channelId();
            lifecycle.reconcile();assertTrue(WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get().isEmpty());
            assertEquals("METRIC_CHANNEL_UNAVAILABLE",lifecycle.unavailable().get(malformed.channelId));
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
