package com.socialpilot.app.data.ai;

import androidx.core.util.Supplier;
import com.socialpilot.app.domain.contract.ai.AiError;
import com.socialpilot.app.domain.contract.ai.AiEvent;
import com.socialpilot.app.domain.contract.ai.AiRequest;
import com.socialpilot.app.domain.contract.ai.AiTaskType;
import com.socialpilot.app.domain.contract.ai.AiUsage;
import com.socialpilot.app.domain.contract.ai.ModelEntry;
import com.socialpilot.app.domain.contract.ai.UsageRecord;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/** One optional second attempt for a single content stage. Never used for images or external writes. */
public final class ContentFallback {
    public interface Choices extends AiGateway.Selections {
        ModelEntry fallbackFor(AiRequest.Provider provider, String model);
        long fallbackRevision();
    }

    public static long revision(AiGateway gateway) {
        Choices choices = gateway.fallbackChoices();
        return choices == null ? -1 : choices.fallbackRevision();
    }

    private final AiGateway gateway;
    private final long consent;
    private final AiRequest primary;
    private final ModelEntry alternate;
    private final AtomicBoolean consumed = new AtomicBoolean();

    private ContentFallback(AiGateway gateway, AiRequest primary, ModelEntry alternate, long consent) {
        this.consent = consent;
        this.gateway = gateway;
        this.primary = primary;
        this.alternate = alternate;
    }

    public static ContentFallback plan(AiGateway gateway, AiGateway.Finished first, long consent) {
        AiRequest request = first.request;
        AiEvent event = first.terminal;
        UsageRecord row = first.usage;
        if (request == null || request.task != AiRequest.Task.TEXT || first.budgetStopped
                || first.dispatchClaimFailed || first.ledgerWriteFailed || event.type != AiEvent.Type.FAILED
                || event.mayHaveDispatched || event.partial || !first.text.isEmpty()
                || event.usage.state != AiUsage.State.MISSING
                || row == null || row.settlement != UsageRecord.Settlement.RELEASED
                || row.taskType != AiTaskType.CONTENT_TEXT || row.usage.state != AiUsage.State.MISSING
                || !request.requestId.equals(row.requestId) || !request.requestId.equals(event.requestId)
                || !request.sessionId.equals(row.sessionId) || !Objects.equals(request.channelId, row.channelId)
                || !request.stepId.equals(row.stepId) || !request.model.equals(row.model)
                || request.provider != row.provider) return null;
        AiError.Code code = event.error.code;
        if (code != AiError.Code.CONNECTION_FAILED && code != AiError.Code.PROVIDER_UNAVAILABLE) return null;
        Choices choices = gateway.fallbackChoices();
        if (choices == null || choices.fallbackRevision() != consent) return null;
        ModelEntry alternate = choices.fallbackFor(request.provider, request.model);
        return alternate == null || alternate.provider() == request.provider ? null
                : new ContentFallback(gateway, request, alternate, consent);
    }

    /** Revalidate the saved choice on the worker. The dispatch guard reads only volatile branch state. */
    public AiGateway.Submission submit(AiGateway.Call call, AiGateway.Callback callback, Supplier<Boolean> active) {
        if (!consumed.compareAndSet(false, true) || !active.get()
                || call.taskType != AiTaskType.CONTENT_TEXT || !primary.sessionId.equals(call.sessionId)
                || !Objects.equals(primary.channelId, call.channelId)
                || !Objects.equals(primary.connectionRevision, call.connectionRevision)
                || !primary.stepId.equals(call.stepId) || !primary.prompt.equals(call.prompt)
                || primary.maxOutputTokens != call.maxOutputTokens
                || !gateway.canDeliver(call.channelId, call.connectionRevision)
                || gateway.fallbackChoices().fallbackFor(primary.provider, primary.model) != alternate
                || revision(gateway) != consent) {
            throw new IllegalStateException("Fallback is no longer eligible");
        }
        return gateway.submit(call, callback, alternate,
                () -> active.get() && revision(gateway) == consent);
    }
}
