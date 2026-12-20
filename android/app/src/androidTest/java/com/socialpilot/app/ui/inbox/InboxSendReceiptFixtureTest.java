package com.socialpilot.app.ui.inbox;

import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.repository.commentai.*;
import com.socialpilot.app.domain.commentai.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.*;

/** Dedicated UI fixture: no credentials/provider/AI and no production binding. */
public class InboxSendReceiptFixtureTest {
    @Test public void successShowsIdAndReadbackAndRemainsBlockedAfterDialogReopen() throws Exception { exercise(false,false); }
    @Test public void unknownDisablesRetryAcrossDialogReopen() throws Exception { exercise(true,false); }
    @Test public void switchingSelectionDiscardsLateReceipt() throws Exception { exercise(false,true); }
    private void exercise(boolean unknown,boolean changeSelection) throws Exception {
        var instrumentation=InstrumentationRegistry.getInstrumentation();
        var context=instrumentation.getTargetContext();
        assumeTrue("Dedicated package required",context.getPackageName().equals("com.socialpilot.app.qa.tv4sp043"));
        var container=((SocialPilotApplication)context.getApplicationContext()).container();
        var priorDrafts=container.replyDrafts;var priorSender=container.replySender;
        var gate=new CountDownLatch(1);var entered=new CountDownLatch(1);var calls=new AtomicInteger();
        container.replyDrafts=new ReplyDraftAccess(){
            Draft row=new Draft(1,0,"");
            public boolean current(CommentContext c){return c!=null;}
            public Draft load(String k,CommentContext c){return row;}
            public boolean save(String k,CommentContext c,long r,long g,String t){row=new Draft(r+1,g,t);return true;}
            public boolean approve(String k,CommentContext c,long r,long g,String t){return row.text().equals(t);}
        };
        container.replySender=new ReplySendAccess(){
            public CandidateReplyDispatcher.Outcome send(CommentContext c,long r,long g,String t){return sendResult(c,r,g,t).outcome();}
            public ReplySendResult sendResult(CommentContext c,long r,long g,String t){
                calls.incrementAndGet();entered.countDown();
                try{if(!gate.await(10,TimeUnit.SECONDS))throw new IllegalStateException("fixture timeout");}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}
                return unknown?ReplySendResult.of(CandidateReplyDispatcher.Outcome.UNKNOWN):new ReplySendResult(CandidateReplyDispatcher.Outcome.SUCCESS,"fixture-123",ReplyReadbackVerifier.Status.VERIFIED);
            }
        };
        var model=new AtomicReference<InboxViewModel>();var activity=new AtomicReference<InboxActivity>();
        try(var scenario=ActivityScenario.launch(InboxActivity.class)){
            scenario.onActivity(a->{activity.set(a);var m=new ViewModelProvider(a).get(InboxViewModel.class);model.set(m);
                m.composer.select("synthetic",new CommentContext("FACEBOOK","PAGE","account","channel",1,"local","post","parent","query","POST",null,CommentContext.Parent.ROOT,null,"MO_PHONG","v1","c1","t1","post","comment","friendly","en"));m.composer.edit("exact fixture");});
            await(()->model.get().composer.state().canApprove());
            scenario.onActivity(a->model.get().composer.approve("exact fixture"));
            await(()->model.get().composer.state().status()==ReplyComposer.Status.APPROVED);
            scenario.onActivity(a->{show(a);assertTrue(sendButton(a).isEnabled());sendButton(a).performClick();});
            assertEquals(0,calls.get()); // confirmation is required before dispatch
            scenario.onActivity(a->{
                var positive=android.view.inspector.WindowInspector.getGlobalWindowViews().stream()
                    .map(root->root.<Button>findViewById(android.R.id.button1)).filter(java.util.Objects::nonNull).filter(View::isShown).findFirst().orElseThrow();
                assertTrue(positive.performClick());
            });
            assertTrue(entered.await(5,TimeUnit.SECONDS));
            scenario.onActivity(a->{model.get().sendApproved();assertFalse(sendButton(a).isEnabled());
                if(changeSelection)model.get().select(null,null,com.socialpilot.app.data.local.comment.CommentStore.Handled.ALL);});
            gate.countDown();
            if(changeSelection){
                await(()->!model.get().composer.sending());
                scenario.onActivity(a->assertNull(model.get().sendResult.getValue()));
            }else{
                await(()->model.get().sendResult.getValue()!=null);
                scenario.onActivity(a->{
                    assertEquals(unknown?"UNKNOWN":"SUCCESS",model.get().sendStatus.getValue());assertFalse(sendButton(a).isEnabled());
                    assertTrue(contains(dialog(a).getWindow().getDecorView(),a.getString(unknown?R.string.reply_send_unknown:R.string.reply_readback_verified)));
                    if(!unknown)assertTrue(contains(dialog(a).getWindow().getDecorView(),"fixture-123"));
                    dialog(a).dismiss();show(a);assertFalse(sendButton(a).isEnabled());model.get().sendApproved();
                });
            }
            assertEquals(1,calls.get());
        }finally{gate.countDown();container.replyDrafts=priorDrafts;container.replySender=priorSender;}
    }
    private interface Check {boolean ready();}
    private static void await(Check check)throws Exception{long end=System.currentTimeMillis()+10000;while(System.currentTimeMillis()<end){if(check.ready())return;Thread.sleep(25);}fail("UI fixture timed out");}
    private static AlertDialog dialog(InboxActivity a){try{var f=InboxActivity.class.getDeclaredField("composerDialog");f.setAccessible(true);return (AlertDialog)f.get(a);}catch(Exception e){throw new AssertionError(e);}}
    private static void show(InboxActivity a){try{var m=InboxActivity.class.getDeclaredMethod("showComposer",String.class);m.setAccessible(true);m.invoke(a,"MO_PHONG");}catch(Exception e){throw new AssertionError(e);}}
    private static Button sendButton(InboxActivity a){return find(dialog(a).getWindow().getDecorView(),a.getString(R.string.reply_send));}
    private static Button find(View v,String label){if(v instanceof Button b&&label.contentEquals(b.getText()))return b;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){var b=find(g.getChildAt(i),label);if(b!=null)return b;}return null;}
    private static boolean contains(View v,String text){if(v instanceof TextView t&&t.getText().toString().contains(text))return true;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)if(contains(g.getChildAt(i),text))return true;return false;}
}
