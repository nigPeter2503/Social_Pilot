package com.socialpilot.app.data.local.goal;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/** Canonical production12→13 migration; Room metadata supplements the unchanged store DDL. */
public final class GoalMigration {
    private GoalMigration() {}
    public static final Migration MIGRATION_12_13=new Migration(12,13){
        @Override public void migrate(@NonNull SupportSQLiteDatabase db){
            for(String sql:SqlGoalStore.SCHEMA)db.execSQL(sql);
            GoalSchema.installRoomMetadata(db);
        }
    };
}
