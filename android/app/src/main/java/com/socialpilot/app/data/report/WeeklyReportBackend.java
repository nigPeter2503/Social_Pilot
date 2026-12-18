package com.socialpilot.app.data.report;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.local.report.SqlReportStore;
import com.socialpilot.app.domain.report.*;
import java.util.concurrent.Executor;

/** UI commands are serial; IO callbacks never hold the service lock while entering a database transaction. */
public final class WeeklyReportBackend implements WeeklyReportController.Backend {
    public interface Sources { WeeklySource load(WeeklyReportController.Selection selection); }
    private final WeeklyReportService service;
    private final WeeklyReportAccess sources;
    private final Executor io,ui;
    private volatile long generation,activeGeneration;
    private volatile SqlReportStore.Ticket active;
    public WeeklyReportBackend(AiGateway gateway,WeeklyReportAccess sources,Executor io,Executor ui){
        this.sources=sources;this.io=io;this.ui=ui;
        service=new WeeklyReportService(gateway,this::current);
    }
    private boolean current(WeeklySource source){var ticket=active;return ticket!=null&&activeGeneration==generation
        &&ticket.sourceHash().equals(source.key())&&sources.matches(source);}
    @Override public void generate(WeeklyReportController.Selection selection,WeeklyReportController.Completion callback){
        final long operation; synchronized(this){operation=++generation;}
        io.execute(()-> {
            try{
                if(operation!=generation)return;
                WeeklySource source=sources.load(selection);
                if(operation!=generation)return;
                if(source==null){deliver(operation,callback,null,"SOURCE_UNAVAILABLE");return;}
                var q=source.query;
                if(!q.channelId.equals(selection.channelId())||q.revision!=selection.revision()||q.start!=selection.monday()
                    ||!q.zone.equals(selection.zone())||!q.language.equals(selection.language())){deliver(operation,callback,null,"STALE_CONTEXT");return;}
                final SqlReportStore.Ticket ticket;
                synchronized(this){
                    if(operation!=generation)return;
                    ticket=sources.admit(source);
                    if(ticket==null){deliver(operation,callback,null,"STORAGE_UNAVAILABLE");return;}
                    if(!ticket.newlyAdmitted()){deliver(operation,callback,null,"REQUEST_ALREADY_EXISTS");return;}
                    active=ticket;activeGeneration=operation;
                }
                service.startEnveloped(source,result->io.execute(()->finish(operation,ticket,result,callback)));
            }catch(ReportAccessException unavailable){deliver(operation,callback,null,unavailable.code.name());
            }catch(RuntimeException unavailable){
                SqlReportStore.Ticket ticket=null;
                synchronized(this){if(operation==generation){ticket=active;active=null;}}
                if(ticket!=null)sources.cancel(ticket);
                deliver(operation,callback,null,"REPORT_UNAVAILABLE");
            }
        });
    }
    private void finish(long operation,SqlReportStore.Ticket ticket,WeeklyReportEnvelope report,WeeklyReportController.Completion callback){
        synchronized(this){
            if(operation!=generation||active!=ticket)return;
            try{
                if(report.error!=null||report.validatedJson==null){sources.cancel(ticket);active=null;deliver(operation,callback,null,report.error);return;}
                boolean saved=sources.complete(ticket,report);active=null;
                deliver(operation,callback,saved?report:null,saved?null:"STALE_CONTEXT");
            }catch(RuntimeException failed){
                active=null;
                try{sources.cancel(ticket);}catch(RuntimeException unavailable){/* Preserve storage-unavailable; no success or retry is inferred. */}
                deliver(operation,callback,null,"STORAGE_UNAVAILABLE");
            }
        }
    }
    private void deliver(long operation,WeeklyReportController.Completion callback,WeeklyReportEnvelope report,String error){ui.execute(()->{if(operation==generation)callback.finish(report,error);});}
    @Override public void cancel(){
        final SqlReportStore.Ticket ticket;
        synchronized(this){generation++;ticket=active;active=null;}
        service.cancel();
        if(ticket!=null)io.execute(()->sources.cancel(ticket));
    }
}
