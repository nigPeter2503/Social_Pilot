package com.socialpilot.app.ui;

import static com.socialpilot.app.domain.contract.ai.ModelCapabilities.Support.SUPPORTED;
import static com.socialpilot.app.domain.contract.ai.ModelCapabilities.Support.UNSUPPORTED;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.core.AppContainer;
import com.socialpilot.app.data.ai.AiCredentialSource;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.ai.ledger.BudgetLedger;
import com.socialpilot.app.data.ai.ledger.LedgerDatabase;
import com.socialpilot.app.data.ai.pipeline.ChannelPipeline;
import com.socialpilot.app.data.ai.pipeline.RoomAgentStore;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.domain.agent.ChannelBranch;
import com.socialpilot.app.domain.agent.ChannelPlatform;
import com.socialpilot.app.domain.agent.ChannelTarget;
import com.socialpilot.app.domain.agent.PipelineInput;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import com.socialpilot.app.domain.contract.AiProvider;
import com.socialpilot.app.domain.contract.ai.AiError;
import com.socialpilot.app.domain.contract.ai.AiEvent;
import com.socialpilot.app.domain.contract.ai.AiRequest;
import com.socialpilot.app.domain.contract.ai.AiTaskType;
import com.socialpilot.app.domain.contract.ai.AiUsage;
import com.socialpilot.app.domain.contract.ai.AttemptLedger;
import com.socialpilot.app.domain.contract.ai.ModelCapabilities;
import com.socialpilot.app.domain.contract.ai.ModelEntry;
import com.socialpilot.app.domain.contract.ai.PriceSheet;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Currency;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * SP-034: the log, its screen and a raw copy of every app file contain no key. The key is synthetic
 * but goes through the real Keystore store. The text provider is a fixture; nothing uses the network.
 */
@RunWith(AndroidJUnit4.class)
public final class AgentLogPrivacyDeviceTest {
    private static final ChannelTarget FB = new ChannelTarget("fb", ChannelPlatform.FACEBOOK, 3);
    private static final ChannelTarget IG = new ChannelTarget("ig", ChannelPlatform.INSTAGRAM, 2);
    private static final List<String> REASONING = Arrays.asList(
            "chain of thought", "chain-of-thought", "reasoning", "step by step", "suy luận");
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final PipelineInput input = new PipelineInput("brief-privacy", "Đổi sách", "Goal", "Audience",
            "Tone", "vi", Collections.emptyList(), Arrays.asList(FB, IG));

    @Test public void logScreenAndRawFilesNeverContainTheKey() throws Exception {
        AppContainer app = ((SocialPilotApplication) context.getApplicationContext()).container();
        AiCredentialSource credential = app.aiKeys.credentialSource(AiRequest.Provider.OPENAI);
        Assume.assumeTrue("Never replace a key on a device in use", credential.load() == null);
        String key = "sk-fixture" + UUID.randomUUID().toString().replace("-", "");
        String name = "agent-privacy-" + UUID.randomUUID();
        AppDatabase db = AppDatabase.open(context, name + ".db");
        LedgerDatabase ledgerDb = LedgerDatabase.open(context, name + "-ledger.db");
        try {
            app.aiKeys.save(AiRequest.Provider.OPENAI, key);
            assertEquals("The fixture must really hold the key", key, credential.load());
            connect(db, FB);
            connect(db, IG);
            BudgetLedger ledger = new BudgetLedger(ledgerDb.store(), System::currentTimeMillis);
            ledger.setLimits(new AttemptLedger.Limits("USD", 1_000_000, 1_000_000, "UTC"));
            Map<String, String> parents = new HashMap<>();
            parents.put("fb", null);
            parents.put("ig", null);
            RoomAgentStore store = RoomAgentStore.bind(db, ledger).forInput(1, parents, input);

            List<String> prompts = new ArrayList<>();
            PipelineSnapshot normal = run(store, ledger, prompts, credential, false);
            assertEquals(ChannelBranch.Status.FAILED, normal.branch("ig").status);
            // Later steps quote earlier output, so only this session may send the echoed key back.
            PipelineSnapshot echoed = run(store, ledger, new ArrayList<>(), credential, true);
            flush(db);

            for (String prompt : prompts) {
                assertFalse(prompt.contains(key));
                for (String word : REASONING) assertFalse(word, prompt.toLowerCase(Locale.ROOT).contains(word));
            }
            // A provider that repeats the key loses the whole log of that session, not just one line.
            assertNull(store.history(echoed.sessionId));
            assertTrue(db.agentDao().steps(echoed.sessionId).isEmpty());

            String screen = readScreen(store, normal.sessionId);
            assertFalse(screen.contains(key));
            assertTrue(screen, screen.contains(context.getString(R.string.agent_log_tokens, "0", "5", "5")));
            assertTrue(screen, screen.contains(context.getString(R.string.agent_log_missing)));
            assertTrue(screen, screen.contains(context.getString(R.string.agent_log_uncertain)));
            assertTrue(screen, screen.contains(context.getString(R.string.agent_log_cost, "0.000005", "USD")));
            assertTrue(screen, screen.contains(AiError.Code.RATE_LIMITED.name()));

            // Copy the files while the databases are open so the write-ahead log is included.
            int scanned = assertNoFileContains(new File(context.getApplicationInfo().dataDir), key);
            assertTrue("Expected the databases in the scan", scanned > 2);
            assertTrue("The scan must be able to find logged text", contains(
                    new File(context.getDatabasePath(name + ".db").getPath() + "-wal"), "Dàn ý fb"));
            Bundle result = new Bundle();
            result.putInt("filesScanned", scanned);
            result.putString("trace", "\n" + screen);
            InstrumentationRegistry.getInstrumentation().sendStatus(2, result);
        } finally {
            app.aiKeys.delete(AiRequest.Provider.OPENAI);
            db.close();
            ledgerDb.close();
            context.deleteDatabase(name + ".db");
            context.deleteDatabase(name + "-ledger.db");
        }
    }

    /** Facebook reports zero input tokens, then no usage at all. Instagram fails after dispatch. */
    private PipelineSnapshot run(RoomAgentStore store, BudgetLedger ledger, List<String> prompts,
                                 AiCredentialSource credential, boolean echoKey) {
        Map<AiRequest.Provider, AiProvider> providers = new EnumMap<>(AiRequest.Provider.class);
        providers.put(AiRequest.Provider.OPENAI, (request, listener) -> new AiProvider.Attempt() {
            @Override public void run() {
                String key = credential.load();
                assertNotNull(key);
                if (!listener.mayDispatch()) return;
                prompts.add(request.prompt);
                if ("ig".equals(request.channelId) && "draft".equals(request.stepId)) {
                    listener.onEvent(AiEvent.terminal(request, 1, AiEvent.Type.FAILED,
                            new AiError(AiError.Code.RATE_LIMITED, null), AiUsage.MISSING, false, true));
                    return;
                }
                String text = "rule-check".equals(request.stepId) ? "VERDICT: PASS"
                        : ("outline".equals(request.stepId) ? "Dàn ý " : "Bản nháp ") + request.channelId;
                long sequence = 1;
                listener.onEvent(AiEvent.text(request, sequence++, text));
                if (echoKey) {
                    // Split inside the key: no single delta contains it.
                    listener.onEvent(AiEvent.text(request, sequence++, " " + key.substring(0, 5)));
                    listener.onEvent(AiEvent.text(request, sequence++, key.substring(5)));
                }
                boolean missing = "fb".equals(request.channelId) && "draft".equals(request.stepId);
                listener.onEvent(AiEvent.terminal(request, sequence, AiEvent.Type.COMPLETED, null,
                        missing ? AiUsage.MISSING : new AiUsage(0L, 5L, 5L, 0L, null), false, true));
            }
            @Override public void cancel() { }
        });
        ModelEntry model = new ModelEntry(new ModelCapabilities(AiRequest.Provider.OPENAI, "fixture",
                SUPPORTED, SUPPORTED, UNSUPPORTED, SUPPORTED, 4096), EnumSet.of(AiTaskType.CONTENT_TEXT),
                ModelEntry.Verification.VERIFIED, new PriceSheet(Currency.getInstance("USD"), BigDecimal.ONE,
                BigDecimal.ONE, BigDecimal.ONE, "fixture", "fixture", "2026-12-01T00:00:00Z"), "fixture");
        AiGateway gateway = new AiGateway(task -> model, providers, provider -> true, ledger, Runnable::run,
                System::currentTimeMillis);
        return new ChannelPipeline(gateway, Runnable::run, System::currentTimeMillis, store)
                .start(input, snapshot -> { }).snapshot();
    }

    private String readScreen(RoomAgentStore store, String sessionId) {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        Intent intent = new Intent(context, AgentRunActivity.class)
                .putExtra(AgentRunActivity.BRIEF_ID, input.briefId);
        LinkedBlockingQueue<Runnable> jobs = new LinkedBlockingQueue<>();
        AtomicReference<AgentHistoryDialog> view = new AtomicReference<>();
        AtomicReference<String> shown = new AtomicReference<>();
        try (ActivityScenario<AgentRunActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> {
                view.set(new AgentHistoryDialog(activity, store, jobs::add, input.briefId,
                        (channel, revision) -> false));
                view.get().open();
            });
            jobs.remove().run();
            instrumentation.waitForIdleSync();
            scenario.onActivity(activity -> {
                var list = view.get().currentDialog().getListView();
                assertEquals("Only the session without the key is listed", 1, list.getCount());
                assertEquals(sessionId, list.getItemAtPosition(0));
                assertTrue(list.performItemClick(list.getChildAt(0), 0, list.getItemIdAtPosition(0)));
            });
            jobs.remove().run();
            instrumentation.waitForIdleSync();
            scenario.onActivity(activity -> {
                TextView message = view.get().currentDialog().findViewById(android.R.id.message);
                shown.set(message.getText().toString());
                view.get().close();
            });
        }
        return shown.get();
    }

    private static int assertNoFileContains(File file, String key) throws Exception {
        File[] children = file.listFiles();
        if (children == null) {
            if (!file.isFile()) return 0;
            assertFalse(file.getName() + " contains the key", contains(file, key));
            return 1;
        }
        int scanned = 0;
        // "lib" links to the installed APK's native code, outside the app's own data.
        for (File child : children) if (!"lib".equals(child.getName())) scanned += assertNoFileContains(child, key);
        return scanned;
    }

    private static boolean contains(File file, String text) throws Exception {
        byte[] raw = new byte[(int) file.length()];
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
            in.readFully(raw);
        }
        String bytes = new String(raw, StandardCharsets.ISO_8859_1);
        for (var charset : Arrays.asList(StandardCharsets.UTF_8, StandardCharsets.UTF_16LE)) {
            if (bytes.contains(new String(text.getBytes(charset), StandardCharsets.ISO_8859_1))) return true;
        }
        return false;
    }

    private static void flush(AppDatabase db) throws Exception {
        CountDownLatch written = new CountDownLatch(1);
        db.getTransactionExecutor().execute(written::countDown);
        assertTrue(written.await(10, TimeUnit.SECONDS));
    }

    private static void connect(AppDatabase db, ChannelTarget target) {
        ChannelEntity row = new ChannelEntity();
        row.channelId = target.channelId;
        row.platform = target.platform.name();
        row.accountType = target.platform == ChannelPlatform.FACEBOOK ? "PAGE" : "PROFESSIONAL";
        row.externalAccountId = "fixture-" + target.channelId;
        row.displayName = "Fixture " + target.channelId;
        row.status = "CONNECTED";
        row.connectionRevision = target.connectionRevision;
        db.channels().save(row);
    }
}
