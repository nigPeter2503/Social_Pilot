package com.socialpilot.app.data.report;
import com.socialpilot.app.domain.report.*;
import java.util.*;

/** Binding seam for the released observed producer and durable report history. */
public interface WeeklyReportAccess extends WeeklyReportBackend.Sources, WeeklyReportService.Current {
    record History(boolean available,List<WeeklyReportEnvelope> reports) {
        public History { reports=Collections.unmodifiableList(new ArrayList<>(reports)); }
    }
    com.socialpilot.app.data.local.report.SqlReportStore.Ticket admit(WeeklySource source);
    boolean complete(com.socialpilot.app.data.local.report.SqlReportStore.Ticket ticket,WeeklyReportEnvelope report);
    void cancel(com.socialpilot.app.data.local.report.SqlReportStore.Ticket ticket);
    History history(WeeklyReportController.Selection selection);
    static WeeklyReportAccess unavailable(){return new WeeklyReportAccess(){
        public WeeklySource load(WeeklyReportController.Selection selection){return null;}
        public boolean matches(WeeklySource source){return false;}
        public com.socialpilot.app.data.local.report.SqlReportStore.Ticket admit(WeeklySource source){return null;}
        public boolean complete(com.socialpilot.app.data.local.report.SqlReportStore.Ticket ticket,WeeklyReportEnvelope report){return false;}
        public void cancel(com.socialpilot.app.data.local.report.SqlReportStore.Ticket ticket){}
        public History history(WeeklyReportController.Selection selection){return new History(false,Collections.emptyList());}
    };}
}
