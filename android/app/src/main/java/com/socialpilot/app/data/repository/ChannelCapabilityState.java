package com.socialpilot.app.data.repository;

import com.google.gson.*;
import com.socialpilot.app.domain.contract.social.ChannelCapability;
import java.util.*;

/** Versioned payload in the existing Channel column; legacy capability arrays remain readable.
 * The journal is independent of operation presence and is preserved by ordinary capability writes. */
final class ChannelCapabilityState {
    private final Gson gson = new Gson();
    final List<ChannelCapability> capabilities;
    String postEvidence;
    String postDecisionRef;
    InitialFollowerProbeState initialFollowerProbe;

    ChannelCapabilityState(String json) {
        JsonElement root = JsonParser.parseString(json);
        JsonArray values;
        if (root.isJsonArray()) {
            values = root.getAsJsonArray();
            postEvidence = "[]";
        } else {
            JsonObject envelope = root.getAsJsonObject();
            if (envelope.get("formatVersion").getAsInt() != 1)
                throw new IllegalStateException("Unsupported capability payload");
            values = envelope.getAsJsonArray("capabilities");
            postEvidence = envelope.getAsJsonArray("postMetricEvidence").toString();
            postDecisionRef = envelope.has("postDecisionRef") ? envelope.get("postDecisionRef").getAsString() : null;
            if (envelope.has("initialFollowerProbe")) {
                var probe = gson.fromJson(envelope.get("initialFollowerProbe"), InitialFollowerProbeState.class);
                initialFollowerProbe = new InitialFollowerProbeState(probe.attemptId(), probe.status(), probe.retryAfterAt());
            }
        }
        capabilities = new ArrayList<>();
        for (JsonElement value : values) {
            ChannelCapability item = gson.fromJson(value, ChannelCapability.class);
            capabilities.add(new ChannelCapability(item.operation, item.availability, item.reasonCode, item.verifiedAt));
        }
    }

    String encode() {
        if ("[]".equals(postEvidence) && postDecisionRef == null && initialFollowerProbe == null) return gson.toJson(capabilities);
        JsonObject envelope = new JsonObject();
        envelope.addProperty("formatVersion", 1);
        envelope.add("capabilities", gson.toJsonTree(capabilities));
        envelope.add("postMetricEvidence", JsonParser.parseString(postEvidence).getAsJsonArray());
        if (postDecisionRef != null) envelope.addProperty("postDecisionRef", postDecisionRef);
        if (initialFollowerProbe != null) envelope.add("initialFollowerProbe", gson.toJsonTree(initialFollowerProbe));
        return envelope.toString();
    }
}
