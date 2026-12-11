package com.socialpilot.app.data.local.analytics;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/** Durable frozen executions registered in production AppDatabase v8. */
@Entity(tableName = "analytics_projection_executions", indices = @Index("queryKey"))
public class ProjectionExecution {
    @PrimaryKey @NonNull public String commitId = "";
    @NonNull public String queryKey = "";
    @NonNull public String payload = "";
}
