package com.socialpilot.app.data.repository.goal;

import com.google.gson.*;
import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.remote.social.FollowerRequest;
import com.socialpilot.app.data.remote.social.FollowerResult.Source;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope;
import com.socialpilot.app.domain.contract.social.*;
import com.socialpilot.app.domain.goal.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** Runs consumer JSON through the real module. No Room, network or authority fixture. */
public class GoalConsumerSamplesTest {
    private static final Gson GSON = new GsonBuilder().serializeNulls().setPrettyPrinting().create();
    private final Path root = Paths.get("../../docs/evidence/sp-048/consumer-2026-12-17");
    private String string(JsonObject o, String key) {
        return !o.has(key) || o.get(key).isJsonNull() ? null : o.get(key).getAsString();
    }
    private long number(JsonObject o, String key) { return o.get(key).getAsLong(); }
    private Boolean bool(JsonObject o, String key) {
        return o.get(key).isJsonNull() ? null : o.get(key).getAsBoolean();
    }
    private JsonElement tree(Object value) { return GSON.toJsonTree(value); }
    private JsonObject response(String stage, Object result) {
        JsonObject o = new JsonObject(); o.addProperty("stage", stage); o.add("result", tree(result)); return o;
    }
    private MetricSample raw(JsonObject r, MetricDefinition definition, boolean baseline) {
        String count = string(r, baseline ? "baseline" : "actual");
        long at = number(r, baseline ? "baselineAt" : "actualAt");
        return new MetricSample(definition, count == null ? null : new BigDecimal(count).longValueExact(),
                count == null ? "PROVIDER_OMITTED" : null, at, "COLLECTION", at,
                null, null, null, null, null, string(r, "apiVersion"), Source.MO_PHONG, string(r, "sourceRef"));
    }
    private Snapshot snapshot(JsonObject r, MetricSample raw, boolean baseline) {
        JsonObject s = r.getAsJsonObject("scope"); String id = baseline ? "synthetic-baseline" : "synthetic-actual";
        return new Snapshot(id, new Snapshot.Key(string(s, "channelId"), Snapshot.Subject.CHANNEL,
                string(s, "channelId"), "synthetic-collection-" + id),
                new Snapshot.Scope(Platform.valueOf(string(s, "platform")), FollowerRequest.Account.FACEBOOK_PAGE,
                        string(s, "channelId"), string(s, "externalAccountId"), number(s, "connectionRevision")),
                Source.MO_PHONG, raw.collectedAt(), raw.collectedAt(), List.of(raw));
    }
    private GoalDefinition goal(JsonObject r, List<String> baselines) {
        return new GoalDefinition("synthetic-goal", 1, string(r.getAsJsonObject("scope"), "scopeKey"),
                number(r.getAsJsonObject("scope"), "connectionRevision"), string(r, "definitionId"),
                string(r, "definitionVersion"), string(r, "unit"),
                r.has("kind") ? GoalDefinition.Kind.valueOf(string(r, "kind")) : GoalDefinition.Kind.FOLLOWER_LEVEL,
                new BigDecimal(string(r, "baseline")), baselines, new BigDecimal(string(r, "target")),
                number(r, "start"), number(r, "end"), string(r, "zone"), List.of(), number(r, "start"));
    }
    private JsonObject run(JsonObject r) {
        assertEquals(GoalReadEnvelope.CONTRACT, string(r, "contractVersion"));
        assertEquals("SYNTHETIC_MO_PHONG", string(r, "evidence"));
        JsonObject s = r.getAsJsonObject("scope");
        GoalReadEnvelope.Scope scope = new GoalReadEnvelope.Scope(string(s, "scopeKey"),
                new ChannelScope(Platform.valueOf(string(s, "platform")), string(s, "channelId"),
                        r.has("currentRevision") ? number(r, "currentRevision") : number(s, "connectionRevision")),
                AccountType.valueOf(string(s, "accountType")),
                r.has("currentAccountId") ? string(r, "currentAccountId") : string(s, "externalAccountId"));
        MetricDefinition definition = new MetricDefinition(string(r, "definitionId"), "FOLLOWER_COUNT", "COUNT",
                "CHANNEL", "GAUGE", "LATEST", "followers_count", null, null, false, List.of());
        var registry = new Sp046GoalSourceMapper.Registry(definition, string(r, "registryVersion"));
        GoalDefinition seed = goal(r, List.of());
        MetricSample b = raw(r, definition, true), a = raw(r, definition, false);
        var bm = Sp046GoalSourceMapper.map(seed, scope, snapshot(r, b, true), b, registry,
                new Sp046GoalSourceMapper.Quality(true, false, false));
        var am = Sp046GoalSourceMapper.map(seed, scope, snapshot(r, a, false), a, registry,
                new Sp046GoalSourceMapper.Quality(bool(r, "fullCoverage"), bool(r, "stale"), bool(r, "reset")));
        if (r.has("reuseBaselineAsActual") && r.get("reuseBaselineAsActual").getAsBoolean()) am = bm;
        if (bm.value() == null || am.value() == null)
            return response("MAPPER", bm.value() == null ? bm : am);
        boolean omitted = r.has("omitBaseline") && r.get("omitBaseline").getAsBoolean();
        GoalDefinition g = goal(r, omitted ? List.of() : List.of(bm.value().source().sample().id));
        Map<String, GoalSample> baselines = Map.of(bm.value().source().sample().id, bm.value().source().sample());
        // SAVED here means the editor reached a test WritePort; it makes no durability claim.
        boolean readOnly = r.has("readOnlyExisting") && r.get("readOnlyExisting").getAsBoolean();
        GoalDefinition calculationGoal = g;
        if (!readOnly) {
        var edit = new GoalRevisionEditor((revision, previous, key, connection) -> GoalRevisionEditor.WriteOutcome.SAVED)
                .saveRevision(new GoalRevisionEditor.Input(g, string(r, "baseline"), string(r, "target")),
                        0, g.scope, g.connectionRevision, baselines, number(r, "now"));
        if (edit.status() != GoalRevisionEditor.Status.SAVED) return response("EDITOR", edit);
        calculationGoal = edit.revision().goal;
        }
        var p = GoalCalculator.calculate(calculationGoal, g.scope, g.connectionRevision,
                baselines, List.of(am.value().source().sample()), number(r, "now"));
        var metadata = new GoalReadEnvelope.Metadata(g.goalId,
                r.has("envelopeRevision") ? number(r, "envelopeRevision") : g.revision,
                r.has("envelopeDefinition") ? string(r, "envelopeDefinition") : g.definition,
                g.definitionVersion, g.unit, scope);
        Map<String, GoalReadEnvelope.Source> sources = new HashMap<>();
        sources.put(bm.value().source().sample().id, bm.value().source());
        sources.put(am.value().source().sample().id, am.value().source());
        var envelope = GoalReadEnvelope.map(p, metadata, sources);
        JsonObject out = response(envelope.value() == null ? "ENVELOPE_UNAVAILABLE" : "ENVELOPE", envelope);
        out.add("rawBaseline", tree(bm.value())); out.add("rawActual", tree(am.value()));
        return out;
    }
    @Test public void requestsHaveIndependentArithmeticOracleAndSerializedResponsesStayCurrent() throws Exception {
        JsonObject fixture = JsonParser.parseString(new String(Files.readAllBytes(root.resolve("requests-oracle.json")), StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject responses = new JsonObject();
        for (JsonElement item : fixture.getAsJsonArray("cases")) {
            JsonObject row = item.getAsJsonObject(), expected = row.getAsJsonObject("expected");
            String id = string(row, "id"); JsonObject actual = run(row.getAsJsonObject("request"));
            assertEquals(id, string(expected, "stage"), string(actual, "stage"));
            JsonObject result = actual.getAsJsonObject("result");
            if (expected.has("unavailable")) assertEquals(id, string(expected, "unavailable"), string(result, "unavailable"));
            if (expected.has("status")) {
                assertEquals(id, string(expected, "status"), string(result, "status"));
                assertEquals(id, string(expected, "code"), string(result.getAsJsonArray("errors").get(0).getAsJsonObject(), "code"));
            }
            if (string(expected, "stage").equals("ENVELOPE")) {
                JsonObject exact = result.getAsJsonObject("value").getAsJsonObject("progressExact");
                for (String key : List.of("actualDecimal", "rawProgressDecimal", "reason", "completion"))
                    assertEquals(id + "/" + key, expected.get(key), exact.get(key));
                assertEquals("DECIMAL128", string(exact, "precision"));
                assertTrue(result.getAsJsonObject("value").getAsJsonObject("goal").get("progress").isJsonNull());
            }
            responses.add(id, actual);
        }
        Path output = Paths.get("build/sp048-consumer-responses.json");
        Files.write(output, (GSON.toJson(responses) + "\n").getBytes(StandardCharsets.UTF_8));
        if (!"1".equals(System.getenv("SP048_EXPORT_SAMPLES")))
            assertEquals(JsonParser.parseString(new String(Files.readAllBytes(root.resolve("responses.json")), StandardCharsets.UTF_8)), responses);
    }
}
