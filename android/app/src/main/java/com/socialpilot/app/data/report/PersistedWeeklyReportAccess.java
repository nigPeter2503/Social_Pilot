package com.socialpilot.app.data.report;
import com.socialpilot.app.domain.report.*;
import com.socialpilot.app.data.local.report.SqlReportStore;
import java.util.Objects;
public final class PersistedWeeklyReportAccess implements WeeklyReportAccess {
    public interface Producer extends WeeklyReportBackend.Sources, WeeklyReportService.Current {
        long reportRevision(WeeklySource source);
        long generation(WeeklySource source);
        String scope(WeeklyReportController.Selection selection);
    }
    private final Producer producer;private final SqlReportStore store;
    public PersistedWeeklyReportAccess(Producer producer,SqlReportStore store){this.producer=Objects.requireNonNull(producer);this.store=Objects.requireNonNull(store);}
    public WeeklySource load(WeeklyReportController.Selection selection){return producer.load(selection);}
    public boolean matches(WeeklySource source){return producer.matches(source);}
    public SqlReportStore.Ticket admit(WeeklySource source){return producer.matches(source)?store.admit(source,producer.reportRevision(source),producer.generation(source)):null;}
    public boolean complete(SqlReportStore.Ticket ticket,WeeklyReportEnvelope report){return producer.matches(report.source)&&store.complete(ticket,report);}
    public void cancel(SqlReportStore.Ticket ticket){store.cancel(ticket);}
    public History history(WeeklyReportController.Selection selection){String scope=producer.scope(selection);return scope==null?new History(false,java.util.Collections.emptyList()):new History(true,store.history(scope,selection.revision()));}
}
