package com.socialpilot.app.data.repository.analytics;

import com.socialpilot.app.data.local.snapshot.MetricDefinition;
import com.socialpilot.app.data.local.analytics.SnapshotProjectionInputs;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.domain.analytics.AnalyticsSource.*;
import com.socialpilot.app.domain.contract.analytics.*;
import com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.*;
import com.socialpilot.app.domain.contract.social.Platform;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** Canonical formula wiring plus explicitly labelled MO_PHONG arithmetic; no HTTP. */
public class EngagementDefinitionsTest {
    private Map<PostRequest.Query, List<MetricDefinition>> operations(String version) {
        Map<PostRequest.Query, List<MetricDefinition>> result = new LinkedHashMap<>();
        for (var query : List.of(PostRequest.Query.FB_REACTIONS, PostRequest.Query.FB_COMMENTS_TOPLEVEL,
                PostRequest.Query.FB_COMMENTS_STREAM, PostRequest.Query.FB_SHARES, PostRequest.Query.FB_IMPRESSIONS))
            result.put(query, SnapshotReading.expectedDefinitions(new PostRequest(FollowerRequest.Account.FACEBOOK_PAGE,
                    "A", 1, "QA-owner", "QA-post", version, "QA", query, null)));
        return result;
    }
    private EngagementDefinitions.Formula selected(Map<PostRequest.Query, List<MetricDefinition>> operations, Key key) {
        return EngagementDefinitions.facebook(operations).stream().filter(f -> f.definition().key() == key
                && f.definition().components().get(1).contains("FB_COMMENTS_TOPLEVEL")).findFirst().orElseThrow();
    }
    @Test public void commentFiltersHaveDifferentIdsAndExactOrderedComponents() {
        var ops = operations("v27.0"); var formulas = EngagementDefinitions.facebook(ops);
        assertEquals(4, formulas.size()); Set<String> ids = new HashSet<>();
        for (var formula : formulas) {
            assertTrue(ids.add(formula.definition().id()));
            assertEquals(ops.get(PostRequest.Query.FB_REACTIONS).get(0).definitionId(), formula.definition().components().get(0));
            assertEquals(ops.get(PostRequest.Query.FB_SHARES).get(0).definitionId(), formula.definition().components().get(2));
            assertFalse(formula.definition().components().toString().matches(".*(FB_LIKES|REACH|VIEW).*"));
            assertNull(formula.descriptor().providerMetricName());
        }
    }
    @Test public void idsAreStableAndPinVersion() {
        var a = selected(operations("v27.0"), Key.ENGAGEMENT);
        assertEquals(a, selected(operations("v27.0"), Key.ENGAGEMENT));
        assertNotEquals(a.definition().id(), selected(operations("v28.0"), Key.ENGAGEMENT).definition().id());
    }
    @Test public void defaultImpressionNeverBecomesVerifiedByBeingInARateFormula() {
        var formula = selected(operations("v27.0"), Key.ENGAGEMENT_RATE);
        assertEquals(Kind.UNVERIFIED, formula.definition().kind());
        assertEquals("UNVERIFIED", formula.descriptor().measurementKind());
    }
    @Test public void incompleteExplicitMappingCannotUseAnAlias() {
        var ops = operations("v27.0"); ops.remove(PostRequest.Query.FB_REACTIONS);
        assertThrows(IllegalArgumentException.class, () -> EngagementDefinitions.facebook(ops));
    }
    @Test public void descriptorMustMatchTypedFormulaAndOrderedRawKeys() {
        var ops = operations("v27.0"); var formula = selected(ops, Key.ENGAGEMENT);
        List<MetricDefinition> entries = new ArrayList<>(); ops.values().forEach(entries::addAll); entries.add(formula.descriptor());
        new SnapshotProjectionInputs(null, null, null, FollowerResult.Source.MO_PHONG,
                entries, List.of(formula.definition()), Map.of(), (s, m) -> null);
        assertThrows(IllegalArgumentException.class, () -> new SnapshotProjectionInputs(null, null, null,
                FollowerResult.Source.MO_PHONG, entries, List.of(), Map.of(), (s, m) -> null));
        var f = formula.definition(); List<String> wrong = new ArrayList<>(f.components()); Collections.swap(wrong, 0, 1);
        var typed = new Definition(f.id(), f.key(), f.kind(), f.subject(), f.unit(), wrong);
        assertThrows(IllegalArgumentException.class, () -> new SnapshotProjectionInputs(null, null, null,
                FollowerResult.Source.MO_PHONG, entries, List.of(typed), Map.of(), (s, m) -> null));
    }

    private CalculatedValue calculate(Key key, boolean aligned, boolean missing, long impressionDelta) {
        var ops = operations("v27.0");
        // Only the MO_PHONG fixture supplies verified impression semantics. Production stays UNVERIFIED.
        var old = ops.get(PostRequest.Query.FB_IMPRESSIONS).get(0);
        ops.put(PostRequest.Query.FB_IMPRESSIONS, List.of(new MetricDefinition("QA-verified-impression", old.metricKey(),
                "COUNT", "POST", "CUMULATIVE", "TOTAL", "QA_NO_HTTP", "QA-only", "QA-only", false, List.of())));
        var formula = selected(ops, key); var scope = new DashboardQuery.ChannelScope(Platform.FACEBOOK, "A", 1);
        var query = new DashboardQuery(List.of(scope), formula.definition().id(), 100, 300, "Asia/Ho_Chi_Minh",
                new DashboardQuery.Cohort(List.of("p")), DashboardQuery.Grouping.TOPIC, 10);
        List<Definition> definitions = new ArrayList<>(); List<Sample> samples = new ArrayList<>();
        long[][] numbers = {{10, 2, 1, 100}, {17, 5, 3, 100 + impressionDelta}};
        for (int i = 0; i < formula.definition().components().size(); i++) {
            String id = formula.definition().components().get(i);
            MetricDefinition raw = ops.values().stream().flatMap(Collection::stream).filter(d -> d.definitionId().equals(id)).findFirst().orElseThrow();
            Key rawKey = Key.valueOf(raw.metricKey().replace("_COUNT", ""));
            Definition d = new Definition(id, rawKey, Kind.CUMULATIVE, Subject.POST, "COUNT", List.of()); definitions.add(d);
            for (int point = 0; point < 2; point++) {
                if (missing && i == 2 && point == 0) continue;
                long at = point == 0 ? 100 : 300;
                MetricSource source = new MetricSource("QA-snapshot-" + at, "QA-collection-" + at, scope, "p", id,
                        EvidenceSource.MO_PHONG, "QA_NO_HTTP", at, ObservedAtBasis.COLLECTION, at, null, null, "v27.0");
                samples.add(new Sample(d, Subject.POST, numbers[point][i], null, source, aligned ? "QA-reviewed-window-" + at : null));
            }
        }
        definitions.add(formula.definition());
        var batch = new Batch(true, EvidenceSource.MO_PHONG, definitions, List.of(),
                List.of(new DashboardData.PostMetadata(scope, "p", "QA", 50L, null, null)), samples,
                new Attempt(UUID.randomUUID().toString(), 300L, 300L, SyncState.IDLE, false, List.of()));
        var data = new AnalyticsProjector(172800000).project(query, batch, EvidenceSource.MO_PHONG, 400);
        return data.postMetrics().get(0).calculated().stream().filter(v -> v.definitionId().equals(query.metricDefinitionId())).findFirst().orElseThrow();
    }
    @Test public void alignedFixtureEngagementMatchesHandTotal() { assertEquals(12L, calculate(Key.ENGAGEMENT, true, false, 200).value()); }
    @Test public void alignedFixtureRateUsesDeltaRatioNotAveragePercent() { assertEquals(6.0, calculate(Key.ENGAGEMENT_RATE, true, false, 200).value()); }
    @Test public void zeroDenominatorIsNullWithReason() {
        var result = calculate(Key.ENGAGEMENT_RATE, true, false, 0);
        assertNull(result.value()); assertEquals(CalculationReason.ZERO_DENOMINATOR, result.reason());
    }
    @Test public void identicalClocksWithoutAlignmentDoNotProduceEngagement() {
        var result = calculate(Key.ENGAGEMENT, false, false, 200);
        assertNull(result.value()); assertEquals(CalculationReason.INCOMPATIBLE_PERIOD, result.reason());
    }
    @Test public void missingShareBaselineIsAGap() {
        var result = calculate(Key.ENGAGEMENT, true, true, 200);
        assertNull(result.value()); assertEquals(CalculationReason.MISSING_BASELINE, result.reason());
    }
}
