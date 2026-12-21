import com.google.gson.*;
import com.socialpilot.app.core.Sp046ObservedPolicyProposal;
import com.socialpilot.app.core.Sp046ObservedPolicyProposal.*;
import com.socialpilot.app.data.local.snapshot.*;
import java.nio.file.*;
import java.util.*;

/** Offline arithmetic proposal only; reads filtered captures and writes no application database. */
public final class ObservedProposalReplay {
 public static void main(String[] args) throws Exception {
  Gson gson=new GsonBuilder().serializeNulls().setPrettyPrinting().create();
  JsonObject data=JsonParser.parseString(Files.readString(Path.of(args[0]))).getAsJsonObject();
  JsonObject plan=JsonParser.parseString(Files.readString(Path.of(args[1]))).getAsJsonObject();JsonObject target=plan.getAsJsonObject("target");
  Scope scope=new Scope(target.get("channelId").getAsString(),target.get("accountId").getAsString(),1,"v27.0",target.get("grantDigest").getAsString());
  Context ctx=new Context(scope,target.get("localPostId").getAsString(),target.get("externalPostId").getAsString());
  List<Candidate> values=new ArrayList<>();
  for(var element:data.getAsJsonArray("snapshots")){
   Snapshot snapshot=gson.fromJson(element,Snapshot.class);List<Observation> inputs=new ArrayList<>();
   for(var sample:snapshot.samples()){
    Kind kind=switch(sample.definition().metricKey()){case "REACTION_COUNT"->Kind.REACTION;case "COMMENT_COUNT"->Kind.COMMENT_TOPLEVEL;case "SHARE_COUNT"->Kind.SHARE;default->throw new AssertionError("Unexpected metric");};
    inputs.add(new Observation(kind,scope,snapshot.key().subjectId(),sample.definition().definitionId(),sample.value(),sample.missingReason(),sample.observedAt(),sample.collectedAt(),sample.observedAtBasis(),sample.source().name(),snapshot.snapshotId(),snapshot.key().collectionId(),sample.sourceRef()));
   }
   Candidate candidate=Sp046ObservedPolicyProposal.calculate(ctx,inputs,null);
   if(candidate.observedEngagement()!=1L||candidate.perCurrentFollowerPercent()!=null||candidate.rateReason()!=Reason.MISSING_COMPONENT||candidate.providerAtomicSnapshot())throw new AssertionError("Proposal replay");
   values.add(candidate);
  }
  if(Sp046ObservedPolicyProposal.netObservedChange(values.get(0),values.get(1))!=0)throw new AssertionError("Expected net observed change0");
  Scope fixtureScope=new Scope("MO_PHONG_CHANNEL","MO_PHONG_PAGE",1,"v27.0","0".repeat(64));Context fixtureContext=new Context(fixtureScope,"MO_PHONG_POST","MO_PHONG_EXTERNAL_POST");List<Observation> fixture=new ArrayList<>();
  for(var kind:List.of(Kind.REACTION,Kind.COMMENT_TOPLEVEL,Kind.SHARE))fixture.add(new Observation(kind,fixtureScope,"MO_PHONG_POST",Sp046ObservedPolicyProposal.rawDefinition(kind,"v27.0"),kind==Kind.REACTION?2L:kind==Kind.COMMENT_TOPLEVEL?3L:5L,null,1000,1000,"COLLECTION","MO_PHONG","MO_PHONG_SNAPSHOT","MO_PHONG_COLLECTION","NO_PROVIDER"));
  Observation follower=new Observation(Kind.FOLLOWER,fixtureScope,"MO_PHONG_CHANNEL",Sp046ObservedPolicyProposal.rawDefinition(Kind.FOLLOWER,"v27.0"),20L,null,2000,2000,"COLLECTION","MO_PHONG","MO_PHONG_FOLLOWER_SNAPSHOT","MO_PHONG_COLLECTION","NO_PROVIDER");
  var synthetic=Sp046ObservedPolicyProposal.calculate(fixtureContext,fixture,follower);if(synthetic.perCurrentFollowerPercent()!=50.0)throw new AssertionError("Hand-calculated fixture");
  JsonObject result=new JsonObject();result.addProperty("status","PASS_OFFLINE_PROPOSED_POLICY_ONLY");result.addProperty("newMetaGet",0);result.addProperty("productionEnabled",false);result.addProperty("policyAccepted",false);result.addProperty("realCurrentFollowerSampleAvailable",false);result.addProperty("realNumericRateAccepted",false);result.addProperty("legacyStrictProductionFormulaChanged",false);result.addProperty("oldRawTimesRewritten",false);result.addProperty("netObservedEngagementChange",0);result.add("realCounterProposalCandidates",gson.toJsonTree(values));result.add("labelledSyntheticFollowerRateFixture",gson.toJsonTree(synthetic));
  Files.writeString(Path.of(args[2]),gson.toJson(result)+"\n");System.out.println("PASS proposed real observedE1→1/net0; realrate null; MO_PHONG (2+3+5)/20=50%; no production acceptance or IO");
 }
}
