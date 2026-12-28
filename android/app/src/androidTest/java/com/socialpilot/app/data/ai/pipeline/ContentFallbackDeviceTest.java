package com.socialpilot.app.data.ai.pipeline;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.ai.ModelSelectionStore;
import com.socialpilot.app.data.ai.ledger.BudgetLedger;
import com.socialpilot.app.data.ai.ledger.LedgerDatabase;
import com.socialpilot.app.domain.agent.ChannelPlatform;
import com.socialpilot.app.domain.agent.ChannelTarget;
import com.socialpilot.app.domain.agent.PipelineInput;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import com.socialpilot.app.domain.agent.PipelineStage;
import com.socialpilot.app.domain.contract.AiProvider;
import com.socialpilot.app.domain.contract.ai.AiError;
import com.socialpilot.app.domain.contract.ai.AiEvent;
import com.socialpilot.app.domain.contract.ai.AiRequest;
import com.socialpilot.app.domain.contract.ai.AiTaskType;
import com.socialpilot.app.domain.contract.ai.AiUsage;
import com.socialpilot.app.domain.contract.ai.AttemptLedger;
import com.socialpilot.app.domain.contract.ai.ModelCapabilities;
import com.socialpilot.app.domain.contract.ai.ModelEntry;
import com.socialpilot.app.domain.contract.ai.ModelRegistry;
import com.socialpilot.app.domain.contract.ai.PriceSheet;
import com.socialpilot.app.domain.contract.ai.UsageRecord;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.Currency;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.UUID;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Verifies a controlled handoff with the actual Room ledger and two scripted providers. */
@RunWith(AndroidJUnit4.class)
public final class ContentFallbackDeviceTest {
    private static final String BRIEF = "brief-package";
    private static final String TOPIC = "Đổi sách";
    private static final long UPDATED_AT = 100;
    private static final ChannelTarget FB = new ChannelTarget("fb", ChannelPlatform.FACEBOOK, 3);

    @Test public void realLedgerReleasesUnsentPrimaryAndChargesOnlyTheBackupOnce() {
        Context context = ApplicationProvider.getApplicationContext();
        String name = "sp030-" + UUID.randomUUID();
        LedgerDatabase database = Room.inMemoryDatabaseBuilder(context, LedgerDatabase.class).build();
        try {
            BudgetLedger ledger = new BudgetLedger(database.store(), () -> UPDATED_AT);
            ledger.setLimits(new AttemptLedger.Limits("USD", 200_000, 500_000, "UTC"));
            ModelEntry primary = fixtureModel();
            ModelEntry alternate = fixtureModel(AiRequest.Provider.GEMINI);
            ModelSelectionStore choices = new ModelSelectionStore(context.getSharedPreferences(name, 0),
                    new ModelRegistry("fixture", Arrays.asList(primary, alternate)));
            assertTrue(choices.select(AiTaskType.CONTENT_TEXT, primary));
            assertTrue(choices.selectFallback(primary, alternate));
            Map<AiRequest.Provider, AiProvider> providers = new EnumMap<>(AiRequest.Provider.class);
            AiProvider fake = (request, listener) -> new AiProvider.Attempt() {
                @Override public void cancel() {}
                @Override public void run() {
                    assertTrue(listener.mayDispatch());
                    if (request.provider == primary.provider() && "draft".equals(request.stepId)) {
                        AiEvent failed = AiEvent.terminal(request, 1, AiEvent.Type.FAILED,
                                new AiError(AiError.Code.CONNECTION_FAILED, null), AiUsage.MISSING, false, false);
                        listener.onEvent(failed);
                        listener.onEvent(failed);
                        return;
                    }
                    listener.onEvent(AiEvent.text(request, 1, "single " + request.stepId));
                    AiEvent done = AiEvent.terminal(request, 2, AiEvent.Type.COMPLETED, null,
                            new AiUsage(12L, 3L, 15L, 0L, null), false, true);
                    listener.onEvent(done);
                    listener.onEvent(done);
                }
            };
            providers.put(primary.provider(), fake);
            providers.put(alternate.provider(), fake);
            AiGateway gateway = new AiGateway(choices, providers, provider -> true, ledger,
                    Runnable::run, () -> UPDATED_AT);
            PipelineSnapshot snapshot = new ChannelPipeline(gateway, Runnable::run, () -> UPDATED_AT)
                    .start(input(BRIEF, TOPIC, FB), ignored -> {}).snapshot();
            var draft = snapshot.branch("fb").stage(PipelineStage.DRAFT);
            assertEquals("single draft", draft.text);
            assertEquals(2, draft.attempt);
            int released = 0, settled = 0;
            for (UsageRecord row : ledger.forMonth("1970-01")) {
                assertEquals(snapshot.sessionId, row.sessionId);
                if (row.settlement == UsageRecord.Settlement.RELEASED) {
                    released++;
                    assertEquals("draft", row.stepId);
                    assertEquals(primary.provider(), row.provider);
                    assertNotEquals(draft.requestId, row.requestId);
                    assertNull(row.estimateMicros);
                } else {
                    settled++;
                    assertEquals(UsageRecord.Settlement.SETTLED, row.settlement);
                    assertEquals(Long.valueOf(15), row.estimateMicros);
                    if ("draft".equals(row.stepId)) {
                        assertEquals(alternate.provider(), row.provider);
                        assertEquals(draft.requestId, row.requestId);
                    }
                }
            }
            assertEquals(1, released);
            assertEquals(3, settled);
            assertEquals(45, ledger.currentSpend().dayMicros);
        } finally {
            database.close();
            if (android.os.Build.VERSION.SDK_INT >= 24) context.deleteSharedPreferences(name);
            else context.getSharedPreferences(name, 0).edit().clear().apply();
        }
    }

    private static PipelineInput input(String brief, String topic, ChannelTarget... targets) {
        return new PipelineInput(brief, topic, "Goal", "Audience", "Tone", "vi",
                Collections.emptyList(), Arrays.asList(targets));
    }

    private static ModelEntry fixtureModel() {
        return fixtureModel(AiRequest.Provider.OPENAI);
    }

    private static ModelEntry fixtureModel(AiRequest.Provider provider) {
        ModelCapabilities.Support yes = ModelCapabilities.Support.SUPPORTED;
        ModelCapabilities capabilities = new ModelCapabilities(provider, "fixture-text",
                yes, yes, ModelCapabilities.Support.UNSUPPORTED, yes, 4096);
        PriceSheet price = new PriceSheet(Currency.getInstance("USD"), BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.ONE, "fixture-price", "fixture", "2026-12-01T00:00:00Z");
        return new ModelEntry(capabilities, EnumSet.of(AiTaskType.CONTENT_TEXT),
                ModelEntry.Verification.VERIFIED, price, "fixture");
    }
}
