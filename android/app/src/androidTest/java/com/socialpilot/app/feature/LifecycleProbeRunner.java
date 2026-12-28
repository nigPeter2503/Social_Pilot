package com.socialpilot.app.feature;
/** Instrumentation disables regular-app bootstrap; never fabricates Android saved state. */
public final class LifecycleProbeRunner extends androidx.test.runner.AndroidJUnitRunner {
 public static volatile boolean restored;
 @Override public android.app.Application newApplication(ClassLoader loader,String name,android.content.Context context)throws InstantiationException,IllegalAccessException,ClassNotFoundException {System.setProperty("socialpilot.lifecycle.instrumentation","true");return super.newApplication(loader,name,context);}
 @Override public void callActivityOnCreate(android.app.Activity activity,android.os.Bundle state){restored=state!=null;super.callActivityOnCreate(activity,state);}
}
