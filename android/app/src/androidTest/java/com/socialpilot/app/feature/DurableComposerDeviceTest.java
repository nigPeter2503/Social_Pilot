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
}
