package com.socialpilot.app.ui;

import static org.junit.Assert.*;
import android.widget.TextView;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery;
import com.socialpilot.app.domain.contract.social.Platform;
import java.util.*;
import org.junit.Test;

/** Offline, synthetic selections only. Never grants provider or observed source authority. */
public final class AnalyticsRefreshDeviceTest {
    @Test public void refreshFeedbackIsFullyVisibleBelowHeaderWithLongCachedBody() throws Exception {
        try(var screen=ActivityScenario.launch(AnalyticsDashboardActivity.class)){
            Thread.sleep(300);
            screen.onActivity(activity->{
                var model=new ViewModelProvider(activity).get(AnalyticsDashboardViewModel.class);
                try {
                    isolateSyntheticCatalog(model);
                    var choices=AnalyticsDashboardViewModel.class.getDeclaredField("choices");choices.setAccessible(true);
                    ((MutableLiveData<List<AnalyticsDashboardViewModel.Selection>>)choices.get(model)).setValue(List.of());
                    android.widget.LinearLayout details=activity.findViewById(R.id.analyticsDetails);
                    details.removeAllViews();
                    int height=(int)(160*activity.getResources().getDisplayMetrics().density);
                    for(int day=1;day<=7;day++){
                        var row=new TextView(activity);row.setText("MO_PHONG cached follower detail · day "+day+"/7");
                        row.setMinHeight(height);details.addView(row);
                    }
                    activity.findViewById(R.id.analyticsReload).performClick();
                    assertEquals(AnalyticsDashboardViewModel.RefreshState.UNAVAILABLE,model.refresh().getValue());
                } catch(ReflectiveOperationException e){throw new AssertionError(e);}
            });
            visibleBelowHeader(screen);
            screen.onActivity(activity->{
                android.view.View details=activity.findViewById(R.id.analyticsDetails);
                var parent=details.getParent();
                while(parent!=null&&!(parent instanceof android.widget.ScrollView))parent=parent.getParent();
                assertTrue(parent instanceof android.widget.ScrollView);
                var scroll=(android.widget.ScrollView)parent;
                assertTrue("Fixture must exceed the viewport",scroll.getChildAt(0).getHeight()>scroll.getHeight());
                assertEquals(0,scroll.getScrollY());
            });
            for(var state:List.of(AnalyticsDashboardViewModel.RefreshState.CHECKING,
                    AnalyticsDashboardViewModel.RefreshState.QUEUED,AnalyticsDashboardViewModel.RefreshState.OFFLINE,
                    AnalyticsDashboardViewModel.RefreshState.VERIFICATION_REQUESTED)){
                screen.onActivity(activity->setRefresh(activity,state));
                visibleBelowHeader(screen);
            }
            var instrumentation=InstrumentationRegistry.getInstrumentation();
            var screenshot=instrumentation.getUiAutomation().takeScreenshot();
            try(var output=new java.io.FileOutputStream(new java.io.File(
                    instrumentation.getTargetContext().getExternalFilesDir(null),"refresh-feedback-visible.png"))){
                assertTrue(screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,output));
            }finally{screenshot.recycle();}
            screen.onActivity(activity->{
                setRefresh(activity,AnalyticsDashboardViewModel.RefreshState.IDLE);
                assertEquals(android.view.View.GONE,activity.findViewById(R.id.analyticsRefreshStatus).getVisibility());
            });
        }
    }
    private void setRefresh(AnalyticsDashboardActivity activity,AnalyticsDashboardViewModel.RefreshState value){
        try{
            var model=new ViewModelProvider(activity).get(AnalyticsDashboardViewModel.class);
            var field=AnalyticsDashboardViewModel.class.getDeclaredField("refresh");field.setAccessible(true);
            ((MutableLiveData<AnalyticsDashboardViewModel.RefreshState>)field.get(model)).setValue(value);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    /** These selections are renderer fixtures, not Room-backed current scopes. Real invalidation
     * stays covered by AnalyticsScopeRetirementDeviceTest; do not race its catalog with this fixture. */
    private void isolateSyntheticCatalog(AnalyticsDashboardViewModel model)throws ReflectiveOperationException{
        model.stop();
        var changes=AnalyticsDashboardViewModel.class.getDeclaredField("channelChanges");changes.setAccessible(true);
        var app=((com.socialpilot.app.SocialPilotApplication)model.getApplication()).container();
        app.database.getInvalidationTracker().removeObserver((androidx.room.InvalidationTracker.Observer)changes.get(model));
        var epoch=AnalyticsDashboardViewModel.class.getDeclaredField("scopeEpoch");epoch.setAccessible(true);
        ((java.util.concurrent.atomic.AtomicLong)epoch.get(model)).incrementAndGet();
        var generation=AnalyticsDashboardViewModel.class.getDeclaredField("choicesGeneration");generation.setAccessible(true);
        generation.setLong(model,generation.getLong(model)+1);
        var preferred=AnalyticsDashboardViewModel.class.getDeclaredField("preferredSelection");preferred.setAccessible(true);preferred.set(model,null);
    }
    private void visibleBelowHeader(ActivityScenario<AnalyticsDashboardActivity> screen)throws Exception{
        long deadline=android.os.SystemClock.elapsedRealtime()+5000;var visible=new boolean[1];
        while(!visible[0]&&android.os.SystemClock.elapsedRealtime()<deadline){
            screen.onActivity(activity->{
                TextView message=activity.findViewById(R.id.analyticsRefreshStatus);
                var bounds=new android.graphics.Rect();var header=new android.graphics.Rect();var viewport=new android.graphics.Rect();
                activity.getWindow().getDecorView().getWindowVisibleDisplayFrame(viewport);
                activity.findViewById(R.id.analyticsHero).getGlobalVisibleRect(header);
                visible[0]=message.getVisibility()==android.view.View.VISIBLE&&message.getHeight()>0
                        &&message.getGlobalVisibleRect(bounds)&&bounds.height()==message.getHeight()
                        &&viewport.contains(bounds)&&bounds.top>=header.bottom;
            });
            if(!visible[0])Thread.sleep(20);
        }
        assertTrue("Refresh feedback must be fully visible below fixed header without scrolling",visible[0]);
    }
    @Test public void refreshStatusSurvivesCachedSelectionAndOfflineRefreshInBothLanguages() throws Exception {
        assertFalse("QA network precondition",com.socialpilot.app.core.NetworkStatus.of(
                InstrumentationRegistry.getInstrumentation().getTargetContext()).isOnline());
        try(var screen=ActivityScenario.launch(AnalyticsDashboardActivity.class)){
            Thread.sleep(300); // Let the initial cached catalog settle before installing synthetic selections.
            screen.onActivity(activity->{
                var model=new ViewModelProvider(activity).get(AnalyticsDashboardViewModel.class);
                try {
                    isolateSyntheticCatalog(model);
                    var field=AnalyticsDashboardViewModel.class.getDeclaredField("choices");field.setAccessible(true);
                    ((MutableLiveData<List<AnalyticsDashboardViewModel.Selection>>)field.get(model)).setValue(List.of());
                    model.refreshSelected();
                    assertEquals(AnalyticsDashboardViewModel.RefreshState.UNAVAILABLE,model.refresh().getValue());
                    long now=System.currentTimeMillis();
                    var query=new DashboardQuery(List.of(new DashboardQuery.ChannelScope(Platform.FACEBOOK,"qa-refresh",1)),
                            "synthetic-definition",now-1000,now,"Asia/Ho_Chi_Minh",new DashboardQuery.Cohort(List.of()),DashboardQuery.Grouping.TOPIC,10);
                    ((MutableLiveData<List<AnalyticsDashboardViewModel.Selection>>)field.get(model)).setValue(List.of(
                            new AnalyticsDashboardViewModel.Selection("MO_PHONG",query,"COUNT","FOLLOWER_COUNT")));
                    model.select(0);model.group(1);
                    assertEquals(AnalyticsDashboardViewModel.RefreshState.UNAVAILABLE,model.refresh().getValue());
                    assertEquals(activity.getString(R.string.analytics_refresh_unavailable),
                            ((TextView)activity.findViewById(R.id.analyticsRefreshStatus)).getText().toString());
                    model.refreshSelected();
                    for(String language:List.of("vi","en")){
                        var config=new android.content.res.Configuration(activity.getResources().getConfiguration());config.setLocale(Locale.forLanguageTag(language));
                        var localized=activity.createConfigurationContext(config);
                        assertEquals(language.equals("en")?"Refresh from provider":"Làm mới từ nhà cung cấp",localized.getString(R.string.analytics_reload));
                        assertTrue(localized.getString(R.string.analytics_refresh_offline).startsWith(language.equals("en")?"Offline":"Ngoại tuyến"));
                    }
                } catch(ReflectiveOperationException e){throw new AssertionError(e);}
            });
            long deadline=android.os.SystemClock.elapsedRealtime()+10000;var offline=new boolean[1];
            var observed=new java.util.concurrent.atomic.AtomicReference<AnalyticsDashboardViewModel.RefreshState>();
            while(!offline[0]&&android.os.SystemClock.elapsedRealtime()<deadline){
                screen.onActivity(activity->{
                    var model=new ViewModelProvider(activity).get(AnalyticsDashboardViewModel.class);
                    observed.set(model.refresh().getValue());
                    offline[0]=model.refresh().getValue()==AnalyticsDashboardViewModel.RefreshState.OFFLINE;
                    if(offline[0]){model.select(0);assertEquals(AnalyticsDashboardViewModel.RefreshState.OFFLINE,model.refresh().getValue());
                        assertEquals(activity.getString(R.string.analytics_refresh_offline),((TextView)activity.findViewById(R.id.analyticsRefreshStatus)).getText().toString());}
                });
                if(!offline[0])Thread.sleep(20);
            }
            assertTrue("Offline refresh must not enqueue; observed="+observed.get(),offline[0]);
        }
    }
}
