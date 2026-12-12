package com.socialpilot.app.data.report;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.domain.contract.ai.*;
import com.socialpilot.app.domain.report.*;

/** Draft consumer adapter: one frozen request, no persistence, no provider outside gateway. */
public final class WeeklyReportService implements AutoCloseable {
    public interface Current{boolean matches(WeeklySource source);}
    public interface Listener{void finished(String validatedJson,String error);}
    private final AiGateway gateway;private final Current current;
    private long generation;private boolean closed;private AiGateway.Submission active;
    public WeeklyReportService(AiGateway gateway,Current current){this.gateway=gateway;this.current=current;}
    public synchronized void start(WeeklySource source,Listener listener){
        if(closed)throw new IllegalStateException("closed");cancel();final long op=generation;
        if(!deliver(op,source)){listener.finished(null,"STALE_CONTEXT");return;}
        try{
            AiGateway.Submission submission=gateway.submit(new AiGateway.Call(source.query.reportId,source.query.channelId,
                source.query.revision,source.query.requestId,AiTaskType.ANALYTICS_REPORT,WeeklyReportValidator.prompt(source),512),new AiGateway.Callback(){
                public void onEvent(AiEvent e){/* Partial stream is not a validated report. */}
                public void onFinished(AiGateway.Finished f){synchronized(WeeklyReportService.this){
                    if(!deliver(op,source))return;
                    if(f.ledgerWriteFailed||f.budgetStopped||f.terminal.type!=AiEvent.Type.COMPLETED||f.terminal.partial){listener.finished(null,
                        f.ledgerWriteFailed?"LEDGER_WRITE_FAILED":f.budgetStopped?"BUDGET_STOPPED":"PROVIDER_"+f.terminal.type);return;}
                    try{WeeklyReportValidator.validate(f.text,source);}catch(IllegalArgumentException invalid){listener.finished(null,"INVALID_REPORT");return;}
                    listener.finished(f.text,null);
                }}
            });
            if(deliver(op,source)){active=submission;if(!submission.accepted())listener.finished(null,submission.rejection.name());}else submission.cancel();
        }catch(RuntimeException admission){if(deliver(op,source))listener.finished(null,"ADMISSION_EXCEPTION");}
    }
    private boolean deliver(long op,WeeklySource source){
        if(closed||generation!=op)return false;
        try{return current.matches(source)&&gateway.canDeliver(source.query.channelId,source.query.revision);}catch(RuntimeException absent){return false;}
    }
    public synchronized void cancel(){generation++;AiGateway.Submission previous=active;active=null;if(previous!=null)previous.cancel();}
    public synchronized void close(){closed=true;cancel();}
}
