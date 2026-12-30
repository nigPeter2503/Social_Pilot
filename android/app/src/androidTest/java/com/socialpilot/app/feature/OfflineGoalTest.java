package com.socialpilot.app.feature;

import androidx.test.platform.app.InstrumentationRegistry;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.socialpilot.app.data.local.*;
import org.junit.Before;
import org.junit.After;
import com.socialpilot.app.data.local.goal.SqlGoalStore;
import com.socialpilot.app.data.repository.goal.*;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope;
import com.socialpilot.app.domain.contract.social.*;
import com.socialpilot.app.domain.goal.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class OfflineGoalTest implements PersistedGoalReader.Producer {
    static final long START = 1796576400000L, WEEK = 604800000L;
    static final String ZONE = "Asia/Ho_Chi_Minh", PAGE = "qa-page";
    final String name = "offline-" + UUID.randomUUID();
    AppDatabase room;
    SupportSQLiteDatabase db;
    boolean allowed = true;

    void connect() {
        if (room != null) room.close();
        room = AppDatabase.open(InstrumentationRegistry.getInstrumentation().getTargetContext(), name);
        db = room.getOpenHelper().getWritableDatabase();
        assertEquals(AppDatabase.VERSION, db.getVersion());
    }

    @Before public void seedPage() {
        connect();
        var page = new ChannelEntity();
        page.channelId = page.externalAccountId = PAGE;
        page.platform = "FACEBOOK";
        page.accountType = "PAGE";
        page.connectionRevision = 2;
        room.channels().save(page);
        db.execSQL("INSERT INTO metric_definitions VALUES('follower','{}')");
    }

    void seed(String id, long at, long count) {
        db.execSQL("INSERT INTO snapshots VALUES(?,?,2,'MO_PHONG','CHANNEL',?,?,'{}')",
                new Object[]{id, PAGE, PAGE, "collection-" + id});
        db.execSQL("INSERT INTO metric_samples VALUES(?,'follower','NONE',?,?)",
                new Object[]{id, at, Long.toString(count)});
    }

    @After public void cleanup() {
        if (room != null) room.close();
        InstrumentationRegistry.getInstrumentation().getTargetContext().deleteDatabase(name);
    }

    private final GoalReadEnvelope.Scope scope = new GoalReadEnvelope.Scope(PAGE,
            new ChannelScope(Platform.FACEBOOK, PAGE, 2), AccountType.PAGE, PAGE);
    private Runnable committed;
    private String broken;

    @Test public void prepareSaveObserveCommitReopenAndRevoke() {
        var form = bind();
        var selection = new GoalFormAccess.Selection(PAGE, 2, "first");
        assertNull(form.prepare(selection));
        seed("base", START, 100);
        assertNull(form.prepare(new GoalFormAccess.Selection(PAGE, 1, "first")));
        save(form, selection);
        var results = new ArrayList<GoalReadEnvelope.Result>();
        var subscription = form.observe("first", results::add);
        int before = results.size();
        room.runInTransaction(() -> {
            seed("next", START + 1000, 101);
            assertEquals(before, results.size());
        });
        committed.run();
        assertTrue(results.size() > before);
        assertEquals("100", results.get(results.size()-1).value().progressExact.rawProgressDecimal());
        subscription.cancel();
        connect();
        form = bind();
        save(form, new GoalFormAccess.Selection(PAGE, 2, "second"));
        broken = "second";
        var list = form.list(selection);
        assertEquals(1, list.unavailableCount());
        assertEquals("first", list.goals().get(0).goalId());
        assertEquals(101, list.goals().get(0).target().longValueExact());
        results.clear();
        subscription = form.observe("first", results::add);
        assertEquals("101", results.get(results.size()-1).value().progressExact.actualDecimal());
        allowed = false;
        committed.run();
        assertNull(results.get(results.size()-1).value());
        assertFalse(form.list(selection).available());
        assertNull(form.prepare(selection));
        subscription.cancel();
    }

    private void save(GoalFormAccess form, GoalFormAccess.Selection selection) {
        var prepared = form.prepare(selection);
        long baseline = prepared.baselines().get("base").value.longValueExact();
        var result = form.save(prepared, Long.toString(baseline), Long.toString(Math.addExact(baseline, 1)));
        assertEquals(GoalRevisionEditor.Status.SAVED, result.status());
    }

    private GoalFormAccess bind() {
        var inputs = new GoalRuntimeFactory.Inputs((s,r) -> allowed && PAGE.equals(s) && r == 2,
                (id,g) -> new SqlGoalStore.Reference(id,id,"follower","NONE"), this,
                () -> allowed ? new GoalProgressSubscription.Current(PAGE,2,START+2000) : null,
                callback -> { committed = callback; return () -> committed = null; }, Runnable::run, Runnable::run);
        return GoalFormAccess.bind(GoalRuntimeFactory.bind(db, inputs), selection -> {
            if (!allowed || !PAGE.equals(selection.channelId()) || selection.connectionRevision()!=2) return null;
            var g = new GoalDefinition(selection.goalId(),1,PAGE,2,"follower","v1","COUNT",
                    GoalDefinition.Kind.FOLLOWER_LEVEL,null,List.of("base"),null,START,START+WEEK,ZONE,List.of(),START);
            var sources = read(g);
            return sources == null ? null : new GoalFormAccess.Prepared(g,sources.baselines(),0);
        });
    }

    @Override public PersistedGoalReader.Sources read(GoalDefinition g) {
        if (!allowed || !PAGE.equals(g.scope) || g.connectionRevision != 2) return null;
        if (g.goalId.equals(broken)) throw new IllegalStateException("fixture read");
        var refs = new HashMap<String,GoalReadEnvelope.Source>();
        var observations = new ArrayList<GoalSample>();
        try (var rows = db.query("SELECT snapshotId,observedAt,m.payload,collectionId FROM metric_samples m " +
                "JOIN snapshots USING(snapshotId) WHERE channelId=? AND connectionRevision=2 AND source='MO_PHONG' " +
                "AND definitionId='follower' AND observedAt>=? AND observedAt<?", new Object[]{PAGE,g.start,g.end})) {
            while (rows.moveToNext()) {
                String id = rows.getString(0);
                long at = rows.getLong(1);
                var sample = new GoalSample(id,PAGE,2,"follower","v1","COUNT",g.kind,
                        new BigDecimal(rows.getString(2)),at,at,at,true,false,false,List.of());
                refs.put(id,new GoalReadEnvelope.Source(sample,scope,"MO_PHONG",id,rows.getString(3),"fixture",at));
                if (at > g.start) observations.add(sample);
            }
        }
        var base = refs.get("base");
        if (base == null || base.sample().at != g.start) return null;
        var metadata = new GoalReadEnvelope.Metadata(g.goalId,g.revision,"follower","v1","COUNT",scope);
        return new PersistedGoalReader.Sources(metadata,Map.of("base",base.sample()),observations,refs);
    }
}
