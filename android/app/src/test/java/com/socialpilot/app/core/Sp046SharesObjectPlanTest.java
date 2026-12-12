package com.socialpilot.app.core;

import com.google.gson.*;
import java.util.*;
import okhttp3.HttpUrl;
import org.junit.Test;
import static org.junit.Assert.*;

public final class Sp046SharesObjectPlanTest {
    private JsonObject body() { return JsonParser.parseString("{\"id\":\"" + Sp046SharesObjectPlan.POST + "\",\"from\":{\"id\":\"" + Sp046SharesObjectPlan.PAGE + "\"}}").getAsJsonObject(); }
    private JsonObject inspect(JsonObject body) { return Sp046SharesObjectPlan.inspect(200, body.toString(), false); }
    private void stopped(JsonObject result, String reason) {
        assertFalse(result.get("phasePassed").getAsBoolean()); assertEquals(reason, result.get("reason").getAsString());
        assertFalse(result.get("automaticResume").getAsBoolean()); assertFalse(result.get("measurementCreated").getAsBoolean());
        assertFalse(result.has("diagnosticShareCount"));
    }
    @Test public void exactUrlHasNoSecretAndOnlyApprovedFields() {
        HttpUrl url = HttpUrl.get(Sp046SharesObjectPlan.URL); assertEquals(Sp046SharesObjectPlan.URL, url.toString());
        assertEquals(Set.of("fields"), url.queryParameterNames());
        assertEquals("id,from{id},parent_id,attachments.limit(1){type,target{id}},shares", url.queryParameter("fields"));
    }
    @Test public void oldApprovalOrConsumedOrChangedHistoryCannotArm() {
        Map<String,Boolean> used=new HashMap<>(),passed=new HashMap<>();
        for(String p:Sp046ConfirmedPlan.PHASES){used.put(p,p.equals("NEW_VS"));passed.put(p,false);}
        Sp046SharesObjectPlan.requireReady(Sp046SharesObjectPlan.APPROVAL,false,used,passed);
        assertThrows(IllegalStateException.class,()->Sp046SharesObjectPlan.requireReady(Sp046ConfirmedPlan.APPROVAL,false,used,passed));
        assertThrows(IllegalStateException.class,()->Sp046SharesObjectPlan.requireReady(Sp046SharesObjectPlan.APPROVAL,true,used,passed));
        passed.put("NEW_VS",true);
        assertThrows(IllegalStateException.class,()->Sp046SharesObjectPlan.requireReady(Sp046SharesObjectPlan.APPROVAL,false,used,passed));
        passed.put("NEW_VS",false);used.remove("NEW_T2S");
        assertThrows(IllegalStateException.class,()->Sp046SharesObjectPlan.requireReady(Sp046SharesObjectPlan.APPROVAL,false,used,passed));
    }
    @Test public void absentAndNullNeverBecomeZero() {
        JsonObject b=body();JsonObject r=inspect(b);stopped(r,"PROVIDER_OMITTED");assertEquals("ABSENT",r.get("sharesState").getAsString());
        b.add("shares",JsonNull.INSTANCE);r=inspect(b);stopped(r,"PROVIDER_OMITTED");assertEquals("NULL",r.get("sharesState").getAsString());
        b.add("shares",new JsonObject());stopped(inspect(b),"PROVIDER_OMITTED");
        b.getAsJsonObject("shares").add("count",JsonNull.INSTANCE);stopped(inspect(b),"PROVIDER_OMITTED");
    }
    @Test public void onlyExplicitNonnegativeLongCountsSurviveWithoutMeasurementOrResume() {
        for(String value:List.of("0","2","9223372036854775807")){
            JsonObject b=body();b.add("shares",JsonParser.parseString("{\"count\":"+value+"}"));JsonObject r=inspect(b);
            assertTrue(r.get("phasePassed").getAsBoolean());assertEquals(Long.parseLong(value),r.get("diagnosticShareCount").getAsLong());
            assertFalse(r.get("automaticResume").getAsBoolean());assertFalse(r.get("measurementCreated").getAsBoolean());
        }
        for(String value:List.of("-1","1.5","9223372036854775808","\"2\"","true")){
            JsonObject b=body();b.add("shares",JsonParser.parseString("{\"count\":"+value+"}"));stopped(inspect(b),"INVALID_SHARE_COUNT");
        }
    }
    @Test public void permissionRedirectIdentityAndOversizeStopWithoutRawErrorText() {
        String sensitive="synthetic-private-text";
        for(int status:new int[]{200,302,403}){
            JsonObject r=Sp046SharesObjectPlan.inspect(status,"{\"error\":{\"code\":190,\"message\":\""+sensitive+"\"}}",false);
            stopped(r,"HTTP_OR_PROVIDER_ERROR");assertFalse(r.toString().contains(sensitive));
        }
        JsonObject nested=body();nested.add("shares",JsonParser.parseString("{\"count\":2}"));
        nested.add("attachments",JsonParser.parseString("{\"error\":{\"code\":200,\"message\":\"private denial\"}}"));
        JsonObject denied=inspect(nested);stopped(denied,"HTTP_OR_PROVIDER_ERROR");assertFalse(denied.toString().contains("private denial"));
        JsonObject b=body();b.addProperty("id","wrong");stopped(inspect(b),"POST_MISMATCH");
        b=body();b.remove("from");stopped(inspect(b),"OWNER_MISSING_OR_MISMATCH");
        stopped(Sp046SharesObjectPlan.inspect(200,"not json",false),"INVALID_JSON_OR_SHAPE");
        stopped(Sp046SharesObjectPlan.inspect(200,body().toString(),true),"BODY_OVER_LIMIT");
    }
    @Test public void keepsOnlyPublicObjectLineageAndNeverFollowsPagingOrAttachmentUrl() {
        JsonObject b=body();b.add("attachments",JsonParser.parseString("{\"data\":[{\"type\":\"photo\",\"target\":{\"id\":\"123456789\",\"url\":\"https://unapproved.invalid/secret\"},\"title\":\"private caption\"}],\"paging\":{\"next\":\"https://unapproved.invalid/cursor\"}}"));
        JsonObject r=inspect(b);stopped(r,"PROVIDER_OMITTED");assertEquals("photo",r.get("attachmentType").getAsString());
        assertEquals("123456789",r.get("candidateAttachmentTargetId").getAsString());
        for(String denied:List.of("unapproved","secret","caption","cursor","title"))assertFalse(r.toString().contains(denied));
        b.getAsJsonObject("attachments").getAsJsonArray("data").add(new JsonObject());stopped(inspect(b),"ATTACHMENT_LIMIT_MISMATCH");
    }
}
