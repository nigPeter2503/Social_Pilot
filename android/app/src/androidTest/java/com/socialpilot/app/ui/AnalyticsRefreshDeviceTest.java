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
    @Test public void refreshStatusSurvivesCachedSelectionAndOfflineRefreshInBothLanguages() throws Exception {
        try(var screen=ActivityScenario.launch(AnalyticsDashboardActivity.class)){
            Thread.sleep(300); // Let the initial cached catalog settle before installing synthetic selections.
            screen.onActivity(activity->{
                var model=new ViewModelProvider(activity).get(AnalyticsDashboardViewModel.class);
                try {
                    var field=AnalyticsDashboardViewModel.class.getDeclaredField("choices");field.setAccessible(true);
                    long now=System.currentTimeMillis();
                    var query=new DashboardQuery(List.of(new DashboardQuery.ChannelScope(Platform.FACEBOOK,"qa-refresh",1)),
                            "synthetic-definition",now-1000,now,"Asia/Ho_Chi_Minh",new DashboardQuery.Cohort(List.of()),DashboardQuery.Grouping.TOPIC,10);
                    ((MutableLiveData<List<AnalyticsDashboardViewModel.Selection>>)field.get(model)).setValue(List.of(
                            new AnalyticsDashboardViewModel.Selection("MO_PHONG",query,"COUNT","FOLLOWER_COUNT")));
                    var refresh=AnalyticsDashboardViewModel.class.getDeclaredField("refresh");refresh.setAccessible(true);
                    ((MutableLiveData<AnalyticsDashboardViewModel.RefreshState>)refresh.get(model)).setValue(AnalyticsDashboardViewModel.RefreshState.UNAVAILABLE);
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
            while(!offline[0]&&android.os.SystemClock.elapsedRealtime()<deadline){
                screen.onActivity(activity->{
                    var model=new ViewModelProvider(activity).get(AnalyticsDashboardViewModel.class);
                    offline[0]=model.refresh().getValue()==AnalyticsDashboardViewModel.RefreshState.OFFLINE;
                    if(offline[0]){model.select(0);assertEquals(AnalyticsDashboardViewModel.RefreshState.OFFLINE,model.refresh().getValue());
                        assertEquals(activity.getString(R.string.analytics_refresh_offline),((TextView)activity.findViewById(R.id.analyticsRefreshStatus)).getText().toString());}
                });
                if(!offline[0])Thread.sleep(20);
            }
            assertTrue("Owned QA emulator must be offline; no network refresh should enqueue",offline[0]);
        }
    }
}
