package com.socialpilot.app.data.ai;

import static org.junit.Assert.*;
import static com.socialpilot.app.domain.contract.ai.ModelCapabilities.Support.*;
import com.socialpilot.app.data.ai.ledger.BudgetLedger;
import com.socialpilot.app.data.ai.ledger.MemoryLedgerStore;
import com.socialpilot.app.domain.contract.AiProvider;
import com.socialpilot.app.domain.contract.ai.*;
import java.io.*;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

/** Real file journal/shared gateway/ledger; synthetic provider and owner permit only, no HTTP. */
public final class EvaluationRunnerTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private static final String SHA = "5f4e1d16862753fdccf10fbb24066d3c53ba3abd";
    private static final String REV = "fixture-price", MODEL = "fixture-gemini";
    private long now = Instant.parse("2026-12-31T16:59:00Z").toEpochMilli();
    private final AtomicInteger sends = new AtomicInteger();
    private boolean allowed = true, throwProvider;
    private AiUsage usage = new AiUsage(2L, 3L, 6L, 0L, 1L);
    private final List<Runnable> queued = new ArrayList<>();
    private final List<EvaluationRunner.Result> results = new ArrayList<>();
    private final PriceSheet price = new PriceSheet(Currency.getInstance("USD"),BigDecimal.ONE,BigDecimal.ZERO,
            BigDecimal.ONE,REV,"fixture","2026-12-29");
    private ModelEntry model;
    private BudgetLedger ledger;
    private AiGateway gateway;
    private AiProvider provider;
    private EvaluationRunJournal journal;
    private File file;

    @Before public void open() throws Exception {
        model = new ModelEntry(new ModelCapabilities(AiRequest.Provider.GEMINI,MODEL,SUPPORTED,SUPPORTED,
                UNSUPPORTED,SUPPORTED,1024),EnumSet.allOf(AiTaskType.class),ModelEntry.Verification.VERIFIED,price,"fixture");
        ledger = new BudgetLedger(new MemoryLedgerStore(),()->now);
        ledger.setLimits(new AttemptLedger.Limits("USD",500_000,750_000,"Asia/Ho_Chi_Minh"));
        provider = (request,listener)->new AiProvider.Attempt(){
            public void cancel() {}
            public void run(){
                boolean dispatch=listener.mayDispatch();
                if(dispatch)sends.incrementAndGet();
                if(throwProvider)throw new IllegalStateException("synthetic provider failure");
                listener.onEvent(AiEvent.terminal(request,1,dispatch?AiEvent.Type.COMPLETED:AiEvent.Type.CANCELLED,
                        null,dispatch?usage:AiUsage.MISSING,false,dispatch));
            }
        };
        gateway = new AiGateway(task->model,Map.of(AiRequest.Provider.GEMINI,provider),providerId->true,
                ledger,queued::add,()->now);
        file = new File(temp.getRoot(),"campaign.journal");
        journal = EvaluationRunJournal.initialize(file,"campaign",EvaluationRunJournal.Caps.APPROVED);
    }
    private EvaluationRunner runner(){return new EvaluationRunner(gateway,journal,SHA,p->allowed,()->now);}
    private EvaluationRunner.Permit permit(String run){
        return new EvaluationRunner.Permit("campaign","permit-"+run,run,SHA,"SYNTHETIC_QA","STANDARD_PAID",
                MODEL,REV,EvaluationRunner.Kind.COMMENTS,Map.of("a",AiTaskType.COMMENT_CLASSIFICATION,
                "b",AiTaskType.COMMENT_CLASSIFICATION,"c",AiTaskType.COMMENT_CLASSIFICATION,
                "d",AiTaskType.COMMENT_CLASSIFICATION,"e",AiTaskType.COMMENT_CLASSIFICATION),100,now-1000,now+86_400_000);
    }
    private AiGateway.Call call(String run,String id){return new AiGateway.Call(run,null,null,id,AiTaskType.COMMENT_CLASSIFICATION,"fixture",10);}
    private EvaluationRunner.Decision send(String run,String id){return runner().submit(permit(run),id,call(run,id),r->true,results::add);}
    private void drain(){while(!queued.isEmpty())queued.remove(0).run();}
    private void settle(String ticket,long cost) throws Exception {journal.complete(ticket,"request-"+ticket,cost,usage,false,null,now);}
    private void small(EvaluationRunJournal.Caps caps) throws Exception {
        file=new File(temp.getRoot(),UUID.randomUUID()+".journal");journal=EvaluationRunJournal.initialize(file,"campaign",caps);
    }

    @Test public void verifiedUsageUsesSharedLedgerAndRetainsThoughtsAcrossReopen() throws Exception {
        assertTrue(send("r","a").accepted());assertEquals(0,sends.get());drain();
        assertEquals(1,sends.get());assertTrue(results.get(0).verified());
        var row=new EvaluationRunJournal(file).snapshot().entries().get(0);
        assertEquals(6,row.chargedMicros());assertEquals(Long.valueOf(1),row.usage().reasoningTokens);
        assertEquals(SHA,row.sourceSha());assertEquals(REV,row.priceRevision());assertEquals("SYNTHETIC_QA",row.projectAlias());
        assertEquals(6,ledger.currentSpend().dayMicros);assertEquals("SETTLED",row.state());
    }
    @Test public void missingPermitOrRevokedAuthorityNeverPreparesDispatch() {
        assertFalse(runner().submit(null,"a",call("r","a"),r->true,results::add).accepted());
        allowed=false;assertFalse(send("r","a").accepted());drain();assertEquals(0,sends.get());
    }
    @Test public void expiredWrongSourcePriceTierTaskAndSampleAreDenied() {
        var p=permit("r");
        for(var bad:List.of(
                new EvaluationRunner.Permit(p.campaignId(),p.permitId(),p.runId(),"0".repeat(40),p.projectAlias(),p.tier(),MODEL,REV,p.kind(),p.sampleTasks(),100,p.notBeforeMillis(),p.expiresAtMillis()),
                new EvaluationRunner.Permit(p.campaignId(),p.permitId(),p.runId(),SHA,p.projectAlias(),"FREE",MODEL,REV,p.kind(),p.sampleTasks(),100,p.notBeforeMillis(),p.expiresAtMillis()),
                new EvaluationRunner.Permit(p.campaignId(),p.permitId(),p.runId(),SHA,p.projectAlias(),p.tier(),MODEL,"different",p.kind(),p.sampleTasks(),100,p.notBeforeMillis(),p.expiresAtMillis()),
                new EvaluationRunner.Permit(p.campaignId(),p.permitId(),p.runId(),SHA,p.projectAlias(),p.tier(),MODEL,REV,p.kind(),p.sampleTasks(),100,p.notBeforeMillis()-2000,now)))
            assertFalse(runner().submit(bad,"a",call("r","a"),r->true,results::add).accepted());
        assertFalse(runner().submit(p,"unknown",call("r","unknown"),r->true,results::add).accepted());
        assertFalse(runner().submit(p,"a",new AiGateway.Call("r",null,null,"a",AiTaskType.ANALYTICS_REPORT,"p",10),r->true,results::add).accepted());
        drain();assertEquals(0,sends.get());
    }
    @Test public void permitWithdrawnOrExpiredWhileQueuedReleasesWithoutSending() throws Exception {
        assertTrue(send("r","a").accepted());allowed=false;drain();assertEquals(0,sends.get());
        assertEquals("RELEASED",journal.snapshot().entries().get(0).state());
        assertFalse(results.get(0).verified());
    }
    @Test public void missingOrInconsistentUsageHoldsAndStopsWithoutRetry() throws Exception {
        usage=new AiUsage(2L,3L,7L,0L,1L);
        assertTrue(send("r","a").accepted());drain();assertFalse(results.get(0).verified());
        assertEquals("UNCERTAIN",journal.snapshot().entries().get(0).state());
        assertFalse(send("r","b").accepted());drain();assertEquals(1,sends.get());
    }
    @Test public void missingThoughtsIsNotAssumedZeroEvenIfLedgerCanPriceIt() throws Exception {
        usage=new AiUsage(2L,3L,5L,0L,null);assertTrue(send("r","a").accepted());drain();
        assertFalse(results.get(0).verified());assertEquals("UNCERTAIN",journal.snapshot().entries().get(0).state());
    }
    @Test public void actualAboveReservationIsBookedInFullAndStopsNextCall() throws Exception {
        usage=new AiUsage(100L,3L,104L,0L,1L);assertTrue(send("r","a").accepted());drain();
        assertEquals(104,journal.snapshot().entries().get(0).chargedMicros());assertFalse(results.get(0).verified());
        assertFalse(send("r","b").accepted());assertEquals(1,sends.get());
    }
    @Test public void semanticFailureStillBooksCostAndDoesNotRetry() throws Exception {
        assertTrue(runner().submit(permit("r"),"a",call("r","a"),r->false,results::add).accepted());drain();
        assertFalse(results.get(0).verified());
        assertEquals("a",results.get(0).sampleId());
        var snapshot=journal.snapshot();
        assertEquals(1,snapshot.entries().size());
        assertEquals("SETTLED",snapshot.entries().get(0).state());
        assertEquals(6,snapshot.entries().get(0).chargedMicros());
        assertNull(snapshot.stopped());
        assertFalse(send("r","a").accepted());
        assertEquals(1,sends.get());
    }
    @Test public void crashPendingMissingAndTruncatedJournalDenyBeforeGateway() throws Exception {
        journal.reserve(permit("r"),"a",AiTaskType.COMMENT_CLASSIFICATION,10,now);
        journal=new EvaluationRunJournal(file);assertFalse(send("r","b").accepted());assertEquals(0,sends.get());
        try(var out=new FileOutputStream(file,true)){out.write(42);}
        assertFalse(send("r","c").accepted());assertEquals(0,sends.get());
        Files.delete(file.toPath());assertFalse(send("r","d").accepted());assertFalse(file.exists());
    }
    @Test public void perRequestAndPerRunCapsIncludeHoldsAndDoNotRecycleSamples() throws Exception {
        small(new EvaluationRunJournal.Caps(10,20,30,40,10));
        assertThrows(IllegalStateException.class,()->journal.reserve(permit("r"),"a",AiTaskType.COMMENT_CLASSIFICATION,11,now));
        String a=journal.reserve(permit("r"),"a",AiTaskType.COMMENT_CLASSIFICATION,10,now);
        assertThrows(IllegalStateException.class,()->journal.reserve(permit("r"),"b",AiTaskType.COMMENT_CLASSIFICATION,1,now));
        settle(a,10);String b=journal.reserve(permit("r"),"b",AiTaskType.COMMENT_CLASSIFICATION,10,now);settle(b,10);
        assertThrows(IllegalStateException.class,()->journal.reserve(permit("r"),"c",AiTaskType.COMMENT_CLASSIFICATION,1,now));
        assertThrows(IllegalStateException.class,()->journal.reserve(permit("r"),"a",AiTaskType.COMMENT_CLASSIFICATION,0,now));
    }
    @Test public void dailyCapsResetButCampaignTotalSurvivesDayMonthAndNewPermit() throws Exception {
        small(new EvaluationRunJournal.Caps(10,20,30,40,10));
        settle(journal.reserve(permit("r1"),"a",AiTaskType.COMMENT_CLASSIFICATION,10,now),10);
        settle(journal.reserve(permit("r1"),"b",AiTaskType.COMMENT_CLASSIFICATION,10,now),10);
        settle(journal.reserve(permit("r2"),"c",AiTaskType.COMMENT_CLASSIFICATION,10,now),10);
        assertThrows(IllegalStateException.class,()->journal.reserve(permit("r3"),"d",AiTaskType.COMMENT_CLASSIFICATION,1,now));
        now+=120_000;journal=new EvaluationRunJournal(file);
        settle(journal.reserve(permit("r3"),"d",AiTaskType.COMMENT_CLASSIFICATION,10,now),10);
        now+=86_400_000;
        assertThrows(IllegalStateException.class,()->journal.reserve(permit("r4"),"e",AiTaskType.COMMENT_CLASSIFICATION,1,now));
        assertEquals(40,journal.snapshot().entries().stream().mapToLong(EvaluationRunJournal.Entry::chargedMicros).sum());
    }
    @Test public void attemptsCountPersistsEvenForDefinitelyUndispatchedRelease() throws Exception {
        small(new EvaluationRunJournal.Caps(10,20,30,40,2));
        for(String id:List.of("a","b"))journal.complete(journal.reserve(permit("r"),id,AiTaskType.COMMENT_CLASSIFICATION,1,now),"x",null,AiUsage.MISSING,true,null,now);
        journal=new EvaluationRunJournal(file);
        assertThrows(IllegalStateException.class,()->journal.reserve(permit("r"),"c",AiTaskType.COMMENT_CLASSIFICATION,1,now));
    }
    @Test public void settlementIsIdempotentPinnedToReserveDayAndBackwardClockStops() throws Exception {
        String id=journal.reserve(permit("r"),"a",AiTaskType.COMMENT_CLASSIFICATION,10,now);
        String day=journal.snapshot().entries().get(0).day();now+=120_000;settle(id,6);settle(id,1);
        assertEquals(day,journal.snapshot().entries().get(0).day());assertEquals(6,journal.snapshot().entries().get(0).chargedMicros());
        now-=180_000;assertThrows(IllegalStateException.class,()->journal.reserve(permit("r"),"b",AiTaskType.COMMENT_CLASSIFICATION,1,now));
        assertNotNull(journal.snapshot().stopped());
    }
    @Test public void twoJournalOwnersCannotBothReserveAndExistingFileCannotReset() throws Exception {
        var start=new CountDownLatch(1);var accepted=new AtomicInteger();var threads=Executors.newFixedThreadPool(2);
        try{var futures=new ArrayList<Future<?>>();for(String id:List.of("a","b"))futures.add(threads.submit(()->{
            try{start.await();new EvaluationRunJournal(file).reserve(permit("r"),id,AiTaskType.COMMENT_CLASSIFICATION,1,now);accepted.incrementAndGet();}
            catch(IllegalStateException|IOException expected){}catch(InterruptedException e){throw new AssertionError(e);}
        }));start.countDown();for(var f:futures)f.get(10,TimeUnit.SECONDS);}finally{threads.shutdownNow();}
        assertEquals(1,accepted.get());
        assertThrows(IOException.class,()->EvaluationRunJournal.initialize(file,"campaign",EvaluationRunJournal.Caps.APPROVED));
    }
    @Test public void providerExceptionLeavesNoAutomaticSecondAttempt() throws Exception {
        throwProvider=true;assertTrue(send("r","a").accepted());drain();
        assertFalse(send("r","b").accepted());assertEquals(1,sends.get());
    }
    @Test public void expiryDuringQueueReleasesAndNoProviderDispatchOccurs() throws Exception {
        var p=permit("r");assertTrue(runner().submit(p,"a",call("r","a"),r->true,results::add).accepted());
        now=p.expiresAtMillis();drain();assertEquals(0,sends.get());
        assertEquals("RELEASED",journal.snapshot().entries().get(0).state());assertFalse(results.get(0).verified());
    }
    @Test public void perSampleTaskPlanAndPermitConfigurationCannotBeChanged() throws Exception {
        var p=permit("r");
        assertFalse(runner().submit(p,"a",new AiGateway.Call("r",null,null,"a",AiTaskType.COMMENT_REPLY,"fixture",10),r->true,results::add).accepted());
        assertTrue(send("r","a").accepted());drain();
        var changed=new EvaluationRunner.Permit(p.campaignId(),p.permitId(),"different-run",SHA,p.projectAlias(),p.tier(),MODEL,REV,
                p.kind(),p.sampleTasks(),100,p.notBeforeMillis(),p.expiresAtMillis());
        assertFalse(runner().submit(changed,"b",call("different-run","b"),r->true,results::add).accepted());assertEquals(1,sends.get());
    }
    @Test public void reportsNeedTheirOwnPermitAndShareCampaignAndAppAccounting() throws Exception {
        var p=permit("report");
        var report=new EvaluationRunner.Permit(p.campaignId(),p.permitId(),p.runId(),SHA,p.projectAlias(),p.tier(),MODEL,REV,
                EvaluationRunner.Kind.REPORT,Map.of("a",AiTaskType.ANALYTICS_REPORT),2,p.notBeforeMillis(),p.expiresAtMillis());
        assertTrue(runner().submit(report,"a",new AiGateway.Call("report",null,null,"a",AiTaskType.ANALYTICS_REPORT,"fixture",512),r->true,results::add).accepted());
        drain();assertTrue(results.get(0).verified());assertTrue(send("comments","a").accepted());drain();
        assertEquals(2,sends.get());assertEquals(12,ledger.currentSpend().dayMicros);
        assertEquals(12,journal.snapshot().entries().stream().mapToLong(EvaluationRunJournal.Entry::chargedMicros).sum());
    }
    @Test public void missingUsageCannotBeRecordedAsFreeOrRetried() throws Exception {
        usage=AiUsage.MISSING;assertTrue(send("r","a").accepted());drain();
        var row=journal.snapshot().entries().get(0);assertEquals("UNCERTAIN",row.state());assertTrue(row.chargedMicros()>0);
        assertFalse(send("r","b").accepted());assertEquals(1,sends.get());
    }
    @Test public void backwardClockAtSettlementMustNotPublishVerifiedResult() throws Exception {
        assertTrue(runner().submit(permit("r"),"a",call("r","a"),r->{now-=500;return true;},results::add).accepted());
        drain();assertFalse(results.get(0).verified());assertEquals("CLOCK_BACKWARD",journal.snapshot().stopped());
        assertEquals(6,journal.snapshot().entries().get(0).chargedMicros());
    }
    private Process child(String sample,File output) throws Exception {
        var locations=new LinkedHashSet<String>();
        for(Class<?> type:List.of(EvaluationJournalProcessProbe.class,EvaluationRunJournal.class,com.google.gson.Gson.class))
            locations.add(new File(type.getProtectionDomain().getCodeSource().getLocation().toURI()).getPath());
        String java=new File(System.getProperty("java.home"),"bin/"+(System.getProperty("os.name").startsWith("Windows")?"java.exe":"java")).getPath();
        return new ProcessBuilder(java,"-Xmx64m","-cp",String.join(File.pathSeparator,locations),EvaluationJournalProcessProbe.class.getName(),file.getPath(),sample)
                .redirectErrorStream(true).redirectOutput(output).start();
    }
    private static String content(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()),java.nio.charset.StandardCharsets.UTF_8);
    }
    @Test public void actualSecondJvmWaitsForFileLockAndRetainsDeadOwnerHold() throws Exception {
        Process first;File childOutput=new File(temp.getRoot(),"child-a.log");long originalLength=file.length();
        try(var lockFile=new RandomAccessFile(file.getPath()+".lock","rw");var lock=lockFile.getChannel().lock()){
            first=child("a",childOutput);
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
            while(System.nanoTime()<deadline&&!content(childOutput).contains("READY_TO_LOCK")&&first.isAlive())Thread.sleep(10);
            assertTrue(content(childOutput),content(childOutput).contains("READY_TO_LOCK"));
            assertFalse(first.waitFor(300,TimeUnit.MILLISECONDS));assertEquals(originalLength,file.length());
        }
        assertTrue(first.waitFor(10,TimeUnit.SECONDS));assertEquals(content(childOutput),0,first.exitValue());
        assertEquals(1,journal.snapshot().entries().size());
        File secondOutput=new File(temp.getRoot(),"child-b.log");var second=child("b",secondOutput);
        assertTrue(second.waitFor(10,TimeUnit.SECONDS));assertNotEquals(0,second.exitValue());
        assertTrue(content(secondOutput),content(secondOutput).contains("Evaluation admission closed"));
        assertEquals(1,new EvaluationRunJournal(file).snapshot().entries().size());
    }
    private void synchronousGateway(){gateway=new AiGateway(task->model,Map.of(AiRequest.Provider.GEMINI,provider),id->true,ledger,Runnable::run,()->now);}
    @Test public void sequentialBatchCompletesThroughExistingGateway() throws Exception {
        synchronousGateway();
        var result=runner().runBatch(permit("r"),List.of(new EvaluationRunner.Case("a",call("r","a"),r->true),
                new EvaluationRunner.Case("b",call("r","b"),r->true)),1000);
        assertEquals("SUCCEEDED",result.status());assertEquals(2,result.completed().size());assertEquals(2,sends.get());
    }
    @Test public void rejectedResultStopsBatchButNextPermitCanRunRemainingSample() throws Exception {
        synchronousGateway();
        var result=runner().runBatch(permit("r"),List.of(new EvaluationRunner.Case("a",call("r","a"),r->false),
                new EvaluationRunner.Case("b",call("r","b"),r->true)),1000);
        assertEquals("RESULT_REJECTED",result.status());assertEquals(1,result.completed().size());assertEquals(1,sends.get());
        assertEquals("a",result.completed().get(0).sampleId());
        var remaining=runner().runBatch(permit("next"),List.of(
                new EvaluationRunner.Case("b",call("next","b"),r->true)),1000);
        assertEquals("SUCCEEDED",remaining.status());
        assertEquals("b",remaining.completed().get(0).sampleId());
        assertEquals(2,sends.get());
        var entries=journal.snapshot().entries();
        assertEquals(List.of("a","b"),entries.stream().map(EvaluationRunJournal.Entry::sampleId).toList());
        assertEquals(12,entries.stream().mapToLong(EvaluationRunJournal.Entry::chargedMicros).sum());
    }
    @Test public void timedOutBatchCancelsAndDoesNotContinueOnLateCallback() throws Exception {
        var result=runner().runBatch(permit("r"),List.of(new EvaluationRunner.Case("a",call("r","a"),r->true),
                new EvaluationRunner.Case("b",call("r","b"),r->true)),25);
        assertEquals("TIMEOUT",result.status());assertEquals(0,sends.get());drain();
        assertEquals(0,sends.get());assertEquals(1,journal.snapshot().entries().size());
    }
    @Test public void nullSampleIsTypedDenialBeforeAnyReservationOrProvider() throws Exception {
        assertFalse(runner().submit(permit("r"),null,call("r","a"),r->true,results::add).accepted());
        assertEquals("PLAN_DENIED",runner().runBatch(permit("r"),List.of(new EvaluationRunner.Case(null,call("r","a"),r->true)),1000).status());
        assertEquals(0,sends.get());assertTrue(journal.snapshot().entries().isEmpty());
    }
}
