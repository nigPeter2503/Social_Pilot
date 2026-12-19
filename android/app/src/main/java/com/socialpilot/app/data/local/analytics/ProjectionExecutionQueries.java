package com.socialpilot.app.data.local.analytics;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

@Dao
public interface ProjectionExecutionQueries {
    @Query("SELECT * FROM analytics_projection_executions WHERE commitId = :id")
    ProjectionExecution byId(String id);
    @Insert void insert(ProjectionExecution row);
    @Query("DELETE FROM analytics_projection_executions WHERE commitId = :id")
    void delete(String id);
    @Query("SELECT * FROM analytics_projection_executions")
    java.util.List<ProjectionExecution> all();
}
