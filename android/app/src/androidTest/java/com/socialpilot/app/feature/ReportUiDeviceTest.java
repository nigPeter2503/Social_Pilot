package com.socialpilot.app.feature;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.socialpilot.app.ui.report.WeeklyReportActivity;
import com.socialpilot.app.domain.report.*;
import android.view.View;import android.view.ViewGroup;import android.widget.TextView;
import org.junit.*;import org.junit.runner.RunWith;import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class ReportUiDeviceTest {
    @Test public void actualScreenRendersValidatedReportAndUnavailableState() throws Exception {
        try(var scenario=ActivityScenario.launch(WeeklyReportActivity.class)){
            scenario.onActivity(activity->{try{
                var method=WeeklyReportActivity.class.getDeclaredMethod("render",WeeklyReportController.State.class);method.setAccessible(true);
                var source=ReportStoreDeviceTest.source("a",1,"ui-qa");var envelope=ReportStoreDeviceTest.envelope(source);
                var selection=new WeeklyReportController.Selection("a",1,source.query.start,source.query.zone,"vi");
                method.invoke(activity,new WeeklyReportController.State(WeeklyReportController.Status.READY,selection,envelope,null));
                String text=allText(activity.getWindow().getDecorView());assertTrue(text.contains("30 definition"));assertFalse("Raw source ids belong in the sources dialog",text.contains(source.included.get(0).id));
                var decor=activity.getWindow().getDecorView();decor.findViewById(android.R.id.content).requestLayout();var bitmap=android.graphics.Bitmap.createBitmap(decor.getWidth(),decor.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);decor.draw(new android.graphics.Canvas(bitmap));
                try(var out=new java.io.FileOutputStream(new java.io.File(activity.getFilesDir(),"sp050-report-synthetic.png"))){bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}finally{bitmap.recycle();}
                method.invoke(activity,new WeeklyReportController.State(WeeklyReportController.Status.UNAVAILABLE,selection,null,"SOURCE_UNAVAILABLE"));
                assertFalse(allText(activity.getWindow().getDecorView()).contains("30 definition"));
            }catch(Exception failure){throw new AssertionError(failure);}});
        }
    }
    private static String allText(View view){StringBuilder result=new StringBuilder();if(view instanceof TextView text)result.append(text.getText()).append('\n');if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++)result.append(allText(group.getChildAt(i)));return result.toString();}
}
