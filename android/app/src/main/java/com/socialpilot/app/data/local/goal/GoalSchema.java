package com.socialpilot.app.data.local.goal;

import androidx.sqlite.db.SupportSQLiteDatabase;

/** Room names UNIQUE indexes explicitly and cannot express the canonical raw-reference CHECK. */
public final class GoalSchema {
    private GoalSchema() {}

    public static void installRoomMetadata(SupportSQLiteDatabase db) {
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_goal_baseline_refs_goalId_revision_leafId "
                + "ON goal_baseline_refs(goalId,revision,leafId)");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_goal_cache_refs_goalId_revision_queryKey_sourceSetHash_role_leafId "
                + "ON goal_cache_refs(goalId,revision,queryKey,sourceSetHash,role,leafId)");
        String complete="(NEW.snapshotId IS NULL AND NEW.definitionId IS NULL AND NEW.periodKey IS NULL) OR "
                + "(NEW.snapshotId IS NOT NULL AND NEW.definitionId IS NOT NULL AND NEW.periodKey IS NOT NULL)";
        for(String table:new String[]{"goal_baseline_refs","goal_cache_refs"})
            for(String event:new String[]{"INSERT","UPDATE"})
                db.execSQL("CREATE TRIGGER IF NOT EXISTS guard_"+table+"_"+event+" BEFORE "+event+" ON "+table
                        +" WHEN NOT ("+complete+") BEGIN SELECT RAISE(ABORT,'Partial goal raw reference'); END");
    }
}
