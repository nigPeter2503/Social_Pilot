package com.socialpilot.app.data.local.report;

import androidx.room.Dao;
import androidx.room.Query;

@Dao
public interface ReportDao {
    @Query("SELECT * FROM report_revisions WHERE scope=:scope AND connectionRevision=:revision ORDER BY reportId,revision")
    java.util.List<ReportTables.Revision> revisions(String scope, long revision);
}
