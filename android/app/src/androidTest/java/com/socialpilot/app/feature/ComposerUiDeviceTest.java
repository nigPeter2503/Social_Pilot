package com.socialpilot.app.feature;
import androidx.test.core.app.ActivityScenario;import androidx.lifecycle.ViewModelProvider;import com.socialpilot.app.ui.inbox.*;import org.junit.Test;import static org.junit.Assert.*;
public class ComposerUiDeviceTest {
 @Test public void dialogEditsWithoutAuthorityAndRetainsDraftOnDismiss()throws Exception{
  try(var s=ActivityScenario.launch(InboxActivity.class)){
   s.onActivity(a->{var m=new ViewModelProvider(a).get(InboxViewModel.class);m.composer.select("synthetic-test-only",null);m.composer.edit("keep exact draft");});
   for(int i=0;i<200;i++){boolean[] ready={false};s.onActivity(a->ready[0]=new ViewModelProvider(a).get(InboxViewModel.class).composer.state().text().equals("keep exact draft"));if(ready[0])break;Thread.sleep(20);}
   s.onActivity(a->{try{var m=new ViewModelProvider(a).get(InboxViewModel.class);assertEquals("keep exact draft",m.composer.state().text());var show=InboxActivity.class.getDeclaredMethod("showComposer",String.class);show.setAccessible(true);show.invoke(a,"MO_PHONG no authority");var f=InboxActivity.class.getDeclaredField("composerDialog");f.setAccessible(true);var d=(androidx.appcompat.app.AlertDialog)f.get(a);assertFalse(m.composer.state().canSuggest());assertFalse(m.composer.state().canApprove());d.dismiss();assertEquals("keep exact draft",m.composer.state().text());}catch(Exception e){throw new AssertionError(e);}});
  }
 }
}
