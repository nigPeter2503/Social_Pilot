package com.socialpilot.app.data.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.socialpilot.app.domain.contract.ai.AiError;
import com.socialpilot.app.domain.contract.ai.AiEvent;
import com.socialpilot.app.domain.contract.ai.AiRequest;
import com.socialpilot.app.domain.contract.ai.AiTaskType;
import com.socialpilot.app.domain.contract.ai.AiUsage;
import com.socialpilot.app.domain.contract.ai.BudgetPeriod;
import com.socialpilot.app.domain.contract.ai.UsageRecord;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.junit.Test;

/** Executable examples for the SP-034 mapping. No production log store is connected. */
public final class AgentLogScopeFixtureTest {
    private static final String SENSITIVE_FIXTURE = "example-test-secret-do-not-copy";
    private static final AiUsage ZERO = new AiUsage(0L, 0L, 0L, 0L, null);

    @Test public void twoChannelsRetainStatusAndDistinguishZeroMissingAndEstimate() {
        Projection logs = new Projection();
        AiRequest facebook = request("session", "fb", 3L, "outline", "a");
        AiRequest instagram = request("session", "ig", 2L, "draft", "b");
        AiRequest next = request("session", "fb", 3L, "draft", "c");
        AiUsage usage = new AiUsage(10L, 2L, 12L, 0L, 1L);
        logs.accept(done(facebook, ZERO), record(facebook, ZERO, UsageRecord.Settlement.SETTLED, 0L));
        logs.accept(AiEvent.terminal(instagram, 3, AiEvent.Type.FAILED,
                        new AiError(AiError.Code.CONNECTION_FAILED, null), AiUsage.MISSING, false, true),
                record(instagram, AiUsage.MISSING, UsageRecord.Settlement.UNCERTAIN, null));
        logs.accept(done(next, usage), record(next, usage, UsageRecord.Settlement.SETTLED, 18L));
        logs.accept(done(next, usage), record(next, usage, UsageRecord.Settlement.SETTLED, 90L));

        assertEquals(3, logs.rows.size());
        assertEquals("fb", logs.rows.get("a").get("channelId"));
        assertEquals(AiUsage.State.REPORTED, logs.rows.get("a").get("usageState"));
        assertEquals(0L, logs.rows.get("a").get("totalTokens"));
        assertEquals(0L, logs.rows.get("a").get("estimateMicros"));
        assertEquals("ig", logs.rows.get("b").get("channelId"));
        assertEquals(2L, logs.rows.get("b").get("connectionRevision"));
        assertEquals(AiError.Code.CONNECTION_FAILED, logs.rows.get("b").get("errorCode"));
        assertEquals(AiUsage.State.MISSING, logs.rows.get("b").get("usageState"));
        assertNull(logs.rows.get("b").get("totalTokens"));
        assertNull(logs.rows.get("b").get("estimateMicros"));
        assertEquals(UsageRecord.Settlement.UNCERTAIN, logs.rows.get("b").get("settlement"));
        assertEquals(18L, logs.rows.get("c").get("estimateMicros"));
        assertEquals("USD", logs.rows.get("c").get("currency"));
    }

    @Test public void projectionOmitsRawDataAndRefusesUsageFromAnotherAttempt() {
        Projection logs = new Projection();
        AiRequest request = request("session", "fb", 3L, "draft", "attempt");
        AiRequest other = request("session", "ig", 3L, "draft", "attempt");
        logs.accept(AiEvent.started(request, 1), null);
        logs.accept(AiEvent.text(request, 2, SENSITIVE_FIXTURE), null);
        assertTrue(logs.rows.isEmpty());
        logs.accept(AiEvent.terminal(request, 3, AiEvent.Type.CANCELLED,
                        null, ZERO, false, true),
                record(other, ZERO, UsageRecord.Settlement.SETTLED, 0L));
        Map<String, Object> row = logs.rows.get("attempt");
        assertEquals(AiEvent.Type.CANCELLED, row.get("status"));
        assertEquals(AiUsage.State.MISSING, row.get("usageState"));
        assertNull(row.get("estimateMicros"));
        assertFalse(row.containsKey("prompt"));
        assertFalse(row.containsKey("delta"));
        assertFalse(row.containsKey("reasoningTokens"));
        assertFalse(row.toString().contains(SENSITIVE_FIXTURE));
    }

    @Test public void scopedDeletesPreserveSiblingSessionAndReconnectAndRejectLateEvents() {
        Projection logs = new Projection();
        AiRequest sessionA = request("s1", "fb", 3L, "draft", "a");
        AiRequest sessionB = request("s1", "ig", 2L, "outline", "b");
        AiRequest retired = request("s2", "fb", 3L, "draft", "c");
        AiRequest newer = request("s2", "fb", 4L, "draft", "d");
        AiRequest sibling = request("s2", "ig", 2L, "outline", "e");
        AiRequest shared = request("s2", null, null, "shared", "f");
        for (AiRequest current : new AiRequest[] {sessionA, sessionB, retired, newer, sibling, shared}) {
            logs.accept(done(current, ZERO), null);
        }
        logs.deleteSession("s1");
        logs.retireChannel("fb", 3L);
        logs.retireChannel("fb", 2L);

        for (AiRequest late : new AiRequest[] {sessionA, sessionB, retired,
                request("s1", "fb", 4L, "draft", "late-retry"),
                request("s3", "fb", 3L, "draft", "late-channel")}) {
            logs.accept(done(late, ZERO), null);
        }
        assertEquals(Set.of("d", "e", "f"), logs.rows.keySet());
    }

    private static AiRequest request(String sessionId, String channelId, Long revision,
                                     String stepId, String requestId) {
        return new AiRequest(sessionId, channelId, revision, stepId, requestId,
                AiRequest.Provider.OPENAI, "fixture-model", AiRequest.Task.TEXT, SENSITIVE_FIXTURE, 100);
    }

    private static AiEvent done(AiRequest request, AiUsage usage) {
        return AiEvent.terminal(request, 3, AiEvent.Type.COMPLETED, null, usage, false, true);
    }

    private static UsageRecord record(AiRequest request, AiUsage usage,
                                      UsageRecord.Settlement settlement, Long estimate) {
        return new UsageRecord(request.requestId, request.sessionId, request.channelId, request.stepId,
                AiTaskType.CONTENT_TEXT, request.provider, request.model, BudgetPeriod.of(1L, "UTC"),
                2L, usage, settlement, estimate, "USD", "fixture-price");
    }

    private static final class Projection {
        private final Map<String, Map<String, Object>> rows = new LinkedHashMap<>();
        private final Set<String> deletedSessions = new HashSet<>();
        private final Map<String, Long> retiredChannels = new HashMap<>();

        void accept(AiEvent event, UsageRecord ledger) {
            if (event.type == AiEvent.Type.STARTED || event.type == AiEvent.Type.TEXT_DELTA
                    || deletedSessions.contains(event.sessionId)
                    || isRetired(event.channelId, event.connectionRevision)) return;
            rows.computeIfAbsent(event.requestId, key -> project(event, ledger));
        }

        void deleteSession(String sessionId) {
            deletedSessions.add(sessionId);
            rows.values().removeIf(row -> sessionId.equals(row.get("sessionId")));
        }

        void retireChannel(String channelId, long revision) {
            retiredChannels.merge(channelId, revision, Math::max);
            rows.values().removeIf(row -> isRetired((String) row.get("channelId"),
                    (Long) row.get("connectionRevision")));
        }

        private boolean isRetired(String channelId, Long revision) {
            return channelId != null && revision <= retiredChannels.getOrDefault(channelId, 0L);
        }

        private static Map<String, Object> project(AiEvent event, UsageRecord ledger) {
            boolean validLedger = ledger != null && event.requestId.equals(ledger.requestId)
                    && event.sessionId.equals(ledger.sessionId)
                    && Objects.equals(event.channelId, ledger.channelId)
                    && event.stepId.equals(ledger.stepId) && event.provider == ledger.provider
                    && event.model.equals(ledger.model);
            AiUsage usage = validLedger ? ledger.usage : AiUsage.MISSING;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("sessionId", event.sessionId);
            row.put("channelId", event.channelId);
            row.put("connectionRevision", event.connectionRevision);
            row.put("stepId", event.stepId);
            row.put("requestId", event.requestId);
            row.put("status", event.type);
            row.put("errorCode", event.error == null ? null : event.error.code);
            row.put("usageState", usage.state);
            row.put("totalTokens", usage.totalTokens);
            row.put("settlement", validLedger ? ledger.settlement : null);
            row.put("estimateMicros", validLedger ? ledger.estimateMicros : null);
            row.put("currency", validLedger ? ledger.currency : null);
            return row;
        }
    }
}
