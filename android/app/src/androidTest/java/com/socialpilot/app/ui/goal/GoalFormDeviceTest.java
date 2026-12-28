package com.socialpilot.app.ui.goal;

import static org.junit.Assert.*;
import android.content.Intent;
import android.widget.*;
import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.repository.goal.GoalFormAccess;
import com.socialpilot.app.domain.contract.Cancelable;
import com.socialpilot.app.domain.goal.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import org.junit.Test;

/** UI-only synthetic producer; separate from Room/runtime and live-source acceptance. */
public final class GoalFormDeviceTest extends com.socialpilot.app.feature.CandidateDatabaseTest {
    @Override protected void featureSchema(androidx.sqlite.db.SupportSQLiteDatabase db) {
        com.socialpilot.app.data.local.goal.SqlGoalStore.createCandidateSchema(db);
    }
    private final android.content.Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final com.socialpilot.app.core.AppContainer app = ((SocialPilotApplication)context.getApplicationContext()).container();
    private Intent intent() { return new Intent(context,GoalFormActivity.class)
            .putExtra("channelId","fixture-channel").putExtra("connectionRevision",2L); }
    @Test public void missingInputsDisableSaveWithoutAWrite() throws Exception {
        var previous=app.goalForms;app.goalForms=GoalFormAccess.unavailable();
        try(var screen=ActivityScenario.<GoalFormActivity>launch(intent())) {
            waitUntil(screen,a->((TextView)a.findViewById(android.R.id.content).findViewWithTag("goalStatus")).getText()
                    .toString().equals(a.getString(com.socialpilot.app.R.string.goal_form_unavailable)));
            screen.onActivity(a->assertEquals(a.getString(com.socialpilot.app.R.string.goal_form_unavailable),
                    ((TextView)a.findViewById(android.R.id.content).findViewWithTag("goalStatus")).getText().toString()));
        } finally {app.goalForms=previous;}
    }
    @Test public void editedCountsSurviveRecreationAndConflictWithoutOverwrite() throws Exception {
        var fake=new Fake();fake.outcome=GoalRevisionEditor.WriteOutcome.CONFLICT;
        var previous=app.goalForms;app.goalForms=fake;
        try(var screen=ActivityScenario.<GoalFormActivity>launch(intent())) {
            ready(screen);
            screen.onActivity(a->((EditText)a.findViewById(android.R.id.content).findViewWithTag("goalTarget")).setText("123"));
            screen.recreate();ready(screen);
            screen.onActivity(a->{assertEquals("123",((EditText)a.findViewById(android.R.id.content).findViewWithTag("goalTarget")).getText().toString());
                a.findViewById(android.R.id.content).findViewWithTag("goalSave").performClick();});
            waitUntil(screen,a->((TextView)a.findViewById(android.R.id.content).findViewWithTag("goalStatus")).getText()
                    .toString().equals(a.getString(com.socialpilot.app.R.string.goal_form_conflict)));
            assertEquals(1,fake.writes.get());
        } finally {app.goalForms=previous;}
    }
    @Test public void saveObservesOnceAndStopRejectsLateDelivery() throws Exception {
        var fake=new Fake();var previous=app.goalForms;app.goalForms=fake;
        try(var screen=ActivityScenario.<GoalFormActivity>launch(intent())) {
            ready(screen);
            screen.onActivity(a->a.findViewById(android.R.id.content).findViewWithTag("goalSave").performClick());
            waitUntil(screen,a->fake.observes.get()==1);
            screen.onActivity(a->{
                assertFalse(a.findViewById(android.R.id.content).findViewWithTag("goalSave").isEnabled());
                a.findViewById(android.R.id.content).findViewWithTag("goalSave").performClick();
                try(var out=new java.io.FileOutputStream(new java.io.File(context.getExternalFilesDir(null),"goal-form-qa.png"))){
                    var decor=a.getWindow().getDecorView();
                    var bitmap=android.graphics.Bitmap.createBitmap(decor.getWidth(),decor.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
                    decor.draw(new android.graphics.Canvas(bitmap));
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);bitmap.recycle();
                }catch(java.io.IOException failure){throw new AssertionError(failure);}
            });
            assertEquals(1,fake.writes.get());
            var late=fake.changed;
            screen.moveToState(Lifecycle.State.CREATED);
            late.accept(new GoalReadEnvelope.Result(null,GoalReadEnvelope.Unavailable.MISSING_METADATA));
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            screen.onActivity(a->assertNull(new androidx.lifecycle.ViewModelProvider(a).get(GoalFormViewModel.class).progress.getValue()));
            assertTrue(fake.cancels.get()>=1);
            screen.moveToState(Lifecycle.State.RESUMED);ready(screen);
        } finally {app.goalForms=previous;}
    }
    @Test public void invalidCountNeverReachesWritePort() throws Exception {
        var fake=new Fake();var previous=app.goalForms;app.goalForms=fake;
        try(var screen=ActivityScenario.<GoalFormActivity>launch(intent())){
            ready(screen);
            screen.onActivity(a->{((EditText)a.findViewById(android.R.id.content).findViewWithTag("goalTarget")).setText("99");
                a.findViewById(android.R.id.content).findViewWithTag("goalSave").performClick();});
            waitUntil(screen,a->((TextView)a.findViewById(android.R.id.content).findViewWithTag("goalStatus")).getText()
                    .toString().equals(a.getString(com.socialpilot.app.R.string.goal_form_invalid)));
            assertEquals(0,fake.writes.get());
        }finally{app.goalForms=previous;}
    }
    @Test public void formSavesAndObservesThroughApi192SqlAdapter() throws Exception {
        db.setVersion(13); // Explicit candidate fixture; not production Room13 migration.
        var producer=(com.socialpilot.app.data.repository.goal.PersistedGoalReader.Producer)goal->{
            var scope=new GoalReadEnvelope.Scope(goal.scope,
                    new com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope(
                            com.socialpilot.app.domain.contract.social.Platform.FACEBOOK,"fixture-channel",2),
                    com.socialpilot.app.domain.contract.social.AccountType.PAGE,"fixture-owner");
            var baseline=new Fake().prepare(new GoalFormAccess.Selection("fixture-channel",2,null)).baselines().get("baseline");
            var actual=new GoalSample("actual",goal.scope,2,goal.definition,goal.definitionVersion,goal.unit,goal.kind,
                    BigDecimal.valueOf(101),goal.start+1000,goal.start+1000,goal.start+1000,true,false,false,List.of());
            return new com.socialpilot.app.data.repository.goal.PersistedGoalReader.Sources(
                    new GoalReadEnvelope.Metadata(goal.goalId,goal.revision,goal.definition,goal.definitionVersion,goal.unit,scope),
                    Map.of("baseline",baseline),List.of(actual),Map.of(
                    "baseline",new GoalReadEnvelope.Source(baseline,scope,"qa","s1","collection","raw",goal.start),
                    "actual",new GoalReadEnvelope.Source(actual,scope,"qa","s2","collection2","raw",goal.start+1000)));
        };
        var inputs=new com.socialpilot.app.data.repository.goal.GoalRuntimeFactory.Inputs(
                (scope,revision)->true,(leaf,goal)->new com.socialpilot.app.data.local.goal.SqlGoalStore.Reference(leaf,"s1","raw","period"),
                producer,()->new com.socialpilot.app.data.repository.goal.GoalProgressSubscription.Current("fixture-scope",2,Fake.START+2000),
                changed->()->{},app.io,Runnable::run);
        var access=com.socialpilot.app.data.repository.goal.GoalRuntimeFactory.bind(db,inputs);
        assertTrue(access.available());var previous=app.goalForms;
        app.goalForms=GoalFormAccess.bind(access,selection->new Fake().prepare(selection));
        try(var screen=ActivityScenario.<GoalFormActivity>launch(intent())){
            ready(screen);screen.onActivity(a->a.findViewById(android.R.id.content).findViewWithTag("goalSave").performClick());
            waitUntil(screen,a->{var result=new androidx.lifecycle.ViewModelProvider(a).get(GoalFormViewModel.class).progress.getValue();
                return result!=null&&result.value()!=null;});
            screen.onActivity(a->{
                var result=new androidx.lifecycle.ViewModelProvider(a).get(GoalFormViewModel.class).progress.getValue();
                assertEquals("101",result.value().progressExact.actualDecimal());
                assertEquals("100",result.value().progressExact.rawProgressDecimal());
            });
            assertEquals(101,access.store().current("fixture-goal").target.longValueExact());
        }finally{app.goalForms=previous;}
    }
    private void ready(ActivityScenario<GoalFormActivity> screen)throws Exception {
        waitUntil(screen,a->a.findViewById(android.R.id.content).findViewWithTag("goalSave").isEnabled());
    }
    private void waitUntil(ActivityScenario<GoalFormActivity> screen,java.util.function.Predicate<GoalFormActivity> test)throws Exception{
        for(int i=0;i<100;i++){boolean[] ok={false};screen.onActivity(a->ok[0]=test.test(a));if(ok[0])return;Thread.sleep(50);}
        throw new AssertionError("UI did not reach expected state");
    }
    private static final class Fake implements GoalFormAccess{
        static final long START=1796576400000L;
        final AtomicInteger writes=new AtomicInteger(),observes=new AtomicInteger(),cancels=new AtomicInteger();
        GoalRevisionEditor.WriteOutcome outcome=GoalRevisionEditor.WriteOutcome.SAVED;
        volatile Consumer<GoalReadEnvelope.Result> changed;
        public Prepared prepare(Selection selected){
            var metadata=new GoalDefinition("fixture-goal",1,"fixture-scope",2,"followers","v1","COUNT",
                    GoalDefinition.Kind.FOLLOWER_LEVEL,BigDecimal.valueOf(100),List.of("baseline"),BigDecimal.valueOf(101),
                    START,START+604800000L,"Asia/Ho_Chi_Minh",List.of(),START);
            var sample=new GoalSample("baseline","fixture-scope",2,"followers","v1","COUNT",
                    GoalDefinition.Kind.FOLLOWER_LEVEL,BigDecimal.valueOf(100),START,START,START,true,false,false,List.of());
            return new Prepared(metadata,Map.of("baseline",sample),0);
        }
        public GoalRevisionEditor.Result save(Prepared p,String baseline,String target){
            return new GoalRevisionEditor((revision,expected,scope,connection)->{writes.incrementAndGet();return outcome;})
                    .saveRevision(new GoalRevisionEditor.Input(p.metadata(),baseline,target),p.previousRevision(),
                            "fixture-scope",2,p.baselines(),START);
        }
        public Cancelable observe(String id,Consumer<GoalReadEnvelope.Result> callback){
            changed=callback;observes.incrementAndGet();
            callback.accept(new GoalReadEnvelope.Result(null,GoalReadEnvelope.Unavailable.NO_PROGRESS));
            return ()->cancels.incrementAndGet();
        }
    }
}
