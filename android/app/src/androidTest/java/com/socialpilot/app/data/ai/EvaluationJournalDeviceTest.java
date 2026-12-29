package com.socialpilot.app.data.ai;

import static org.junit.Assert.*;
import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.domain.contract.ai.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.*;

/** Native Android file/lock/reopen smoke. No gateway/provider/key; synthetic campaign only. */
public final class EvaluationJournalDeviceTest {
    private final Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final List<File> cleanup=new ArrayList<>();
    private EvaluationRunner.Permit permit(String sample){return new EvaluationRunner.Permit("android-qa","fixture-permit","fixture-run",
            "5f4e1d16862753fdccf10fbb24066d3c53ba3abd","SYNTHETIC_QA","STANDARD_PAID","fixture-model","fixture-price",
            EvaluationRunner.Kind.COMMENTS,Map.of(sample,AiTaskType.COMMENT_CLASSIFICATION),100,1,Long.MAX_VALUE);}
    private File file(){File file=new File(context.getFilesDir(),"eval-native-"+UUID.randomUUID()+".bin");cleanup.add(file);return file;}
    @Before public void privatePackage(){Assume.assumeTrue("Private QA only","com.socialpilot.app.qa.nghieval".equals(context.getPackageName()));}
    @After public void clean(){for(File file:cleanup){file.delete();new File(file.getPath()+".lock").delete();}}
    @Test public void androidFileLocksAllowOnlyOneHeldAttemptAndPersistMetadata() throws Exception {
        File file=file();var journal=EvaluationRunJournal.initialize(file,"android-qa",EvaluationRunJournal.Caps.APPROVED);
        var start=new CountDownLatch(1);var wins=new AtomicInteger();var pool=Executors.newFixedThreadPool(2);
        try{var tasks=new ArrayList<Future<?>>();for(String sample:List.of("a","b"))tasks.add(pool.submit(()->{
            try{start.await();new EvaluationRunJournal(file).reserve(permit(sample),sample,AiTaskType.COMMENT_CLASSIFICATION,10,1000);wins.incrementAndGet();}
            catch(IllegalStateException expected){}catch(Exception failed){throw new AssertionError(failed);}
        }));start.countDown();for(var task:tasks)task.get(10,TimeUnit.SECONDS);}finally{pool.shutdownNow();}
        assertEquals(1,wins.get());var state=journal.snapshot();assertEquals(1,state.entries().size());
        assertEquals("PENDING",state.entries().get(0).state());assertEquals("SYNTHETIC_QA",state.entries().get(0).projectAlias());
        assertThrows(IOException.class,()->EvaluationRunJournal.initialize(file,"android-qa",EvaluationRunJournal.Caps.APPROVED));
    }
    @Test public void androidUsageSettlementKeepsFullOverrunAndStopsAnotherAttempt() throws Exception {
        File file=file();var journal=EvaluationRunJournal.initialize(file,"android-qa",EvaluationRunJournal.Caps.APPROVED);
        String id=journal.reserve(permit("a"),"a",AiTaskType.COMMENT_CLASSIFICATION,10,1000);
        journal.complete(id,"synthetic-request",12L,new AiUsage(2L,3L,6L,0L,1L),false,null,1001);
        var reopened=new EvaluationRunJournal(file);assertEquals(12,reopened.snapshot().entries().get(0).chargedMicros());
        assertEquals("ACTUAL_EXCEEDS_RESERVATION",reopened.snapshot().stopped());
        assertThrows(IllegalStateException.class,()->reopened.reserve(permit("b"),"b",AiTaskType.COMMENT_CLASSIFICATION,1,1002));
    }
    @Test public void androidTruncatedFrameAndMissingFileNeverResetCampaign() throws Exception {
        File file=file();var journal=EvaluationRunJournal.initialize(file,"android-qa",EvaluationRunJournal.Caps.APPROVED);
        try(var out=new FileOutputStream(file,true)){out.write(1);out.getFD().sync();}
        assertThrows(IOException.class,journal::snapshot);assertTrue(file.delete());
        assertThrows(IOException.class,journal::snapshot);assertFalse(file.exists());
    }
    @Test public void pendingHoldAcrossFreshInstrumentationProcess() throws Exception {
        String phase=InstrumentationRegistry.getArguments().getString("evalPhase");
        Assume.assumeTrue("Explicit seed/recover protocol only",phase!=null);
        File file=new File(context.getFilesDir(),"eval-qa-process-hold.bin");
        var prefs=context.getSharedPreferences("eval-qa-process-hold",0);
        if("seed".equals(phase)){
            var journal=EvaluationRunJournal.initialize(file,"android-qa",EvaluationRunJournal.Caps.APPROVED);
            journal.reserve(permit("a"),"a",AiTaskType.COMMENT_CLASSIFICATION,10,1000);
            assertTrue(prefs.edit().putInt("seedPid",android.os.Process.myPid()).commit());
        }else{
            assertEquals("recover",phase);assertNotEquals(prefs.getInt("seedPid",0),android.os.Process.myPid());
            var journal=new EvaluationRunJournal(file);assertEquals(1,journal.snapshot().entries().size());
            assertEquals(10,journal.snapshot().entries().get(0).chargedMicros());
            assertThrows(IllegalStateException.class,()->journal.reserve(permit("b"),"b",AiTaskType.COMMENT_CLASSIFICATION,1,1001));
            cleanup.add(file);assertTrue(prefs.edit().clear().commit());
        }
    }
}
