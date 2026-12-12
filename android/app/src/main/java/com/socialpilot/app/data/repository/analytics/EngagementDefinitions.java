package com.socialpilot.app.data.repository.analytics;

import com.google.gson.Gson;
import com.socialpilot.app.data.local.snapshot.MetricDefinition;
import com.socialpilot.app.data.remote.social.PostRequest;
import com.socialpilot.app.domain.analytics.AnalyticsSource.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/** Local formula proposals, not provider definitions, permissions or alignment evidence. */
public final class EngagementDefinitions {
    public static final String AGGREGATION = "LOCAL_DERIVED_V1";
    public record Formula(MetricDefinition descriptor, Definition definition) {}
    private EngagementDefinitions() {}

    /** Both comment filters remain distinct; consumers must select one explicitly. */
    public static List<Formula> facebook(Map<PostRequest.Query, List<MetricDefinition>> operations) {
        List<Formula> result = new ArrayList<>();
        for (PostRequest.Query comments : List.of(PostRequest.Query.FB_COMMENTS_TOPLEVEL, PostRequest.Query.FB_COMMENTS_STREAM)) {
            List<MetricDefinition> components = List.of(one(operations, PostRequest.Query.FB_REACTIONS),
                    one(operations, comments), one(operations, PostRequest.Query.FB_SHARES));
            result.add(formula(Key.ENGAGEMENT, components));
            List<MetricDefinition> rate = new ArrayList<>(components);
            rate.add(one(operations, PostRequest.Query.FB_IMPRESSIONS));
            result.add(formula(Key.ENGAGEMENT_RATE, rate));
        }
        return List.copyOf(result);
    }

    private static MetricDefinition one(Map<PostRequest.Query, List<MetricDefinition>> operations, PostRequest.Query query) {
        List<MetricDefinition> values = operations.get(query);
        if (values == null || values.size() != 1) throw new IllegalArgumentException("Explicit connector definition required");
        return values.get(0);
    }

    private static Formula formula(Key key, List<MetricDefinition> components) {
        List<String> expected = key == Key.ENGAGEMENT
                ? List.of("REACTION_COUNT", "COMMENT_COUNT", "SHARE_COUNT")
                : List.of("REACTION_COUNT", "COMMENT_COUNT", "SHARE_COUNT", "IMPRESSION_COUNT");
        boolean cumulative = true;
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < components.size(); i++) {
            MetricDefinition component = components.get(i);
            if (!expected.get(i).equals(component.metricKey()) || !"POST".equals(component.entityType())
                    || !"COUNT".equals(component.unit()) || !component.componentDefinitionIds().isEmpty())
                throw new IllegalArgumentException("Explicit raw component required");
            cumulative &= "CUMULATIVE".equals(component.measurementKind());
            ids.add(component.definitionId());
        }
        Kind kind = cumulative ? Kind.CUMULATIVE : Kind.UNVERIFIED;
        String unit = key == Key.ENGAGEMENT ? "COUNT" : "PERCENT";
        String policy = key == Key.ENGAGEMENT ? "reaction+comment+share" : "100*(reaction+comment+share)/impression";
        String id = "analytics-facebook-" + key.name().toLowerCase(Locale.ROOT) + "-v1-"
                + digest(new Gson().toJson(List.of(policy, ids, kind.name(), unit, "reviewed-alignment-required")));
        MetricDefinition descriptor = new MetricDefinition(id, key.name(), unit, "POST", kind.name(),
                AGGREGATION, null, policy, "REVIEWED_COMPONENT_ALIGNMENT_REQUIRED", false, ids);
        return new Formula(descriptor, new Definition(id, key, kind, Subject.POST, unit, ids));
    }

    private static String digest(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder();
            for (byte b : hash) result.append(String.format(Locale.ROOT, "%02x", b & 255));
            return result.toString();
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException("SHA-256 unavailable", impossible); }
    }
}
