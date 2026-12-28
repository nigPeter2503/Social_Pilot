package com.socialpilot.app.data.report;
import static org.junit.Assert.*;
import static com.socialpilot.app.domain.report.WeeklyReportTest.*;
import com.socialpilot.app.domain.report.*;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.domain.contract.*;
import com.socialpilot.app.domain.contract.ai.*;
import com.socialpilot.app.testing.RecordingBudget;
import java.util.*;
import java.math.BigDecimal;
import org.junit.Test;

public class WeeklyReportServiceTest {
    private final List<Runnable> queue=new ArrayList<>();private final RecordingBudget ledger=new RecordingBudget();
    private final List<AiRequest> requests=new ArrayList<>();private final List<String> received=new ArrayList<>();
    private final WeeklySource vi=fixture("vi",false),en=fixture("en",true);
    private boolean inline, noModel,admissionFailure,partial,stop,current=true;private String json;
    private final AiProvider provider=(request,listener)->{
        requests.add(request);String result=json;
        return new AiProvider.Attempt(){boolean cancelled;public void cancel(){cancelled=true;}
            public void run(){listener.onEvent(AiEvent.text(request,1,result));if(stop)ledger.exhaust();
                listener.onEvent(AiEvent.terminal(request,2,cancelled?AiEvent.Type.CANCELLED:partial?AiEvent.Type.FAILED:AiEvent.Type.COMPLETED,
                    partial&&!cancelled?new AiError(AiError.Code.INCOMPLETE,null):null,AiUsage.MISSING,partial,true));}
        };
    };
    private WeeklyReportService service(){
        ModelEntry entry=new ModelEntry(new ModelCapabilities(AiRequest.Provider.OPENAI,"MO_PHONG",
                ModelCapabilities.Support.SUPPORTED,ModelCapabilities.Support.SUPPORTED,ModelCapabilities.Support.UNSUPPORTED,
                ModelCapabilities.Support.SUPPORTED,512),EnumSet.of(AiTaskType.ANALYTICS_REPORT),ModelEntry.Verification.VERIFIED,
                new PriceSheet(Currency.getInstance("USD"),BigDecimal.ONE,BigDecimal.ZERO,BigDecimal.ONE,"fixture","MO_PHONG","2026-12-13T00:00:00Z"),"fixture");
        AttemptLedger fault=(AttemptLedger)java.lang.reflect.Proxy.newProxyInstance(AttemptLedger.class.getClassLoader(),new Class<?>[]{AttemptLedger.class},(proxy,method,args)->{
            if(admissionFailure&&method.getName().equals("reserve"))throw new IllegalStateException("fixture");
            try{return method.invoke(ledger,args);}catch(java.lang.reflect.InvocationTargetException e){throw e.getCause();}
        });
        Map<AiRequest.Provider,AiProvider> providers=new EnumMap<>(AiRequest.Provider.class);providers.put(AiRequest.Provider.OPENAI,provider);
        return new WeeklyReportService(new AiGateway(task->noModel?null:entry,providers,key->true,fault,job -> { if (inline) job.run(); else queue.add(job); },
                ()->1797123600000L,(channel,rev)->current),source->current);
    }
    private void start(WeeklyReportService service,WeeklySource source){service.start(source,(result,error)->received.add(error==null?source.query.requestId:error));}
    @Test public void compactResponseThroughGatewayReturnsEveryFrozenClaim() {
        var full=com.google.gson.JsonParser.parseString(output(vi)).getAsJsonObject();
        var expected=full.remove("claims");
        for(String section:List.of("interpretations","actions")) {
            var one=new com.google.gson.JsonArray();one.add(full.getAsJsonArray(section).get(0));full.add(section,one);
        }
        json=full.toString();
        var results=new ArrayList<String>();
        service().start(vi,(result,error)->{assertNull(error);results.add(result);});
        queue.remove(0).run();
        assertEquals(1,results.size());
        assertEquals(expected,com.google.gson.JsonParser.parseString(results.get(0)).getAsJsonObject().get("claims"));
        WeeklyReportValidator.validate(results.get(0),vi);
        assertEquals(1,requests.size());assertEquals(1,ledger.usage.records.size());
    }
    @Test public void gatewayPinsTaskUsageAndFrozenSourceWithNoDirectProviderCalls(){
        WeeklyReportService s=service();json=output(vi);start(s,vi);queue.remove(0).run();json=output(en);start(s,en);queue.remove(0).run();
        assertEquals(Arrays.asList(vi.query.requestId,en.query.requestId),received);assertEquals(2,ledger.seen.size());assertEquals(2,ledger.usage.records.size());
        assertNotEquals(requests.get(0).requestId,requests.get(1).requestId);
        assertTrue(requests.get(0).prompt.contains(vi.key()));assertTrue(requests.get(1).prompt.contains(en.key()));
    }
    @Test public void noModelBudgetDeniedAndAdmissionExceptionDispatchZero(){
        WeeklyReportService s=service();json=output(vi);noModel=true;start(s,vi);noModel=false;ledger.next=BudgetManager.Admission.LIMIT_REACHED;start(s,vi);
        ledger.next=BudgetManager.Admission.RESERVED;admissionFailure=true;start(s,vi);
        assertEquals(Arrays.asList("NO_MODEL_SELECTED","BUDGET_LIMIT_REACHED","ADMISSION_EXCEPTION"),received);assertTrue(requests.isEmpty());assertTrue(queue.isEmpty());
    }
    @Test public void invalidPartialLedgerWriteAndBudgetStopNeverCompleteReport(){
        WeeklyReportService s=service();json="broken";start(s,vi);queue.remove(0).run();json=output(vi);partial=true;start(s,vi);queue.remove(0).run();
        partial=false;ledger.failNextComplete=true;start(s,vi);queue.remove(0).run();stop=true;start(s,vi);queue.remove(0).run();
        assertEquals(Arrays.asList("INVALID_REPORT","PROVIDER_FAILED","LEDGER_WRITE_FAILED","BUDGET_STOPPED"),received);
    }
    @Test public void reversedLanguageQueriesCancelStaleRevisionAndCloseDropLateCompletion(){
        WeeklyReportService s=service();json=output(vi);start(s,vi);json=output(en);start(s,en);queue.remove(1).run();queue.remove(0).run();
        assertEquals(Collections.singletonList(en.query.requestId),received);
        start(s,en);s.cancel();queue.remove(0).run();start(s,en);current=false;queue.remove(0).run();current=true;start(s,en);s.close();queue.remove(0).run();
        assertEquals(Collections.singletonList(en.query.requestId),received);
    }
    @Test public void staleInputNeverReservesOrPrepares(){WeeklyReportService s=service();current=false;json=output(vi);start(s,vi);
        assertEquals(Collections.singletonList("STALE_CONTEXT"),received);assertTrue(ledger.seen.isEmpty());assertTrue(requests.isEmpty());}
    @Test public void responseFromWrongFrozenRequestIsRejected(){WeeklyReportService s=service();json=output(vi);start(s,en);queue.remove(0).run();assertEquals(Collections.singletonList("INVALID_REPORT"),received);}

    private WeeklySource typed() {
        var scope = new WeeklyLeafIdentity.Scope("opaque",new com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope(
                com.socialpilot.app.domain.contract.social.Platform.FACEBOOK,"channel",1),
                com.socialpilot.app.domain.contract.social.AccountType.PAGE,"account");
        var q = new WeeklySource.Query("report","logical","opaque","channel",1,"vi",1704067200000L,"UTC");
        var m = new WeeklySource.Metric("likes","likes","v1","COUNT",WeeklySource.Kind.LEVEL,null,null);
        var id = new WeeklyLeafIdentity("producer",scope,"snapshot","collection","post","local","native","likes","v1","COUNT",WeeklySource.Kind.LEVEL);
        return WeeklySource.freeze(q,scope,Arrays.asList(m),Arrays.asList(new WeeklySource.Reading(id,m,BigDecimal.ZERO,q.start+1,q.start+1,q.start+1,q.start+2,false,true)));
    }
    @Test public void envelopedReadUsesValidatedFrozenSourceAndCancelsLateCallbacks() {
        WeeklySource source=typed();json=output(source);WeeklyReportService s=service();
        List<WeeklyReportEnvelope> results=new ArrayList<>();
        s.startEnveloped(source,results::add);queue.remove(0).run();
        assertEquals(1,results.size());assertEquals(json,results.get(0).validatedJson);
        assertEquals(source.key(),results.get(0).frozenKey);assertSame(source,results.get(0).source);
        assertEquals(requests.get(0).requestId,results.get(0).trace.gatewayRequestId());
        s.startEnveloped(source,results::add);s.cancel();queue.remove(0).run();assertEquals(1,results.size());
        json="<a href='https://ai.invalid'>invented</a>";s.startEnveloped(source,results::add);queue.remove(0).run();
        assertNull(results.get(1).validatedJson);assertEquals("INVALID_REPORT",results.get(1).error);
    }
    @Test public void missingTypedSourceNeverAdmitsAndAbsentGatewayIdStaysNull() {
        WeeklyReportService s=service();List<WeeklyReportEnvelope> results=new ArrayList<>();
        assertThrows(IllegalArgumentException.class,()->s.startEnveloped(vi,results::add));assertTrue(queue.isEmpty());
        noModel=true;s.startEnveloped(typed(),results::add);
        assertEquals(1,results.size());assertNull(results.get(0).trace.gatewayRequestId());
        assertEquals("NO_MODEL_SELECTED",results.get(0).error);assertTrue(requests.isEmpty());assertTrue(ledger.seen.isEmpty());
    }

    private void checkTrace(WeeklyReportService.AttemptTrace trace, WeeklySource table, int index) {
        AiRequest request = requests.get(index);
        assertEquals(table.query.reportId, trace.reportId());
        assertEquals(table.query.requestId, trace.logicalRequestId());
        assertNotEquals(trace.logicalRequestId(), trace.gatewayRequestId());
        assertEquals(request.requestId, trace.gatewayRequestId());
        assertTrue(ledger.seen.contains(trace.gatewayRequestId()));
        UsageRecord record = ledger.usage.records.get(trace.gatewayRequestId());
        assertEquals(trace.reportId(), record.sessionId);
        assertEquals(trace.logicalRequestId(), record.stepId);
    }

    @Test public void inlineCompletionCanStartAnotherAttemptBeforeSubmitReturns() {
        inline = true;
        WeeklyReportService service = service();
        json = output(vi);
        List<WeeklyReportService.AttemptTrace> finished = new ArrayList<>();
        WeeklyReportService.AttemptTrace first = service.startTraced(vi, (trace, result, error) -> {
            assertNull(error);
            assertEquals(json, result);
            finished.add(trace);
            service.startTraced(vi, (next, text, failure) -> finished.add(next));
        });
        assertEquals(first, finished.get(0));
        checkTrace(first, vi, 0);
        checkTrace(finished.get(1), vi, 1);
        assertNotEquals(first.gatewayRequestId(), finished.get(1).gatewayRequestId());
    }

    @Test public void cancelledAttemptKeepsItsReceiptWithoutOverwritingNewLanguage() {
        WeeklyReportService service = service();
        List<WeeklyReportService.AttemptTrace> finished = new ArrayList<>();
        WeeklyReportService.TraceListener listener = (trace, text, error) -> finished.add(trace);
        json = output(vi);
        WeeklyReportService.AttemptTrace first = service.startTraced(vi, listener);
        json = output(en);
        WeeklyReportService.AttemptTrace second = service.startTraced(en, listener);
        queue.remove(1).run();
        queue.remove(0).run();
        assertEquals(Collections.singletonList(second), finished);
        checkTrace(first, vi, 0);
        checkTrace(second, en, 1);
    }

    @Test public void rejectionOnlyExposesAnIdWhenGatewayReturnsOne() {
        WeeklyReportService service = service();
        List<WeeklyReportService.AttemptTrace> finished = new ArrayList<>();
        WeeklyReportService.TraceListener listener = (trace, text, error) -> {
            assertNull(text);
            assertNotNull(error);
            finished.add(trace);
        };
        noModel = true;
        assertNull(service.startTraced(vi, listener).gatewayRequestId());
        noModel = false;
        ledger.next = BudgetManager.Admission.LIMIT_REACHED;
        WeeklyReportService.AttemptTrace denied = service.startTraced(en, listener);
        assertTrue(ledger.seen.contains(denied.gatewayRequestId()));
        assertEquals(denied, finished.get(1));
        admissionFailure = true;
        assertNull(service.startTraced(vi, listener).gatewayRequestId());
        assertEquals(3, finished.size());
        assertTrue(requests.isEmpty());
    }

    @Test public void newReportAndConnectionRevisionKeepTheirOwnTrace() {
        WeeklyReportService service = service();
        WeeklySource.Query q = new WeeklySource.Query("new-report", "next", vi.query.scope,
                vi.query.channelId, 2, "vi", vi.query.start, vi.query.zone);
        WeeklySource next = WeeklySource.freeze(q, Collections.singletonList(delta("m")), Collections.emptyList());
        List<WeeklyReportService.AttemptTrace> finished = new ArrayList<>();
        WeeklyReportService.TraceListener listener = (trace, text, error) -> {
            assertNull(error);
            finished.add(trace);
        };
        json = output(vi);
        WeeklyReportService.AttemptTrace previous = service.startTraced(vi, listener);
        json = output(next);
        WeeklyReportService.AttemptTrace latest = service.startTraced(next, listener);
        queue.remove(1).run();
        queue.remove(0).run();
        assertEquals(Collections.singletonList(latest), finished);
        checkTrace(previous, vi, 0);
        checkTrace(latest, next, 1);
        assertEquals(Long.valueOf(2), requests.get(1).connectionRevision);
    }

    @Test public void duplicateLanguageNeverPublishesRawAmbiguousReport() {
        WeeklyReportService s=service();
        for(String language:List.of("en","vi")) {
            json="{\"language\":\""+language+"\","+output(vi).substring(1);
            start(s,vi);queue.remove(0).run();
        }
        assertEquals(List.of("INVALID_REPORT","INVALID_REPORT"),received);
    }
}
