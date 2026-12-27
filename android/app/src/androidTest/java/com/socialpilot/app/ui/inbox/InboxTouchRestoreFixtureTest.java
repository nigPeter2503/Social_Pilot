package com.socialpilot.app.ui.inbox;
import static com.socialpilot.app.data.repository.commentai.ReplyTransportFixtures.*;

import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import androidx.sqlite.db.*;
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.Gson;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.local.comment.StoredComment;
import com.socialpilot.app.data.local.publishedpost.PublishedPost;
import com.socialpilot.app.data.local.reply.SqlReplyStore;
import com.socialpilot.app.data.remote.social.CommentPageRequest;
import com.socialpilot.app.data.repository.comment.*;
import com.socialpilot.app.data.repository.commentai.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.*;
import static com.socialpilot.app.data.local.feature.FeatureSql.number;

/** Three isolated runs: touch/recreate, processSeed, force-stop, processRestore. Never uses a real grant. */
public class InboxTouchRestoreFixtureTest {
    private static final String PROCESS_DB="tv4-process-receipt.db";
    private static final String EXACT="MO_PHONG touch reply";
    @Test public void touchConfirmationAndReceiptSurviveActivityRecreation()throws Exception{run("tv4-touch-receipt.db",true,true);}
    @Test public void processSeed()throws Exception{
        assumeTrue("Explicit process seed phase required","process-seed".equals(InstrumentationRegistry.getArguments().getString("fixturePhase")));
        run(PROCESS_DB,true,false);
        assertTrue(target().getSharedPreferences("tv4-process-fixture",0).edit().putInt("seedPid",android.os.Process.myPid()).commit());
        System.out.println("TV4_PROCESS_SEED_PID="+android.os.Process.myPid());
    }
    @Test public void processRestore()throws Exception{
        assumeTrue("Explicit process restore phase required","process-restore".equals(InstrumentationRegistry.getArguments().getString("fixturePhase")));
        int seed=target().getSharedPreferences("tv4-process-fixture",0).getInt("seedPid",-1);
        assertTrue("Seed must run first",seed>0);assertNotEquals("Must stop target process between phases",seed,android.os.Process.myPid());
        System.out.println("TV4_PROCESS_RESTORE_PID="+android.os.Process.myPid()+" SEED_PID="+seed);
        run(PROCESS_DB,false,false);
        assertTrue(target().getSharedPreferences("tv4-process-fixture",0).edit().putInt("restorePid",android.os.Process.myPid()).commit());
        assertTrue(target().deleteDatabase(PROCESS_DB));
    }
    private static android.content.Context target(){return InstrumentationRegistry.getInstrumentation().getTargetContext();}
    private void run(String database,boolean seed,boolean recreate)throws Exception{
        assumeTrue("Dedicated package only",target().getPackageName().equals("com.socialpilot.app.qa.tv4sp043"));
        var container=((SocialPilotApplication)target().getApplicationContext()).container();
        assertFalse("Production sender must still be unbound",container.replySender.available());
        var priorDrafts=container.replyDrafts;var priorSender=container.replySender;var priorAuthority=container.replyContextAuthority;
        if(seed)target().deleteDatabase(database);
        var helper=new FrameworkSQLiteOpenHelperFactory().create(SupportSQLiteOpenHelper.Configuration.builder(target()).name(database).callback(new SupportSQLiteOpenHelper.Callback(1){
            public void onConfigure(SupportSQLiteDatabase db){db.setForeignKeyConstraintsEnabled(true);}
            public void onCreate(SupportSQLiteDatabase db){SqlReplyStore.createCandidateSchema(db);}
            public void onUpgrade(SupportSQLiteDatabase db,int oldVersion,int newVersion){throw new AssertionError("fixture only");}
        }).build());
        var db=helper.getWritableDatabase();
        var store=new SqlReplyStore(db,c->c.channelId.equals("touch-fixture")&&c.connectionRevision==1,
                id->new SqlReplyStore.ProtectedIdentity("synthetic-action","synthetic-target"));
        var access=new SqlReplyDraftAccess(store);
        var dispatcher=new CandidateReplyDispatcher(store,new Object(), immediate(p->{if(!seed)throw new AssertionError("Restoration must never send");assertEquals(EXACT,p.exactText());return "789";}),
                new ReplyReadbackVerifier((p,id)->new ReplyReadbackVerifier.Observation(p.context().key(),id,"456",EXACT)));
        container.replyDrafts=access;container.replySender=access.sender(dispatcher,"fixture",(connection,attempt)->true);
        container.replyContextAuthority=f->new SelectedCommentContext.Stamps(f,"fixture-source","fixture-content","fixture-tone","friendly","en");
        var model=new AtomicReference<InboxViewModel>();
        try(var scenario=ActivityScenario.launch(InboxActivity.class)){
            select(scenario,model);
            if(seed){
                scenario.onActivity(a->model.get().composer.edit(EXACT));await(()->model.get().composer.state().text().equals(EXACT)&&model.get().composer.state().canApprove());
                scenario.onActivity(InboxTouchRestoreFixtureTest::show);
                tap(button(scenario,R.string.reply_approve),true);tap(positive(),true);
                await(()->model.get().composer.state().status()==com.socialpilot.app.domain.commentai.ReplyComposer.Status.APPROVED);
                tap(button(scenario,R.string.reply_send),true);assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_attempts"));
                tap(positive(),true);
            }
            await(()->"SUCCESS".equals(model.get().sendStatus.getValue()));
            if(recreate){
                scenario.recreate();select(scenario,model);await(()->"SUCCESS".equals(model.get().sendStatus.getValue()));
            }
            scenario.onActivity(a->{show(a);assertEquals("789",model.get().sendResult.getValue().replyId());assertEquals(ReplyReadbackVerifier.Status.VERIFIED,model.get().sendResult.getValue().verification());
                assertEquals(EXACT,model.get().composer.state().text());assertFalse(find(dialog(a).getWindow().getDecorView(),a.getString(R.string.reply_send)).isEnabled());
                assertTrue(contains(dialog(a).getWindow().getDecorView(),"789"));assertTrue(contains(dialog(a).getWindow().getDecorView(),a.getString(R.string.reply_readback_verified)));});
            tap(button(scenario,R.string.reply_send),false);
            assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_attempts"));assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_receipts"));
        }finally{container.replyDrafts=priorDrafts;container.replySender=priorSender;container.replyContextAuthority=priorAuthority;helper.close();if(recreate)target().deleteDatabase(database);}
    }
    private static void select(ActivityScenario<InboxActivity> scenario,AtomicReference<InboxViewModel> model)throws Exception{
        scenario.onActivity(a->{var m=new ViewModelProvider(a).get(InboxViewModel.class);model.set(m);m.compose(selected());});
        await(()->model.get().composerContext.getValue()!=null&&model.get().composerContext.getValue().context()!=null&&model.get().composer.state().canSuggest());
    }
    private static InboxRepository.SelectedComment selected(){
        var q=new CommentPageRequest(CommentPageRequest.Account.FACEBOOK_PAGE,"touch-fixture",1,"account","123",CommentPageRequest.Target.POST,"123",null,CommentPageRequest.Query.FB_TOPLEVEL,10,null,"v27.0",null);
        var json=new Gson();
        var c=json.fromJson("{\"localPostId\":\"local\",\"message\":\"comment\",\"observation\":{\"scope\":{\"platform\":\"FACEBOOK\",\"channelId\":\"touch-fixture\",\"connectionRevision\":1},\"postId\":\"123\",\"commentId\":\"456\",\"parentState\":\"ROOT\",\"contentState\":\"AVAILABLE\",\"message\":\"comment\",\"source\":\"MO_PHONG\",\"sourceRef\":\"fixture\",\"syncedAt\":1}}",StoredComment.class);
        var post=json.fromJson("{\"id\":\"local\",\"scope\":{\"platform\":\"FACEBOOK\",\"accountType\":\"PAGE\",\"channelId\":\"touch-fixture\",\"connectionRevision\":1,\"externalAccountId\":\"account\"},\"externalPostId\":\"123\",\"content\":\"post\",\"contentSourceRef\":\"fixture\",\"ownershipEvidenceRef\":\"fixture\"}",PublishedPost.class);
        return new InboxRepository.SelectedComment(new CommentInbox.Selection(q,c,null),post,null);
    }
    private static Button button(ActivityScenario<InboxActivity> scenario,int label){var found=new AtomicReference<Button>();scenario.onActivity(a->found.set(find(dialog(a).getWindow().getDecorView(),a.getString(label))));assertNotNull(found.get());return found.get();}
    private static Button positive(){var b=new AtomicReference<Button>();InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{for(var root:android.view.inspector.WindowInspector.getGlobalWindowViews()){Button v=root.findViewById(android.R.id.button1);if(v!=null&&v.isShown())b.set(v);}});assertNotNull(b.get());return b.get();}
    private static void tap(View view,boolean enabled){
        var instrumentation=InstrumentationRegistry.getInstrumentation();var point=new int[2];
        instrumentation.runOnMainSync(()->{assertTrue(view.isShown());if(enabled)assertTrue(view.isEnabled());view.getLocationOnScreen(point);point[0]+=view.getWidth()/2;point[1]+=view.getHeight()/2;});
        long start=SystemClock.uptimeMillis();
        for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){var event=MotionEvent.obtain(start,SystemClock.uptimeMillis(),action,point[0],point[1],0);event.setSource(InputDevice.SOURCE_TOUCHSCREEN);try{assertTrue(instrumentation.getUiAutomation().injectInputEvent(event,true));}finally{event.recycle();}}
        instrumentation.waitForIdleSync();
    }
    private static AlertDialog dialog(InboxActivity a){try{var f=InboxActivity.class.getDeclaredField("composerDialog");f.setAccessible(true);return (AlertDialog)f.get(a);}catch(Exception e){throw new AssertionError(e);}}
    private static void show(InboxActivity a){try{var m=InboxActivity.class.getDeclaredMethod("showComposer",String.class);m.setAccessible(true);m.invoke(a,"MO_PHONG touch/process fixture");}catch(Exception e){throw new AssertionError(e);}}
    private static Button find(View v,String text){if(v instanceof Button b&&text.contentEquals(b.getText()))return b;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){var b=find(g.getChildAt(i),text);if(b!=null)return b;}return null;}
    private static boolean contains(View v,String text){if(v instanceof TextView t&&t.getText().toString().contains(text))return true;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)if(contains(g.getChildAt(i),text))return true;return false;}
    private static void await(BooleanSupplier check)throws Exception{long end=SystemClock.uptimeMillis()+10000;while(SystemClock.uptimeMillis()<end){if(check.getAsBoolean())return;Thread.sleep(25);}fail("Touch/restore fixture timed out");}
}
