package com.socialpilot.app.data.local.goal;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import com.socialpilot.app.data.local.snapshot.SnapshotRows;

/** Room structure for SqlGoalStore's canonical tables; no second Goal write path. */
public final class GoalTables {
    private GoalTables() {}

    @Entity(tableName="goal_revisions",primaryKeys={"goalId","revision"})
    public static class Revision {
        @NonNull public String goalId="";
        public long revision;
        @NonNull public String scope="";
        public long connectionRevision;
        @NonNull public String payload="";
    }

    @Entity(tableName="goal_heads",primaryKeys="goalId",foreignKeys=@ForeignKey(
            entity=Revision.class,parentColumns={"goalId","revision"},childColumns={"goalId","revision"}))
    public static class Head {
        @NonNull public String goalId="";
        public long revision;
        @NonNull public String scope="";
        public long connectionRevision;
    }

    @Entity(tableName="goal_baseline_refs",primaryKeys={"goalId","revision","ordinal"},
            indices={@Index(value={"goalId","revision","leafId"},unique=true),
                    @Index(name="goal_baseline_raw",value={"snapshotId","definitionId","periodKey"})},
            foreignKeys={@ForeignKey(entity=Revision.class,parentColumns={"goalId","revision"},
                    childColumns={"goalId","revision"},onDelete=ForeignKey.CASCADE),
                    @ForeignKey(entity=SnapshotRows.Sample.class,parentColumns={"snapshotId","definitionId","periodKey"},
                            childColumns={"snapshotId","definitionId","periodKey"})})
    public static class BaselineRef {
        @NonNull public String goalId="";
        public long revision;
        public long ordinal;
        @NonNull public String leafId="";
        public String snapshotId;
        public String definitionId;
        public String periodKey;
    }

    @Entity(tableName="goal_cache",primaryKeys={"goalId","revision","queryKey","sourceSetHash"},
            foreignKeys=@ForeignKey(entity=Revision.class,parentColumns={"goalId","revision"},
                    childColumns={"goalId","revision"},onDelete=ForeignKey.CASCADE))
    public static class Cache {
        @NonNull public String goalId="";
        public long revision;
        @NonNull public String queryKey="";
        @NonNull public String sourceSetHash="";
        @NonNull public String payload="";
    }

    @Entity(tableName="goal_cache_refs",primaryKeys={"goalId","revision","queryKey","sourceSetHash","role","ordinal"},
            indices={@Index(value={"goalId","revision","queryKey","sourceSetHash","role","leafId"},unique=true),
                    @Index(name="goal_cache_raw",value={"snapshotId","definitionId","periodKey"})},
            foreignKeys={@ForeignKey(entity=Cache.class,parentColumns={"goalId","revision","queryKey","sourceSetHash"},
                    childColumns={"goalId","revision","queryKey","sourceSetHash"},onDelete=ForeignKey.CASCADE),
                    @ForeignKey(entity=SnapshotRows.Sample.class,parentColumns={"snapshotId","definitionId","periodKey"},
                            childColumns={"snapshotId","definitionId","periodKey"})})
    public static class CacheRef {
        @NonNull public String goalId="";
        public long revision;
        @NonNull public String queryKey="";
        @NonNull public String sourceSetHash="";
        @NonNull public String role="";
        public long ordinal;
        @NonNull public String leafId="";
        public String snapshotId;
        public String definitionId;
        public String periodKey;
    }
}
