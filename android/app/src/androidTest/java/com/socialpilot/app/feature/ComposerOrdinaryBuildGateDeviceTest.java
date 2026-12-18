package com.socialpilot.app.feature;
/** Explicit ordinary-build negative control; no network or source privilege is granted. */
public final class ComposerOrdinaryBuildGateDeviceTest {
 @org.junit.Test public void lifecycleBootstrapIsAbsentAndDefaultPortStillBlocks()throws Exception{
  org.junit.Assume.assumeTrue("ordinary build invocation only","true".equals(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("ordinary")));
  var ctx=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext();org.junit.Assert.assertTrue(ctx.getPackageName().contains(".qa."));
  var app=(com.socialpilot.app.SocialPilotApplication)ctx.getApplicationContext();org.junit.Assert.assertEquals(com.socialpilot.app.SocialPilotApplication.class,app.getClass());org.junit.Assert.assertFalse(app.container().replyDrafts.current(null));org.junit.Assert.assertNull(app.container().replyDrafts.load("qa",null));
  try{Class.forName("com.socialpilot.app.qa.ComposerLifecycleQaApplication",false,ctx.getClassLoader());org.junit.Assert.fail("QA class leaked into ordinary APK");}catch(ClassNotFoundException expected){}
  try{ctx.getPackageManager().getActivityInfo(new android.content.ComponentName(ctx,"com.socialpilot.app.qa.ComposerLifecycleQaLauncherActivity"),0);org.junit.Assert.fail("QA activity leaked into ordinary manifest");}catch(android.content.pm.PackageManager.NameNotFoundException expected){}
 }
}
