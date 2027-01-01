package com.socialpilot.app.ui;

import static org.junit.Assert.*;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.domain.contract.analytics.*;
import com.socialpilot.app.domain.contract.social.Platform;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.Test;

/** Synthetic Room samples through the real binding, plus a barrier at the queued UI delivery. */
public final class AnalyticsScopeRetirementDeviceTest {
    @Test public void dashboardDropsRetiredRenderedAndQueuedRevisionAndKeepsOtherPage() throws Exception { exercise(false); }
    @Test public void topicPickerDropsRetiredRevisionAndReloadsReconnectedScope() throws Exception { exercise(true); }

    private void exercise(boolean picker) throws Exception {
        var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        org.junit.Assume.assumeTrue("QA only",(context.getPackageName().equals("com.socialpilot.app.sp047qa") || context.getPackageName().equals("com.socialpilot.app.qa.nghiblock191") || context.getPackageName().equals("com.socialpilot.app.qa.nghirecovery191")));
        var app=((SocialPilotApplication)context.getApplicationContext()).container();
        ChannelEntity a=channel(app,"QA retire A"), b=channel(app,"QA keep B");
        seed(app,a,17);seed(app,b,83);
        int attemptsBefore=attempts(app);
        try(var screen=ActivityScenario.<AnalyticsDashboardActivity>launch(new android.content.Intent(context,AnalyticsDashboardActivity.class)
                .putExtra("pickEffectiveTopic",picker))) {
            select(screen,a.channelId,1);awaitValue(screen,a.channelId,1,17L);
            AtomicBoolean retired=new AtomicBoolean();AtomicInteger staleDeliveries=new AtomicInteger();
            screen.onActivity(activity -> {
                var model=new ViewModelProvider(activity).get(AnalyticsDashboardViewModel.class);
                model.data().observe(activity,value -> {if(retired.get() && contains(value,a.channelId,1,17L))staleDeliveries.incrementAndGet();});
                try {
                    var generation=AnalyticsDashboardViewModel.class.getDeclaredField("generation");generation.setAccessible(true);
                    var epochField=AnalyticsDashboardViewModel.class.getDeclaredField("scopeEpoch");epochField.setAccessible(true);
                    var epoch=(AtomicLong)epochField.get(model);long oldEpoch=epoch.get();
                    var publish=AnalyticsDashboardViewModel.class.getDeclaredMethod("publish",long.class,long.class,DashboardData.class);publish.setAccessible(true);
                    // This callback is ahead of the catalog-clear runnable in the UI queue.
                    publish.invoke(model,generation.getLong(model),oldEpoch,model.data().getValue());
                    CountDownLatch changed=new CountDownLatch(1);AtomicReference<Throwable> failure=new AtomicReference<>();
                    app.io.execute(() -> {
                        try {
                            a.status="DISCONNECTED";app.database.channels().save(a);
                            for(int i=0;i<100&&epoch.get()==oldEpoch;i++) {
                                app.database.getInvalidationTracker().refreshVersionsSync();Thread.sleep(10);
                            }
                            assertTrue("Room channel observer must invalidate independently",epoch.get()>oldEpoch);
                            retired.set(true);
                        } catch(Throwable error){failure.set(error);}finally{changed.countDown();}
                    });
                    assertTrue(changed.await(5,TimeUnit.SECONDS));
                    if(failure.get()!=null)throw new AssertionError(failure.get());
                } catch(Exception error){throw new AssertionError(error);}
            });
            awaitCatalog(screen,a.channelId,1,false);
            screen.onActivity(activity -> {
                var model=new ViewModelProvider(activity).get(AnalyticsDashboardViewModel.class);
                assertFalse(contains(model.data().getValue(),a.channelId,1,17L));
                assertFalse(AnalyticsDashboardDeviceTest.text(activity.findViewById(R.id.analyticsDetails)).contains("QA retire A"));
            });
            assertEquals("Queued old revision must never be republished",0,staleDeliveries.get());
            select(screen,b.channelId,1);awaitValue(screen,b.channelId,1,83L);
            // Reconnect the same internal channel with a new revision and no new snapshots.
            a.connectionRevision=2;a.status="CONNECTED";app.database.channels().save(a);
            awaitCatalog(screen,a.channelId,2,true);
            awaitValue(screen,b.channelId,1,83L); // selection identity survives an unrelated catalog change
            select(screen,a.channelId,2);
            for(int i=0;i<100;i++) {
                final boolean[] ready={false};screen.onActivity(activity -> {
                    var value=new ViewModelProvider(activity).get(AnalyticsDashboardViewModel.class).data().getValue();
                    ready[0]=value!=null&&value.query().scopes().contains(new DashboardQuery.ChannelScope(Platform.FACEBOOK,a.channelId,2));
                    assertFalse(contains(value,a.channelId,1,17L));
                });if(ready[0])break;if(i==99)fail("Reconnected query not loaded");Thread.sleep(25);
            }
            assertEquals(attemptsBefore,attempts(app));
        } finally {
            for(var row:List.of(a,b)) {
                row.status="DISCONNECTED";app.database.channels().save(row);
                app.snapshots.deleteRetired("FACEBOOK",row.channelId,row.connectionRevision);
                app.database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM channels WHERE channelId=?",new Object[]{row.channelId});
            }
        }
    }
    private ChannelEntity channel(com.socialpilot.app.core.AppContainer app,String name) {
        var connection=app.channels.save(new com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse(
                UUID.randomUUID().toString(),"FACEBOOK","QA-"+UUID.randomUUID(),"PAGE",name,"QA-not-real",null,"bearer",null));
        var row=app.database.channels().find(connection.info.channelId);row.graphApiVersion="v27.0";app.database.channels().save(row);return row;
    }
    private void seed(com.socialpilot.app.core.AppContainer app,ChannelEntity row,long value) {
        var scope=new DashboardQuery.ChannelScope(Platform.FACEBOOK,row.channelId,1);
        MetricDefinition definition=null;
        for(var d:app.analytics.registryProvider().forScopes(List.of(scope)).definitions())if(d.metricKey().equals("FOLLOWER_COUNT"))definition=d;
        assertNotNull(definition);final MetricDefinition metric=definition;long now=System.currentTimeMillis()-1000;
        var sample=new MetricSample(metric,value,null,now,"COLLECTION",now,null,null,null,null,null,"v27.0",FollowerResult.Source.API_THAT,"QA synthetic no network");
        var snapshot=new Snapshot(UUID.randomUUID().toString(),new Snapshot.Key(row.channelId,Snapshot.Subject.CHANNEL,row.channelId,UUID.randomUUID().toString()),
                new Snapshot.Scope(Platform.FACEBOOK,FollowerRequest.Account.FACEBOOK_PAGE,row.channelId,row.externalAccountId,1),FollowerResult.Source.API_THAT,now,now,List.of(sample));
        app.snapshots.transaction(tx->{tx.register(metric);tx.saveSnapshot(snapshot);return null;});
    }
    private void awaitCatalog(ActivityScenario<AnalyticsDashboardActivity> screen,String id,long revision,boolean present) throws Exception {
        for(int i=0;i<200;i++) {boolean[] ready={false};screen.onActivity(a->{var options=new ViewModelProvider(a).get(AnalyticsDashboardViewModel.class).choices().getValue();
            boolean found=false;if(options!=null)for(var option:options)found|=option.query().scopes().contains(new DashboardQuery.ChannelScope(Platform.FACEBOOK,id,revision));
            ready[0]=found==present;});if(ready[0])return;Thread.sleep(25);}fail("Catalog scope not refreshed");
    }
    private void select(ActivityScenario<AnalyticsDashboardActivity> screen,String id,long revision) throws Exception {
        awaitCatalog(screen,id,revision,true);screen.onActivity(a->{var model=new ViewModelProvider(a).get(AnalyticsDashboardViewModel.class);var options=model.choices().getValue();
            for(int i=0;i<options.size();i++)if(options.get(i).query().scopes().contains(new DashboardQuery.ChannelScope(Platform.FACEBOOK,id,revision))&&options.get(i).metricKey().equals("FOLLOWER_COUNT")) {
                ((android.widget.Spinner)a.findViewById(R.id.analyticsSelector)).setSelection(i);model.select(i);return;
            }fail("Follower choice missing");});
    }
    private static boolean contains(DashboardData data,String id,long revision,Long expected) {
        if(data==null)return false;for(var card:data.channelCards())if(card.scope().equals(new DashboardQuery.ChannelScope(Platform.FACEBOOK,id,revision))
                &&card.follower()!=null&&expected.equals(card.follower().value()))return true;return false;
    }
    private void awaitValue(ActivityScenario<AnalyticsDashboardActivity> screen,String id,long revision,Long value) throws Exception {
        for(int i=0;i<200;i++){boolean[] ready={false};screen.onActivity(a->ready[0]=contains(new ViewModelProvider(a).get(AnalyticsDashboardViewModel.class).data().getValue(),id,revision,value));
            if(ready[0])return;Thread.sleep(25);}fail("Expected cached follower "+value);
    }
    private int attempts(com.socialpilot.app.core.AppContainer app) {
        try(var rows=app.database.getOpenHelper().getReadableDatabase().query("SELECT COUNT(*) FROM metric_collection_attempts")){assertTrue(rows.moveToFirst());return rows.getInt(0);}
    }
}
