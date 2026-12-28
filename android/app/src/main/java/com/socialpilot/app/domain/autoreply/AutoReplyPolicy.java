package com.socialpilot.app.domain.autoreply;
import java.util.*;

/** Pure draft eligibility. No transport, worker, persistence or production registration. */
public final class AutoReplyPolicy {
    public enum Label { QUESTION, PRAISE, FEEDBACK, NEGATIVE, SPAM, UNKNOWN }
    public enum Prior { NEVER, SUCCESS, UNKNOWN, IN_FLIGHT }
    public enum Reason { ELIGIBLE, OFF, STALE_CONFIG, STALE_SCOPE, NO_GRANT, UNKNOWN_PARENT,
        PRIOR_OUTCOME, PII, UNCERTAIN, LABEL_DENIED, EVALUATION_MISSING, FAQ_NOT_APPROVED,
        CONTENT_MISSING, QUOTA, INVALID_INPUT }
    public static final class Config {
        public final String channel, scope, evaluationVersion, faqVersion, zoneId;
        public final long connectionRevision, version;
        public final boolean enabled;
        public final int dailyLimit;
        public final Map<String, String> approvedFaq;
        public Config(String channel, String scope, long connectionRevision, long version,
                boolean enabled, int dailyLimit, String evaluationVersion, String faqVersion,
                Map<String, String> approvedFaq, String zoneId) {
            if (channel == null || scope == null || connectionRevision < 1 || version < 1
                    || dailyLimit < 0 || dailyLimit > 10 || !Arrays.asList(TimeZone.getAvailableIDs()).contains(zoneId))
                throw new IllegalArgumentException("invalid policy config");
            this.channel = channel; this.scope = scope; this.connectionRevision = connectionRevision;
            this.version = version; this.enabled = enabled; this.dailyLimit = dailyLimit;
            this.evaluationVersion = evaluationVersion; this.faqVersion = faqVersion; this.zoneId = zoneId;
            this.approvedFaq = Collections.unmodifiableMap(new HashMap<>(Objects.requireNonNull(approvedFaq)));
        }
        public static Config disabled(String channel, String scope, long revision) {
            return new Config(channel, scope, revision, 1, false, 10, null, null, Collections.emptyMap(), "Asia/Ho_Chi_Minh");
        }
    }
    /** Supplied by trusted context/classifier/config ports, never deserialized from comment text. */
    public static final class Input {
        public final String contextKey, scope, content, evaluationVersion, faqId, faqVersion;
        public final long connectionRevision, configVersion;
        public final Label label;
        public final Prior prior;
        public final boolean currentGrant, replyAvailable, parentKnown, pii, uncertain, evaluationReviewed;
        public final int quotaUsed;
        public Input(String key, String scope, long revision, long configVersion, Label label, Prior prior,
                boolean grant, boolean reply, boolean parent, boolean pii, boolean uncertain,
                String evaluationVersion, boolean evaluationReviewed, String faqId, String faqVersion,
                String content, int used) {
            contextKey = key; this.scope = scope; connectionRevision = revision; this.configVersion = configVersion;
            this.label = label; this.prior = prior; currentGrant = grant; replyAvailable = reply; parentKnown = parent;
            this.pii = pii; this.uncertain = uncertain; this.evaluationVersion = evaluationVersion;
            this.evaluationReviewed = evaluationReviewed; this.faqId = faqId; this.faqVersion = faqVersion;
            this.content = content; quotaUsed = used;
        }
    }
    public static final class Decision {
        public final Reason reason;
        public final String contextKey, content;
        public final long configVersion, connectionRevision;
        private Decision(Reason reason, Input input) {
            this.reason = reason; contextKey = input == null ? null : input.contextKey;
            content = input == null ? null : input.content;
            configVersion = input == null ? 0 : input.configVersion;
            connectionRevision = input == null ? 0 : input.connectionRevision;
        }
        public boolean eligible() { return reason == Reason.ELIGIBLE; }
    }
    private static boolean text(String s) { return s != null && !s.trim().isEmpty(); }
    public Decision evaluate(Config config, Input input) { return new Decision(reason(config, input), input); }
    private Reason reason(Config c, Input i) {
        if (c == null || i == null) return Reason.INVALID_INPUT;
        if (!c.enabled) return Reason.OFF;
        if (c.version != i.configVersion) return Reason.STALE_CONFIG;
        if (!c.scope.equals(i.scope) || c.connectionRevision != i.connectionRevision) return Reason.STALE_SCOPE;
        if (!text(i.contextKey) || i.label == null || i.prior == null || i.quotaUsed < 0) return Reason.INVALID_INPUT;
        if (!i.currentGrant || !i.replyAvailable) return Reason.NO_GRANT;
        if (!i.parentKnown) return Reason.UNKNOWN_PARENT;
        if (i.prior != Prior.NEVER) return Reason.PRIOR_OUTCOME;
        if (i.pii) return Reason.PII;
        if (i.uncertain || i.label == Label.UNKNOWN) return Reason.UNCERTAIN;
        if (i.label != Label.PRAISE && i.label != Label.QUESTION) return Reason.LABEL_DENIED;
        if (!i.evaluationReviewed || !text(c.evaluationVersion) || !c.evaluationVersion.equals(i.evaluationVersion)) return Reason.EVALUATION_MISSING;
        if (!text(i.content)) return Reason.CONTENT_MISSING;
        if (i.label == Label.QUESTION && (!text(c.faqVersion) || !c.faqVersion.equals(i.faqVersion)
                || !text(i.faqId) || !i.content.equals(c.approvedFaq.get(i.faqId)))) return Reason.FAQ_NOT_APPROVED;
        if (i.quotaUsed >= c.dailyLimit) return Reason.QUOTA;
        return Reason.ELIGIBLE;
    }
    /** Re-evaluate immutable proposed content against freshly resolved config/context before claim. */
    public boolean stillEligible(Decision old, Config current, Input latest) {
        return old != null && old.eligible() && latest != null && old.contextKey.equals(latest.contextKey)
                && old.content.equals(latest.content) && old.configVersion == latest.configVersion
                && old.connectionRevision == latest.connectionRevision && evaluate(current, latest).eligible();
    }
}
