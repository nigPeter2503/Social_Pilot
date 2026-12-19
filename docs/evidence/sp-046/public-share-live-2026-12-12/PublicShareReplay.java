import com.google.gson.*;
import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.analytics.*;
import com.socialpilot.app.domain.analytics.AnalyticsSource.*;
import com.socialpilot.app.domain.contract.analytics.*;
import com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.*;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.*;
import com.socialpilot.app.domain.contract.social.Platform;
import java.nio.file.*;
import java.util.*;

/** Diagnostic replay of redacted Room readback through production projector; no Room8 install/commit. */
public final class PublicShareReplay {
 public static void main(String[] args) throws Exception {
  Gson gson=new GsonBuilder().serializeNulls().setPrettyPrinting().create();
  JsonObject input=JsonParser.parseString(Files.readString(Path.of(args[0]))).getAsJsonObject();
  List<Snapshot> snapshots=new ArrayList<>();for(var e:input.getAsJsonArray("snapshots"))snapshots.add(gson.fromJson(e,Snapshot.class));
  if(snapshots.size()!=2)throw new AssertionError("Two real snapshots required");
  Snapshot first=snapshots.get(0);String post=first.key().subjectId();var scope=new ChannelScope(Platform.FACEBOOK,first.scope().channelId(),1);
  Map<String,Definition> definitions=new LinkedHashMap<>();Map<PostRequest.Query,List<MetricDefinition>> ops=new EnumMap<>(PostRequest.Query.class);
  for(var q:List.of(PostRequest.Query.FB_REACTIONS,PostRequest.Query.FB_COMMENTS_TOPLEVEL,PostRequest.Query.FB_COMMENTS_STREAM,PostRequest.Query.FB_SHARES,PostRequest.Query.FB_IMPRESSIONS)){
   var req=new PostRequest(FollowerRequest.Account.FACEBOOK_PAGE,scope.channelId(),1,first.scope().externalAccountId(),"1427548503779474_122117042619532657","v27.0","DIAGNOSTIC_REGISTRY_NO_REQUEST",q,null);
   var ds=SnapshotReading.expectedDefinitions(req);ops.put(q,ds);for(var d:ds){Key key=switch(d.metricKey()){case "REACTION_COUNT"->Key.REACTION;case "COMMENT_COUNT"->Key.COMMENT;case "SHARE_COUNT"->Key.SHARE;case "IMPRESSION_COUNT"->Key.IMPRESSION;default->throw new AssertionError("Unexpected definition");};Kind kind;try{kind=Kind.valueOf(d.measurementKind());}catch(IllegalArgumentException e){kind=Kind.UNVERIFIED;}definitions.put(d.definitionId(),new Definition(d.definitionId(),key,kind,Subject.POST,d.unit(),List.of()));}
  }
  var formulas=EngagementDefinitions.facebook(ops);for(var f:formulas)definitions.put(f.definition().id(),f.definition());
  var engagement=formulas.stream().filter(f->f.definition().key()==Key.ENGAGEMENT&&f.definition().components().get(1).contains("TOPLEVEL")).findFirst().orElseThrow().definition();
  var rate=formulas.stream().filter(f->f.definition().key()==Key.ENGAGEMENT_RATE&&f.definition().components().get(1).contains("TOPLEVEL")).findFirst().orElseThrow().definition();
  List<Sample> samples=new ArrayList<>();long min=Long.MAX_VALUE,max=0;
  for(var s:snapshots)for(var m:s.samples()){
   if(m.source()!=FollowerResult.Source.API_THAT||m.value()==null||!s.key().subjectId().equals(post))throw new AssertionError("Source/value/scope");
   var definition=definitions.get(m.definition().definitionId());if(definition==null)throw new AssertionError("Unknown real definition");
   var source=new MetricSource(s.snapshotId(),s.key().collectionId(),scope,post,definition.id(),EvidenceSource.API_THAT,m.sourceRef(),m.observedAt(),ObservedAtBasis.valueOf(m.observedAtBasis()),m.collectedAt(),m.providerPeriodStart(),m.providerPeriodEnd(),m.providerApiVersion());
   samples.add(new Sample(definition,Subject.POST,m.value(),null,source,null));min=Math.min(min,m.observedAt());max=Math.max(max,m.observedAt());
  }
  if(samples.size()!=6)throw new AssertionError("Six real samples required");
  var batch=new Batch(true,EvidenceSource.API_THAT,new ArrayList<>(definitions.values()),List.of(new Channel(scope,"REDACTED_PAGE",null)),List.of(new DashboardData.PostMetadata(scope,post,null,null,null,null)),samples,new Attempt("DIAGNOSTIC_ONLY_NO_DURABLE_PROJECTION_COMMIT",max,max,SyncState.IDLE,true,List.of()));
  var projector=new AnalyticsProjector(48L*3600000);JsonObject output=new JsonObject();JsonArray cases=new JsonArray();
  for(var selected:List.of(definitions.get(ops.get(PostRequest.Query.FB_SHARES).get(0).definitionId()),engagement,rate)){
   var q=new DashboardQuery(List.of(scope),selected.id(),min-1,max+1,"Asia/Ho_Chi_Minh",new Cohort(List.of(post)),Grouping.TOPIC,10);
   var a=projector.project(q,batch,EvidenceSource.API_THAT,max+1);var b=projector.project(q,batch,EvidenceSource.API_THAT,max+1);
   if(!gson.toJson(a).equals(gson.toJson(b)))throw new AssertionError("Replay changed provenance");
   var metric=a.postMetrics().get(0).calculated().stream().filter(x->x.definitionId().equals(selected.id())).findFirst().orElseThrow();
   if(selected.key()==Key.SHARE){if(metric.value()==null||metric.value().longValue()!=0)throw new AssertionError("Real share delta must be 0");}else if(metric.value()!=null)throw new AssertionError("Unverified alignment/denominator cannot create numeric E/ER");
   cases.add(gson.toJsonTree(a));
   var wrong=new DashboardQuery(List.of(scope),selected.id(),min-1,max+1,"Asia/Ho_Chi_Minh",new Cohort(List.of("wrong-local-id")),Grouping.TOPIC,10);
   if(!projector.project(wrong,batch,EvidenceSource.API_THAT,max+1).postMetrics().isEmpty())throw new AssertionError("Cohort leak");
   try{projector.project(q,batch,EvidenceSource.MO_PHONG,max+1);throw new AssertionError("Namespace leak");}catch(IllegalArgumentException expected){}
  }
  output.addProperty("status","PASS");output.addProperty("kind","PRODUCTION_JAVA_PROJECTOR_OFFLINE_PORT_REPLAY_FROM_REDACTED_ROOM_CAPTURE");output.addProperty("inputSource","API_THAT_REAL_CAPTURE_NOT_MO_PHONG");output.addProperty("room8InstalledOrMigrated",false);output.addProperty("durableProjectionCommitCreated",false);output.addProperty("networkRequests",0);output.addProperty("realSamples",samples.size());output.addProperty("alignmentEvidence","UNVERIFIED_NULL_PRESERVED");output.addProperty("repeatReplayExact",true);output.addProperty("wrongCohortAndNamespaceRejected",true);output.add("cases",cases);
  Files.writeString(Path.of(args[1]),gson.toJson(output)+"\n");System.out.println("PASS raw shares1→1/delta0, numericEER null, exact repeat/cohort/namespace guards; zero network, no Room8 commit");
 }
}
