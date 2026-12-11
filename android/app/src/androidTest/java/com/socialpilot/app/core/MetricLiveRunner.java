package com.socialpilot.app.core;

import android.app.Application;
import android.content.Context;
import androidx.test.runner.AndroidJUnitRunner;
import androidx.work.Configuration;
import androidx.work.testing.WorkManagerTestInitHelper;

/** Diagnostic process only. Never constructs SocialPilotApplication/AppContainer or restores disk work. */
public final class MetricLiveRunner extends AndroidJUnitRunner {
    @Override public Application newApplication(ClassLoader cl, String name, Context context)
            throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        Application app = super.newApplication(getClass().getClassLoader(), IsolatedApplication.class.getName(), context);
        // Before ContentProviders (including AndroidX Startup) are installed. Test WorkManager uses
        // an in-memory database/TestScheduler, so existing persistent jobs cannot be restored.
        WorkManagerTestInitHelper.initializeTestWorkManager(app, new Configuration.Builder().build());
        return app;
    }

    public static final class IsolatedApplication extends Application {
        // LoadedApk has not installed its Application yet during Instrumentation.newApplication.
        @Override public Context getApplicationContext() { return this; }
    }
}
