package com.socialpilot.app.data.repository.analytics;

import com.socialpilot.app.data.local.analytics.SnapshotProjectionInputs;
import com.socialpilot.app.data.local.snapshot.MetricDefinition;
import com.socialpilot.app.data.remote.social.FollowerResult.Source;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

/** Registry boundary must reject tempting provider aliases before a production source is bound. */
public class SnapshotProjectionRegistryTest {
    private static MetricDefinition definition(String key, String aggregation, String window) {
        return new MetricDefinition("pinned-v1", key, "COUNT", "POST", "CUMULATIVE", aggregation,
                "provider-name", null, window, false, List.of());
    }
    private static void bind(MetricDefinition... entries) {
        new SnapshotProjectionInputs(null, null, null, Source.MO_PHONG, List.of(entries), List.of(), Map.of(), (s, m) -> null);
    }
    @Test public void viewsLikesAndUniqueViewersAreNotImpressionOrReaction() {
        for (String alias : List.of("MEDIA_VIEW_COUNT", "UNIQUE_MEDIA_VIEWER_COUNT", "LIKE_COUNT", "PROVIDER_LIKE_COUNT", "MEMBERS_REACHED_COUNT")) {
            assertThrows(IllegalArgumentException.class, () -> bind(definition(alias, "TOTAL", "LIFETIME")));
        }
    }
    @Test public void reachRequiresPinnedDistinctLifetimeSemantics() {
        bind(definition("REACH_COUNT", "DISTINCT_TOTAL", "LIFETIME"));
        assertThrows(IllegalArgumentException.class, () -> bind(definition("REACH_COUNT", "TOTAL", "LIFETIME")));
        assertThrows(IllegalArgumentException.class, () -> bind(definition("REACH_COUNT", "DISTINCT_TOTAL", "DAY")));
    }
    @Test public void duplicateDefinitionIdentityCannotReplaceRegistry() {
        var original = definition("REACTION_COUNT", "TOTAL", "LIFETIME");
        var changed = definition("IMPRESSION_COUNT", "TOTAL", "LIFETIME");
        assertThrows(IllegalArgumentException.class, () -> bind(original, changed));
    }
}
