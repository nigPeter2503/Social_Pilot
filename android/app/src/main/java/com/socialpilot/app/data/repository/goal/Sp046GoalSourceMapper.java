package com.socialpilot.app.data.repository.goal;

import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.domain.goal.*;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

/** Unbound SP046 source adapter. Registry/quality decisions must come from the producer. */
public final class Sp046GoalSourceMapper {
    public enum Unavailable { MISSING_METADATA, SCOPE_MISMATCH, DEFINITION_MISMATCH,
        SOURCE_MISMATCH, INVALID_TIME, INVALID_COUNT, DELTA_EVIDENCE_REQUIRED }
    /** Explicit immutable registry entry; never parse a version from an opaque definition ID. */
    public record Registry(MetricDefinition definition, String definitionVersion) {}
    /** Unknown quality is not equivalent to fresh/full/no-reset. */
    public record Quality(Boolean fullCoverage, Boolean stale, Boolean reset) {}
    /** Retain the original evidence, including basis, provider window and missing reason. */
    public record Mapped(GoalReadEnvelope.Source source, Snapshot snapshot, MetricSample raw) {}
    public record Result(Mapped value, Unavailable unavailable) {}

    private Sp046GoalSourceMapper() {}

    public static Result map(GoalDefinition goal, GoalReadEnvelope.Scope currentScope,
            Snapshot snapshot, MetricSample raw, Registry registry, Quality quality) {
        if (goal == null || currentScope == null || currentScope.channel() == null
                || currentScope.channel().platform() == null || !text(currentScope.channel().channelId())
                || currentScope.channel().connectionRevision() < 1 || currentScope.accountType() == null
                || !text(currentScope.scopeKey()) || !text(currentScope.externalAccountId())
                || snapshot == null || snapshot.scope() == null || snapshot.key() == null
                || raw == null || raw.definition() == null || registry == null || registry.definition() == null
                || !text(registry.definitionVersion()) || quality == null || quality.fullCoverage() == null
                || quality.stale() == null || quality.reset() == null)
            return absent(Unavailable.MISSING_METADATA);
        Snapshot.Scope s = snapshot.scope();
        if (s.account() == null || s.platform() != s.account().platform
                || s.platform() != currentScope.channel().platform() || s.account().type != currentScope.accountType()
                || !Objects.equals(s.channelId(), currentScope.channel().channelId())
                || !Objects.equals(s.externalAccountId(), currentScope.externalAccountId())
                || s.connectionRevision() != currentScope.channel().connectionRevision()
                || !Objects.equals(goal.scope, currentScope.scopeKey())
                || goal.connectionRevision != s.connectionRevision()) return absent(Unavailable.SCOPE_MISMATCH);
        MetricDefinition d = raw.definition();
        if (!text(d.definitionId()) || !text(d.unit()) || !text(d.metricKey())
                || !text(d.measurementKind()) || !text(d.entityType()) || !text(d.aggregation()))
            return absent(Unavailable.MISSING_METADATA);
        if (!d.equals(registry.definition()) || !Objects.equals(goal.definition, d.definitionId())
                || !Objects.equals(goal.definitionVersion, registry.definitionVersion())
                || !Objects.equals(goal.unit, d.unit())) return absent(Unavailable.DEFINITION_MISMATCH);
        if (!text(snapshot.snapshotId()) || !text(snapshot.key().collectionId()) || !text(raw.sourceRef())
                || !text(raw.providerApiVersion()) || !text(raw.observedAtBasis()))
            return absent(Unavailable.MISSING_METADATA);
        if (snapshot.source() == null || snapshot.source() != raw.source()
                || !Objects.equals(snapshot.key().channelId(), s.channelId()) || !snapshot.samples().contains(raw)
                || snapshot.samples().stream().filter(x -> Objects.equals(x.definition(), d)
                    && Objects.equals(x.providerPeriodStart(), raw.providerPeriodStart())
                    && Objects.equals(x.providerPeriodEnd(), raw.providerPeriodEnd())).count() != 1
                || (raw.value() == null) != text(raw.missingReason())) return absent(Unavailable.SOURCE_MISMATCH);
        if (snapshot.collectionStartedAt() < 0 || raw.observedAt() < 0
                || raw.collectedAt() < raw.observedAt() || raw.collectedAt() < snapshot.collectionStartedAt()
                || raw.collectedAt() > snapshot.collectedAt()
                || !("PROVIDER".equals(raw.observedAtBasis()) || "COLLECTION".equals(raw.observedAtBasis())))
            return absent(Unavailable.INVALID_TIME);
        if (raw.value() != null && raw.value() < 0) return absent(Unavailable.INVALID_COUNT);
        // Neither a raw cumulative counter nor an observed engagement sum proves a period DELTA.
        if (goal.kind == GoalDefinition.Kind.ENGAGEMENT_INCREASE)
            return absent(Unavailable.DELTA_EVIDENCE_REQUIRED);
        if (goal.kind != GoalDefinition.Kind.FOLLOWER_LEVEL || !"FOLLOWER_COUNT".equals(d.metricKey())
                || !"GAUGE".equals(d.measurementKind()) || !"COUNT".equals(d.unit())
                || !"LATEST".equals(d.aggregation())
                || !"CHANNEL".equals(d.entityType()) || !goal.cohort.isEmpty()
                || snapshot.key().subjectType() != Snapshot.Subject.CHANNEL
                || !Objects.equals(snapshot.key().subjectId(), s.channelId())
                || raw.providerPeriodStart() != null || raw.providerPeriodEnd() != null)
            return absent(Unavailable.DEFINITION_MISMATCH);
        String id = identity(snapshot, raw, currentScope, registry.definitionVersion());
        GoalSample sample = new GoalSample(id, goal.scope, goal.connectionRevision, goal.definition,
                goal.definitionVersion, goal.unit, goal.kind,
                raw.value() == null ? null : BigDecimal.valueOf(raw.value()), raw.observedAt(),
                raw.observedAt(), raw.observedAt(), quality.fullCoverage(), quality.stale(), quality.reset(), goal.cohort);
        GoalReadEnvelope.Source source = new GoalReadEnvelope.Source(sample, currentScope,
                snapshot.source().name(), snapshot.snapshotId(), snapshot.key().collectionId(),
                raw.sourceRef(), raw.collectedAt());
        return new Result(new Mapped(source, snapshot, raw), null);
    }

    private static String identity(Snapshot s, MetricSample r, GoalReadEnvelope.Scope scope, String version) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String field : Arrays.asList("sp048-source/1", s.source().name(), scope.scopeKey(),
                    s.scope().platform().name(), s.scope().account().name(), s.scope().externalAccountId(),
                    s.scope().channelId(), Long.toString(s.scope().connectionRevision()), s.snapshotId(),
                    s.key().collectionId(), s.key().subjectType().name(), s.key().subjectId(),
                    r.definition().definitionId(), version, r.definition().unit(), r.providerApiVersion(),
                    Long.toString(r.observedAt()), r.observedAtBasis())) {
                byte[] bytes = field.getBytes(StandardCharsets.UTF_8);
                digest.update(ByteBuffer.allocate(4).putInt(bytes.length).array());
                digest.update(bytes);
            }
            StringBuilder hex = new StringBuilder("sp048-source:");
            for (byte b : digest.digest()) hex.append(String.format(Locale.ROOT, "%02x", b & 255));
            return hex.toString();
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    private static boolean text(String value) { return value != null && !value.trim().isEmpty(); }
    private static Result absent(Unavailable reason) { return new Result(null, reason); }
}
