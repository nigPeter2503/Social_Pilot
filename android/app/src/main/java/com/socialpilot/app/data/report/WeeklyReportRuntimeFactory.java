package com.socialpilot.app.data.report;

import androidx.sqlite.db.SupportSQLiteDatabase;
import com.socialpilot.app.data.local.feature.FeatureSql;
import com.socialpilot.app.data.local.report.SqlReportStore;
import com.socialpilot.app.domain.report.*;

/** Conditional release seam; no dataset, provider rights, IDs, periods or AI permit fallback. */
public final class WeeklyReportRuntimeFactory {
    private WeeklyReportRuntimeFactory() {}
    public record Inputs(PersistedWeeklyReportAccess.Producer producer,FeatureSql.Guard guard,SqlReportStore.References references) {}
    public static WeeklyReportAccess bind(SupportSQLiteDatabase db,Inputs in){
        if(db==null||in==null||in.producer()==null||in.guard()==null||in.references()==null||db.getVersion()<14)
            return WeeklyReportAccess.unavailable();
        try(var rows=db.query("SELECT reportId FROM report_revisions LIMIT 0")){rows.getCount();}
        catch(RuntimeException missing){return WeeklyReportAccess.unavailable();}
        var delegate=in.producer();
        var typed=new PersistedWeeklyReportAccess.Producer(){
            public WeeklySource load(WeeklyReportController.Selection selection){
                var source=delegate.load(selection);return matches(source)?source:null;
            }
            public boolean matches(WeeklySource source){
                try{WeeklyReportEnvelope.requireTyped(source);return delegate.matches(source);}
                catch(IllegalArgumentException missing){return false;}
            }
            public long reportRevision(WeeklySource source){return delegate.reportRevision(source);}
            public long generation(WeeklySource source){return delegate.generation(source);}
            public String scope(WeeklyReportController.Selection selection){return delegate.scope(selection);}
        };
        return new PersistedWeeklyReportAccess(typed,new SqlReportStore(db,in.guard(),in.references()));
    }
}
