package com.socialpilot.app.qa.inbox;
import android.app.Application;
import android.content.Context;
import androidx.test.runner.AndroidJUnitRunner;
import androidx.work.Configuration;
import androidx.work.testing.WorkManagerTestInitHelper;
/** No AppContainer, app startup, persistent WorkManager or provider binding is constructed. */
public final class InboxPreflightRunner extends AndroidJUnitRunner {
    @Override public Application newApplication(ClassLoader loader,String name,Context context)
            throws InstantiationException,IllegalAccessException,ClassNotFoundException {
        Application app=super.newApplication(getClass().getClassLoader(),OfflineApplication.class.getName(),context);
        WorkManagerTestInitHelper.initializeTestWorkManager(app,new Configuration.Builder().build());return app;
    }
    public static final class OfflineApplication extends Application {
        @Override public Context getApplicationContext(){return this;}
    }
}
