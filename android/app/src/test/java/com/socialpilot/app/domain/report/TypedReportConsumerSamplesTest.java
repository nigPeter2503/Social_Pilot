package com.socialpilot.app.domain.report;

import com.google.gson.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** Typed synthetic leaves -> real freeze/validator. No provider or weekly data invented. */
public class TypedReportConsumerSamplesTest {
    private final Path root=Paths.get("../../docs/evidence/sp-050/handoff-2026-12-17");
    private final Gson gson=new GsonBuilder().serializeNulls().setPrettyPrinting().create();
    private JsonElement read(String name)throws Exception{return JsonParser.parseString(new String(Files.readAllBytes(root.resolve(name)),StandardCharsets.UTF_8));}
    private String text(JsonObject o,String name){return !o.has(name)||o.get(name).isJsonNull()?null:o.get(name).getAsString();}
    private WeeklySource.Metric metric(JsonObject m){return new WeeklySource.Metric(text(m,"id"),text(m,"definition"),text(m,"version"),text(m,"unit"),WeeklySource.Kind.valueOf(text(m,"kind")),text(m,"numerator"),text(m,"denominator"));}
    private WeeklySource freeze(JsonObject row){
        JsonObject q=row.getAsJsonObject("query");WeeklySource.Query query=new WeeklySource.Query(text(q,"reportId"),text(q,"requestId"),text(q,"scope"),text(q,"channelId"),q.get("revision").getAsLong(),text(q,"language"),q.get("start").getAsLong(),text(q,"zone"));
        WeeklyLeafIdentity.Scope scope=gson.fromJson(row.get("scope"),WeeklyLeafIdentity.Scope.class);
        List<WeeklySource.Metric> metrics=new ArrayList<>();for(JsonElement m:row.getAsJsonArray("metrics"))metrics.add(metric(m.getAsJsonObject()));
        List<WeeklySource.Reading> readings=new ArrayList<>();
        for(JsonElement item:row.getAsJsonArray("readings")){JsonObject r=item.getAsJsonObject();String value=text(r,"value");
            readings.add(new WeeklySource.Reading(gson.fromJson(r.get("identity"),WeeklyLeafIdentity.class),metric(r.getAsJsonObject("metric")),value==null?null:new BigDecimal(value),r.get("eventAt").getAsLong(),r.get("actualStart").getAsLong(),r.get("actualEnd").getAsLong(),r.get("collectedAt").getAsLong(),r.get("stale").getAsBoolean(),r.get("full").getAsBoolean()));
        }
        return WeeklySource.freeze(query,scope,metrics,readings);
    }
    @Test public void fullSparseStaleConflictAndMismatchUseActualTypedFreezeAndValidator()throws Exception{
        JsonObject responses=new JsonObject();Map<String,WeeklySource> sources=new HashMap<>();
        for(JsonElement item:read("typed-requests-oracle.json").getAsJsonObject().getAsJsonArray("cases")){
            JsonObject row=item.getAsJsonObject(),expected=row.getAsJsonObject("expected");String id=text(row,"id");JsonObject packet=new JsonObject();
            if(expected.has("rejectedBeforeFreeze")){assertThrows(IllegalArgumentException.class,()->freeze(row));packet.addProperty("rejectedBeforeFreeze",true);responses.add(id,packet);continue;}
            WeeklySource source=freeze(row);sources.put(id,source);
            for(String key:expected.keySet()){JsonObject e=expected.getAsJsonObject(key);WeeklySource.Row actual=source.rows.get(key);
                assertEquals(id+"/"+key,text(e,"reason"),actual.reason);
                if(e.get("value").isJsonNull())assertNull(actual.value);else assertEquals(0,new BigDecimal(text(e,"value")).compareTo(actual.value));
            }
            String output=WeeklyReportTest.output(source);WeeklyReportValidator.validate(output,source);
            Set<String> allowlist=new HashSet<>();for(WeeklySource.Sample s:source.included)allowlist.add(s.id);
            for(WeeklySource.Row r:source.rows.values())assertTrue(allowlist.containsAll(r.sourceIds));
            assertEquals(source.key(),freeze(row).key());
            packet.add("source",gson.toJsonTree(source));packet.add("validatedStructuredReport",JsonParser.parseString(output));
            packet.add("citationAllowlist",gson.toJsonTree(new TreeSet<>(allowlist)));packet.addProperty("sourceKey",source.key());
            packet.addProperty("realAi","NOT_RUN");responses.add(id,packet);
        }
        BigDecimal previous=sources.get("prior").rows.get("engagement").value,current=sources.get("full").rows.get("engagement").value;
        assertEquals(new BigDecimal("10"),current.subtract(previous));
        assertEquals(0,new BigDecimal("50").compareTo(current.subtract(previous).multiply(new BigDecimal("100")).divide(previous)));
        assertEquals(0,sources.get("full").rows.get("ratio").value.subtract(sources.get("prior").rows.get("ratio").value).signum());
        Files.write(Paths.get("build/sp050-typed-responses.json"),(gson.toJson(responses)+"\n").getBytes(StandardCharsets.UTF_8));
        if(!"1".equals(System.getenv("SP_HANDOFF_EXPORT")))assertEquals(read("typed-responses.json"),responses);
    }
}
