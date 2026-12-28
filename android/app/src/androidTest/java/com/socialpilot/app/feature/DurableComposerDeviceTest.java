package com.socialpilot.app.feature;
import android.content.Context;import androidx.lifecycle.ViewModelProvider;import androidx.test.core.app.ActivityScenario;import androidx.test.platform.app.InstrumentationRegistry;import com.socialpilot.app.SocialPilotApplication;import com.socialpilot.app.ui.inbox.*;import com.socialpilot.app.data.local.reply.SqlReplyStore;import com.socialpilot.app.data.repository.commentai.*;import com.socialpilot.app.domain.commentai.*;import androidx.sqlite.db.SupportSQLiteDatabase;import java.util.concurrent.atomic.AtomicBoolean;import org.junit.Test;import static org.junit.Assert.*;import static com.socialpilot.app.data.local.feature.FeatureSql.*;
/** Candidate DB and synthetic authority only. No production schema or network operations. */
public class DurableComposerDeviceTest extends CandidateDatabaseTest {
 protected void featureSchema(SupportSQLiteDatabase db){SqlReplyStore.createCandidateSchema(db);}
 private final AtomicBoolean allowed=new AtomicBoolean(true);
 private CommentContext context(String channel,long rev){return new CommentContext("FACEBOOK","PAGE","qa-owner-"+channel,channel,rev,"qa-local","qa-post","qa-comment","qa-query","POST",null,CommentContext.Parent.ROOT,null,"MO_PHONG","test-source","test-content","test-tone","qa-post","qa-comment","friendly","en");}
 private SqlReplyStore store(){return new SqlReplyStore(db,c->allowed.get(),id->new SqlReplyStore.ProtectedIdentity("qa-key-"+id.canonicalAccountId(),"qa-target-"+id.canonicalAccountId()));}
 private InboxViewModel model(InboxActivity a){return new ViewModelProvider(a).get(InboxViewModel.class);}
 private void await(ActivityScenario<InboxActivity> s,String text)throws Exception{for(int i=0;i<200;i++){boolean[] ready={false};s.onActivity(a->ready[0]=text.equals(model(a).composer.state().text()));if(ready[0])return;Thread.sleep(20);}fail("Durable draft not delivered");}
 @Test public void actualActivityRotateDismissAndDatabaseReopenKeepExactDraft()throws Exception{
  var app=(SocialPilotApplication)InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationContext();var old=app.container().replyDrafts;app.container().replyDrafts=new SqlReplyDraftAccess(store());
  try{try(var s=ActivityScenario.launch(InboxActivity.class)){
   s.onActivity(a->{model(a).composer.select("draft",context("a",1));model(a).composer.edit(" exact 😀 ");});await(s," exact 😀 ");
   assertTrue("selection identity must never become retained draft/attempt metadata",text(db,"SELECT draftId FROM reply_drafts").matches("draft-[a-f0-9-]{36}"));
   s.recreate();s.onActivity(a->model(a).composer.select("draft",context("a",1)));await(s," exact 😀 ");
   s.onActivity(a->{try{var m=InboxActivity.class.getDeclaredMethod("showComposer",String.class);m.setAccessible(true);m.invoke(a,"MO_PHONG candidate");var f=InboxActivity.class.getDeclaredField("composerDialog");f.setAccessible(true);((androidx.appcompat.app.AlertDialog)f.get(a)).dismiss();}catch(Exception e){throw new AssertionError(e);}});
   s.onActivity(a->model(a).composer.select("draft",context("a",1)));await(s," exact 😀 ");
  }
  reopen();app.container().replyDrafts=new SqlReplyDraftAccess(store());try(var s=ActivityScenario.launch(InboxActivity.class)){s.onActivity(a->model(a).composer.select("draft",context("a",1)));await(s," exact 😀 ");}
  assertEquals(" exact 😀 ",store().loadDraft(text(db,"SELECT draftId FROM reply_drafts"),context("a",1)).text());
  }finally{app.container().replyDrafts=old;}
 }
 @Test public void approveEditScopeRetireAndMissingAuthorityAreFailClosed()throws Exception{
  var store=store();var c=context("a",1);assertTrue(store.saveDraft("a",c,0,1,"first"));assertTrue(store.approve("a",1,1,"first"));assertTrue(store.approve("a",1,1,"first"));assertTrue(store.saveDraft("a",c,1,2,"edited"));
  var id=new ReplyActionIdentity("qa",com.socialpilot.app.domain.contract.social.Platform.FACEBOOK,com.socialpilot.app.domain.contract.social.AccountType.PAGE,c.accountId,c.nativePostId,null,CommentContext.Parent.ROOT,null,c.nativeCommentId);assertNull(store.reserve("a",1,"old-approval",id,(d,a)->true));
  assertTrue(store.saveDraft("b",context("b",1),0,1,"keepB"));assertTrue(store.saveDraft("a2",context("a",2),0,1,"keepR2"));store.deleteRetired("a",1);assertNull(store.loadDraft("a",c));assertNotNull(store.loadDraft("b",context("b",1)));assertNotNull(store.loadDraft("a2",context("a",2)));
  allowed.set(false);assertFalse(store.current(context("b",1)));assertNull(store.loadDraft("b",context("b",1)));assertFalse(store.saveDraft("denied",context("a",1),0,1,"x"));assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_attempts"));
 }
 private String dialogText(android.view.View v){var b=new StringBuilder();if(v instanceof android.widget.TextView t)b.append(t.getText()).append('\n');if(v instanceof android.view.ViewGroup g)for(int i=0;i<g.getChildCount();i++)b.append(dialogText(g.getChildAt(i)));return b.toString();}

 private androidx.appcompat.app.AlertDialog dialog(InboxActivity a){try{var f=InboxActivity.class.getDeclaredField("composerDialog");f.setAccessible(true);return (androidx.appcompat.app.AlertDialog)f.get(a);}catch(Exception e){throw new AssertionError(e);}}
 private void awaitStatus(ActivityScenario<InboxActivity> screen,ReplyComposer.Status status)throws Exception{for(int i=0;i<250;i++){boolean[] ready={false};screen.onActivity(a->ready[0]=model(a).composer.state().status()==status);if(ready[0])return;Thread.sleep(20);}fail("Composer status timeout: "+status);}
 private void captureDialog(ActivityScenario<InboxActivity> screen,String name)throws Exception{for(int i=0;i<250;i++){boolean[] ready={false};screen.onActivity(a->{var d=dialog(a);ready[0]=d!=null&&d.isShowing()&&d.getWindow().getDecorView().getWidth()>0&&d.getWindow().getDecorView().getHeight()>0;});if(ready[0]){screen.onActivity(a->UiReviewCapture.save(a,dialog(a).getWindow().getDecorView(),name));return;}Thread.sleep(20);}fail("Composer dialog layout timeout");}
 @Test public void verifiedEditableDraftDoesNotDisplayUnavailableWarning()throws Exception{verifiedStatusMatrix("en");}
 @Test public void vietnameseVerifiedDraftStatusAndApprovalAreConsistent()throws Exception{verifiedStatusMatrix("vi");}
 private void verifiedStatusMatrix(String language)throws Exception{
  var inst=InstrumentationRegistry.getInstrumentation();var app=(SocialPilotApplication)inst.getTargetContext().getApplicationContext();var old=app.container().replyDrafts;app.container().replyDrafts=new SqlReplyDraftAccess(store());
  inst.runOnMainSync(()->androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(androidx.core.os.LocaleListCompat.forLanguageTags(language)));
  try(var screen=ActivityScenario.launch(InboxActivity.class)){
   screen.onActivity(a->{model(a).composer.select("status-draft",context("a",1));model(a).composer.edit("approved context text");});await(screen,"approved context text");
   screen.onActivity(a->{try{assertTrue(model(a).composer.state().canSuggest());assertTrue(model(a).composer.state().canApprove());var show=InboxActivity.class.getDeclaredMethod("showComposer",String.class);show.setAccessible(true);show.invoke(a,"MO_PHONG verified context");assertFalse("Enabled composer controls contradict unavailable status",dialogText(dialog(a).getWindow().getDecorView()).contains(a.getString(com.socialpilot.app.R.string.reply_unavailable)));}catch(Exception e){throw new AssertionError(e);}});
   captureDialog(screen,"sp043-verified-composer-"+language+".png");
   screen.onActivity(a->model(a).composer.approve("approved context text"));awaitStatus(screen,ReplyComposer.Status.APPROVED);
   screen.onActivity(a->assertTrue(dialogText(dialog(a).getWindow().getDecorView()).contains(a.getString(com.socialpilot.app.R.string.reply_approved))));captureDialog(screen,"sp043-approved-composer-"+language+".png");
   allowed.set(false);screen.onActivity(a->model(a).composer.invalidate());awaitStatus(screen,ReplyComposer.Status.STALE);
   screen.onActivity(a->{assertFalse(model(a).composer.state().canSuggest());assertFalse(model(a).composer.state().canApprove());assertTrue(dialogText(dialog(a).getWindow().getDecorView()).contains(a.getString(com.socialpilot.app.R.string.reply_unavailable)));});
   assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_attempts"));
  }finally{app.container().replyDrafts=old;inst.runOnMainSync(()->androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(androidx.core.os.LocaleListCompat.getEmptyLocaleList()));}
 }

}
