package com.socialpilot.app.domain.autoreply;
import static org.junit.Assert.*;
import com.google.gson.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static com.socialpilot.app.domain.autoreply.AutoReplyPolicy.*;

public class AutoReplyPolicyTest {
    private final AutoReplyPolicy policy = new AutoReplyPolicy();
    private static final String ANSWER = "Please see the published workshop schedule.";
    private Config config(boolean enabled, long version, int limit, String channel, long revision) {
        Map<String,String> faq=new HashMap<>();faq.put("hours",ANSWER);
        return new Config(channel,"scope-"+channel,revision,version,enabled,limit,"evaluation-fixture-v1","faq-fixture-v1",faq,"Asia/Ho_Chi_Minh");
    }
    private Input input(String scenario, String key, int used) {
        return new Input(key,scenario.equals("scope-changed")?"scope-b":"scope-a",scenario.equals("reconnected")?2:1,
                scenario.equals("config-changed")?2:1,
                scenario.equals("negative")?Label.NEGATIVE:scenario.equals("feedback")?Label.FEEDBACK:scenario.equals("spam")?Label.SPAM:
                scenario.equals("unknown-label")?Label.UNKNOWN:scenario.contains("faq")?Label.QUESTION:Label.PRAISE,
                scenario.equals("answered")?Prior.SUCCESS:scenario.equals("unknown-after-send")?Prior.UNKNOWN:scenario.equals("already-in-flight")?Prior.IN_FLIGHT:Prior.NEVER,
                !scenario.equals("grant-lost"),!scenario.equals("reply-unavailable"),!scenario.equals("parent-unknown"),
                scenario.equals("pii"),scenario.equals("uncertain"),"evaluation-fixture-v1",!scenario.equals("evaluation-unreviewed"),
                scenario.equals("unapproved-faq")?"unknown":"hours",scenario.equals("faq-version-changed")?"old":"faq-fixture-v1",
                scenario.equals("empty-content")?"":ANSWER,used);
    }
    /** Test-only atomic quota/outcome fixture. Never registered as runtime persistence. */
    private final class FakeDispatcher {
        final Map<String,Integer> used=new HashMap<>(); final Set<String> attempts=new HashSet<>();int writes;
        synchronized boolean dispatch(Decision decision,Config current,Input latest,String day,boolean uncertain) {
            String quota=current.channel+"/"+day;int count=used.getOrDefault(quota,0);
            if(!policy.stillEligible(decision,current,latest)||count>=current.dailyLimit||!attempts.add(current.channel+"/"+latest.contextKey))return false;
            used.put(quota,count+1);writes++;
            // UNKNOWN deliberately keeps both quota and attempt tombstone; no blind retry.
            return true;
        }
    }
    @Test public void everyForbiddenOracleRowHasExpectedReasonAndZeroDispatch() throws Exception {
        Path root=Paths.get("../../docs/evidence/sp-044");
        JsonArray cases=JsonParser.parseString(new String(Files.readAllBytes(root.resolve("deny-oracle.json")),StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("cases");
        JsonArray actual=new JsonArray();
        for(JsonElement item:cases){JsonObject row=item.getAsJsonObject();String id=row.get("id").getAsString();
            Config c=config(!id.equals("default-off"),1,10,"a",1);Input i=input(id,id,id.equals("quota-exhausted")?10:0);
            Decision decision=policy.evaluate(c,i);assertEquals(id,Reason.valueOf(row.get("expected").getAsString()),decision.reason);
            FakeDispatcher fake=new FakeDispatcher();assertFalse(id,fake.dispatch(decision,c,i,"2026-12-13",false));assertEquals(0,fake.writes);
            JsonObject result=new JsonObject();result.addProperty("case",id);result.addProperty("reason",decision.reason.name());result.addProperty("dispatch",fake.writes);actual.add(result);
        }
        Files.write(Paths.get("build/sp044-deny-results.json"),new GsonBuilder().setPrettyPrinting().create().toJson(actual).getBytes(StandardCharsets.UTF_8));
        assertEquals(21,cases.size());
        Config defaultConfig=Config.disabled("a","scope-a",1);
        assertEquals(Reason.OFF,policy.evaluate(defaultConfig,input("safe","id",0)).reason);
    }
    @Test public void praiseAndOnlyApprovedFaqCanBeEligible() {
        Config c=config(true,1,10,"a",1);
        assertTrue(policy.evaluate(c,input("safe","a",0)).eligible());assertTrue(policy.evaluate(c,input("approved-faq","b",0)).eligible());
        assertFalse(policy.evaluate(c,input("unapproved-faq","b",0)).eligible());
    }
    @Test public void eleventhAndReducedNPlusOneAreDeniedWithSeparateChannelAndDay() {
        for(int limit:new int[]{0,2,10}){FakeDispatcher fake=new FakeDispatcher();Config c=config(true,1,limit,"a",1);
            for(int n=0;n<limit;n++){Input i=input("safe","c"+n,n);assertTrue(fake.dispatch(policy.evaluate(c,i),c,i,"2026-12-13",false));}
            Input next=input("safe","next",limit);assertFalse(fake.dispatch(policy.evaluate(c,next),c,next,"2026-12-13",false));assertEquals(limit,fake.writes);
            if(limit>0){Input i=input("safe","new-day",0);assertTrue(fake.dispatch(policy.evaluate(c,i),c,i,"2026-12-14",false));}
        }
    }
    @Test public void lastSlotAndTwoJobsSameCommentClaimAtMostOnce() throws Exception {
        FakeDispatcher fake=new FakeDispatcher();Config c=config(true,1,1,"a",1);ExecutorService workers=Executors.newFixedThreadPool(2);
        try {for(String mode:Arrays.asList("last-slot","same-comment")){
            FakeDispatcher f=new FakeDispatcher();Config concurrentConfig=config(true,1,mode.equals("same-comment")?10:1,"a",1);List<Callable<Boolean>> jobs=new ArrayList<>();
            for(int n=0;n<2;n++){Input i=input("safe",mode.equals("same-comment")?"same":"comment"+n,0);Decision d=policy.evaluate(concurrentConfig,i);jobs.add(()->f.dispatch(d,concurrentConfig,i,"2026-12-13",false));}
            List<Future<Boolean>> results=workers.invokeAll(jobs);assertNotEquals(results.get(0).get(),results.get(1).get());assertEquals(1,f.writes);
        }}finally{workers.shutdownNow();}
    }
    @Test public void optOutDisconnectConfigContentChangeAndLateCallbacksFailFinalGate() {
        Config c=config(true,1,10,"a",1);Input i=input("safe","comment",0);Decision d=policy.evaluate(c,i);FakeDispatcher fake=new FakeDispatcher();
        assertFalse(fake.dispatch(d,config(false,2,10,"a",1),i,"2026-12-13",false));
        assertFalse(fake.dispatch(d,config(true,1,10,"a",2),i,"2026-12-13",false));
        assertFalse(fake.dispatch(d,c,input("grant-lost","comment",0),"2026-12-13",false));
        Input changed=new Input("comment","scope-a",1,1,Label.PRAISE,Prior.NEVER,true,true,true,false,false,"evaluation-fixture-v1",true,null,null,"different text",0);
        assertFalse(fake.dispatch(d,c,changed,"2026-12-13",false));assertEquals(0,fake.writes);
        Config b=config(true,1,10,"b",1);Input bi=new Input("b-comment","scope-b",1,1,Label.PRAISE,Prior.NEVER,true,true,true,false,false,"evaluation-fixture-v1",true,null,null,"Cảm ơn bạn!",0);
        assertTrue(fake.dispatch(policy.evaluate(b,bi),b,bi,"2026-12-13",false));assertEquals(1,fake.writes);
    }
    @Test public void uncertainSendKeepsQuotaAndReconnectDoesNotResetSameChannelDay() {
        FakeDispatcher fake=new FakeDispatcher();Config c=config(true,1,1,"a",1);Input i=input("safe","comment",0);Decision d=policy.evaluate(c,i);
        assertTrue(fake.dispatch(d,c,i,"2026-12-13",true));assertFalse(fake.dispatch(d,c,i,"2026-12-13",false));
        Config next=config(true,1,1,"a",2);Input ni=new Input("new-comment","scope-a",2,1,Label.PRAISE,Prior.NEVER,true,true,true,false,false,"evaluation-fixture-v1",true,null,null,ANSWER,0);
        assertFalse(fake.dispatch(policy.evaluate(next,ni),next,ni,"2026-12-13",false));assertEquals(1,fake.writes);
    }
}
