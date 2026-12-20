package com.socialpilot.app.core;

import com.google.gson.*;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.*;

/** TEST-ONLY proposal: bounded observation index, never the production aligned E/impression ER.
 * Arithmetic does not approve a policy, verify ownership/grants, allocate IDs, persist or send IO. */
public final class Sp046ObservedPolicyProposal {
    public static final boolean PRODUCTION_ENABLED = false;
    public static final long MAX_SPAN_MILLIS = 30_000;
    public static final String E_ID = "proposal-fb-observed-engagement-total-top-level-window30s-v1";
    public static final String RATE_ID = "proposal-fb-observed-engagement-per-current-page-follower-window30s-v1";
    public enum Kind { REACTION, COMMENT_TOPLEVEL, SHARE, FOLLOWER }
    public enum Reason { MISSING_COMPONENT, INCOMPATIBLE_SCOPE, INCOMPATIBLE_DEFINITION,
        INCOMPATIBLE_SOURCE, INVALID_TIME_ORDER, OBSERVATION_WINDOW_EXCEEDED, ZERO_DENOMINATOR, COUNT_OVERFLOW }
    public record Scope(String channelId, String accountId, long revision, String apiVersion, String grantDigest) {
        public Scope {
            if (channelId == null || channelId.isBlank() || accountId == null || accountId.isBlank()
                    || revision < 1 || apiVersion == null || !apiVersion.matches("v[0-9]+\\.[0-9]+")
                    || grantDigest == null || !grantDigest.matches("[0-9a-f]{64}")) throw new IllegalArgumentException("Scope");
        }
    }
    public record Context(Scope scope, String localPostId, String externalPostId) {
        public Context { Objects.requireNonNull(scope); if (localPostId == null || localPostId.isBlank()
                || externalPostId == null || externalPostId.isBlank()) throw new IllegalArgumentException("Post identity"); }
    }
    public record Observation(Kind kind, Scope scope, String entityId, String definitionId, Long value,
            String missingReason, long observedAt, long collectedAt, String observedAtBasis, String source,
            String snapshotId, String collectionId, String sourceRef) {
        public Observation {
            Objects.requireNonNull(kind); Objects.requireNonNull(scope);
            for (String text : new String[]{entityId, definitionId, snapshotId, collectionId, sourceRef})
                if (text == null || text.isBlank()) throw new IllegalArgumentException("Provenance required");
            if ((value == null) != (missingReason != null) || value != null && value < 0
                    || observedAt < 0 || collectedAt < observedAt || !"COLLECTION".equals(observedAtBasis)
                    || !("API_THAT".equals(source) || "MO_PHONG".equals(source)))
                throw new IllegalArgumentException("Observation");
        }
    }
    public record Window(long start, long end) {}
    public record Candidate(Context context, String engagementDefinitionId, String rateDefinitionId,
            Long observedEngagement, Reason engagementReason, Double perCurrentFollowerPercent, Reason rateReason,
            Window engagementObservationWindow, Window rateObservationWindow,
            List<Observation> inputs, String acceptance, String timeSemantics, boolean providerAtomicSnapshot) {
        public Candidate { inputs = List.copyOf(inputs); }
    }
    public record BundleCounts(long reactions, long commentsTopLevel, long shares) {}
    private Sp046ObservedPolicyProposal() {}

    public static String rawDefinition(Kind kind, String version) {
        return kind == Kind.FOLLOWER ? "follower-FACEBOOK_PAGE-" + version + "-v1"
                : "post-FACEBOOK_PAGE-" + (kind == Kind.REACTION ? "FB_REACTIONS-REACTION_COUNT"
                : kind == Kind.COMMENT_TOPLEVEL ? "FB_COMMENTS_TOPLEVEL-COMMENT_COUNT" : "FB_SHARES-SHARE_COUNT")
                + "-" + version + "-CUMULATIVE-v1";
    }
    private static Reason validate(Context context, List<Observation> inputs) {
        Set<Kind> kinds = new HashSet<>(); String source = null;
        for (var input : inputs) {
            if (!kinds.add(input.kind())) return Reason.INCOMPATIBLE_DEFINITION;
            if (!context.scope().equals(input.scope()) || !Objects.equals(input.entityId(),
                    input.kind() == Kind.FOLLOWER ? context.scope().channelId() : context.localPostId()))
                return Reason.INCOMPATIBLE_SCOPE;
            if (!rawDefinition(input.kind(), context.scope().apiVersion()).equals(input.definitionId()))
                return Reason.INCOMPATIBLE_DEFINITION;
            if (source != null && !source.equals(input.source())) return Reason.INCOMPATIBLE_SOURCE;
            source = input.source();
        }
        return null;
    }
    private static Window window(List<Observation> inputs) {
        long start = Long.MAX_VALUE, end = 0;
        for (var input : inputs) { start = Math.min(start, input.observedAt()); end = Math.max(end, input.collectedAt()); }
        return new Window(start, end);
    }
    public static Candidate calculate(Context context, List<Observation> postCounters, Observation follower) {
        List<Observation> post = List.copyOf(postCounters), all = new ArrayList<>(post);
        if (follower != null) all.add(follower);
        Reason eReason = validate(context, post); Long total = null; Window eWindow = post.isEmpty() ? null : window(post);
        boolean hasAll = post.size() == 3;
        Set<Kind> kinds = new HashSet<>(); for (var input : post) { kinds.add(input.kind()); hasAll &= input.value() != null; }
        hasAll &= kinds.equals(Set.of(Kind.REACTION, Kind.COMMENT_TOPLEVEL, Kind.SHARE));
        if (eReason == null && !hasAll) eReason = Reason.MISSING_COMPONENT;
        if (eReason == null && eWindow.end() - eWindow.start() > MAX_SPAN_MILLIS) eReason = Reason.OBSERVATION_WINDOW_EXCEEDED;
        if (eReason == null) try {
            total = 0L; for (var input : post) total = Math.addExact(total, input.value());
        } catch (ArithmeticException overflow) { total = null; eReason = Reason.COUNT_OVERFLOW; }
        Double rate = null; Reason rReason = eReason; Window rWindow = follower == null || post.isEmpty() ? null : window(all);
        if (rReason == null) rReason = validate(context, all);
        if (rReason == null && (follower == null || follower.kind() != Kind.FOLLOWER || follower.value() == null)) rReason = Reason.MISSING_COMPONENT;
        if (rReason == null && rWindow.end() - rWindow.start() > MAX_SPAN_MILLIS) rReason = Reason.OBSERVATION_WINDOW_EXCEEDED;
        if (rReason == null && follower.value() == 0) rReason = Reason.ZERO_DENOMINATOR;
        if (rReason == null) rate = BigDecimal.valueOf(total).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(follower.value()), MathContext.DECIMAL128).doubleValue();
        return new Candidate(context, E_ID + "-" + context.scope().apiVersion(), RATE_ID + "-" + context.scope().apiVersion(), total, eReason, rate, rReason, eWindow, rWindow,
                all, "PROPOSED_NOT_ACCEPTED_NOT_PRODUCTION", "CLIENT_OBSERVATION_WINDOW_NOT_PROVIDER_MEASUREMENT_TIME", false);
    }
    public static long netObservedChange(Candidate first, Candidate second) {
        if (!first.context().equals(second.context()) || first.observedEngagement() == null
                || second.observedEngagement() == null || first.engagementObservationWindow().end()
                >= second.engagementObservationWindow().start()) throw new IllegalArgumentException("Incompatible observation pairs");
        if (!first.inputs().get(0).source().equals(second.inputs().get(0).source())) throw new IllegalArgumentException("Source");
        return Math.subtractExact(second.observedEngagement(), first.observedEngagement());
    }
    private static JsonObject safeBody(int status, String body, String expectedId) {
        if (status != 200 || body == null || body.length() > 65_536 || body.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 65_536) throw new IllegalArgumentException("HTTP or size rejected");
        JsonElement parsed = JsonParser.parseString(body);
        if (!parsed.isJsonObject() || hasError(parsed, 0)) throw new IllegalArgumentException("Provider body rejected");
        JsonObject root = parsed.getAsJsonObject(); JsonElement id = root.get("id");
        if (id == null || !id.isJsonPrimitive() || !id.getAsJsonPrimitive().isString()
                || !expectedId.equals(id.getAsString())) throw new IllegalArgumentException("Exact identity required");
        return root;
    }
    private static boolean hasError(JsonElement value, int depth) {
        if (depth > 16) return true;
        if (value.isJsonObject()) {
            if (value.getAsJsonObject().has("error")) return true;
            for (var entry : value.getAsJsonObject().entrySet()) if (hasError(entry.getValue(), depth + 1)) return true;
        } else if (value.isJsonArray()) for (var child : value.getAsJsonArray()) if (hasError(child, depth + 1)) return true;
        return false;
    }
    private static long count(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException("Explicit numeric counter required");
        long n = new BigDecimal(value.getAsString()).longValueExact();
        if (n < 0) throw new IllegalArgumentException("Negative counter"); return n;
    }
    private static long summary(JsonObject root, String edge) {
        JsonObject object = root.getAsJsonObject(edge);
        if (object == null || !object.has("data") || !object.get("data").isJsonArray()
                || !object.getAsJsonArray("data").isEmpty()) throw new IllegalArgumentException("Aggregate-only empty data required");
        return count(object.getAsJsonObject("summary").get("total_count"));
    }
    public static BundleCounts parseBundle(int http, String body, String expectedPost) {
        JsonObject root = safeBody(http, body, expectedPost);
        return new BundleCounts(summary(root, "reactions"), summary(root, "comments"), count(root.getAsJsonObject("shares").get("count")));
    }
    public static long parseFollower(int http, String body, String expectedPage) {
        return count(safeBody(http, body, expectedPage).get("followers_count"));
    }
}
