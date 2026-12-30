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
    @Test public void rotateBeforePrepareReturnsDoesNotPersistEmptyCounts() throws Exception {
        var started=new java.util.concurrent.CountDownLatch(1);
        var release=new java.util.concurrent.CountDownLatch(1);
        var fake=new Fake(){
            @Override public Prepared prepare(Selection selection){
                started.countDown();
                try{assertTrue(release.await(10,java.util.concurrent.TimeUnit.SECONDS));}
                catch(InterruptedException e){throw new AssertionError(e);}
                return super.prepare(selection);
            }
        };
        var previous=app.goalForms;app.goalForms=fake;
        try(var screen=ActivityScenario.<GoalFormActivity>launch(intent().putExtra("goalId","fixture-goal"))){
            assertTrue(started.await(5,java.util.concurrent.TimeUnit.SECONDS));
            screen.recreate();release.countDown();ready(screen);
            screen.onActivity(a->{
                assertEquals("100",((EditText)a.findViewById(android.R.id.content).findViewWithTag("goalBaseline")).getText().toString());
                assertEquals("101",((EditText)a.findViewById(android.R.id.content).findViewWithTag("goalTarget")).getText().toString());
            });
        }finally{release.countDown();app.goalForms=previous;}
    }
    @Test public void anotherChannelChangeReloadsWithoutDiscardingUserText() throws Exception {
        var fake=new Fake();var previous=app.goalForms;app.goalForms=fake;
        String other="goal-other-"+java.util.UUID.randomUUID();
        try(var screen=ActivityScenario.<GoalFormActivity>launch(intent())){
            ready(screen);screen.onActivity(a->((EditText)a.findViewById(android.R.id.content).findViewWithTag("goalTarget")).setText("123"));
            int before=fake.prepares.get();insertChannel(other,other);
            waitUntil(screen,a->fake.prepares.get()>before&&!Boolean.TRUE.equals(
                    new androidx.lifecycle.ViewModelProvider(a).get(GoalFormViewModel.class).busy.getValue()));
            ready(screen);
            screen.onActivity(a->assertEquals("123",((EditText)a.findViewById(android.R.id.content).findViewWithTag("goalTarget")).getText().toString()));
            fake.denied=true;
            app.database.runInTransaction(()->app.database.getOpenHelper().getWritableDatabase().execSQL(
                    "UPDATE channels SET displayName='changed' WHERE channelId=?",new Object[]{other}));
            waitUntil(screen,a->Boolean.TRUE.equals(new androidx.lifecycle.ViewModelProvider(a).get(GoalFormViewModel.class).unavailable.getValue()));
            screen.onActivity(a->assertFalse(a.findViewById(android.R.id.content).findViewWithTag("goalSave").isEnabled()));
        }finally{app.goalForms=previous;app.database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM channels WHERE channelId=?",new Object[]{other});}
    }
    @Test public void invalidNewGoalCanResumeWithoutLookingUpAnUncommittedId() throws Exception {
        var fake=new Fake();fake.rejectUncommitted=true;
        var previous=app.goalForms;app.goalForms=fake;
        try(var screen=ActivityScenario.<GoalFormActivity>launch(intent())){
            ready(screen);screen.onActivity(a->{
                ((EditText)a.findViewById(android.R.id.content).findViewWithTag("goalTarget")).setText("99");
                a.findViewById(android.R.id.content).findViewWithTag("goalSave").performClick();
            });
            waitUntil(screen,a->{var r=new androidx.lifecycle.ViewModelProvider(a).get(GoalFormViewModel.class).saved.getValue();
                return r!=null&&r.status()==GoalRevisionEditor.Status.INVALID;});
            screen.moveToState(Lifecycle.State.CREATED);screen.moveToState(Lifecycle.State.RESUMED);ready(screen);
            screen.onActivity(a->assertFalse(new androidx.lifecycle.ViewModelProvider(a).get(GoalFormViewModel.class).state.contains("submittedGoalId")));
        }finally{app.goalForms=previous;}
    }
    @Test public void titleRespectsStatusBarInsetsOnEdgeToEdgeAndroid() throws Exception {
        var previous=app.goalForms;app.goalForms=new Fake();
        try(var screen=ActivityScenario.<GoalFormActivity>launch(intent())){
            ready(screen);
            if(android.os.Build.VERSION.SDK_INT>=35)screen.onActivity(a->{
                var insets=androidx.core.view.ViewCompat.getRootWindowInsets(a.getWindow().getDecorView());
                assertNotNull(insets);int[] location=new int[2];
                a.findViewById(android.R.id.content).findViewWithTag("goalTitle").getLocationOnScreen(location);
                assertTrue("Title must be below system bar",location[1]>=insets.getInsets(
                        androidx.core.view.WindowInsetsCompat.Type.statusBars()).top);
            });
        }finally{app.goalForms=previous;}
    }
    @Test public void missingInputsDisableSaveWithoutAWrite() throws Exception {
        var previous=app.goalForms;app.goalForms=GoalFormAccess.unavailable();
        try(var screen=ActivityScenario.<GoalFormActivity>launch(intent())) {
            waitUntil(screen,a->((TextView)a.findViewById(android.R.id.content).findViewWithTag("goalStatus")).getText()
                    .toString().equals(a.getString(com.socialpilot.app.R.string.goal_form_unavailable)));
            screen.onActivity(a->assertEquals(a.getString(com.socialpilot.app.R.string.goal_form_unavailable),
                    ((TextView)a.findViewById(android.R.id.content).findViewWithTag("goalStatus")).getText().toString()));
        } finally {app.goalForms=previous;}
    }
    @Test public void formUsesSharedHeaderFieldsAndFooter() throws Exception {
        var previous=app.goalForms;app.goalForms=new Fake();
        try(var screen=ActivityScenario.<GoalFormActivity>launch(intent())) {
            ready(screen);screen.onActivity(a->{
                assertTrue(a.findViewById(com.socialpilot.app.R.id.goalSave) instanceof com.google.android.material.button.MaterialButton);
                var input=a.findViewById(com.socialpilot.app.R.id.goalTarget);
                assertTrue(input instanceof com.google.android.material.textfield.TextInputEditText);
                assertTrue(input.getParent().getParent() instanceof com.google.android.material.textfield.TextInputLayout);
                assertNotNull(a.findViewById(com.socialpilot.app.R.id.headerBack));
                assertSame(a.findViewById(com.socialpilot.app.R.id.goalFooter),a.findViewById(com.socialpilot.app.R.id.goalSave).getParent());
            });
        }finally{app.goalForms=previous;}
    }
    @Test public void unavailableDashboardClickExplainsMissingInputs() throws Exception {
        var previous=app.goalForms;app.goalForms=GoalFormAccess.unavailable();
        insertChannel("fixture-channel","fixture-owner");
        try(var screen=ActivityScenario.<com.socialpilot.app.ui.AnalyticsDashboardActivity>launch(com.socialpilot.app.ui.AnalyticsDashboardActivity.class)){
            waitUntil(screen,a->((Spinner)a.findViewById(com.socialpilot.app.R.id.analyticsSelector)).getCount()>0);
            screen.onActivity(a->a.findViewById(com.socialpilot.app.R.id.analyticsGoalForm).performClick());
            waitUntil(screen,a->{
                try{var field=a.getClass().getDeclaredField("goalDialog");field.setAccessible(true);
                    var dialog=(androidx.appcompat.app.AlertDialog)field.get(a);
                    return dialog!=null&&dialog.isShowing()&&dialog.findViewById(android.R.id.message)!=null;
                }catch(ReflectiveOperationException e){throw new AssertionError(e);}
            });
        }finally{app.goalForms=previous;app.database.getOpenHelper().getWritableDatabase().execSQL(
                "DELETE FROM channels WHERE channelId='fixture-channel'");}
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
        var broken=new java.util.concurrent.atomic.AtomicBoolean(false);
        var missing=new java.util.concurrent.atomic.AtomicBoolean(false);
        var mismatch=new java.util.concurrent.atomic.AtomicBoolean(false);
        var revoked=new java.util.concurrent.atomic.AtomicBoolean(false);
        var producer=(com.socialpilot.app.data.repository.goal.PersistedGoalReader.Producer)goal->{
            if(broken.get() && goal.goalId.equals("missing-goal")) throw new IllegalStateException("fixture");
            if(missing.get()&&goal.goalId.equals("missing-goal"))return null;
            var scope=new GoalReadEnvelope.Scope(goal.scope,
                    new com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope(
                            com.socialpilot.app.domain.contract.social.Platform.FACEBOOK,mismatch.get()?"wrong-channel":"fixture-channel",2),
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
                producer,()->revoked.get()?null:new com.socialpilot.app.data.repository.goal.GoalProgressSubscription.Current("fixture-scope",2,Fake.START+2000),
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
            var listing=app.goalForms.list(new GoalFormAccess.Selection("fixture-channel",2,null));
            assertTrue(listing.available());assertEquals(1,listing.goals().size());
            assertEquals("fixture-goal",listing.goals().get(0).goalId());
            var prepared=new Fake().prepare(new GoalFormAccess.Selection("fixture-channel",2,null));
            var old=prepared.metadata();
            var second=new GoalDefinition("missing-goal",1,old.scope,old.connectionRevision,old.definition,old.definitionVersion,
                    old.unit,old.kind,old.baseline,old.baselineIds,old.target,old.start,old.end,old.zoneId,old.cohort,old.createdAt);
            assertEquals(GoalRevisionEditor.Status.SAVED,app.goalForms.save(
                    new GoalFormAccess.Prepared(second,prepared.baselines(),0),"100","102").status());
            assertEquals(2,app.goalForms.list(new GoalFormAccess.Selection("fixture-channel",2,null)).goals().size());
            broken.set(true);
            listing=app.goalForms.list(new GoalFormAccess.Selection("fixture-channel",2,null));
            assertTrue(listing.available());
            assertEquals(1,listing.unavailableCount());
            assertEquals(1,listing.goals().size());
            assertEquals("fixture-goal",listing.goals().get(0).goalId());
            broken.set(false);
            missing.set(true);
            listing=app.goalForms.list(new GoalFormAccess.Selection("fixture-channel",2,null));
            assertTrue(listing.available());assertEquals(1,listing.goals().size());assertEquals(1,listing.unavailableCount());
            assertEquals("fixture-goal",listing.goals().get(0).goalId());
            mismatch.set(true);assertFalse(app.goalForms.list(new GoalFormAccess.Selection("fixture-channel",2,null)).available());
            mismatch.set(false);revoked.set(true);assertFalse(app.goalForms.list(new GoalFormAccess.Selection("fixture-channel",2,null)).available());
            revoked.set(false);
        }finally{app.goalForms=previous;}
        previous=app.goalForms;app.goalForms=GoalFormAccess.bind(access,selection->new Fake().prepare(selection));
        insertChannel("fixture-channel","fixture-owner");
        try(var dashboard=ActivityScenario.<com.socialpilot.app.ui.AnalyticsDashboardActivity>launch(com.socialpilot.app.ui.AnalyticsDashboardActivity.class)){
            waitUntil(dashboard,a->((android.widget.Spinner)a.findViewById(com.socialpilot.app.R.id.analyticsSelector)).getCount()>0);
            dashboard.onActivity(a->a.findViewById(com.socialpilot.app.R.id.analyticsGoalForm).performClick());
            waitUntil(dashboard,a->{
                try {
                    var field=a.getClass().getDeclaredField("goalDialog");field.setAccessible(true);
                    var dialog=(androidx.appcompat.app.AlertDialog)field.get(a);
                    return dialog!=null&&dialog.isShowing()&&dialog.getListView().getCount()==2;
                }catch(ReflectiveOperationException e){throw new AssertionError(e);}
            });
            // The persisted list is independent of AnalyticsProjector's empty goals DTO.
            dashboard.onActivity(a->assertTrue(((TextView)a.findViewById(com.socialpilot.app.R.id.analyticsGoalSummary))
                    .getText().toString().contains("101")));
        }finally{app.goalForms=previous;app.database.getOpenHelper().getWritableDatabase().execSQL(
                "DELETE FROM channels WHERE channelId='fixture-channel'");}
    }
    private void ready(ActivityScenario<GoalFormActivity> screen)throws Exception {
        waitUntil(screen,a->a.findViewById(android.R.id.content).findViewWithTag("goalSave").isEnabled());
    }
    private <A extends android.app.Activity> void waitUntil(ActivityScenario<A> screen,java.util.function.Predicate<A> test)throws Exception{
        for(int i=0;i<100;i++){boolean[] ok={false};screen.onActivity(a->ok[0]=test.test(a));if(ok[0])return;Thread.sleep(50);}
        throw new AssertionError("UI did not reach expected state");
    }
    private void insertChannel(String id,String external) {
        var row=new com.socialpilot.app.data.local.ChannelEntity();row.channelId=id;row.platform="FACEBOOK";
        row.accountType="PAGE";row.externalAccountId=external;row.displayName=id;row.status="CONNECTED";
        row.sessionId="fixture";row.tokenType="fixture";row.connectionRevision=2;row.graphApiVersion="v27.0";app.database.channels().save(row);
    }
    private static class Fake implements GoalFormAccess{
        static final long START=1796576400000L;
        final AtomicInteger writes=new AtomicInteger(),observes=new AtomicInteger(),cancels=new AtomicInteger();
        final AtomicInteger prepares=new AtomicInteger();
        volatile boolean denied,rejectUncommitted;
        GoalRevisionEditor.WriteOutcome outcome=GoalRevisionEditor.WriteOutcome.SAVED;
        volatile Consumer<GoalReadEnvelope.Result> changed;
        public Prepared prepare(Selection selected){
            prepares.incrementAndGet();
            if(denied||rejectUncommitted&&selected.goalId()!=null&&writes.get()==0)return null;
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
