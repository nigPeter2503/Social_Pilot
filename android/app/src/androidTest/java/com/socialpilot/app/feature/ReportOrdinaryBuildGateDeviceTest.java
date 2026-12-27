package com.socialpilot.app.feature;
/** Explicit ordinary-build negative control; no network or source privilege is granted. */
public final class ReportOrdinaryBuildGateDeviceTest {
 @org.junit.Test public void lifecycleBootstrapIsAbsentAndDefaultPortStillBlocks()throws Exception{
  org.junit.Assume.assumeTrue("ordinary build invocation only","true".equals(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("ordinary")));
  var ctx=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext();org.junit.Assert.assertTrue(ctx.getPackageName().contains(".qa."));
  var app=(com.socialpilot.app.SocialPilotApplication)ctx.getApplicationContext();org.junit.Assert.assertEquals(com.socialpilot.app.SocialPilotApplication.class,app.getClass());var s=new com.socialpilot.app.domain.report.WeeklyReportController.Selection("qa-channel",1,1796576400000L,"Asia/Ho_Chi_Minh","vi");org.junit.Assert.assertFalse(app.container().weeklyReports.history(s).available());
  try{Class.forName("com.socialpilot.app.qa.ReportLifecycleQaApplication",false,ctx.getClassLoader());org.junit.Assert.fail("QA class leaked into ordinary APK");}catch(ClassNotFoundException expected){}
  try{ctx.getPackageManager().getActivityInfo(new android.content.ComponentName(ctx,"com.socialpilot.app.qa.ReportLifecycleQaLauncherActivity"),0);org.junit.Assert.fail("QA activity leaked into ordinary manifest");}catch(android.content.pm.PackageManager.NameNotFoundException expected){}
 }
}
