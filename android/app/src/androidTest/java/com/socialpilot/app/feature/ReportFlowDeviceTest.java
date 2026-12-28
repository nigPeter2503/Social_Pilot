package com.socialpilot.app.feature;
import android.view.*;import android.widget.*;import androidx.lifecycle.ViewModelProvider;import androidx.test.core.app.ActivityScenario;import androidx.test.platform.app.InstrumentationRegistry;import androidx.sqlite.db.SupportSQLiteDatabase;import androidx.room.Room;
import com.socialpilot.app.SocialPilotApplication;import com.socialpilot.app.R;import com.socialpilot.app.ui.report.*;import com.socialpilot.app.data.local.ChannelEntity;import com.socialpilot.app.data.local.report.SqlReportStore;import com.socialpilot.app.data.report.*;import com.socialpilot.app.domain.report.*;import com.socialpilot.app.data.ai.AiGateway;import com.socialpilot.app.data.ai.ledger.*;import com.socialpilot.app.domain.contract.*;import com.socialpilot.app.domain.contract.ai.*;
import java.util.*;import java.math.BigDecimal;import java.util.concurrent.atomic.*;import java.text.SimpleDateFormat;import org.junit.Test;import static org.junit.Assert.*;
/** Synthetic sources/model/provider on an isolated QA installation. No production source fallback. */
public class ReportFlowDeviceTest extends CandidateDatabaseTest {
 protected void featureSchema(SupportSQLiteDatabase db){SqlReportStore.createCandidateSchema(db);}
 private boolean defer;private final AtomicReference<Runnable> deferred=new AtomicReference<>();
 private final AtomicBoolean current=new AtomicBoolean(true),offline=new AtomicBoolean(false);private final AtomicInteger sends=new AtomicInteger();
 private SqlReportStore store(){return new SqlReportStore(db,(s,r)->current.get(),sample->new SqlReportStore.RawRef("s1","raw","period"));}
 private WeeklyReportAccess access(WeeklySource source){return new PersistedWeeklyReportAccess(new PersistedWeeklyReportAccess.Producer(){
  public WeeklySource load(WeeklyReportController.Selection selection){return offline.get()?null:source;}
  public boolean matches(WeeklySource s){return current.get()&&s.key().equals(source.key());}
  public long reportRevision(WeeklySource s){return 1;}public long generation(WeeklySource s){return 1;}
  public String scope(WeeklyReportController.Selection selection){return current.get()&&selection.channelId().equals(source.query.channelId)&&selection.revision()==source.query.revision?source.query.scope:null;}
 },store());}
 private ModelEntry model(){return new ModelEntry(new ModelCapabilities(AiRequest.Provider.OPENAI,"MO_PHONG",ModelCapabilities.Support.SUPPORTED,ModelCapabilities.Support.SUPPORTED,ModelCapabilities.Support.UNSUPPORTED,ModelCapabilities.Support.SUPPORTED,512),EnumSet.of(AiTaskType.ANALYTICS_REPORT),ModelEntry.Verification.VERIFIED,new PriceSheet(Currency.getInstance("USD"),BigDecimal.ONE,BigDecimal.ZERO,BigDecimal.ONE,"fixture","MO_PHONG","2026-12-18T00:00:00Z"),"fixture");}
 private AiGateway gateway(WeeklySource source,BudgetLedger ledger){Map<AiRequest.Provider,AiProvider> providers=new EnumMap<>(AiRequest.Provider.class);providers.put(AiRequest.Provider.OPENAI,(request,listener)->new AiProvider.Attempt(){public void cancel(){}public void run(){if(!listener.mayDispatch())return;sends.incrementAndGet();listener.onEvent(AiEvent.text(request,1,ReportStoreDeviceTest.output(source)));Runnable finish=()->listener.onEvent(AiEvent.terminal(request,2,AiEvent.Type.COMPLETED,null,new AiUsage(10L,10L,20L,0L,null),false,true));if(defer)deferred.set(finish);else finish.run();}});return new AiGateway(task->model(),providers,key->true,ledger,Runnable::run,()->source.query.end,(channel,revision)->current.get());}
 private Object field(Object instance,String name){try{var f=instance.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(instance);}catch(Exception e){throw new AssertionError(e);}}
 private WeeklyReportController controller(WeeklyReportActivity activity){return (WeeklyReportController)field(new ViewModelProvider(activity).get(WeeklyReportViewModel.class),"controller");}
 private Button button(View view,int text){String expected=InstrumentationRegistry.getInstrumentation().getTargetContext().getString(text);if(view instanceof Button b&&b.getText().toString().equals(expected))return b;if(view instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){var b=button(g.getChildAt(i),text);if(b!=null)return b;}return null;}
 private void await(ActivityScenario<WeeklyReportActivity> s,java.util.function.Predicate<WeeklyReportActivity> ready)throws Exception{for(int i=0;i<300;i++){boolean[] ok={false};s.onActivity(a->ok[0]=ready.test(a));if(ok[0])return;Thread.sleep(20);}fail("Report flow timeout");}
 private void select(ActivityScenario<WeeklyReportActivity> s,WeeklySource source)throws Exception{
  await(s,a->{Spinner spinner=(Spinner)field(a,"channel");for(int i=0;i<spinner.getCount();i++)if(spinner.getItemAtPosition(i).toString().equals(source.query.channelId))return true;return false;});
  s.onActivity(a->{Spinner spinner=(Spinner)field(a,"channel");for(int i=0;i<spinner.getCount();i++)if(spinner.getItemAtPosition(i).toString().equals(source.query.channelId))spinner.setSelection(i);SimpleDateFormat format=new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT);format.setTimeZone(TimeZone.getTimeZone(source.query.zone));((EditText)field(a,"week")).setText(format.format(new Date(source.query.start)));((EditText)field(a,"zone")).setText(source.query.zone);((Spinner)field(a,"language")).setSelection(0);});
  InstrumentationRegistry.getInstrumentation().waitForIdleSync();
 }
 @Test public void cancelAfterAdmissionRejectsLateCompletionAndReplayDoesNotCallAi(){
  var app=InstrumentationRegistry.getInstrumentation().getTargetContext();var source=ReportStoreDeviceTest.source("a",1,"cancel-logical");var ledgerDb=Room.inMemoryDatabaseBuilder(app,LedgerDatabase.class).build();var ledger=new BudgetLedger(ledgerDb.store(),()->source.query.end);ledger.setLimits(new AttemptLedger.Limits("USD",100000000,100000000,"UTC"));defer=true;var io=new ArrayDeque<Runnable>();var errors=new ArrayList<String>();
  try{var backend=new WeeklyReportBackend(gateway(source,ledger),access(source),io::add,Runnable::run);var selection=new WeeklyReportController.Selection("a",1,source.query.start,source.query.zone,"vi");backend.generate(selection,(report,error)->errors.add(error));io.remove().run();assertNotNull(deferred.get());assertEquals(1,sends.get());backend.cancel();while(!io.isEmpty())io.remove().run();deferred.get().run();while(!io.isEmpty())io.remove().run();assertTrue(errors.isEmpty());assertEquals("CANCELLED",com.socialpilot.app.data.local.feature.FeatureSql.text(db,"SELECT state FROM report_revisions"));assertTrue(store().history(source.query.scope,1).isEmpty());backend.generate(selection,(report,error)->errors.add(error));while(!io.isEmpty())io.remove().run();assertEquals(List.of("REQUEST_ALREADY_EXISTS"),errors);assertEquals(1,sends.get());}finally{ledgerDb.close();}
 }
 @Test public void screenGatewaySqlHistoryOfflineReplayAndLateDialogAreScoped()throws Exception{
  var app=(SocialPilotApplication)InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationContext();String channel="report-flow-"+UUID.randomUUID();var source=ReportStoreDeviceTest.source(channel,1,"same-logical-request");
  var row=new ChannelEntity();row.channelId=channel;row.displayName=channel;row.platform="FACEBOOK";row.accountType="PAGE";row.externalAccountId="owner-"+channel;row.connectionRevision=1;row.status="CONNECTED";row.sessionId="MO_PHONG";row.tokenType="MO_PHONG";app.container().database.channels().save(row);
  var ledgerDb=Room.inMemoryDatabaseBuilder(app,LedgerDatabase.class).build();var ledger=new BudgetLedger(ledgerDb.store(),()->source.query.end);ledger.setLimits(new AttemptLedger.Limits("USD",100000000,100000000,"UTC"));
  var oldAccess=app.container().weeklyReports;var aiField=app.container().getClass().getField("ai");aiField.setAccessible(true);var oldAi=aiField.get(app.container());aiField.set(app.container(),gateway(source,ledger));app.container().weeklyReports=access(source);
  try{
   try(var screen=ActivityScenario.launch(WeeklyReportActivity.class)){
    select(screen,source);screen.onActivity(a->button(a.getWindow().getDecorView(),R.string.report_generate).performClick());await(screen,a->controller(a).state().status()==WeeklyReportController.Status.READY);assertEquals(1,sends.get());
    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
    screen.onActivity(a->{
     var decor=a.getWindow().getDecorView();
     var bitmap=android.graphics.Bitmap.createBitmap(decor.getWidth(),decor.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
     try(var out=new java.io.FileOutputStream(new java.io.File(a.getFilesDir(),"sp050-report-flow-ready.png"))){
      decor.draw(new android.graphics.Canvas(bitmap));bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);
     }catch(java.io.IOException failure){throw new AssertionError(failure);}finally{bitmap.recycle();}
    });
    assertEquals(1,store().history(source.query.scope,1).size());assertNotNull(store().history(source.query.scope,1).get(0).trace.gatewayRequestId());
    screen.onActivity(a->button(a.getWindow().getDecorView(),R.string.report_history).performClick());await(screen,a->field(a,"activeDialog") instanceof androidx.appcompat.app.AlertDialog d&&d.isShowing());
    screen.onActivity(a->{var dialog=(androidx.appcompat.app.AlertDialog)field(a,"activeDialog");var list=dialog.getListView();var queued=list.getOnItemClickListener();((EditText)field(a,"week")).setText("2026-12-14");queued.onItemClick(list,null,0,0);assertNotEquals("stale history callback must not render after cancel",WeeklyReportController.Status.READY,controller(a).state().status());assertNull("stale dialog must not restore visibleReport",field(a,"visibleReport"));});
    select(screen,source);screen.onActivity(a->button(a.getWindow().getDecorView(),R.string.report_generate).performClick());await(screen,a->"REQUEST_ALREADY_EXISTS".equals(controller(a).state().reason()));assertEquals(1,sends.get());
   }
   reopen();offline.set(true);app.container().weeklyReports=access(source);
   try(var screen=ActivityScenario.launch(WeeklyReportActivity.class)){select(screen,source);screen.onActivity(a->button(a.getWindow().getDecorView(),R.string.report_history).performClick());await(screen,a->field(a,"activeDialog") instanceof androidx.appcompat.app.AlertDialog d&&d.isShowing());screen.onActivity(a->{var dialog=(androidx.appcompat.app.AlertDialog)field(a,"activeDialog");dialog.getListView().performItemClick(null,0,0);assertNotNull(field(a,"visibleReport"));});assertEquals(1,sends.get());}
  }finally{app.container().weeklyReports=oldAccess;aiField.set(app.container(),oldAi);ledgerDb.close();app.container().database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM channels WHERE channelId=?",new Object[]{channel});}
 }
 @Test public void openingScreenDoesNotClaimAUserCancellation()throws Exception{
  try(var screen=ActivityScenario.launch(WeeklyReportActivity.class)){
   InstrumentationRegistry.getInstrumentation().waitForIdleSync();Thread.sleep(200);
   screen.onActivity(a->{assertNotEquals("Opening a screen is not a cancelled report",a.getString(R.string.report_cancelled),((TextView)field(a,"result")).getText().toString());});
  }
 }
 @Test public void backgroundReturnReloadsVisibleHistoryUsingCurrentAuthority()throws Exception{
  var app=(SocialPilotApplication)InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationContext();String channel="report-resume-"+UUID.randomUUID();var source=ReportStoreDeviceTest.source(channel,1,"resume-request");
  var row=new ChannelEntity();row.channelId=channel;row.displayName=channel;row.platform="FACEBOOK";row.accountType="PAGE";row.externalAccountId="owner-"+channel;row.connectionRevision=1;row.status="CONNECTED";row.sessionId="MO_PHONG";row.tokenType="MO_PHONG";app.container().database.channels().save(row);
  assertTrue(store().complete(store().admit(source,1,1),ReportStoreDeviceTest.envelope(source)));offline.set(true);var previous=app.container().weeklyReports;app.container().weeklyReports=access(source);
  try(var screen=ActivityScenario.launch(WeeklyReportActivity.class)){
   select(screen,source);screen.onActivity(a->button(a.getWindow().getDecorView(),R.string.report_history).performClick());await(screen,a->field(a,"activeDialog") instanceof androidx.appcompat.app.AlertDialog d&&d.isShowing());
   screen.onActivity(a->{var d=(androidx.appcompat.app.AlertDialog)field(a,"activeDialog");d.getListView().performItemClick(null,0,0);assertNotNull(field(a,"visibleReport"));});
   screen.moveToState(androidx.lifecycle.Lifecycle.State.CREATED);screen.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
   await(screen,a->field(a,"visibleReport") instanceof WeeklyReportEnvelope e&&source.query.reportId.equals(e.source.query.reportId));
   screen.onActivity(a->{assertEquals(source.query.reportId,((WeeklyReportEnvelope)field(a,"visibleReport")).source.query.reportId);UiReviewCapture.save(a,a.getWindow().getDecorView(),"sp050-resumed-report.png");});assertEquals(0,sends.get());
   screen.moveToState(androidx.lifecycle.Lifecycle.State.CREATED);current.set(false);screen.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
   await(screen,a->field(a,"visibleReport")==null&&((TextView)field(a,"result")).getText().toString().equals(a.getString(R.string.report_history_unavailable)));assertEquals(0,sends.get());
  }finally{app.container().weeklyReports=previous;app.container().database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM channels WHERE channelId=?",new Object[]{channel});}
 }

}
