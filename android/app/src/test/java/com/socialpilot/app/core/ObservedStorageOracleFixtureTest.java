package com.socialpilot.app.core;

import com.google.gson.*;
import com.socialpilot.app.core.Sp046ObservedPolicyProposal.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** Contract/preview arithmetic only. No collector/Room0.2 runtime is simulated. */
public class ObservedStorageOracleFixtureTest {
    private final Path root=Paths.get("../../docs/evidence/sp-046/handoff-2026-12-17");
    private final Gson gson=new GsonBuilder().serializeNulls().setPrettyPrinting().create();
    private JsonElement read(String file)throws Exception{return JsonParser.parseString(new String(Files.readAllBytes(root.resolve(file)),StandardCharsets.UTF_8));}
    @Test public void previewValuesMatchO04ThroughO07WhileStorageRemainsNotRun()throws Exception {
        JsonArray cases=read("observed-storage-oracle.json").getAsJsonObject().getAsJsonArray("cases");assertEquals(9,cases.size());
        JsonObject responses=new JsonObject();
        for(JsonElement item:cases){JsonObject row=item.getAsJsonObject();assertEquals("NOT_RUN",row.get("durableRuntime").getAsString());
            if(!row.has("previews"))continue;
            Scope scope=new Scope("synthetic-channel","synthetic-account",7,"v27.0","a".repeat(64));
            Context context=new Context(scope,"synthetic-local","synthetic-native");JsonObject attempts=new JsonObject();
            for(JsonElement element:row.getAsJsonArray("previews")){JsonObject p=element.getAsJsonObject();String attempt=p.get("id").getAsString();
                List<Observation> counters=new ArrayList<>();Observation follower=null;JsonArray times=p.getAsJsonArray("times"),counts=p.getAsJsonArray("counts");
                Kind[] kinds={Kind.REACTION,Kind.COMMENT_TOPLEVEL,Kind.SHARE,Kind.FOLLOWER};
                for(int i=0;i<4;i++){JsonElement count=i==3?p.get("follower"):counts.get(i);Long value=count.isJsonNull()?null:count.getAsLong();long at=times.get(i).getAsLong();
                    Observation o=new Observation(kinds[i],scope,i==3?scope.channelId():context.localPostId(),Sp046ObservedPolicyProposal.rawDefinition(kinds[i],scope.apiVersion()),value,value==null?"PROVIDER_OMITTED":null,at,at,"COLLECTION","MO_PHONG","synthetic-snapshot-"+attempt+"-"+kinds[i],"synthetic-collection-"+attempt,"synthetic/source");
                    if(i==3)follower=o;else counters.add(o);
                }
                var snapshot=Sp046ObservedConsumerDraft.preview(true,context,counters,follower).orElseThrow();JsonObject expected=p.getAsJsonObject("expected");
                assertEquals(expected.get("status").getAsString(),snapshot.status().name());
                for(String metric:List.of("engagement","rate")){Number actual=metric.equals("engagement")?snapshot.engagement().value():snapshot.rate().value();if(expected.get(metric).isJsonNull())assertNull(actual);else assertEquals(expected.get(metric).getAsDouble(),actual.doubleValue(),0);}
                assertEquals(expected.get("rateReason").isJsonNull()?null:expected.get("rateReason").getAsString(),snapshot.rate().nullReason()==null?null:snapshot.rate().nullReason().name());
                attempts.add(attempt,gson.toJsonTree(snapshot));
            }
            responses.add(row.get("id").getAsString(),attempts);
        }
        assertFalse(Sp046ObservedConsumerDraft.PRODUCTION_ENABLED);
        Files.write(Paths.get("build/sp046-observed-preview-responses.json"),(gson.toJson(responses)+"\n").getBytes(StandardCharsets.UTF_8));
        if(!"1".equals(System.getenv("SP_HANDOFF_EXPORT")))assertEquals(read("observed-preview-responses.json"),responses);
    }
}
