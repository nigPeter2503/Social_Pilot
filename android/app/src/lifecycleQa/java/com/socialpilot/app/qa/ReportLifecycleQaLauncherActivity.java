package com.socialpilot.app.qa;
/** Explicit QA property and isolated package required; never in the ordinary APK. */
public final class ReportLifecycleQaLauncherActivity extends android.app.Activity {
 @Override public void onCreate(android.os.Bundle state){super.onCreate(state);if(!getPackageName().contains(".qa."))throw new SecurityException("QA only");startActivity(new android.content.Intent(this,com.socialpilot.app.ui.report.WeeklyReportActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));finish();}
}
