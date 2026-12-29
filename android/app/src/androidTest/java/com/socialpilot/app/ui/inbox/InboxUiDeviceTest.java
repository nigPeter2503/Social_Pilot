package com.socialpilot.app.ui.inbox;

import android.content.Context;
import android.widget.*;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.Gson;
import com.socialpilot.app.R;
import com.socialpilot.app.data.local.comment.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.comment.*;
import com.socialpilot.app.domain.contract.social.*;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;
import static org.junit.Assert.*;

/** MO_PHONG renderer input only; never written to production Room. QA install has its own package. */
public class InboxUiDeviceTest {
    private static Map<String,String> map(String... pairs) {
        Map<String,String> result=new LinkedHashMap<>();
        for(int i=0;i<pairs.length;i+=2) result.put(pairs[i],pairs[i+1]);return result;
    }
    private CommentPageRequest query(boolean ig) {
        return new CommentPageRequest(ig?CommentPageRequest.Account.INSTAGRAM_PROFESSIONAL:CommentPageRequest.Account.FACEBOOK_PAGE,
                ig?"fixture-ig":"fixture-fb",1,"fixture-account","fixture-post",CommentPageRequest.Target.POST,"fixture-post",null,
                ig?CommentPageRequest.Query.IG_COMMENTS:CommentPageRequest.Query.FB_TOPLEVEL,2,null,"v27.0",null);
    }
    private StoredComment row(CommentPageRequest q,String id) {
        return new Gson().fromJson("{\"localPostId\":\"local-"+q.channelId+"\",\"message\":\"MO_PHONG comment\","
                +"\"parentState\":\"UNKNOWN\",\"observation\":{\"scope\":{\"platform\":\""+q.platform+"\","
                +"\"channelId\":\""+q.channelId+"\",\"connectionRevision\":1},\"postId\":\"fixture-post\","
                +"\"commentId\":\""+id+"\",\"source\":\"MO_PHONG\"}}",StoredComment.class);
    }
    private CommentRepository.View view(CommentRepository.State state,SocialError error,StoredComment... rows) {
        return new CommentRepository.View(state,state!=CommentRepository.State.OFFLINE_CACHED&&state!=CommentRepository.State.OFFLINE_NO_CACHE,
                error!=null&&error.code==SocialError.Code.AUTH_REQUIRED?ConnectionStatus.REAUTH_REQUIRED:ConnectionStatus.CONNECTED,
                Arrays.asList(rows),null,null,null,200L,123L,CommentRepository.Freshness.STALE,null,null,
                error==null?null:"FIXTURE_ERROR",error,null);
    }
    @Test public void vietnameseStateMatrixAndScopedRows() throws Exception { matrix("vi"); }
    @Test public void englishStateMatrixAndScopedRows() throws Exception { matrix("en"); }
    private void matrix(String language) throws Exception {
        try(var screen=ActivityScenario.launch(InboxActivity.class)) {
            LocaleListCompat previous=AppCompatDelegate.getApplicationLocales();
            screen.onActivity(a->AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language)));
            try {
                await(screen,language);
                screen.onActivity(a->{
                    try {
                        Method render=InboxActivity.class.getDeclaredMethod("render",InboxViewModel.State.class);render.setAccessible(true);
                        var fb=query(false);var ig=query(true);
                        var labels=new InboxRepository.Labels(map(fb.channelId,"MO_PHONG Facebook",ig.channelId,"MO_PHONG Instagram"),
                                map("local-"+fb.channelId,"MO_PHONG bài Facebook","local-"+ig.channelId,"MO_PHONG bài Instagram"),
                                map(fb.queryFingerprint,"local-"+fb.channelId,ig.queryFingerprint,"local-"+ig.channelId),Collections.emptyMap());
                        for(var state:CommentRepository.State.values()) {
                            var snapshot=CommentInbox.load(Arrays.asList(fb,ig),new CommentInbox.Filter(null,null,CommentStore.Handled.ALL),
                                    (q,h)->view(state,null,row(q,"same")));
                            render.invoke(a,new InboxViewModel.State(false,false,snapshot,snapshot,labels));
                            LinearLayout rows=a.findViewById(R.id.inboxRows);assertEquals(2,rows.getChildCount());
                            assertTrue(text(rows.getChildAt(0)).contains("MO_PHONG"));
                            assertTrue(((TextView)a.findViewById(R.id.inboxContent)).getText().toString().contains("1970"));
                        }
                        for(var code:new SocialError.Code[]{SocialError.Code.AUTH_REQUIRED,SocialError.Code.PERMISSION_REQUIRED,SocialError.Code.NETWORK_ERROR}) {
                            var error=new SocialError(code,code==SocialError.Code.AUTH_REQUIRED?SocialError.NextAction.RECONNECT:
                                    code==SocialError.Code.PERMISSION_REQUIRED?SocialError.NextAction.RESOLVE_PERMISSION:SocialError.NextAction.RETRY_WHEN_SAFE);
                            var snapshot=CommentInbox.load(Arrays.asList(fb,ig),new CommentInbox.Filter(null,null,CommentStore.Handled.ALL),
                                    (q,h)->view(q==fb?CommentRepository.State.ERROR:CommentRepository.State.READY,q==fb?error:null,row(q,"same")));
                            render.invoke(a,new InboxViewModel.State(false,false,snapshot,snapshot,labels));
                            assertEquals(2,((LinearLayout)a.findViewById(R.id.inboxRows)).getChildCount());
                        }
                        render.invoke(a,new InboxViewModel.State(true,false,null,null,null));
                        assertEquals(a.getString(R.string.inbox_loading),((TextView)a.findViewById(R.id.inboxContent)).getText().toString());
                        render.invoke(a,new InboxViewModel.State(false,true,null,null,null));
                        assertEquals(a.getString(R.string.inbox_error),((TextView)a.findViewById(R.id.inboxContent)).getText().toString());
                        var finalSnapshot=CommentInbox.load(Arrays.asList(fb,ig),new CommentInbox.Filter(null,null,CommentStore.Handled.ALL),
                                (q,h)->view(CommentRepository.State.OFFLINE_CACHED,null,row(q,"same")));
                        render.invoke(a,new InboxViewModel.State(false,false,finalSnapshot,finalSnapshot,labels));
                    } catch(Exception e){throw new AssertionError(e);}
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                screen.onActivity(a->capture(a,language));
            } finally {screen.onActivity(a->AppCompatDelegate.setApplicationLocales(previous));}
        }
    }
    private static String text(android.view.View view) {
        if(view instanceof TextView label)return label.getText()+"\n";
        var all=new StringBuilder();
        if(view instanceof android.view.ViewGroup group)for(int i=0;i<group.getChildCount();i++)all.append(text(group.getChildAt(i)));
        return all.toString();
    }
    private static void capture(InboxActivity a,String language) {
        var root=(LinearLayout)a.findViewById(R.id.inboxRoot);
        var scroll=(ScrollView)root.getChildAt(1);
        for(boolean bottom:new boolean[]{false,true}) {
            if(bottom)scroll.fullScroll(android.view.View.FOCUS_DOWN);else scroll.scrollTo(0,0);
            var bitmap=android.graphics.Bitmap.createBitmap(root.getWidth(),root.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
            var canvas=new android.graphics.Canvas(bitmap);canvas.drawColor(androidx.core.content.ContextCompat.getColor(a,R.color.sp_paper));root.draw(canvas);
            try(var file=new java.io.FileOutputStream(new java.io.File(a.getFilesDir(),"sp042-mo-phong-"+language+(bottom?"-rows":"")+".png"))) {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,file);
            } catch(Exception failure){throw new AssertionError(failure);}finally{bitmap.recycle();}
        }
    }
    private static void await(ActivityScenario<InboxActivity> screen,String language) throws Exception {
        long deadline=System.currentTimeMillis()+10000;
        while(System.currentTimeMillis()<deadline){AtomicBoolean ready=new AtomicBoolean();screen.onActivity(a->{
            var vm=new ViewModelProvider(a).get(InboxViewModel.class);
            ready.set(vm.state.getValue()!=null&&!vm.state.getValue().loading()&&a.getResources().getConfiguration().locale.getLanguage().equals(language));
        });if(ready.get())return;Thread.sleep(50);}fail("Inbox load/locale timed out");
    }
    @Test public void recreateRetainsExactEmptyFiltersAndDoesNotAttachRefresh() throws Exception {
        try(var screen=ActivityScenario.launch(InboxActivity.class)) {
            screen.onActivity(a->new ViewModelProvider(a).get(InboxViewModel.class).select("missing-channel","missing-post",CommentStore.Handled.HANDLED));
            screen.recreate();
            screen.onActivity(a->{var vm=new ViewModelProvider(a).get(InboxViewModel.class);
                assertEquals("missing-channel",vm.saved.get("channel"));assertEquals("missing-post",vm.saved.get("post"));
                assertEquals(CommentStore.Handled.HANDLED,vm.handled());vm.cancelRefresh();vm.select(null,null,CommentStore.Handled.ALL);
            });
        }
    }
    @Test public void processRestartRetainsFiltersWithNewPid() {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String phase=InstrumentationRegistry.getArguments().getString("inboxPhase");
        if(phase==null)return;
        try(var screen=ActivityScenario.launch(InboxActivity.class)) {
            screen.onActivity(a->{var vm=new ViewModelProvider(a).get(InboxViewModel.class);
                if(phase.equals("seed")) {
                    vm.select("restart-channel","restart-post",CommentStore.Handled.UNHANDLED);
                    context.getSharedPreferences("sp042_mo_phong_evidence",0).edit().putInt("pid",android.os.Process.myPid()).commit();
                } else {
                    assertNotEquals(context.getSharedPreferences("sp042_mo_phong_evidence",0).getInt("pid",0),android.os.Process.myPid());
                    assertEquals("restart-channel",vm.saved.get("channel"));assertEquals("restart-post",vm.saved.get("post"));
                    assertEquals(CommentStore.Handled.UNHANDLED,vm.handled());vm.select(null,null,CommentStore.Handled.ALL);
                }
            });
        }
    }
    @Test public void stopRejectsQueuedLoadsAndReattachDoesNotDispatchRefresh() throws Exception {
        try(var screen=ActivityScenario.launch(InboxActivity.class)) {
            final InboxViewModel[] vm=new InboxViewModel[1];
            screen.onActivity(a->vm[0]=new ViewModelProvider(a).get(InboxViewModel.class));
            java.util.concurrent.CountDownLatch entered=new java.util.concurrent.CountDownLatch(4);
            java.util.concurrent.CountDownLatch release=new java.util.concurrent.CountDownLatch(1);
            var app=(com.socialpilot.app.SocialPilotApplication)InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationContext();
            for(int i=0;i<4;i++) app.container().io.execute(()->{entered.countDown();try{release.await(10,java.util.concurrent.TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}});
            assertTrue(entered.await(10,java.util.concurrent.TimeUnit.SECONDS));
            final InboxViewModel.State[] stopped=new InboxViewModel.State[1];
            try {
                screen.onActivity(a->{vm[0].select("old-filter",null,CommentStore.Handled.ALL);vm[0].select("new-filter",null,CommentStore.Handled.UNHANDLED);});
                screen.moveToState(androidx.lifecycle.Lifecycle.State.CREATED);
                InstrumentationRegistry.getInstrumentation().runOnMainSync(()->stopped[0]=vm[0].state.getValue());
            } finally {release.countDown();}
            Thread.sleep(300);InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->assertSame(stopped[0],vm[0].state.getValue()));
            screen.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
            screen.onActivity(a->{
                assertEquals("new-filter",vm[0].saved.get("channel"));
                try {var field=InboxViewModel.class.getDeclaredField("refresh");field.setAccessible(true);assertNull(field.get(vm[0]));}
                catch(Exception e){throw new AssertionError(e);}
                vm[0].select(null,null,CommentStore.Handled.ALL);
            });
        }
    }
    @Test public void channelInvalidationClearsRenderedOldScopeBeforeReload() throws Exception {
        try(var screen=ActivityScenario.launch(InboxActivity.class)) {
            screen.onActivity(a->{
                var vm=new ViewModelProvider(a).get(InboxViewModel.class);
                var q=query(false);var snapshot=CommentInbox.load(Arrays.asList(q),new CommentInbox.Filter(null,null,CommentStore.Handled.ALL),
                        (request,handled)->view(CommentRepository.State.OFFLINE_CACHED,null,row(request,"old-scope")));
                vm.state.setValue(new InboxViewModel.State(false,false,snapshot,snapshot,new InboxRepository.Labels(
                        map(q.channelId,"MO_PHONG"),map("local-"+q.channelId,"MO_PHONG"),map(q.queryFingerprint,"local-"+q.channelId),Collections.emptyMap())));
                assertEquals(1,((LinearLayout)a.findViewById(R.id.inboxRows)).getChildCount());
                try {vm.cacheChanged(true);}
                catch(Exception e){throw new AssertionError(e);}
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            screen.onActivity(a->assertEquals(0,((LinearLayout)a.findViewById(R.id.inboxRows)).getChildCount()));
        }
    }
    @Test public void mainNavigationOpensInbox() {
        var instrumentation=InstrumentationRegistry.getInstrumentation();
        var monitor=instrumentation.addMonitor(InboxActivity.class.getName(),null,false);
        android.app.Activity opened=null;
        try(var screen=ActivityScenario.launch(com.socialpilot.app.ui.MainActivity.class)) {
            screen.onActivity(a->{
                var button=a.findViewById(R.id.openInbox);
                button.requestRectangleOnScreen(new android.graphics.Rect(0,0,button.getWidth(),button.getHeight()),true);
            });
            instrumentation.waitForIdleSync();
            var visible=new android.graphics.Rect();
            var center=new float[2];
            screen.onActivity(a->{
                var button=a.findViewById(R.id.openInbox);
                assertTrue("Navigation button must be visible",button.isShown()&&button.getGlobalVisibleRect(visible));
                assertTrue(button.isEnabled());
                int[] location=new int[2];button.getLocationOnScreen(location);
                center[0]=location[0]+button.getWidth()/2f;center[1]=location[1]+button.getHeight()/2f;
            });
            // Public input injection keeps an actual touch/navigation check on API37,
            // where Espresso3.6.1 reflects a removed InputManager hidden API.
            long down=android.os.SystemClock.uptimeMillis();
            for(int action:new int[]{android.view.MotionEvent.ACTION_DOWN,android.view.MotionEvent.ACTION_UP}) {
                var event=android.view.MotionEvent.obtain(down,android.os.SystemClock.uptimeMillis(),action,
                        center[0],center[1],0);
                event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                try {assertTrue("Touch injection rejected",instrumentation.getUiAutomation().injectInputEvent(event,true));}
                finally {event.recycle();}
            }
            opened=instrumentation.waitForMonitorWithTimeout(monitor,5000);
            assertNotNull("Touch must open InboxActivity",opened);
            assertEquals(InboxActivity.class,opened.getClass());
            instrumentation.waitForIdleSync();
            var inbox=opened;
            instrumentation.runOnMainSync(()->assertTrue(inbox.findViewById(R.id.inboxRoot).isShown()));
        } finally {
            if(opened!=null){var inbox=opened;instrumentation.runOnMainSync(inbox::finish);}
            instrumentation.removeMonitor(monitor);
        }
    }
}
