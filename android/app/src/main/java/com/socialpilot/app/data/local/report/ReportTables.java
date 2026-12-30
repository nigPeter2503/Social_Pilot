package com.socialpilot.app.data.local.report;

import androidx.annotation.NonNull;
import androidx.room.*;
import com.socialpilot.app.data.local.snapshot.SnapshotRows;

public final class ReportTables {
    private ReportTables() {}

    @Entity(tableName="report_revisions", primaryKeys={"reportId", "revision"},
            indices={@Index(value={"scope", "logicalRequestId"}, unique=true),
                    @Index(value={"channelId", "connectionRevision"})})
    public static class Revision {
        @NonNull public String reportId;
        public long revision;
        @NonNull public String scope;
        @NonNull public String channelId;
        public long connectionRevision;
        @NonNull public String logicalRequestId;
        @NonNull public String sourceHash;
        @NonNull public String manifestHash;
        public long generation;
        @NonNull public String state;
        @NonNull public String sourceJson;
        public String validatedJson;
        public String gatewayRequestId;
    }

    @Entity(tableName="report_sources", primaryKeys={"reportId", "revision", "ordinal"},
            indices={@Index(value={"reportId", "revision", "leafId"}, unique=true),
                    @Index(name="report_sources_raw", value={"snapshotId","definitionId","periodKey"})},
            foreignKeys={@ForeignKey(entity=Revision.class, parentColumns={"reportId", "revision"}, childColumns={"reportId", "revision"}, onDelete=ForeignKey.CASCADE),
                    @ForeignKey(entity=SnapshotRows.Sample.class, parentColumns={"snapshotId", "definitionId", "periodKey"}, childColumns={"snapshotId", "definitionId", "periodKey"})})
    public static class Source {
        @NonNull public String reportId;
        public long revision;
        public long ordinal;
        @NonNull public String leafId;
        @NonNull public String snapshotId;
        @NonNull public String definitionId;
        @NonNull public String periodKey;
        @NonNull public String payload;
    }

    @Entity(tableName="report_claims", primaryKeys={"reportId", "revision", "ordinal"},
            indices={@Index(value={"reportId", "revision", "rowId"}, unique=true)},
            foreignKeys={@ForeignKey(entity=Revision.class, parentColumns={"reportId", "revision"}, childColumns={"reportId", "revision"}, onDelete=ForeignKey.CASCADE)})
    public static class Claim {
        @NonNull public String reportId;
        public long revision;
        public long ordinal;
        @NonNull public String rowId;
        @NonNull public String payload;
    }

    @Entity(tableName="report_claim_sources", primaryKeys={"reportId", "revision", "claimOrdinal", "sourceOrdinal"},
            indices={@Index(value={"reportId", "revision", "sourceOrdinal"}, unique=false)},
            foreignKeys={@ForeignKey(entity=Claim.class, parentColumns={"reportId", "revision", "ordinal"}, childColumns={"reportId", "revision", "claimOrdinal"}, onDelete=ForeignKey.CASCADE),
                    @ForeignKey(entity=Source.class, parentColumns={"reportId", "revision", "ordinal"}, childColumns={"reportId", "revision", "sourceOrdinal"})})
    public static class Link {
        @NonNull public String reportId;
        public long revision;
        public long claimOrdinal;
        public long sourceOrdinal;
    }
}
