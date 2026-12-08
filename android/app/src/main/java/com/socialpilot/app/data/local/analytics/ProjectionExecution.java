package com.socialpilot.app.data.local.analytics;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/** Candidate schema only, pending the main-v7 gate and SP-046's 7->8 registration. */
@Entity(tableName = "analytics_projection_executions", indices = @Index("queryKey"))
public class ProjectionExecution {
    @PrimaryKey @NonNull public String commitId = "";
    @NonNull public String queryKey = "";
    @NonNull public String payload = "";
}
