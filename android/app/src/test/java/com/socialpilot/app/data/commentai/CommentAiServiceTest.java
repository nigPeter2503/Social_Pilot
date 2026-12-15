package com.socialpilot.app.data.commentai;
import static org.junit.Assert.*;
import static com.socialpilot.app.domain.commentai.CommentCoreTest.*;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.domain.commentai.*;
import com.socialpilot.app.domain.contract.*;
import com.socialpilot.app.domain.contract.ai.*;
import com.socialpilot.app.testing.RecordingBudget;
import java.util.*;
import java.math.BigDecimal;
import org.junit.Test;

public class CommentAiServiceTest {
    private final List<Runnable> queue = new ArrayList<>();
    private final RecordingBudget ledger = new RecordingBudget();
    private final List<AiRequest> requests = new ArrayList<>();
    private final List<String> received = new ArrayList<>();
    private String output;
    private String selectedKey;
    private boolean noModel, admissionFailure, partial, stopBudget, current = true;
    private final CommentContext c = context("a", 1, CommentContext.Parent.ROOT);
    private final AiProvider provider = (request, listener) -> {
        requests.add(request);
        return new AiProvider.Attempt() {
            boolean cancelled;
            public void cancel() { cancelled = true; }
            public void run() {
                // Deliberately emits even after cancel, exercising gateway/consumer guards.
                listener.onEvent(AiEvent.text(request, 1, output == null ? response(c, true) : output));
                if (stopBudget) ledger.exhaust();
                listener.onEvent(AiEvent.terminal(request, 2,
                        cancelled ? AiEvent.Type.CANCELLED : partial ? AiEvent.Type.FAILED : AiEvent.Type.COMPLETED,
                        partial && !cancelled ? new AiError(AiError.Code.INCOMPLETE, null) : null,
                        AiUsage.MISSING, partial, true));
            }
        };
    };
    private CommentAiService service() {
        ModelEntry model = new ModelEntry(new ModelCapabilities(AiRequest.Provider.OPENAI, "MO_PHONG",
                ModelCapabilities.Support.SUPPORTED, ModelCapabilities.Support.SUPPORTED,
                ModelCapabilities.Support.UNSUPPORTED, ModelCapabilities.Support.SUPPORTED, 256),
                EnumSet.of(AiTaskType.COMMENT_CLASSIFICATION, AiTaskType.COMMENT_REPLY),
                ModelEntry.Verification.VERIFIED,
                new PriceSheet(Currency.getInstance("USD"), BigDecimal.ONE, BigDecimal.ZERO,
                        BigDecimal.ONE, "fixture", "MO_PHONG", "2026-12-13T00:00:00Z"), "fixture");
        AttemptLedger faultLedger = (AttemptLedger) java.lang.reflect.Proxy.newProxyInstance(
                AttemptLedger.class.getClassLoader(), new Class<?>[]{AttemptLedger.class}, (proxy, method, args) -> {
                    if (admissionFailure && method.getName().equals("reserve")) throw new IllegalStateException("fixture");
                    try { return method.invoke(ledger, args); }
                    catch (java.lang.reflect.InvocationTargetException failure) { throw failure.getCause(); }
                });
        Map<AiRequest.Provider, AiProvider> providers = new EnumMap<>(AiRequest.Provider.class);
        providers.put(AiRequest.Provider.OPENAI, provider);
        return new CommentAiService(new AiGateway(task -> noModel ? null : model, providers, key -> true,
                faultLedger, queue::add, () -> 1797123600000L, (channel, rev) -> current), ctx -> current && (selectedKey == null || selectedKey.equals(ctx.key())));
    }
    private void start(CommentAiService s, boolean reply) {
        s.start(c, reply, (result, error) -> received.add(error == null ? result.label.name() : error));
    }
    @Test public void classificationAndReplyUseDistinctBudgetedAttempts() {
        CommentAiService s = service(); output = response(c, false); start(s, false); queue.remove(0).run();
        output = response(c, true); start(s, true); queue.remove(0).run();
        assertEquals(Arrays.asList("QUESTION", "QUESTION"), received);
        assertNotEquals(requests.get(0).requestId, requests.get(1).requestId);
        assertEquals(2, ledger.seen.size()); assertEquals(2, ledger.usage.records.size());
        assertEquals("COMMENT_CLASSIFICATION", requests.get(0).stepId); assertEquals("COMMENT_REPLY", requests.get(1).stepId);
    }
    @Test public void noModelBudgetDenialAndAdmissionExceptionNeverDispatch() {
        CommentAiService s = service(); noModel = true; start(s, true);
        noModel = false; ledger.next = BudgetManager.Admission.LIMIT_REACHED; start(s, true);
        ledger.next = BudgetManager.Admission.RESERVED; admissionFailure = true; start(s, true);
        assertEquals(Arrays.asList("NO_MODEL_SELECTED", "BUDGET_LIMIT_REACHED", "ADMISSION_EXCEPTION"), received);
        assertTrue(requests.isEmpty()); assertTrue(queue.isEmpty());
    }
    @Test public void malformedPartialLedgerFailureAndBudgetStopAreNotSuccess() {
        CommentAiService s = service(); output = "broken"; start(s, true); queue.remove(0).run();
        output = response(c, true); partial = true; start(s, true); queue.remove(0).run();
        partial = false; ledger.failNextComplete = true; start(s, true); queue.remove(0).run();
        stopBudget = true; start(s, true); queue.remove(0).run();
        assertEquals(Arrays.asList("MALFORMED", "PROVIDER_FAILED", "LEDGER_WRITE_FAILED", "BUDGET_STOPPED"), received);
    }
    @Test public void sameNativeIdAcrossScopeAndReconnectCannotReceiveEachOthersResults() {
        CommentAiService s=service(); selectedKey=c.key(); output=response(c,true); start(s,true);
        CommentContext b=context("b",1,CommentContext.Parent.ROOT); selectedKey=b.key(); output=response(b,true);
        s.start(b,true,(result,error)->received.add(error==null?"B":"ERROR"));queue.remove(1).run();queue.remove(0).run();
        assertEquals(Collections.singletonList("B"),received);
        selectedKey=c.key();output=response(c,true);start(s,true);
        CommentContext reconnected=context("a",2,CommentContext.Parent.ROOT);selectedKey=reconnected.key();queue.remove(0).run();
        assertEquals(Collections.singletonList("B"),received);
        output=response(reconnected,true);s.start(reconnected,true,(result,error)->received.add(error==null?"R2":"ERROR"));queue.remove(0).run();
        assertEquals(Arrays.asList("B","R2"),received);
    }
    @Test public void staleInputCannotReserveOrPrepareEvenWithInlineGateway() {
        CommentAiService s = service(); current = false; start(s, true);
        assertEquals(Collections.singletonList("STALE_CONTEXT"), received);
        assertTrue(ledger.seen.isEmpty()); assertTrue(requests.isEmpty()); assertTrue(queue.isEmpty());
    }
    @Test public void reversedOperationsCancelDisconnectAndCloseDropLateResults() {
        CommentAiService s = service(); start(s, true); start(s, true);
        queue.remove(1).run(); queue.remove(0).run(); assertEquals(Collections.singletonList("QUESTION"), received);
        start(s, true); s.cancel(); queue.remove(0).run();
        start(s, true); current = false; queue.remove(0).run(); current = true;
        start(s, true); s.close(); queue.remove(0).run();
        assertEquals(Collections.singletonList("QUESTION"), received);
    }

    @Test public void ambiguousOutputProducesNoSuggestionOrRetry() {
        output = "{\"label\":\"NEGATIVE\"," + response(c, true).substring(1);
        service().start(c, true, (result, error) -> {
            assertNull(result);
            received.add(error);
        });
        queue.remove(0).run();
        assertEquals(Collections.singletonList("MALFORMED"), received);
        assertEquals(1, requests.size());
        assertTrue(queue.isEmpty());
    }

    @Test public void independentComposersKeepSeparateSessionsAndLedgerIds() {
        CommentAiService first = service();
        start(first, true);
        queue.remove(0).run();
        start(first, true);
        queue.remove(0).run();
        start(service(), true);
        queue.remove(0).run();
        assertEquals(requests.get(0).sessionId, requests.get(1).sessionId);
        assertNotEquals(requests.get(0).sessionId, requests.get(2).sessionId);
        assertEquals(3, ledger.seen.size());
        for (AiRequest request : requests) {
            assertNotEquals(request.sessionId, request.requestId);
            assertTrue(ledger.seen.contains(request.requestId));
            assertEquals(request.sessionId, ledger.usage.records.get(request.requestId).sessionId);
        }
    }
}
