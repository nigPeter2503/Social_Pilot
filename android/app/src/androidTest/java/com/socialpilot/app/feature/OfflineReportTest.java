package com.socialpilot.app.feature;

import com.socialpilot.app.data.local.report.SqlReportStore;
import com.socialpilot.app.data.report.*;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope;
import com.socialpilot.app.domain.contract.social.*;
import com.socialpilot.app.domain.report.*;
import com.socialpilot.app.domain.report.WeeklyReportController.Selection;
import java.math.BigDecimal;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.socialpilot.app.data.local.feature.FeatureSql.number;

/** Instrumentation only. Frozen counts and local output never enter the live gateway. */
public class OfflineReportTest extends OfflinePageFixture implements PersistedWeeklyReportAccess.Producer {
    private final Selection p1 = new Selection(PAGE,2,START-WEEK,ZONE,"vi");
    private final Selection p2 = new Selection(PAGE,2,START,ZONE,"vi");
    private final Map<String,Boolean> coverage = Map.of("p1",true,"p2",false);

    @Test public void cleanupUsesReportOwnerEvenWhenEveryReadingWasExcluded() {
        var store = new SqlReportStore(db, (scope, revision) -> true,
                sample -> { throw new AssertionError("Excluded samples must not become raw refs"); });
        var excluded = excludedReport("excluded", PAGE, 2);
        assertTrue(excluded.included.isEmpty());
        assertEquals("OUTSIDE_WEEK", excluded.excluded.get(0).reason);
        store.admit(excluded, 1, 1);
        store.admit(excludedReport("new-revision", PAGE, 3), 1, 1);
        store.admit(excludedReport("other-channel", "other-page", 2), 1, 1);
        assertEquals(0, number(db, "SELECT COUNT(*) FROM report_sources"));

        room.runInTransaction(() -> SqlReportStore.deleteRetiredByRawChannel(db, PAGE, 2));

        assertEquals(0, number(db, "SELECT COUNT(*) FROM report_revisions WHERE reportId='excluded'"));
        assertEquals(2, number(db, "SELECT COUNT(*) FROM report_revisions"));
    }

    private WeeklySource excludedReport(String id, String channel, long revision) {
        String scopeKey = "owner/" + channel + "/" + revision;
        var query = new WeeklySource.Query(id, "request-" + id, scopeKey, channel, revision, "vi", START, ZONE);
        var scope = new WeeklyLeafIdentity.Scope(scopeKey, new ChannelScope(Platform.FACEBOOK, channel, revision),
                AccountType.PAGE, channel);
        var metric = new WeeklySource.Metric("followers", "follower", "v1", "COUNT", WeeklySource.Kind.LEVEL, null, null);
        var leaf = new WeeklyLeafIdentity("MO_PHONG", scope, "discarded", "collection", "CHANNEL", channel, channel,
                metric.definition, metric.version, metric.unit, metric.kind);
        long outside = START - 1;
        var reading = new WeeklySource.Reading(leaf, metric, BigDecimal.ONE, outside, outside, outside, outside, false, true);
        return WeeklySource.freeze(query, scope, List.of(metric), List.of(reading));
    }

    @Test public void separateWeeksRequireCurrentEvidenceAndRetireReferences() {
        var access = bind();
        assertNull(access.load(new Selection(PAGE,2,START+WEEK,ZONE,"vi")));
        assertNull(access.load(new Selection(PAGE,1,START,ZONE,"vi")));
        var missing = access.load(p2);
        assertNull(missing.rows.get("followers").value);
        assertEquals("MISSING",missing.rows.get("followers").reason);
        seed("p1", START-1, 100);
        seed("p2", START, 101);
        seed("outside", START+WEEK, 999);
        assertFalse(access.matches(missing));
        var first = access.load(p1);
        var second = access.load(p2);
        assertEquals(START,first.query.end);
        assertEquals(START+WEEK,second.query.end);
        assertEquals("NONE",first.rows.get("followers").reason);
        assertEquals("PARTIAL",second.rows.get("followers").reason);
        assertEquals(100,first.rows.get("followers").value.intValueExact());
        assertEquals(101,second.rows.get("followers").value.intValueExact());
        for (var source : List.of(first,second)) {
            assertEquals(1,source.included.size());
            var ticket = access.admit(source);
            assertTrue(ticket.newlyAdmitted());
            var output = ReportStoreDeviceTest.envelope(source);
            allowed = false;
            assertFalse(access.complete(ticket,output));
            assertFalse(access.history(p1).available());
            assertNull(access.load(p2));
            allowed = true;
            assertTrue(access.complete(ticket,output));
        }
        connect();
        var history = bind().history(p2).reports();
        assertEquals(2,history.size());
        var keys = new HashSet<String>();
        for (var report : history) keys.add(report.source.key());
        assertEquals(Set.of(first.key(),second.key()),keys);
        assertEquals(2,number(db,"SELECT COUNT(*) FROM report_sources JOIN metric_samples " +
                "USING(snapshotId,definitionId,periodKey) WHERE snapshotId IN ('p1','p2')"));
        room.runInTransaction(() -> SqlReportStore.deleteRetiredByRawChannel(db,PAGE,2));
        for (String table : List.of("report_sources","report_claims","report_revisions"))
            assertEquals(0,number(db,"SELECT COUNT(*) FROM " + table));
        assertEquals(3,number(db,"SELECT COUNT(*) FROM metric_samples"));
    }

    private WeeklyReportAccess bind() {
        return WeeklyReportRuntimeFactory.bind(db,new WeeklyReportRuntimeFactory.Inputs(this,
                (s,r) -> allowed && PAGE.equals(s) && r==2,
                sample -> new SqlReportStore.RawRef(sample.identity.snapshotId(),sample.definition,"NONE")));
    }

    public String scope(Selection s) { return allowed && (p1.equals(s) || p2.equals(s)) ? PAGE : null; }
    public long generation(WeeklySource s) { return 1; }
    public long reportRevision(WeeklySource s) { return 1; }
    public boolean matches(WeeklySource source) {
        if (!allowed || source == null) return false;
        var q = source.query;
        var fresh = load(new Selection(q.channelId,q.revision,q.start,q.zone,q.language));
        return fresh != null && fresh.key().equals(source.key());
    }

    public WeeklySource load(Selection s) {
        if (scope(s)==null) return null;
        var q = new WeeklySource.Query("offline-"+s.monday(),"read-"+s.monday(),PAGE,PAGE,2,"vi",s.monday(),ZONE);
        var typed = new WeeklyLeafIdentity.Scope(PAGE,new ChannelScope(Platform.FACEBOOK,PAGE,2),AccountType.PAGE,PAGE);
        var metric = new WeeklySource.Metric("followers","follower","v1","COUNT",WeeklySource.Kind.LEVEL,null,null);
        var readings = new ArrayList<WeeklySource.Reading>();
        try (var rows = db.query("SELECT snapshotId,collectionId,observedAt,m.payload FROM snapshots JOIN " +
                "metric_samples m USING(snapshotId) WHERE channelId=? AND connectionRevision=2 AND source='MO_PHONG' " +
                "AND definitionId='follower' AND periodKey='NONE' AND observedAt>=? AND observedAt<?",
                new Object[]{PAGE,q.start,q.end})) {
            while (rows.moveToNext()) {
                String id = rows.getString(0);
                long at = rows.getLong(2);
                var leaf = new WeeklyLeafIdentity("MO_PHONG",typed,id,rows.getString(1),"CHANNEL",PAGE,PAGE,
                        metric.definition,metric.version,metric.unit,metric.kind);
                readings.add(new WeeklySource.Reading(leaf,metric,new BigDecimal(rows.getString(3)),
                        at,at,at,at,false,Boolean.TRUE.equals(coverage.get(id))));
            }
        }
        return WeeklySource.freeze(q,typed,List.of(metric),readings);
    }
}
