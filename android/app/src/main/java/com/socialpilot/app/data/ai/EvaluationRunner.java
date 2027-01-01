package com.socialpilot.app.data.ai;

import com.socialpilot.app.domain.contract.Cancelable;
import com.socialpilot.app.domain.contract.ai.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** IO-only conditional evaluation harness. Owner authority is explicit; default app never installs it.
 * All real dispatch and daily/monthly budget/usage stay in the existing shared AiGateway. */
public final class EvaluationRunner {
    public enum Kind { COMMENTS, REPORT }
    public record Permit(String campaignId,String permitId,String runId,String sourceSha,String projectAlias,
            String tier,String model,String priceRevision,Kind kind,Map<String,AiTaskType> sampleTasks,int maxAttempts,
            long notBeforeMillis,long expiresAtMillis) {
        public Permit {
            for(String id:List.of(campaignId,permitId,runId,projectAlias,model,priceRevision,tier))identifier(id);
            if(sourceSha==null||!sourceSha.matches("[a-f0-9]{40}")||kind==null||sampleTasks==null
                    ||sampleTasks.isEmpty()||sampleTasks.size()>100||maxAttempts<1||maxAttempts>100
                    ||notBeforeMillis<0||expiresAtMillis<=notBeforeMillis)throw new IllegalArgumentException("Incomplete permit");
            sampleTasks=Map.copyOf(sampleTasks);for(String id:sampleTasks.keySet())identifier(id);
        }
        String key(){
            var ids=new ArrayList<>(sampleTasks.keySet());Collections.sort(ids);
            String plan=ids.stream().map(id->id+"="+sampleTasks.get(id).name()).collect(java.util.stream.Collectors.joining(","));
            String text=String.join("\n",campaignId,permitId,runId,sourceSha,projectAlias,tier,model,priceRevision,
                    kind.name(),plan,String.valueOf(maxAttempts),String.valueOf(notBeforeMillis),String.valueOf(expiresAtMillis));
            try{
                byte[] digest=MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
                StringBuilder out=new StringBuilder();for(byte b:digest)out.append(String.format(Locale.ROOT,"%02x",b&255));return out.toString();
            }catch(java.security.NoSuchAlgorithmException missing){throw new IllegalStateException("SHA-256 unavailable",missing);}
        }
    }
    /** Fast, nonblocking trusted project/tier/quota/owner-decision check; never parsed from comment/model text. */
    public interface Authority { boolean current(Permit permit); }
    public record Result(boolean verified,AiGateway.Finished finished,String status,String sampleId) {}
    public record Decision(boolean accepted,String status,Cancelable cancelable) {}
    public record Case(String sampleId,AiGateway.Call call,Predicate<AiGateway.Finished> verifier) {}
    public record BatchResult(List<Result> completed,String status) {}
    /** Blocking sequential orchestration on a dedicated worker. Never retries a case or resumes after a late callback. */
    public BatchResult runBatch(Permit permit,List<Case> cases,long timeoutMillis) {
        if(!current(permit)||cases==null||cases.isEmpty()||cases.size()>permit.maxAttempts()||timeoutMillis<=0)
            return new BatchResult(List.of(),"PLAN_DENIED");
        var ids=new HashSet<String>();
        for(Case item:cases)if(item==null||!ids.add(item.sampleId())||!caseAllowed(permit,item.sampleId(),item.call(),item.verifier()))
            return new BatchResult(List.of(),"PLAN_DENIED");
        var completed=new ArrayList<Result>();
        for(Case item:List.copyOf(cases)){
            var result=new java.util.concurrent.atomic.AtomicReference<Result>();
            var done=new java.util.concurrent.CountDownLatch(1);
            Decision submission=submit(permit,item.sampleId(),item.call(),item.verifier(),value->{result.set(value);done.countDown();});
            if(!submission.accepted())return new BatchResult(List.copyOf(completed),submission.status());
            try{
                long wait=Math.min(timeoutMillis,Math.max(1,permit.expiresAtMillis()-clock.nowMillis()));
                if(!done.await(wait,java.util.concurrent.TimeUnit.MILLISECONDS)){
                    try{submission.cancelable().cancel();}catch(RuntimeException unknown){return new BatchResult(List.copyOf(completed),"CANCEL_UNCERTAIN");}
                    return new BatchResult(List.copyOf(completed),"TIMEOUT");
                }
            }catch(InterruptedException interrupted){
                Thread.currentThread().interrupt();
                try{submission.cancelable().cancel();}catch(RuntimeException unknown){return new BatchResult(List.copyOf(completed),"CANCEL_UNCERTAIN");}
                return new BatchResult(List.copyOf(completed),"INTERRUPTED");
            }
            completed.add(result.get());
            if(!result.get().verified())return new BatchResult(List.copyOf(completed),result.get().status());
        }
        return new BatchResult(List.copyOf(completed),"SUCCEEDED");
    }
    private final AiGateway gateway;
    private final EvaluationRunJournal journal;
    private final String sourceSha;
    private final Authority authority;
    private final AiGateway.Clock clock;
    public EvaluationRunner(AiGateway gateway,EvaluationRunJournal journal,String sourceSha,Authority authority,AiGateway.Clock clock){
        this.gateway=Objects.requireNonNull(gateway);this.journal=Objects.requireNonNull(journal);
        if(sourceSha==null||!sourceSha.matches("[a-f0-9]{40}"))throw new IllegalArgumentException("Build source required");
        this.sourceSha=sourceSha;this.authority=Objects.requireNonNull(authority);this.clock=Objects.requireNonNull(clock);
    }
    static void identifier(String value){
        if(value==null||!value.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,199}"))throw new IllegalArgumentException("Invalid evaluation identifier");
    }
    private boolean current(Permit p){
        try{long now=clock.nowMillis();return p!=null&&sourceSha.equals(p.sourceSha())&&"STANDARD_PAID".equals(p.tier())
                &&now>=p.notBeforeMillis()&&now<p.expiresAtMillis()&&authority.current(p);}
        catch(RuntimeException unavailable){return false;}
    }
    public Decision submit(Permit permit,String sampleId,AiGateway.Call call,Predicate<AiGateway.Finished> verifier,
            Consumer<Result> callback){
        if(!current(permit)||callback==null||!caseAllowed(permit,sampleId,call,verifier))
            return new Decision(false,"PERMIT_DENIED",null);
        AiGateway.Resolution resolution;
        try{resolution=gateway.resolve(call);}catch(RuntimeException unavailable){return new Decision(false,"GATEWAY_UNAVAILABLE",null);}
        if(resolution.rejection!=null||resolution.entry.provider()!=AiRequest.Provider.GEMINI
                ||!permit.model().equals(resolution.entry.model())||!permit.priceRevision().equals(resolution.entry.price.priceRevision)
                ||!"USD".equals(resolution.entry.price.currency.getCurrencyCode()))return new Decision(false,"MODEL_OR_PRICE_DENIED",null);
        String ticket;
        try{ticket=journal.reserve(permit,sampleId,call.taskType,resolution.entry.price.upperBound(resolution.request).micros,clock.nowMillis());}
        catch(Exception closed){return new Decision(false,"CAMPAIGN_CLOSED",null);}
        AtomicBoolean finished=new AtomicBoolean();
        try{
            AiGateway.Submission submission=gateway.submit(call,new AiGateway.Callback(){
                public void onEvent(AiEvent event){} // Gateway owns event validation and final text; no intermediate scoring.
                public void onFinished(AiGateway.Finished value){
                    if(!finished.compareAndSet(false,true))return;
                    UsageRecord row=value.usage;
                    boolean released=row!=null&&row.settlement==UsageRecord.Settlement.RELEASED&&!value.terminal.mayHaveDispatched;
                    AiCostEstimate priced=row==null?null:resolution.entry.price.fromUsage(value.request.provider,row.usage);
                    boolean costKnown=!value.ledgerWriteFailed&&row!=null&&row.settlement==UsageRecord.Settlement.SETTLED
                            &&row.usage.reasoningTokens!=null&&priced!=null&&Objects.equals(row.estimateMicros,priced.micros)
                            &&permit.priceRevision().equals(row.priceRevision)&&"USD".equals(row.currency)
                            &&permit.model().equals(row.model)&&row.provider==AiRequest.Provider.GEMINI;
                    boolean valid=false;
                    try{valid=costKnown&&value.terminal.type==AiEvent.Type.COMPLETED&&!value.terminal.partial&&!value.budgetStopped
                            &&row.usage.outputTokens+row.usage.reasoningTokens<=call.maxOutputTokens
                            &&priced.micros<=resolution.entry.price.upperBound(resolution.request).micros&&verifier.test(value)&&current(permit);}
                    catch(RuntimeException rejected){valid=false;}
                    String status=valid?"VERIFIED":released?"NOT_DISPATCHED":costKnown?"RESULT_REJECTED":"UNCERTAIN";
                    try{journal.complete(ticket,value.requestId,costKnown?priced.micros:null,row==null?AiUsage.MISSING:row.usage,
                            released,costKnown||released?null:status,clock.nowMillis());
                        if(valid&&journal.snapshot().stopped()!=null){valid=false;status="CAMPAIGN_STOPPED";}}
                    catch(Exception storage){callback.accept(new Result(false,value,"STORAGE_UNAVAILABLE",sampleId));return;}
                    callback.accept(new Result(valid,value,status,sampleId));
                }
            },resolution.entry,()->current(permit));
            if(!submission.accepted()){
                if(!finished.get())journal.complete(ticket,submission.requestId,null,AiUsage.MISSING,true,null,clock.nowMillis());
                return new Decision(false,"GATEWAY_"+submission.rejection,submission);
            }
            return new Decision(true,"ACCEPTED",submission);
        }catch(Exception unknown){
            // Submission may have incurred cost. Keep the durable hold; no retry, release or reset guess.
            return new Decision(false,"DISPATCH_UNCERTAIN",null);
        }
    }
    private static boolean allowedTask(Kind kind,AiTaskType task){
        return kind==Kind.REPORT?task==AiTaskType.ANALYTICS_REPORT:
                task==AiTaskType.COMMENT_CLASSIFICATION||task==AiTaskType.COMMENT_REPLY;
    }
    private static boolean caseAllowed(Permit permit,String sampleId,AiGateway.Call call,Predicate<AiGateway.Finished> verifier){
        return sampleId!=null&&call!=null&&verifier!=null&&permit.sampleTasks().get(sampleId)==call.taskType
                &&permit.runId().equals(call.sessionId)&&Objects.equals(sampleId,call.stepId)
                &&allowedTask(permit.kind(),call.taskType)&&call.maxOutputTokens>0
                &&call.maxOutputTokens<=(call.taskType==AiTaskType.ANALYTICS_REPORT?512:256);
    }
}
