package com.socialpilot.app.data.local.report;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

public final class ReportMigration {
    private ReportMigration() {}
    public static final Migration MIGRATION_13_14=new Migration(13,14){
        @Override public void migrate(@NonNull SupportSQLiteDatabase db){for(String sql:SqlReportStore.SCHEMA)db.execSQL(sql);install(db);}
    };

    public static void install(SupportSQLiteDatabase db) {
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_report_revisions_scope_logicalRequestId ON report_revisions(scope,logicalRequestId)");
        db.execSQL("CREATE INDEX IF NOT EXISTS index_report_revisions_channelId_connectionRevision ON report_revisions(channelId,connectionRevision)");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_report_sources_reportId_revision_leafId ON report_sources(reportId,revision,leafId)");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_report_claims_reportId_revision_rowId ON report_claims(reportId,revision,rowId)");
        db.execSQL("CREATE INDEX IF NOT EXISTS index_report_claim_sources_reportId_revision_sourceOrdinal ON report_claim_sources(reportId,revision,sourceOrdinal)");
        for (String event : new String[]{"INSERT","UPDATE"})
            db.execSQL("CREATE TRIGGER IF NOT EXISTS report_state_" + event + " BEFORE " + event +
                    " ON report_revisions WHEN NEW.state NOT IN ('PENDING','COMPLETED','CANCELLED','RETIRED')" +
                    " BEGIN SELECT RAISE(ABORT,'Invalid report state'); END");
    }
}
