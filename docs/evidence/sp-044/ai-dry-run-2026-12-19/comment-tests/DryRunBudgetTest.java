package com.socialpilot.app.testing;

import com.google.gson.*;
import com.socialpilot.app.data.ai.ledger.BudgetLedger;
import com.socialpilot.app.data.ai.ledger.MemoryLedgerStore;
import com.socialpilot.app.domain.contract.BudgetManager.Admission;
import com.socialpilot.app.domain.contract.ai.*;
import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.Test;
import static com.socialpilot.app.testing.DryRunSupport.*;
import static org.junit.Assert.*;

public final class DryRunBudgetTest {
    private static final AiUsage TEN_THOUSAND = new AiUsage(0L, 3900L, 4000L, 0L, 100L);
    private static final AiUsage ONE = new AiUsage(3L, 0L, 3L, 0L, 0L);

    @Test public void capAndUnknownBoundariesStopBeforeAnotherDispatch() throws Exception {
        var results = new JsonObject();
        var tranche = new Batch();
        check(tranche, new AiUsage(0L, 4001L, 4001L, 0L, 0L), "REQUEST_CAP");
        results.add("perRequest", tranche.snapshot());
        fill(tranche, 30, TEN_THOUSAND);
        check(tranche, TEN_THOUSAND, "RUN_CAP");
        results.add("perRun", tranche.snapshot());
        tranche.startRun();
        fill(tranche, 20, TEN_THOUSAND);
        check(tranche, TEN_THOUSAND, "DAY_CAP");
        results.add("perDay", tranche.snapshot());
        tranche.tomorrow();
        fill(tranche, 25, TEN_THOUSAND);
        check(tranche, TEN_THOUSAND, "TOTAL_CAP");
        results.add("total", tranche.snapshot());

        var requests = new Batch();
        fill(requests, 100, ONE);
        check(requests, ONE, "ATTEMPT_CAP");
        results.add("attempts", requests.snapshot());

        for (AiUsage usage : new AiUsage[] { AiUsage.MISSING, new AiUsage(1L, 1L, 2L, 2L, 0L) }) {
            var batch = new Batch();
            var estimate = PRICE.fromUsage(PROVIDER, TEN_THOUSAND);
            assertNull(PRICE.fromUsage(PROVIDER, usage));
            assertEquals("ADMITTED", batch.submit(estimate, usage));
            assertEquals(1, batch.attempts);
            assertEquals(0, batch.used);
            assertEquals(10_000, batch.held);
            assertEquals(1, batch.ledger.currentSpend().uncertainAttempts);
            check(batch, ONE, "UNCERTAIN_STOP");
            results.add(usage.state == AiUsage.State.MISSING ? "missingUsage" : "unknownSettlement", batch.snapshot());
        }
        write("budget-observed.json", results);
    }

    private static void fill(Batch batch, int count, AiUsage usage) {
        for (int i = 0; i < count; i++) assertEquals("ADMITTED", batch.submit(PRICE.fromUsage(PROVIDER, usage), usage));
    }

    private static void check(Batch batch, AiUsage usage, String blockedBy) {
        int attempted = batch.attempts;
        assertEquals(blockedBy, batch.submit(PRICE.fromUsage(PROVIDER, usage), usage));
        assertEquals(attempted, batch.attempts);
    }

    /** Simulates outer run/attempt admission. Daily admission and uncertain reservation use the real ledger. */
    private static final class Batch {
        private final AtomicLong now = new AtomicLong(TIME);
        private final BudgetLedger ledger = new BudgetLedger(new MemoryLedgerStore(), now::get);
        private final JsonObject caps;
        private int attempts;
        private long tranche, used, held;
        private String status;

        Batch() throws Exception {
            caps = read("prepared-inputs.json").getAsJsonObject("capsMicros");
            ledger.setLimits(new AttemptLedger.Limits("USD", cap("dailyCap"), cap("totalCap"), ZONE));
        }

        long cap(String key) { return caps.get(key).getAsLong(); }
        void startRun() { tranche = 0; }
        void tomorrow() { now.addAndGet(86_400_000L); startRun(); }

        String submit(AiCostEstimate estimate, AiUsage usage) {
            if (held > 0) return status = "UNCERTAIN_STOP";
            if (attempts >= cap("maxAttempts")) return status = "ATTEMPT_CAP";
            long amount = estimate.micros;
            if (amount > cap("perRequestCap")) return status = "REQUEST_CAP";
            if (tranche + amount > cap("perRunCap")) return status = "RUN_CAP";
            if (used + held + amount > cap("totalCap")) return status = "TOTAL_CAP";
            var request = new AiRequest("qa", "qa", 1L, "classify", "stress-" + attempts,
                    PROVIDER, MODEL, AiRequest.Task.TEXT, "fixture", 512);
            var admitted = ledger.reserve(request, AiTaskType.COMMENT_CLASSIFICATION, estimate);
            if (admitted != Admission.RESERVED) {
                assertEquals(Admission.LIMIT_REACHED, admitted);
                assertTrue(ledger.currentSpend().dayMicros + amount > cap("dailyCap"));
                return status = "DAY_CAP";
            }
            attempts++;
            tranche += amount;
            assertTrue(ledger.claimDispatch(request.requestId));
            var cost = PRICE.fromUsage(PROVIDER, usage);
            var entry = ledger.complete(request.requestId, true, cost, usage);
            if (cost == null) {
                assertEquals(UsageRecord.Settlement.UNCERTAIN, entry.settlement);
                assertNull(entry.estimateMicros);
                held += amount;
            } else {
                assertEquals(UsageRecord.Settlement.SETTLED, entry.settlement);
                used += entry.estimateMicros;
            }
            return status = "ADMITTED";
        }

        JsonObject snapshot() {
            var out = new JsonObject();
            out.addProperty("blockedBy", status);
            out.addProperty("attempts", attempts);
            out.addProperty("trancheMicros", tranche);
            out.addProperty("dayMicros", ledger.currentSpend().dayMicros);
            out.addProperty("monthMicros", ledger.currentSpend().monthMicros);
            out.addProperty("day", ledger.currentSpend().period.dayKey);
            out.addProperty("usedMicros", used);
            out.addProperty("heldMicros", held);
            return out;
        }
    }
}
