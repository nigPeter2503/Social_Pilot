package com.socialpilot.app.domain.report;
import static org.junit.Assert.*;
import com.google.gson.*;
import java.math.BigDecimal;
import java.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

public class WeeklyReportTest {
    @Test public void compactModelOutputReceivesAllFrozenClaimsWithoutEchoingThem() {
        WeeklySource source=fixture("vi",false);
        JsonObject complete=JsonParser.parseString(output(source)).getAsJsonObject();
        JsonElement expected=complete.remove("claims");
        for(String section:List.of("interpretations","actions")) {
            JsonArray one=new JsonArray();one.add(complete.getAsJsonArray(section).get(0));complete.add(section,one);
        }
        String compact=complete.toString();
        String normalized=WeeklyReportValidator.completeModelReport(compact,source);
        WeeklyReportValidator.validate(normalized,source);
        assertEquals(expected,JsonParser.parseString(normalized).getAsJsonObject().get("claims"));
        assertFalse(WeeklyReportValidator.prompt(source).contains("Every frozen row must occur once"));
        complete.addProperty("sourceKey","wrong");
        assertThrows(IllegalArgumentException.class,()->WeeklyReportValidator.completeModelReport(complete.toString(),source));
        assertThrows(IllegalArgumentException.class,()->WeeklyReportValidator.completeModelReport(compact.replace("\"language\":", "\"language\":\"en\",\"language\":"),source));
    }
    public static final long MONDAY=1796576400000L; // 2026-12-07T00:00:00+07:00
    public static WeeklySource.Query query(String language,String request){return new WeeklySource.Query("report",request,"scope-a","a",1,language,MONDAY,"Asia/Ho_Chi_Minh");}
    public static WeeklySource.Metric delta(String id){return new WeeklySource.Metric(id,id+"-definition","v1","COUNT",WeeklySource.Kind.DELTA,null,null);}
    public static WeeklySource.Sample sample(WeeklySource.Query q,WeeklySource.Metric metric,String id,String value,long at,long start,long end,boolean full){
        return new WeeklySource.Sample(id,q.scope,q.revision,metric,value==null?null:new BigDecimal(value),at,start,end,q.end,"collection-"+id,false,full);
    }
    public static WeeklySource fixture(String language,boolean sparse){
        WeeklySource.Query q=query(language,"request-"+language);WeeklySource.Metric a=delta("engagement"),b=delta("followers-window");
        WeeklySource.Metric rate=new WeeklySource.Metric("rate","fixture-aligned-ratio","v1","PERCENT",WeeklySource.Kind.RATE,a.id,b.id);
        return WeeklySource.freeze(q,Arrays.asList(a,b,rate),Arrays.asList(
            sample(q,a,"a1","10",q.start+1000,q.start,q.start+1000,!sparse),
            sample(q,a,"a2","20",q.end-1,q.start+1000,q.end,!sparse),
            sample(q,b,"b1",sparse?null:"60",q.end-1,q.start,q.end,!sparse)));
    }
    public static String output(WeeklySource source){
        JsonObject root=new JsonObject();root.addProperty("sourceKey",source.key());root.addProperty("language",source.query.language);JsonArray claims=new JsonArray();
        for(Map.Entry<String,WeeklySource.Row> item:source.rows.entrySet()){WeeklySource.Row row=item.getValue();JsonObject c=new JsonObject();
            c.addProperty("rowId",item.getKey());if(row.value==null)c.add("value",JsonNull.INSTANCE);else c.addProperty("value",row.value);
            c.addProperty("reason",row.reason);c.addProperty("definition",row.metric.definition);c.addProperty("version",row.metric.version);c.addProperty("unit",row.metric.unit);
            c.addProperty("start",row.actualStart);c.addProperty("end",row.actualEnd);c.addProperty("zone",source.query.zone);JsonArray refs=new JsonArray();for(String id:row.sourceIds)refs.add(id);c.add("sourceIds",refs);claims.add(c);
        }root.add("claims",claims);
        JsonArray interpretations=new JsonArray(),actions=new JsonArray(),hypotheses=new JsonArray();
        for(Map.Entry<String,WeeklySource.Row> item:source.rows.entrySet()){
            JsonObject observation=new JsonObject();observation.addProperty("code",item.getValue().value==null?"INSUFFICIENT_DATA":"OBSERVATION");observation.addProperty("rowId",item.getKey());interpretations.add(observation);
            JsonObject action=new JsonObject();action.addProperty("code",item.getValue().reason.equals("NONE")?"REVIEW_CONTENT":"COLLECT_MORE");action.addProperty("rowId",item.getKey());actions.add(action);
        }
        root.add("interpretations",interpretations);root.add("hypotheses",hypotheses);root.add("actions",actions);return root.toString();
    }
    private void invalid(JsonObject output,WeeklySource source){try{WeeklyReportValidator.validate(output.toString(),source);fail(output.toString());}catch(IllegalArgumentException expected){}}
    @Test public void completeSparseAndEmptyHaveIndependentArithmeticAndNullOracle() throws Exception {
        WeeklySource full=fixture("vi",false),sparse=fixture("en",true);
        assertEquals(0,new BigDecimal("30").compareTo(full.rows.get("engagement").value));
        assertEquals(0,new BigDecimal("50").compareTo(full.rows.get("rate").value));
        assertEquals("NONE",full.rows.get("engagement").reason);assertEquals("PARTIAL",sparse.rows.get("engagement").reason);
        assertNull(sparse.rows.get("rate").value);assertEquals("MISSING_DENOMINATOR_OR_NUMERATOR",sparse.rows.get("rate").reason);
        WeeklySource empty=WeeklySource.freeze(query("en","empty"),Collections.singletonList(delta("a")),Collections.emptyList());
        assertNull(empty.rows.get("a").value);assertEquals("MISSING",empty.rows.get("a").reason);
        JsonArray fixtures=new JsonArray();for(WeeklySource s:Arrays.asList(full,sparse,empty)){String report=output(s);WeeklyReportValidator.validate(report,s);JsonObject packet=new JsonObject();packet.add("source",new Gson().toJsonTree(s));packet.add("output",JsonParser.parseString(report));packet.addProperty("validation","PASS");fixtures.add(packet);}
        Files.write(Paths.get("build/sp050-fixture-results.json"),new GsonBuilder().setPrettyPrinting().create().toJson(fixtures).getBytes(StandardCharsets.UTF_8));
    }
    @Test public void sourceSelectorDropsWrongScopeRevisionDefinitionAndOutsideWindow() {
        WeeklySource.Query q=query("vi","selection");WeeklySource.Metric m=delta("engagement"),wrong=new WeeklySource.Metric(m.id,"other","v1","COUNT",WeeklySource.Kind.DELTA,null,null);
        WeeklySource.Query b=new WeeklySource.Query("report","b","scope-b","b",2,"vi",q.start,q.zone);
        List<WeeklySource.Sample> samples=Arrays.asList(sample(q,m,"valid","0",q.end-1,q.start,q.end,true),
            sample(q,m,"at-end","999",q.end,q.start,q.end,true),sample(q,m,"before","999",q.start-1,q.start,q.end,true),
            sample(b,m,"other-scope","999",q.end-1,q.start,q.end,true),sample(q,wrong,"wrong-definition","999",q.end-1,q.start,q.end,true));
        WeeklySource frozen=WeeklySource.freeze(q,Collections.singletonList(m),samples);assertEquals(4,frozen.excluded.size());assertEquals(BigDecimal.ZERO,frozen.rows.get(m.id).value);
        assertEquals(Collections.singletonList("valid"),frozen.rows.get(m.id).sourceIds);
    }
    @Test public void zeroDenominatorConflictsOverlapsAndLifetimeLevelsNeverBecomeWeeklyTotals() {
        WeeklySource.Query q=query("vi","bounds");WeeklySource.Metric a=delta("a"),b=delta("b"),r=new WeeklySource.Metric("rate","ratio","v1","PERCENT",WeeklySource.Kind.RATE,"a","b");
        WeeklySource s=WeeklySource.freeze(q,Arrays.asList(a,b,r),Arrays.asList(sample(q,a,"a1","0",q.end-1,q.start,q.end,true),sample(q,b,"b1","0",q.end-1,q.start,q.end,true)));
        assertEquals(BigDecimal.ZERO,s.rows.get("a").value);assertNull(s.rows.get("rate").value);assertEquals("ZERO_DENOMINATOR",s.rows.get("rate").reason);WeeklyReportValidator.validate(output(s),s);
        WeeklySource zeroInterval=WeeklySource.freeze(q,Collections.singletonList(a),Collections.singletonList(sample(q,a,"zero-span","999",q.start+1,q.start,q.start,true)));
        assertNull(zeroInterval.rows.get("a").value);assertEquals("INVALID_BOUNDS",zeroInterval.excluded.get(0).reason);
        WeeklySource.Sample duplicate=sample(q,a,"same","1",q.end-1,q.start,q.end,true);s=WeeklySource.freeze(q,Collections.singletonList(a),Arrays.asList(duplicate,duplicate));assertNull(s.rows.get("a").value);assertEquals("CONFLICT",s.rows.get("a").reason);
        WeeklySource.Metric level=new WeeklySource.Metric("lifetime","lifetime-definition","v1","COUNT",WeeklySource.Kind.LEVEL,null,null);
        s=WeeklySource.freeze(q,Collections.singletonList(level),Arrays.asList(sample(q,level,"l1","100",q.start+1,q.start,q.start+1,true),sample(q,level,"l2","110",q.end-1,q.start,q.end-1,true)));
        assertEquals(new BigDecimal("110"),s.rows.get("lifetime").value);assertNotEquals(new BigDecimal("210"),s.rows.get("lifetime").value);
    }
    @Test public void validatorRejectsInventedNumbersRefsDefinitionUnitPeriodZoneAndCausality() {
        WeeklySource source=fixture("vi",false);
        for(String field:Arrays.asList("value","sourceIds","definition","version","unit","start","end","zone","reason")){
            JsonObject report=JsonParser.parseString(output(source)).getAsJsonObject(),claim=report.getAsJsonArray("claims").get(0).getAsJsonObject();
            if(field.equals("value")||field.equals("start")||field.equals("end"))claim.addProperty(field,999);
            else if(field.equals("sourceIds")){JsonArray a=new JsonArray();a.add("unknown");claim.add(field,a);}else claim.addProperty(field,"wrong");invalid(report,source);
        }
        JsonObject report=JsonParser.parseString(output(source)).getAsJsonObject();report.addProperty("causalClaim","Campaign caused growth of 50%");invalid(report,source);
        report=JsonParser.parseString(output(source)).getAsJsonObject();report.addProperty("language","en");invalid(report,source);
        report=JsonParser.parseString(output(source)).getAsJsonObject();report.getAsJsonArray("claims").remove(0);invalid(report,source);
        WeeklySource sparse=fixture("en",true);report=JsonParser.parseString(output(sparse)).getAsJsonObject();report.getAsJsonArray("claims").get(2).getAsJsonObject().addProperty("value",0);invalid(report,sparse);
    }
    @Test public void weekUsesPinnedIanaZoneAndLanguageFrozenSourceIsImmutable() {
        WeeklySource.Query q=query("en","week");assertEquals(604800000L,q.end-q.start);
        try{new WeeklySource.Query("r","q","s","a",1,"en",q.start+1,q.zone);fail();}catch(IllegalArgumentException expected){}
        WeeklySource source=fixture("en",false);try{source.rows.clear();fail();}catch(UnsupportedOperationException expected){}
        assertNotEquals(source.key(),fixture("vi",false).key());
    }

    private final WeeklySource.Query week = query("vi", "collision");
    private final WeeklySource.Metric m = delta("m");
    private final WeeklySource.Metric z = new WeeklySource.Metric("z", "level", "v1", "COUNT",
            WeeklySource.Kind.LEVEL, null, null);
    private final WeeklySource.Metric ratio = new WeeklySource.Metric("r", "ratio", "v1", "PERCENT",
            WeeklySource.Kind.RATE, "m", "z");

    private WeeklySource.Sample source(WeeklySource.Metric metric, String id, String value) {
        return sample(week, metric, id, value, week.end - 1, week.start, week.end, true);
    }

    private WeeklySource freeze(WeeklySource.Sample... samples) {
        return WeeklySource.freeze(week, Arrays.asList(m, z, ratio), Arrays.asList(samples));
    }

    private void conflicts(WeeklySource table, String... metrics) {
        for (String id : metrics) {
            WeeklySource.Row row = table.rows.get(id);
            assertEquals(id + " value=" + row.value, "CONFLICT", row.reason);
            assertNull(row.value);
            assertFalse(row.sourceIds.contains("one"));
        }
    }

    @Test public void deltaFirstDoesNotWin() {
        conflicts(freeze(source(m, "one", "5"), source(z, "one", "42")), "m", "z", "r");
    }

    @Test public void levelFirstDoesNotWin() {
        conflicts(freeze(source(z, "one", "42"), source(m, "one", "5")), "z", "m", "r");
    }

    @Test public void collisionsAreExcludedFromBothSidesAndCannotBeCited() {
        WeeklySource.Sample a = source(m, "one", "5"), b = source(z, "one", "42");
        WeeklySource table = freeze(a, b);
        assertEquals(table.key(), freeze(b, a).key());
        assertTrue(table.included.isEmpty());
        assertEquals(2, table.excluded.size());
        for (WeeklySource.Exclusion e : table.excluded) assertEquals("DUPLICATE_SOURCE", e.reason);
        WeeklyReportValidator.validate(output(table), table);
        JsonObject report = JsonParser.parseString(output(table)).getAsJsonObject();
        JsonObject claim = report.getAsJsonArray("claims").get(0).getAsJsonObject();
        claim.getAsJsonArray("sourceIds").add("one");
        invalid(report, table);
        claim.add("sourceIds", new JsonArray());
        claim.addProperty("value", 5);
        invalid(report, table);
    }

    @Test public void repeatedValueOrMetadataInvalidatesDependentRates() {
        for (WeeklySource.Metric metric : Arrays.asList(m, z)) {
            WeeklySource.Sample a = source(metric, "one", "5");
            WeeklySource.Sample other = source(metric == m ? z : m, "good", "10");
            for (WeeklySource.Sample b : Arrays.asList(a, source(metric, "one", "6"),
                    sample(week, metric, "one", "5", week.end - 1, week.start, week.end, false))) {
                WeeklySource table = freeze(a, other, b);
                conflicts(table, metric.id, "r");
                assertEquals(Collections.singletonList(other), table.included);
                assertEquals(Collections.singletonList("good"), table.rows.get("r").sourceIds);
                assertEquals(table.key(), freeze(b, a, other).key());
            }
        }
    }

    @Test public void sourcePermutationPreservesKeyExclusionsAndCitations() {
        WeeklySource.Sample a = source(m, "a", "5"), b = source(z, "b", "42");
        WeeklySource.Sample c = source(delta("unknown"), "c", "5");
        WeeklySource.Sample d = sample(week, m, "d", "7", week.end, week.start, week.end, true);
        WeeklySource left = freeze(b, c, d, a), right = freeze(a, d, c, b);
        assertEquals(left.key(), right.key());
        assertEquals(output(left), output(right));
        assertThrows(UnsupportedOperationException.class, () -> left.excluded.clear());
        assertThrows(UnsupportedOperationException.class, () -> left.included.clear());
        assertThrows(UnsupportedOperationException.class, () -> left.rows.get("r").sourceIds.clear());
    }

    @Test public void springForwardWeekEndsAtLocalMondayMidnight() {
        Calendar start = Calendar.getInstance(TimeZone.getTimeZone("America/New_York"), Locale.ROOT);
        start.clear();
        start.set(2026, Calendar.MARCH, 2);
        WeeklySource.Query q = new WeeklySource.Query("report", "dst", "scope", "a", 1,
                "en", start.getTimeInMillis(), "America/New_York");
        assertEquals(167L * 3600000, q.end - q.start);
    }
}
