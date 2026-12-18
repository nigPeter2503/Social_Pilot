package com.socialpilot.app.ui.report;

import android.app.Application;
import android.os.*;
import androidx.lifecycle.*;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.data.report.*;
import com.socialpilot.app.domain.report.*;
import java.util.*;

public final class WeeklyReportViewModel extends AndroidViewModel {
    final MutableLiveData<List<ChannelEntity>> channels = new MutableLiveData<>(Collections.emptyList());
    final MutableLiveData<WeeklyReportController.State> state = new MutableLiveData<>();
    final WeeklyReportController controller;
    private boolean cleared;
    private long channelGeneration;
    private final androidx.room.InvalidationTracker.Observer channelChanges;
    private long historyGeneration;
    final MutableLiveData<com.socialpilot.app.data.report.WeeklyReportAccess.History> history = new MutableLiveData<>();
    public WeeklyReportViewModel(Application application) {
        super(application);
        var container = ((SocialPilotApplication) application).container();
        Handler main = new Handler(Looper.getMainLooper());
        // Observed producer authority and persistence are not released yet. No call is admitted.
        controller = new WeeklyReportController(new WeeklyReportBackend(container.ai, container.weeklyReports,
                container.io, main::post), state::setValue);
        state.setValue(controller.state());
        channelChanges=new androidx.room.InvalidationTracker.Observer("channels") {
            @Override public void onInvalidated(java.util.Set<String> tables){main.post(()->{if(!cleared){cancel();channels.setValue(Collections.emptyList());reloadChannels();}});}
        };
        container.database.getInvalidationTracker().addObserver(channelChanges);
        reloadChannels();
    }
    private void reloadChannels(){
        var container=((SocialPilotApplication)getApplication()).container();
        Handler main=new Handler(Looper.getMainLooper());long operation=++channelGeneration;
        container.io.execute(() -> {
            List<ChannelEntity> result;
            try { result = container.database.channels().list(); } catch (RuntimeException unavailable) { result = Collections.emptyList(); }
            List<ChannelEntity> loaded = result;
            main.post(() -> { if (!cleared&&operation==channelGeneration) channels.setValue(loaded); });
        });
    }
    void cancel(){historyGeneration++;history.setValue(null);controller.cancel();}
    void loadHistory(){
        var selection=controller.state().selection();if(selection==null)return;
        long operation=++historyGeneration;
        var container=((SocialPilotApplication)getApplication()).container();
        container.io.execute(()-> {
            com.socialpilot.app.data.report.WeeklyReportAccess.History loaded;
            try{loaded=container.weeklyReports.history(selection);}catch(RuntimeException unavailable){loaded=new com.socialpilot.app.data.report.WeeklyReportAccess.History(false,Collections.emptyList());}
            var result=loaded;new Handler(Looper.getMainLooper()).post(()->{if(!cleared&&operation==historyGeneration&&selection.equals(controller.state().selection()))history.setValue(result);});
        });
    }
    @Override protected void onCleared() { cleared = true;historyGeneration++;channelGeneration++;controller.close();((SocialPilotApplication)getApplication()).container().database.getInvalidationTracker().removeObserver(channelChanges); }
}
