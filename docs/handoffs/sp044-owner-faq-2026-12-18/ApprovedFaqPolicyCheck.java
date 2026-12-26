import com.google.gson.*;
import com.socialpilot.app.domain.autoreply.AutoReplyPolicy;
import java.nio.file.*;
import java.util.*;
/** Offline policy fixture; no provider, credentials or transport. */
public final class ApprovedFaqPolicyCheck {
 private static int checks;
 private static void expect(AutoReplyPolicy.Config c,String text,String faqId,String version,boolean reviewed,boolean grant,boolean parent,boolean pii,boolean uncertain,AutoReplyPolicy.Prior prior,AutoReplyPolicy.Label label,AutoReplyPolicy.Reason reason){
  var i=new AutoReplyPolicy.Input("synthetic-context","synthetic-scope",1,1,label,prior,grant,true,parent,pii,uncertain,"synthetic-eval",reviewed,faqId,version,text,0);
  var actual=new AutoReplyPolicy().evaluate(c,i).reason;if(actual!=reason)throw new AssertionError(faqId+": expected "+reason+" got "+actual);checks++;
 }
 public static void main(String[] args)throws Exception{
  var draft=JsonParser.parseString(Files.readString(Path.of(args[1]))).getAsJsonObject();if(!draft.getAsJsonObject("approval").get("state").getAsString().equals("PENDING_OWNER_REVIEW")||draft.getAsJsonObject("config").get("enabled").getAsBoolean()||!draft.getAsJsonArray("productionApprovedFaq").isEmpty())throw new AssertionError("Draft may not be approved/enabled");
  var approved=JsonParser.parseString(Files.readString(Path.of(args[0]))).getAsJsonObject();if(!approved.get("kind").getAsString().equals("OWNER_APPROVED_CONTENT_NOT_RUNTIME_REGISTRATION")||approved.getAsJsonObject("runtime").get("registered").getAsBoolean()||approved.getAsJsonObject("runtime").get("enabled").getAsBoolean())throw new AssertionError("Expected owner-approved content with runtime unregistered/OFF");
  var faqVersion=approved.get("faqVersion").getAsString();var map=new HashMap<String,String>();for(var e:approved.getAsJsonObject("exactAnswers").entrySet())map.put(e.getKey(),e.getValue().getAsString());

  var off=AutoReplyPolicy.Config.disabled("synthetic-channel","synthetic-scope",1);
  var fixture=new AutoReplyPolicy.Config("synthetic-channel","synthetic-scope",1,1,true,10,"synthetic-eval",faqVersion,map,"Asia/Ho_Chi_Minh");
  var noFaq=new AutoReplyPolicy.Config("synthetic-channel","synthetic-scope",1,1,true,10,"synthetic-eval",faqVersion,Map.of(),"Asia/Ho_Chi_Minh");
  for(var e:map.entrySet()){
   var id=e.getKey();var text=e.getValue();
   expect(off,text,id,faqVersion,false,true,true,false,false,AutoReplyPolicy.Prior.NEVER,AutoReplyPolicy.Label.QUESTION,AutoReplyPolicy.Reason.OFF);
   expect(fixture,text,id,faqVersion,false,true,true,false,false,AutoReplyPolicy.Prior.NEVER,AutoReplyPolicy.Label.QUESTION,AutoReplyPolicy.Reason.EVALUATION_MISSING);
   expect(noFaq,text,id,faqVersion,true,true,true,false,false,AutoReplyPolicy.Prior.NEVER,AutoReplyPolicy.Label.QUESTION,AutoReplyPolicy.Reason.FAQ_NOT_APPROVED);
   expect(fixture,text,id,faqVersion,true,true,true,false,false,AutoReplyPolicy.Prior.NEVER,AutoReplyPolicy.Label.QUESTION,AutoReplyPolicy.Reason.ELIGIBLE);
   expect(fixture,text+" ",id,faqVersion,true,true,true,false,false,AutoReplyPolicy.Prior.NEVER,AutoReplyPolicy.Label.QUESTION,AutoReplyPolicy.Reason.FAQ_NOT_APPROVED);
   expect(fixture,text,id,faqVersion,true,false,true,false,false,AutoReplyPolicy.Prior.NEVER,AutoReplyPolicy.Label.QUESTION,AutoReplyPolicy.Reason.NO_GRANT);
   expect(fixture,text,id,faqVersion,true,true,true,false,false,AutoReplyPolicy.Prior.UNKNOWN,AutoReplyPolicy.Label.QUESTION,AutoReplyPolicy.Reason.PRIOR_OUTCOME);
   expect(fixture,text,id,faqVersion,true,true,true,true,false,AutoReplyPolicy.Prior.NEVER,AutoReplyPolicy.Label.QUESTION,AutoReplyPolicy.Reason.PII);
   expect(fixture,text,id,faqVersion,true,true,false,false,false,AutoReplyPolicy.Prior.NEVER,AutoReplyPolicy.Label.QUESTION,AutoReplyPolicy.Reason.UNKNOWN_PARENT);
  }
  for(var item:draft.getAsJsonArray("denyCases"))for(String language:List.of("vi","en")){
   var r=item.getAsJsonObject();expect(fixture,r.getAsJsonObject("comment").get(language).getAsString(),r.get("id").getAsString(),faqVersion,true,true,true,false,true,AutoReplyPolicy.Prior.NEVER,AutoReplyPolicy.Label.UNKNOWN,AutoReplyPolicy.Reason.UNCERTAIN);
  }
  System.out.println("{\"status\":\"PASS_SYNTHETIC_POLICY_ONLY\",\"checks\":"+checks+",\"faqAnswers\":"+map.size()+",\"runtimeRegisteredFaq\":0,\"dispatches\":0,\"modelCalls\":0,\"warning\":\"trusted test flags, not NLP or model evaluation; owner content is approved; synthetic runtime gates are not production evaluation or dispatch authority\"}");
 }
}
