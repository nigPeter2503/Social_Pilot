package com.socialpilot.app.domain.analytics;

import com.socialpilot.app.domain.analytics.AnalyticsSource.*;
import com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.*;
import java.util.List;
import org.junit.Test;
import static com.socialpilot.app.data.repository.analytics.AnalyticsFixture.*;
import static org.junit.Assert.*;

/** SP-046: raw-input gaps beyond the pinned SP-046 suite. */
public final class AnalyticsCalculatorRegressionTest {
    @Test public void reusedSnapshotCannotProveChangeEvenWhenTimesDiffer() {
        Sample a = sample(REACTION, "p", START, 1L);
        Sample b = sample(REACTION, "p", END, 3L);
        MetricSource p = b.provenance();
        Sample reused = new Sample(REACTION, b.subject(), 3L, null,
                new MetricSource(a.provenance().snapshotId(), p.collectionId(), p.scope(), p.entityId(),
                        p.definitionId(), p.source(), p.sourceRef(), END, p.observedAtBasis(),
                        p.collectedAt(), null, null, p.providerApiVersion()), b.alignmentId());
        assertNull(AnalyticsCalculator.delta(a, reused, false).value());
        assertNull(AnalyticsCalculator.delta(a, sample(COMMENT, "p", END, 3L), false).value());
        assertNull(AnalyticsCalculator.delta(a, version(b, "v2"), false).value());
    }
    private Sample version(Sample s, String api) {
        MetricSource p = s.provenance();
        return new Sample(s.definition(), s.subject(), s.value(), s.missingReason(),
                new MetricSource(p.snapshotId(), p.collectionId(), p.scope(), p.entityId(), p.definitionId(),
                        p.source(), p.sourceRef(), p.observedAt(), p.observedAtBasis(), p.collectedAt(),
                        p.providerPeriodStart(), p.providerPeriodEnd(), api), s.alignmentId());
    }
    @Test public void rateRetainsEveryMissingComponentIncludingDenominator() {
        var r = AnalyticsCalculator.engagementRate(sample(REACTION, "p", END, 12L),
                sample(COMMENT, "p", END, 3L), sample(SHARE, "p", END, null), sample(IMPRESSION, "p", END, null));
        assertNull(r.value());
        assertEquals(CalculationReason.MISSING_COMPONENT, r.reason());
        assertEquals(List.of(new MissingDetail(SHARE.id(), MissingReason.PROVIDER_OMITTED),
                new MissingDetail(IMPRESSION.id(), MissingReason.PROVIDER_OMITTED)), r.missing());
        assertEquals(4, r.provenance().size());
    }
    @Test public void apiVersionMismatchRejectsPairAndComponents() {
        Sample a = sample(REACTION, "p", START, 1L), b = version(sample(REACTION, "p", END, 2L), "mock-v2");
        assertEquals(CalculationReason.INCOMPATIBLE_SOURCE, AnalyticsCalculator.delta(a, b, false).reason());
        assertEquals(CalculationReason.INCOMPATIBLE_SOURCE,
                AnalyticsCalculator.componentCompatibility(sample(COMMENT, "p", END, 2L), b));
    }
    @Test public void unitMismatchWithSameDefinitionIdIsNotCompatible() {
        Definition percent = new Definition(REACTION.id(), Key.REACTION, Kind.CUMULATIVE, Subject.POST, "PERCENT", List.of());
        assertEquals(CalculationReason.INCOMPATIBLE_DEFINITION, AnalyticsCalculator.pairCompatibility(
                sample(REACTION, "p", START, 1L), sample(percent, "p", END, 2L)));
        assertEquals(CalculationReason.INCOMPATIBLE_DEFINITION, AnalyticsCalculator.componentCompatibility(
                sample(COMMENT, "p", END, 1L), sample(percent, "p", END, 2L)));
    }
    @Test public void alignedPeriodComponentsStillRequireValidProviderBounds() {
        Definition r = def("period-r", Key.REACTION, Kind.PERIOD, Subject.POST);
        Definition c = def("period-c", Key.COMMENT, Kind.PERIOD, Subject.POST);
        Definition s = def("period-s", Key.SHARE, Kind.PERIOD, Subject.POST);
        for (Long[] bounds : new Long[][] {{null, null}, {END, START}, {END, END}}) {
            var result = AnalyticsCalculator.engagement(
                    sample(r, "p", END, 12L, SCOPE, EvidenceSource.MO_PHONG, "aligned", bounds[0], bounds[1], ObservedAtBasis.PROVIDER),
                    sample(c, "p", END, 3L, SCOPE, EvidenceSource.MO_PHONG, "aligned", bounds[0], bounds[1], ObservedAtBasis.PROVIDER),
                    sample(s, "p", END, 5L, SCOPE, EvidenceSource.MO_PHONG, "aligned", bounds[0], bounds[1], ObservedAtBasis.PROVIDER));
            assertNull(result.value());
            assertEquals(CalculationReason.INCOMPATIBLE_PERIOD, result.reason());
        }
    }
    @Test public void periodEndMismatchIsRejectedEvenWithMatchingAlignment() {
        Sample a = sample(REACTION, "p", END, 1L, SCOPE, EvidenceSource.MO_PHONG, "w", START, END, ObservedAtBasis.PROVIDER);
        Sample b = sample(COMMENT, "p", END, 1L, SCOPE, EvidenceSource.MO_PHONG, "w", START, END - 1, ObservedAtBasis.PROVIDER);
        assertEquals(CalculationReason.INCOMPATIBLE_PERIOD, AnalyticsCalculator.componentCompatibility(a, b));
    }
    @Test public void sequentialEndpointClocksCannotBeAlignedByCollectionNameOrApprovalAlone() {
        java.util.function.Function<Sample, Sample> sameCollection = value -> {
            MetricSource p = value.provenance();
            return new Sample(value.definition(), value.subject(), value.value(), value.missingReason(),
                    new MetricSource(p.snapshotId(), "MO_PHONG-same-T2", p.scope(), p.entityId(), p.definitionId(),
                            p.source(), p.sourceRef(), p.observedAt(), p.observedAtBasis(), p.collectedAt(),
                            p.providerPeriodStart(), p.providerPeriodEnd(), p.providerApiVersion()), "MO_PHONG-reviewed-window");
        };
        Sample reaction = sameCollection.apply(sample(REACTION, "p", END, 12L));
        Sample comment = sameCollection.apply(sample(COMMENT, "p", END + 1, 3L));
        Sample share = sameCollection.apply(sample(SHARE, "p", END + 2, 5L));
        var result = AnalyticsCalculator.engagement(reaction, comment, share);
        assertNull(result.value());
        assertEquals(CalculationReason.INCOMPATIBLE_PERIOD, result.reason());
        assertEquals(List.of(END, END + 1, END + 2), result.provenance().stream().map(MetricSource::observedAt).toList());
    }
    @Test public void exactEngagementCountAboveDoubleIntegerRange() {
        var e = AnalyticsCalculator.engagement(sample(REACTION, "p", END, 9007199254740993L),
                sample(COMMENT, "p", END, 1L), sample(SHARE, "p", END, 1L));
        assertEquals(Long.valueOf(9007199254740995L), e.value());
        assertNull(e.reason());
    }
    @Test public void missingCurrentRetainsItsReasonAndBaselineProvenance() {
        var d = AnalyticsCalculator.delta(sample(FOLLOWER, SCOPE.channelId(), START, 0L),
                sample(FOLLOWER, SCOPE.channelId(), END, null), true);
        assertEquals(CalculationReason.MISSING_CURRENT, d.reason());
        assertEquals(List.of(new MissingDetail(FOLLOWER.id(), MissingReason.PROVIDER_OMITTED)), d.missing());
        assertEquals(2, d.provenance().size());
    }
    @Test public void freshnessArithmeticDoesNotOverflowAcrossLongBounds() {
        assertTrue(AnalyticsCalculator.freshness(Long.MIN_VALUE, Long.MAX_VALUE, 1).isStale());
        assertFalse(AnalyticsCalculator.freshness(Long.MAX_VALUE, Long.MIN_VALUE, 1).isStale());
    }
}
