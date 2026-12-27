package com.socialpilot.app.feature;
import android.view.*;import android.widget.*;import androidx.lifecycle.ViewModelProvider;import androidx.test.core.app.ActivityScenario;import androidx.test.platform.app.InstrumentationRegistry;import androidx.sqlite.db.SupportSQLiteDatabase;import androidx.room.Room;
import com.socialpilot.app.SocialPilotApplication;import com.socialpilot.app.R;import com.socialpilot.app.ui.report.*;import com.socialpilot.app.data.local.ChannelEntity;import com.socialpilot.app.data.local.report.SqlReportStore;import com.socialpilot.app.data.report.*;import com.socialpilot.app.domain.report.*;import com.socialpilot.app.data.ai.AiGateway;import com.socialpilot.app.data.ai.ledger.*;import com.socialpilot.app.domain.contract.*;import com.socialpilot.app.domain.contract.ai.*;
import java.util.*;import java.math.BigDecimal;import java.util.concurrent.atomic.*;import java.text.SimpleDateFormat;import org.junit.Test;import static org.junit.Assert.*;
/** Synthetic sources/model/provider on an isolated QA installation. No production source fallback. */
public class ReportUiKillDeviceTest extends ProcessDeathDatabaseTest {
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

 private void marker(String name,String value){try{var ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();try(var out=ctx.openFileOutput(name,0)){out.write(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));out.getFD().sync();}}catch(Exception e){throw new AssertionError(e);}}
 private String run(){return InstrumentationRegistry.getArguments().getString("runId");}
 private void row(SocialPilotApplication app,String id){var row=new ChannelEntity();row.channelId=id;row.displayName=id;row.platform="FACEBOOK";row.accountType="PAGE";row.externalAccountId="owner-"+id;row.connectionRevision=1;row.status="CONNECTED";row.sessionId="MO_PHONG";row.tokenType="MO_PHONG";app.container().database.channels().save(row);}
 private void resumed(android.app.Activity activity,java.util.function.Predicate<WeeklyReportActivity> condition)throws Exception{for(int i=0;i<300;i++){boolean[] done={false};InstrumentationRegistry.getInstrumentation().runOnMainSync(()->done[0]=condition.test((WeeklyReportActivity)activity));if(done[0])return;Thread.sleep(20);}fail("Report UI restore timeout");}
 @Test public void historyAndSelectionRestoreAfterBackgroundSigkill()throws Exception{
  var inst=InstrumentationRegistry.getInstrumentation();var app=(SocialPilotApplication)inst.getTargetContext().getApplicationContext();
  String id="zz-report-"+run();var source=ReportStoreDeviceTest.source(id,1,"ui-request-"+run());
  current.set(seed()||!"true".equals(InstrumentationRegistry.getArguments().getString("deny")));offline.set(true);
  var ledgerDb=Room.inMemoryDatabaseBuilder(app,LedgerDatabase.class).build();var ledger=new BudgetLedger(ledgerDb.store(),()->source.query.end);ledger.setLimits(new AttemptLedger.Limits("USD",100000000,100000000,"UTC"));
  var oldAccess=app.container().weeklyReports;var aiField=app.container().getClass().getField("ai");aiField.setAccessible(true);Object oldAi=aiField.get(app.container());app.container().weeklyReports=access(source);aiField.set(app.container(),gateway(source,ledger));
  try{
   if(seed()){
    row(app,"aa-other-"+run());row(app,id);assertTrue(store().complete(store().admit(source,1,10),ReportStoreDeviceTest.envelope(source)));
    receipt();var cfg=new com.google.gson.JsonObject();cfg.addProperty("runId",run());cfg.addProperty("database","process-death-"+run()+".db");cfg.addProperty("deny",false);cfg.addProperty("seedUi",true);cfg.add("source",new com.google.gson.Gson().toJsonTree(source));marker("lifecycle-qa.json",cfg.toString());
   }else{
    String body;try(var in=app.openFileInput("qa-ui-"+run());var out=new java.io.ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);body=new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);}
    var record=com.google.gson.JsonParser.parseString(body).getAsJsonObject();assertTrue("Framework supplied state must survive regular relaunch",record.get("frameworkSavedState").getAsBoolean());assertTrue("UI must recover from the store",record.get("ready").getAsBoolean());assertEquals(0,record.get("loadCalls").getAsInt());
    if(current.get()){assertEquals("2026-11-30",record.get("week").getAsString());assertEquals("UTC",record.get("zone").getAsString());assertEquals(1,record.get("languagePosition").getAsInt());assertEquals(id,record.get("channel").getAsString());assertEquals(source.query.reportId,record.get("reportId").getAsString());assertEquals(source.key(),record.get("sourceKey").getAsString());assertTrue(record.get("detail").getAsString().contains("s1"));assertTrue(record.get("detail").getAsString().contains("collection"));}
    else assertFalse(record.has("reportId"));
    assertEquals(0,sends.get());receipt();

   }
  }finally{app.container().weeklyReports=oldAccess;aiField.set(app.container(),oldAi);ledgerDb.close();}
 }
}
