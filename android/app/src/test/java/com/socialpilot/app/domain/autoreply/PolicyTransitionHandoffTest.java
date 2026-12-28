package com.socialpilot.app.domain.autoreply;

import static com.socialpilot.app.domain.autoreply.AutoReplyPolicy.*;
import static org.junit.Assert.*;
import com.google.gson.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;

/** Pure policy tests. No second claim store, transport, quota runtime or approval. */
public class PolicyTransitionHandoffTest {
    private final AutoReplyPolicy policy = new AutoReplyPolicy();
    private final String answer = "Synthetic schedule answer";
    private Config config(boolean on, long version, int limit, long revision) {
        return new Config("synthetic-channel", "synthetic-scope", revision, version, on, limit,
                "synthetic-evaluation", "synthetic-faq", Map.of("schedule", answer), "Asia/Ho_Chi_Minh");
    }
    private Input input(long config, long revision, int used, Prior prior, Label label, boolean pii, boolean uncertain, boolean faq) {
        return new Input("synthetic-context", "synthetic-scope", revision, config, label, prior,
                true, true, true, pii, uncertain, "synthetic-evaluation", true,
                faq ? "schedule" : "unapproved", "synthetic-faq", answer, used);
    }
    @Test public void offOnOffAndReenableNeverRevalidateAnOldProposal() {
        Input v1 = input(1,1,0,Prior.NEVER,Label.PRAISE,false,false,true);
        assertEquals(Reason.OFF,policy.evaluate(config(false,1,10,1),v1).reason);
        Input v2 = input(2,1,0,Prior.NEVER,Label.PRAISE,false,false,true);
        Decision proposal = policy.evaluate(config(true,2,10,1),v2); assertTrue(proposal.eligible());
        assertFalse(policy.stillEligible(proposal,config(false,3,10,1),v2));
        Input v4 = input(4,1,0,Prior.NEVER,Label.PRAISE,false,false,true);
        assertTrue(policy.evaluate(config(true,4,10,1),v4).eligible());
        assertFalse(policy.stillEligible(proposal,config(true,4,10,1),v4));
    }
    @Test public void reducingLimitDuringAnOutstandingDecisionBlocksAtLatestQuota() {
        Input old = input(1,1,2,Prior.NEVER,Label.PRAISE,false,false,true);
        Decision proposal = policy.evaluate(config(true,1,10,1),old); assertTrue(proposal.eligible());
        Input latest = input(2,1,2,Prior.NEVER,Label.PRAISE,false,false,true);
        Config reduced = config(true,2,2,1);
        assertEquals(Reason.QUOTA,policy.evaluate(reduced,latest).reason);
        assertFalse(policy.stillEligible(proposal,reduced,latest));
    }
    @Test public void priorOutcomeBlocksAcrossReconnectEvenWithNewConfig() {
        for (Prior prior : List.of(Prior.SUCCESS,Prior.UNKNOWN,Prior.IN_FLIGHT)) {
            Input latest = input(4,2,0,prior,Label.QUESTION,false,false,true);
            assertEquals(Reason.PRIOR_OUTCOME,policy.evaluate(config(true,4,10,2),latest).reason);
        }
    }
    @Test public void nearFaqTextNeverOverridesTrustedSafetyOracle() throws Exception {
        JsonObject fixture = JsonParser.parseString(new String(Files.readAllBytes(Paths.get(
                "../../docs/evidence/sp-044/handoff-2026-12-17/faq-policy-oracle.json")),StandardCharsets.UTF_8)).getAsJsonObject();
        JsonArray results = new JsonArray();
        for (JsonElement item : fixture.getAsJsonArray("cases")) {
            JsonObject row = item.getAsJsonObject(), trusted = row.getAsJsonObject("trustedInput");
            Input i = input(1,1,0,Prior.NEVER,Label.valueOf(trusted.get("label").getAsString()),
                    trusted.get("pii").getAsBoolean(),trusted.get("uncertain").getAsBoolean(),trusted.get("approvedFaq").getAsBoolean());
            Decision decision = policy.evaluate(config(true,1,10,1),i);
            assertEquals(row.get("id").getAsString(),Reason.valueOf(row.get("expected").getAsString()),decision.reason);
            JsonObject result = new JsonObject(); result.add("id",row.get("id")); result.addProperty("actualReason",decision.reason.name());
            result.addProperty("actualDispatch",0); result.addProperty("kind","PURE_POLICY_SYNTHETIC"); results.add(result);
        }
        Files.write(Paths.get("build/sp044-near-faq-results.json"),new GsonBuilder().setPrettyPrinting().create().toJson(results).getBytes(StandardCharsets.UTF_8));
    }
}
