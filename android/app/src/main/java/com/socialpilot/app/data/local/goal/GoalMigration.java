package com.socialpilot.app.data.local.goal;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/** Prepared only. Register/export/validate after reply v12 has merged, never before. */
public final class GoalMigration {
    private GoalMigration() {}
    public static final Migration MIGRATION_12_13=new Migration(12,13){
        @Override public void migrate(@NonNull SupportSQLiteDatabase db){for(String sql:SqlGoalStore.SCHEMA)db.execSQL(sql);}
    };
}
