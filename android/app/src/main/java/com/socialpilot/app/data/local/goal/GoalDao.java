package com.socialpilot.app.data.local.goal;

import androidx.room.Dao;
import androidx.room.Query;
import java.util.List;

/** Storage reads only. Consumer authority checks stay in GoalFormAccess/SqlGoalStore. */
@Dao
public interface GoalDao {
    @Query("SELECT * FROM goal_heads WHERE scope=:scope AND connectionRevision=:connectionRevision ORDER BY goalId")
    List<GoalTables.Head> heads(String scope,long connectionRevision);

    @Query("SELECT * FROM goal_revisions WHERE goalId=:goalId AND revision=:revision")
    GoalTables.Revision revision(String goalId,long revision);
}
