package com.socialpilot.app.data.local.analytics;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/** Frozen materialized projection and input manifest. Registration needs the shared schema slot. */
@Entity(tableName = "analytics_projection_commits", indices = {
        @Index(value = "commitId", unique = true), @Index(value = {"queryKey", "sequence"})})
public final class ProjectionCommit {
    @PrimaryKey(autoGenerate = true) public long sequence;
    @NonNull public String commitId = "";
    @NonNull public String queryKey = "";
    @NonNull public String payload = "";
}
