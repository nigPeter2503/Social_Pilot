package com.socialpilot.app.data.local.analytics;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

@Dao
public interface ProjectionQueries {
    @Query("SELECT * FROM analytics_projection_commits WHERE queryKey = :key ORDER BY sequence DESC LIMIT 1")
    ProjectionCommit latest(String key);
    @Query("SELECT * FROM analytics_projection_commits WHERE commitId = :id")
    ProjectionCommit byId(String id);
    @Insert long insert(ProjectionCommit row);
}
