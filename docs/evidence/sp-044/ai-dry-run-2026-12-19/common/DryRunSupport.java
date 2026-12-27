package com.socialpilot.app.testing;

import com.google.gson.*;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.ai.ledger.BudgetLedger;
import com.socialpilot.app.data.ai.ledger.MemoryLedgerStore;
import com.socialpilot.app.domain.contract.AiProvider;
import com.socialpilot.app.domain.contract.ai.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import static org.junit.Assert.*;

final class DryRunSupport {
    static final Gson GSON = new GsonBuilder().serializeNulls().setPrettyPrinting().create();
    static final AiRequest.Provider PROVIDER = AiRequest.Provider.GEMINI;
    static final String MODEL = "MO_PHONG-gemini";
    static final String ZONE = "Asia/Ho_Chi_Minh";
    static final long TIME = 1797656400000L;
    static final PriceSheet PRICE = new PriceSheet(Currency.getInstance("USD"), new BigDecimal("0.30"),
            new BigDecimal("0.30"), new BigDecimal("2.50"), "MO_PHONG-2026-12-19", "fixture", "2026-12-19");

    private final BudgetLedger ledger = newLedger();
    private final ArrayDeque<Runnable> queue = new ArrayDeque<>();
    private final AiGateway gateway = new AiGateway(task -> new ModelEntry(
            new ModelCapabilities(PROVIDER, MODEL, ModelCapabilities.Support.SUPPORTED,
                    ModelCapabilities.Support.SUPPORTED, ModelCapabilities.Support.UNSUPPORTED,
                    ModelCapabilities.Support.SUPPORTED, 512),
            EnumSet.of(AiTaskType.COMMENT_CLASSIFICATION, AiTaskType.COMMENT_REPLY, AiTaskType.ANALYTICS_REPORT),
            ModelEntry.Verification.VERIFIED, PRICE, "in-process fake registry"), Map.of(PROVIDER, this::prepare),
            key -> true, ledger, queue::add, () -> TIME, (channel, revision) -> true);
    private String response;
    private AiUsage usage;
    private AiRequest request;
    private long before;
    private long reserved;
    private int fakeCalls;

    private AiProvider.Attempt prepare(AiRequest dispatched, AiProvider.Listener listener) {
        request = dispatched;
        long current = ledger.currentSpend().dayMicros;
        assertEquals(PRICE.upperBound(dispatched).micros, current - before);
        reserved = current - before;
        return new AiProvider.Attempt() {
            public void cancel() {}
            public void run() {
                assertTrue(listener.mayDispatch());
                fakeCalls++;
                if (response != null) listener.onEvent(AiEvent.text(dispatched, 1, response));
                listener.onEvent(AiEvent.terminal(dispatched, 2, AiEvent.Type.COMPLETED, null, usage, false, true));
            }
        };
    }

    static BudgetLedger newLedger() {
        var ledger = new BudgetLedger(new MemoryLedgerStore(), () -> TIME);
        ledger.setLimits(new AttemptLedger.Limits("USD", 500_000, 750_000, ZONE));
        return ledger;
    }

    AiGateway gateway() { return gateway; }

    void next(String response, long input, long output, long thinking) {
        this.response = response;
        usage = new AiUsage(input, output, input + output + thinking, 0L, thinking);
        before = ledger.currentSpend().dayMicros;
        request = null;
    }

    JsonObject finish() {
        assertEquals(1, queue.size());
        queue.remove().run();
        assertNotNull(request);
        var period = ledger.currentSpend().period;
        var record = ledger.forMonth(period.monthKey).stream()
                .filter(row -> row.requestId.equals(request.requestId)).findFirst().orElseThrow();
        assertEquals(UsageRecord.Settlement.SETTLED, record.settlement);
        long cost = PRICE.fromUsage(PROVIDER, usage).micros;
        assertEquals(Long.valueOf(cost), record.estimateMicros);
        assertEquals(before + cost, ledger.currentSpend().dayMicros);
        assertTrue(cost <= reserved);
        JsonObject result = new JsonObject();
        result.add("usage", GSON.toJsonTree(record.usage));
        result.addProperty("reservedMicros", reserved);
        result.addProperty("settledMicros", cost);
        result.addProperty("heldMicros", 0);
        result.addProperty("callOutputCap", request.maxOutputTokens);
        result.addProperty("registryOutputCap", 512);
        result.addProperty("model", MODEL);
        result.addProperty("priceRevision", record.priceRevision);
        return result;
    }

    int fakeCalls() { return fakeCalls; }

    private static Path path(String file) { return Paths.get(Objects.requireNonNull(System.getenv("TV4_AI_QA_OUTPUT")), file); }
    static JsonObject read(String file) throws Exception {
        return JsonParser.parseString(new String(Files.readAllBytes(path(file)), StandardCharsets.UTF_8)).getAsJsonObject();
    }
    static void write(String file, JsonObject value) throws Exception {
        Files.write(path(file), (GSON.toJson(value) + "\n").getBytes(StandardCharsets.UTF_8));
    }
    static String str(JsonObject obj, String field) { return obj.get(field).getAsString(); }
}
