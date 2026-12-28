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
    /** Per-call receipt. The gateway ID is absent if admission exposed no Submission. */
    public record AttemptTrace(String reportId, String logicalRequestId, String gatewayRequestId) {}
    public interface TraceListener {
        void finished(AttemptTrace trace, String validatedJson, String error);
    }

    public interface EnvelopeListener { void finished(WeeklyReportEnvelope result); }
    /** Typed read path. Missing producer identity fails before gateway admission. */
    public AttemptTrace startEnveloped(WeeklySource source, EnvelopeListener listener) {
        WeeklyReportEnvelope.requireTyped(source);
        return startTraced(source, (trace, json, error) -> listener.finished(WeeklyReportEnvelope.map(source,
                new WeeklyReportEnvelope.Trace(trace.reportId(),trace.logicalRequestId(),trace.gatewayRequestId()),json,error)));
    }

    public AttemptTrace start(WeeklySource source, Listener listener) {
        return startTraced(source, (trace, json, error) -> listener.finished(json, error));
    }

    private static AttemptTrace trace(WeeklySource source, String gatewayId) {
        return new AttemptTrace(source.query.reportId, source.query.requestId, gatewayId);
    }

    public synchronized AttemptTrace startTraced(WeeklySource source, TraceListener listener) {
        if (closed) throw new IllegalStateException("closed");
        cancel();
        final long op = generation;
        if (!deliver(op, source)) {
            AttemptTrace rejected = trace(source, null);
            listener.finished(rejected, null, "STALE_CONTEXT");
            return rejected;
        }
        class Completion implements AiGateway.Callback {
            boolean finished;
            public void onEvent(AiEvent event) { /* Never publish partial text. */ }

            public void onFinished(AiGateway.Finished result) {
                synchronized (WeeklyReportService.this) {
                    if (!deliver(op, source)) return;
                    // Completion can run inline, before submit returns or a listener starts a new query.
                    finished = true;
                    active = null;
                    AttemptTrace completed = trace(source, result.requestId);
                    String error = failure(result, source);
                    listener.finished(completed, error == null ? WeeklyReportValidator.completeModelReport(result.text,source) : null, error);
                }
            }
        }
        Completion completion = new Completion();
        AiGateway.Submission submission;
        try {
            submission = gateway.submit(new AiGateway.Call(source.query.reportId, source.query.channelId,
                    source.query.revision, source.query.requestId, AiTaskType.ANALYTICS_REPORT,
                    WeeklyReportValidator.prompt(source), 512), completion);
        } catch (RuntimeException admission) {
            if (completion.finished) throw admission;
            AttemptTrace failed = trace(source, null);
            if (deliver(op, source)) listener.finished(failed, null, "ADMISSION_EXCEPTION");
            return failed;
        }
        AttemptTrace submitted = trace(source, submission.requestId);
        if (completion.finished) return submitted;
        if (!deliver(op, source)) submission.cancel();
        else if (!submission.accepted()) listener.finished(submitted, null, submission.rejection.name());
        else active = submission;
        return submitted;
    }

    private static String failure(AiGateway.Finished result, WeeklySource source) {
        if (result.ledgerWriteFailed) return "LEDGER_WRITE_FAILED";
        if (result.budgetStopped) return "BUDGET_STOPPED";
        if (result.terminal.type != AiEvent.Type.COMPLETED || result.terminal.partial) {
            return "PROVIDER_" + result.terminal.type;
        }
        try {
            WeeklyReportValidator.completeModelReport(result.text, source);
            return null;
        } catch (IllegalArgumentException invalid) {
            return "INVALID_REPORT";
        }
    }

    private boolean deliver(long op,WeeklySource source){
        if(closed||generation!=op)return false;
        try{return current.matches(source)&&gateway.canDeliver(source.query.channelId,source.query.revision);}catch(RuntimeException absent){return false;}
    }
    public synchronized void cancel(){generation++;AiGateway.Submission previous=active;active=null;if(previous!=null)previous.cancel();}
    public synchronized void close(){closed=true;cancel();}
}
