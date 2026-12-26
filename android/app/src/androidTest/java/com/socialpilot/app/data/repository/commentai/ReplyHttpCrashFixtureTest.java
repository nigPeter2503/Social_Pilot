package com.socialpilot.app.data.repository.commentai;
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
import com.google.gson.JsonObject;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.local.reply.SqlReplyStore;
import com.socialpilot.app.ui.inbox.InboxActivity;
import com.socialpilot.app.ui.inbox.InboxViewModel;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import okhttp3.mockwebserver.MockResponse;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.*;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;

/** Explicit crash-seed (expected interrupted) and crash-restore runs in a dedicated QA package. */
public class ReplyHttpCrashFixtureTest {
    private static final String DB="e104-http-crash.db";
    private static android.content.Context target(){return InstrumentationRegistry.getInstrumentation().getTargetContext();}
    private static void phase(String expected){
        assumeTrue("Explicit crash phase only",expected.equals(InstrumentationRegistry.getArguments().getString("fixturePhase")));
        assertEquals("com.socialpilot.app.qa.tv4sp043",target().getPackageName());
    }
    private static SupportSQLiteOpenHelper helper(){return new FrameworkSQLiteOpenHelperFactory().create(SupportSQLiteOpenHelper.Configuration.builder(target()).name(DB).callback(new SupportSQLiteOpenHelper.Callback(1){
        public void onConfigure(SupportSQLiteDatabase db){db.setForeignKeyConstraintsEnabled(true);}
        public void onCreate(SupportSQLiteDatabase db){SqlReplyStore.createCandidateSchema(db);}
        public void onUpgrade(SupportSQLiteDatabase db,int oldVersion,int newVersion){throw new AssertionError("fixture only");}
    }).build());}
    @Test public void seedAcceptedHttpBeforeReceiptCommit()throws Exception{
        phase("crash-seed");target().deleteDatabase(DB);new File(target().getFilesDir(),"e104-crash-accepted.json").delete();new File(target().getFilesDir(),"e104-crash-recovery.json").delete();
        try(var helper=helper();var loop=new ReplyHttpFixture.Loopback()){
            var db=helper.getWritableDatabase();var store=ReplyHttpFixture.store(db);var c=ReplyHttpFixture.context(false);
            assertTrue(store.saveDraft("crash-draft",c,0,1,ReplyHttpFixture.TEXT));assertTrue(store.approve("crash-draft",1,1,ReplyHttpFixture.TEXT));
            loop.server.enqueue(new MockResponse().setBody("{\"id\":\"789\"}"));
            var http=new MetaManualReplyTransport(loop.client,x->new MetaManualReplyTransport.Grant(x.key(),"fixture-token"),loop.server.url("/"));
            var dispatcher=new CandidateReplyDispatcher(store,new Object(), immediate(payload->{
                String replyId=http.send(payload);assertEquals("789",replyId);
                var request=loop.server.takeRequest(5,TimeUnit.SECONDS);assertNotNull(request);assertEquals("POST",request.getMethod());assertEquals("/v27.0/456/comments",request.getPath());assertEquals(1,loop.server.getRequestCount());
                assertEquals("DISPATCHING",text(db,"SELECT state FROM reply_claims"));assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_receipts"));
                db.execSQL("CREATE TABLE qa_acceptance(pid INTEGER NOT NULL,replyId TEXT NOT NULL,posts INTEGER NOT NULL)");db.execSQL("INSERT INTO qa_acceptance VALUES(?, ?, 1)",new Object[]{android.os.Process.myPid(),replyId});
                var proof=new JsonObject();proof.addProperty("seedPid",android.os.Process.myPid());proof.addProperty("providerAcceptedId",replyId);proof.addProperty("posts",1);proof.addProperty("gets",0);proof.addProperty("state","DISPATCHING");proof.addProperty("receipts",0);proof.addProperty("barrier","HTTP_RETURNED_ID_BEFORE_DISPATCHER_CONFIRM");
                write("e104-crash-accepted.json",proof);
                var status=new android.os.Bundle();status.putString("qaBarrier","HTTP_RETURNED_ID_BEFORE_DISPATCHER_CONFIRM");InstrumentationRegistry.getInstrumentation().sendStatus(2,status);
                // Test-only decorator pauses after the real HTTP adapter returned the fake provider ID.
                // No DB transaction is open and the production dispatcher has not received that ID yet.
                new CountDownLatch(1).await(60,TimeUnit.SECONDS);throw new AssertionError("Host must force-stop at the barrier");
            }),new ReplyReadbackVerifier((p,id)->{throw new AssertionError("Readback must not start before receipt commit");}));
            dispatcher.sendResult("crash-draft",1,"crash-attempt",ReplyHttpFixture.identity(c),(connection,attempt)->true);
            fail("Seed is expected to be interrupted by host");
        }
    }
    @Test public void recoverUnknownInNewProcessWithoutResend()throws Exception{
        phase("crash-restore");assertTrue(target().getDatabasePath(DB).exists());
        var container=((SocialPilotApplication)target().getApplicationContext()).container();assertFalse(container.replySender.available());
        var oldDrafts=container.replyDrafts;var oldSender=container.replySender;var oldAuthority=container.replyContextAuthority;
        try(var helper=helper()){
            var db=helper.getWritableDatabase();int seedPid=(int)number(db,"SELECT pid FROM qa_acceptance");assertNotEquals(seedPid,android.os.Process.myPid());
            assertEquals("789",text(db,"SELECT replyId FROM qa_acceptance"));assertEquals(1,number(db,"SELECT posts FROM qa_acceptance"));
            assertEquals("DISPATCHING",text(db,"SELECT state FROM reply_claims"));assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_receipts"));
            var store=ReplyHttpFixture.store(db);assertEquals(1,store.interruptPending(1));assertEquals("UNKNOWN",text(db,"SELECT state FROM reply_claims"));
            var access=new SqlReplyDraftAccess(store);var sends=new java.util.concurrent.atomic.AtomicInteger();
            var dispatcher=new CandidateReplyDispatcher(store,new Object(), immediate(payload->{sends.incrementAndGet();throw new AssertionError("Recovery must never send");}));
            container.replyDrafts=access;container.replySender=access.sender(dispatcher,"e104",(connection,attempt)->true);container.replyContextAuthority=ReplyHttpFixture::stamps;
            var model=new AtomicReference<InboxViewModel>();
            try(var scenario=ActivityScenario.launch(InboxActivity.class)){
                scenario.onActivity(a->{var m=new ViewModelProvider(a).get(InboxViewModel.class);model.set(m);m.compose(ReplyHttpFixture.selected(false));});
                await(()->"UNKNOWN".equals(model.get().sendStatus.getValue())&&model.get().composer.state().text().equals(ReplyHttpFixture.TEXT));
                var button=new AtomicReference<Button>();
                scenario.onActivity(a->{
                    show(a);assertNull(model.get().sendResult.getValue().replyId());assertTrue(contains(dialog(a).getWindow().getDecorView(),a.getString(R.string.reply_send_unknown)));
                    button.set(find(dialog(a).getWindow().getDecorView(),a.getString(R.string.reply_send)));assertNotNull(button.get());assertFalse(button.get().isEnabled());model.get().sendApproved();
                });
                tap(button.get());assertEquals(0,sends.get());assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_attempts"));assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_receipts"));
                assertNull(store.reserve("crash-draft",1,"manual-retry",ReplyHttpFixture.identity(ReplyHttpFixture.context(false)),(connection,attempt)->true));
            }
            assertEquals("ok",text(db,"PRAGMA integrity_check"));try(var rows=db.query("PRAGMA foreign_key_check")){assertEquals(0,rows.getCount());}
            var proof=new JsonObject();proof.addProperty("seedPid",seedPid);proof.addProperty("restorePid",android.os.Process.myPid());proof.addProperty("state","UNKNOWN");proof.addProperty("ui","UNKNOWN");proof.addProperty("sendDisabled",true);proof.addProperty("resends",sends.get());proof.addProperty("attempts",number(db,"SELECT COUNT(*) FROM reply_attempts"));proof.addProperty("receipts",number(db,"SELECT COUNT(*) FROM reply_receipts"));proof.addProperty("providerAcceptedId","789");proof.addProperty("integrity","ok");write("e104-crash-recovery.json",proof);
        }finally{container.replyDrafts=oldDrafts;container.replySender=oldSender;container.replyContextAuthority=oldAuthority;}
        assertTrue(target().deleteDatabase(DB));
    }
    private static void write(String name,JsonObject value)throws Exception{
        var complete=new File(target().getFilesDir(),name);var temporary=new File(target().getFilesDir(),name+".tmp");
        try(var out=new FileOutputStream(temporary)){out.write(value.toString().getBytes(StandardCharsets.UTF_8));out.getFD().sync();}
        assertTrue("Publish complete barrier proof atomically",temporary.renameTo(complete));
    }
    private static AlertDialog dialog(InboxActivity a){try{var f=InboxActivity.class.getDeclaredField("composerDialog");f.setAccessible(true);return (AlertDialog)f.get(a);}catch(Exception e){throw new AssertionError(e);}}
    private static void show(InboxActivity a){try{var m=InboxActivity.class.getDeclaredMethod("showComposer",String.class);m.setAccessible(true);m.invoke(a,"E104 · MO_PHONG interrupted send");}catch(Exception e){throw new AssertionError(e);}}
    private static Button find(View v,String text){if(v instanceof Button b&&text.contentEquals(b.getText()))return b;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){var b=find(g.getChildAt(i),text);if(b!=null)return b;}return null;}
    private static boolean contains(View v,String text){if(v instanceof TextView t&&t.getText().toString().contains(text))return true;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)if(contains(g.getChildAt(i),text))return true;return false;}
    private static void tap(View view){var instrumentation=InstrumentationRegistry.getInstrumentation();var point=new int[2];instrumentation.runOnMainSync(()->{view.getLocationOnScreen(point);point[0]+=view.getWidth()/2;point[1]+=view.getHeight()/2;});long down=SystemClock.uptimeMillis();for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){var event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,point[0],point[1],0);event.setSource(InputDevice.SOURCE_TOUCHSCREEN);try{assertTrue(instrumentation.getUiAutomation().injectInputEvent(event,true));}finally{event.recycle();}}instrumentation.waitForIdleSync();}
    private static void await(BooleanSupplier check)throws Exception{long end=SystemClock.uptimeMillis()+10000;while(SystemClock.uptimeMillis()<end){if(check.getAsBoolean())return;Thread.sleep(25);}fail("UNKNOWN UI was not restored");}
}
