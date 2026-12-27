package com.socialpilot.app.data.repository.analytics;

import static com.socialpilot.app.data.repository.analytics.AnalyticsFixture.*;
import static org.junit.Assert.*;
import com.google.gson.*;
import com.socialpilot.app.domain.analytics.AnalyticsSource.*;
import com.socialpilot.app.domain.contract.analytics.*;
import com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.*;
import com.socialpilot.app.domain.contract.analytics.DashboardData.*;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;

/** Existing fixture builder -> real projector, with hand-computed consumer expectations. */
public class ConsumerQuerySamplesTest {
    private final Path root = Paths.get("../../docs/evidence/sp-046/handoff-2026-12-17");
    private final Gson gson = new GsonBuilder().serializeNulls().setPrettyPrinting().create();
    private String text(JsonObject o,String k) { return o.has(k)&&!o.get(k).isJsonNull()?o.get(k).getAsString():null; }
    private JsonElement read(String file) throws Exception { return JsonParser.parseString(new String(Files.readAllBytes(root.resolve(file)),StandardCharsets.UTF_8)); }
    @Test public void querySamplesRetainArithmeticNullsScopeAndOriginalSourceRefs() throws Exception {
        JsonObject responses = new JsonObject();
        for(JsonElement item:read("query-inputs-oracle.json").getAsJsonObject().getAsJsonArray("cases")) {
            JsonObject row=item.getAsJsonObject(),q=row.getAsJsonObject("query"),expected=row.getAsJsonObject("expected");
            String id=text(row,"id"); List<PostMetadata> posts=new ArrayList<>(); List<Sample> raw=new ArrayList<>();
            for(JsonElement value:row.getAsJsonArray("posts")) {
                JsonObject p=value.getAsJsonObject();String postId=text(p,"id");
                posts.add(post(postId,p.has("publishedOffset")?START+p.get("publishedOffset").getAsLong():null,text(p,"topic"),text(p,"format")));
                if(!p.has("omitBefore"))raw.addAll(counters(postId,START,0,0,0,0));
                JsonArray a=p.getAsJsonArray("after");raw.addAll(counters(postId,END,a.get(0).getAsLong(),a.get(1).getAsLong(),a.get(2).getAsLong(),a.get(3).getAsLong()));
            }
            List<Channel> channels=List.of();
            if(id.equals("chart-gap")||id.equals("permission")) {
                channels=List.of(new Channel(SCOPE,"SYNTHETIC",FOLLOWER.id()));
                if(id.equals("chart-gap")) {raw.add(sample(FOLLOWER,SCOPE.channelId(),START+15*60000,100L));raw.add(sample(FOLLOWER,SCOPE.channelId(),END,95L));}
                else { Sample missing=sample(FOLLOWER,SCOPE.channelId(),END,null);raw.add(new Sample(FOLLOWER,Subject.CHANNEL,null,MissingReason.PERMISSION_REQUIRED,missing.provenance(),missing.alignmentId())); }
            }
            List<String> cohort=new ArrayList<>();for(JsonElement c:q.getAsJsonArray("cohort"))cohort.add(c.getAsString());
            DashboardQuery query=new DashboardQuery(List.of(SCOPE),text(q,"definition"),START,END,text(q,"zone"),new Cohort(cohort),Grouping.valueOf(text(q,"grouping")),10);
            Batch batch=new Batch(true,EvidenceSource.MO_PHONG,DEFINITIONS,channels,posts,raw,
                    new Attempt("synthetic-attempt-"+id,END+7,END+7,SyncState.IDLE,false,List.of()));
            DashboardData d=new AnalyticsProjector(STALE_POLICY).project(query,batch,EvidenceSource.MO_PHONG,END+10);
            if(expected.has("weekly"))assertEquals(id,expected.get("weekly").getAsLong(),d.weeklyEngagement().get(0).metric().value().longValue());
            if(expected.has("weeklyReason"))assertEquals(text(expected,"weeklyReason"),d.weeklyEngagement().get(0).metric().reason().name());
            if(expected.has("contentState"))assertEquals(text(expected,"contentState"),d.contentState().name());
            if(expected.has("groupKeys"))assertEquals(expected.get("groupKeys"),gson.toJsonTree(d.groupedMetrics().stream().map(GroupedMetric::groupKey).toArray()));
            if(expected.has("groupValues")) {
                JsonArray a=expected.getAsJsonArray("groupValues");assertEquals(id,a.size(),d.groupedMetrics().size());
                for(int i=0;i<a.size();i++) { Number v=d.groupedMetrics().get(i).metric().value();if(a.get(i).isJsonNull())assertNull(id,v);else assertEquals(id,a.get(i).getAsDouble(),v.doubleValue(),0); }
            }
            if(expected.has("postReason"))assertEquals(text(expected,"postReason"),d.topPostExclusions().get(0).reason().name());
            if(expected.has("groupReason"))assertEquals(text(expected,"groupReason"),d.groupedMetrics().get(0).metric().reason().name());
            if(expected.has("top"))assertEquals(expected.get("top"),gson.toJsonTree(d.topPosts().stream().map(t->t.post().postId()).toArray()));
            if(expected.has("follower")) {MetricReading f=d.channelCards().get(0).follower();if(expected.get("follower").isJsonNull())assertNull(f.value());else assertEquals(expected.get("follower").getAsLong(),f.value().longValue());if(expected.has("followerReason"))assertEquals(text(expected,"followerReason"),f.missingReason().name());}
            if(expected.has("growthCount")) {assertEquals(expected.get("growthCount").getAsInt(),d.growthPoints().size());GrowthPoint gap=d.growthPoints().get(1);assertTrue(gap.isGap());assertNull(gap.reading().value());assertTrue(gap.reading().sourceSnapshotIds().isEmpty());}
            JsonObject packet=new JsonObject();packet.add("query",gson.toJsonTree(query));packet.add("input",gson.toJsonTree(batch));packet.add("expectedDto",gson.toJsonTree(d));responses.add(id,packet);
        }
        Files.write(Paths.get("build/sp046-query-responses.json"),(gson.toJson(responses)+"\n").getBytes(StandardCharsets.UTF_8));
        if(!"1".equals(System.getenv("SP_HANDOFF_EXPORT")))assertEquals(read("query-responses.json"),responses);
    }
}
