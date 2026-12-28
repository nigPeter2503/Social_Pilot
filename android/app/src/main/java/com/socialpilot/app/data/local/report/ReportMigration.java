package com.socialpilot.app.data.local.report;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/** Prepared only. Register/export/validate after Goal v13, with no business dependency on Goal. */
public final class ReportMigration {
    private ReportMigration() {}
    public static final Migration MIGRATION_13_14=new Migration(13,14){
        @Override public void migrate(@NonNull SupportSQLiteDatabase db){for(String sql:SqlReportStore.SCHEMA)db.execSQL(sql);}
    };
}
