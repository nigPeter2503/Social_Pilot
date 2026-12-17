package com.socialpilot.app.feature;
import androidx.test.core.app.ActivityScenario;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.socialpilot.app.ui.inbox.*;
import org.junit.*;import org.junit.runner.RunWith;import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class ComposerUiDeviceTest {
    @Test public void dialogEditsWithoutAuthorityAndRetainsDraftOnDismiss() {
        try(var scenario=ActivityScenario.launch(InboxActivity.class)){
            scenario.onActivity(activity->{try{
                var model=new ViewModelProvider(activity).get(InboxViewModel.class);model.composer.select("synthetic-test-only",null);model.composer.edit("keep exact draft");
                var method=InboxActivity.class.getDeclaredMethod("showComposer",String.class);method.setAccessible(true);method.invoke(activity,"MO_PHONG — no real reply");
                var field=InboxActivity.class.getDeclaredField("composerDialog");field.setAccessible(true);var dialog=(androidx.appcompat.app.AlertDialog)field.get(activity);
                assertTrue(dialog.isShowing());assertFalse(model.composer.state().canSuggest());assertFalse(model.composer.state().canApprove());dialog.dismiss();
                assertEquals("keep exact draft",model.composer.state().text());
                model.composer.select("synthetic-test-only",null);assertEquals("keep exact draft",model.composer.state().text());
            }catch(Exception failure){throw new AssertionError(failure);}});
        }
    }
}
