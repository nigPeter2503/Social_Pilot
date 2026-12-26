import com.google.gson.*;
import com.socialpilot.app.domain.commentai.*;
import java.nio.file.*;
public final class ApprovedTonePromptCheck {
 private static int checks;
 private static void require(boolean b){if(!b)throw new AssertionError();checks++;}
 private static CommentContext context(String version,String tone,String language){return new CommentContext("FACEBOOK","PAGE","SYNTHETIC_OWNER","synthetic-channel",1,"local-post","native-post","native-comment","synthetic-query","POST",null,CommentContext.Parent.ROOT,null,"MO_PHONG","synthetic-source-v1","synthetic-content-v1",version,"SocialPilot project demo",language.equals("vi")?"SocialPilot là gì?":"What is SocialPilot?",tone,language);}
 private static void rejected(String json,CommentContext c){try{CommentResponse.parse(json,c,true);throw new AssertionError("stale/wrong language accepted");}catch(IllegalArgumentException expected){checks++;}}
 public static void main(String[] args)throws Exception{
  var policy=JsonParser.parseString(Files.readString(Path.of(args[0]))).getAsJsonObject();var version=policy.get("version").getAsString();require(!policy.getAsJsonObject("runtime").get("registered").getAsBoolean());
  for(String language:new String[]{"vi","en"}){
   var tone=policy.getAsJsonObject("toneByLanguage").get(language).getAsString();var c=context(version,tone,language);require(c.toneVersion.equals(version)&&c.tone.equals(tone));
   var prompt=CommentResponse.prompt(c,true);var data=JsonParser.parseString(prompt.substring(prompt.indexOf(" Context data: ")+15)).getAsJsonObject();require(data.get("tone").getAsString().equals(tone));require(data.get("language").getAsString().equals(language));
   var response=new JsonObject();response.addProperty("label","QUESTION");response.addProperty("contextKey",c.key());response.addProperty("language",language);response.addProperty("suggestion",language.equals("vi")?"SocialPilot là đồ án ứng dụng Android.":"SocialPilot is an Android app project.");require(CommentResponse.parse(response.toString(),c,true).suggestion.equals(response.get("suggestion").getAsString()));
   response.addProperty("language",language.equals("vi")?"en":"vi");rejected(response.toString(),c);response.addProperty("language",language);
   var changed=context(version+".next",tone,language);require(!changed.key().equals(c.key()));rejected(response.toString(),changed);
  }
  try{context(version,"polite","und");throw new AssertionError("unknown language accepted");}catch(IllegalArgumentException expected){checks++;}
  try{context(version,"","vi");throw new AssertionError("empty tone accepted");}catch(IllegalArgumentException expected){checks++;}
  System.out.println("{\"status\":\"PASS_EXISTING_PROMPT_CONTEXT_PARSE_CONTRACT\",\"checks\":"+checks+",\"languages\":[\"vi\",\"en\"],\"modelCalls\":0,\"dispatches\":0,\"scope\":\"approved tone in synthetic context; prompt/parsing/invalidation only, no model behavior or live authority claim\"}");
 }
}
