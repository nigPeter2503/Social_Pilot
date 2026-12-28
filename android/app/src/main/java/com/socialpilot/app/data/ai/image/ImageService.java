package com.socialpilot.app.data.ai.image;

import androidx.core.util.Supplier;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.domain.agent.ChannelTarget;
import com.socialpilot.app.domain.agent.ImageAsset;
import com.socialpilot.app.domain.agent.ImageSpec;
import com.socialpilot.app.domain.agent.TemplateLayout;
import com.socialpilot.app.domain.contract.BudgetManager;
import com.socialpilot.app.domain.contract.Cancelable;
import com.socialpilot.app.domain.contract.ai.AiCostEstimate;
import com.socialpilot.app.domain.contract.ai.AiError;
import com.socialpilot.app.domain.contract.ai.AiRequest;
import com.socialpilot.app.domain.contract.ai.AiTaskType;
import com.socialpilot.app.domain.contract.ai.AiUsage;
import com.socialpilot.app.domain.contract.ai.AttemptLedger;
import com.socialpilot.app.domain.contract.ai.ImageTokenPrice;
import com.socialpilot.app.domain.contract.ai.ModelEntry;
import com.socialpilot.app.domain.contract.ai.PriceSheet;
import com.socialpilot.app.domain.contract.ai.UsageRecord;
import java.io.IOException;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

/**
 * Channel images (SP-032). A generation goes through the same model selection, BYOK gate and
 * shared ledger as text: reserve the image price before dispatch, settle or hold after. When
 * generation cannot start (no usable model, size or budget), the local template is used instead;
 * it makes no provider call and costs nothing. A provider failure after dispatch is reported, not
 * silently replaced: the caller may ask for {@link #template} explicitly. Text is never touched.
 */
public final class ImageService {
    private static final String REVISION_CHECK_FAILED = "REVISION_CHECK_FAILED";
    /** Whether a channel connection is still at the revision the image was made for. */
    public interface RevisionCheck {
        boolean current(String channelId, long connectionRevision);

        /** Production serializes this claim with connection changes. The claim runs no caller code. */
        default Result claimIfCurrent(String channelId, long connectionRevision, Supplier<Result> claim) {
            return current(channelId, connectionRevision) ? claim.get() : null;
        }
    }

    /** For fixtures whose caller supplies the connection scope. */
    public static final RevisionCheck CALLER_REVISION = (channelId, revision) -> true;

    public interface Callback {
        /** Called once outside the locks. Check revision again when applying a result asynchronously. */
        void onFinished(Result result);
    }

    public static final class Request {
        public final String sessionId;
        public final ChannelTarget target;
        public final String stepId;
        public final ImageSpec spec;
        /** Image description (week-4 IMAGE_PROMPT output); the spec style is appended. */
        public final String prompt;
        /** Template headline, usually the topic or the first line of the post. */
        public final String headline;
        public final String footer;

        public Request(String sessionId, ChannelTarget target, String stepId, ImageSpec spec, String prompt,
                       String headline, String footer) {
            this.sessionId = Objects.requireNonNull(sessionId);
            this.target = Objects.requireNonNull(target);
            this.stepId = Objects.requireNonNull(stepId);
            this.spec = Objects.requireNonNull(spec);
            if (spec.platform != target.platform) throw new IllegalArgumentException("Spec of another channel");
            this.prompt = prompt == null ? "" : prompt;
            this.headline = headline == null ? "" : headline;
            this.footer = footer == null ? "" : footer;
        }
    }

    public static final class Result {
        public enum Status { READY, FAILED, CANCELLED, STALE }

        public final Status status;
        public final ImageAsset asset;
        public final String requestId;
        public final AiError error;
        /** Pre-dispatch reason (template fallback) or STORAGE_FAILED / INVALID_IMAGE. */
        public final String reason;
        /** From the ledger's stored row; null when nothing was reserved or {@link #ledgerWriteFailed}. */
        public final UsageRecord.Settlement settlement;
        public final Long estimateMicros;
        public final boolean budgetStopped;
        /** The terminal could not be written: cost unknown, the reservation stays held (UNCERTAIN at next start). */
        public final boolean ledgerWriteFailed;

        Result(Status status, ImageAsset asset, String requestId, AiError error, String reason,
               UsageRecord.Settlement settlement, Long estimateMicros, boolean budgetStopped) {
            this(status, asset, requestId, error, reason, settlement, estimateMicros, budgetStopped, false);
        }

        private Result(Status status, ImageAsset asset, String requestId, AiError error, String reason,
                       UsageRecord.Settlement settlement, Long estimateMicros, boolean budgetStopped,
                       boolean ledgerWriteFailed) {
            this.status = status;
            this.asset = asset;
            this.requestId = requestId;
            this.error = error;
            this.reason = reason;
            this.settlement = settlement;
            this.estimateMicros = estimateMicros;
            this.budgetStopped = budgetStopped;
            this.ledgerWriteFailed = ledgerWriteFailed;
        }

        Result withLedgerWriteFailed() {
            return new Result(status, asset, requestId, error, reason, null, null, budgetStopped, true);
        }
    }

    private final AiGateway.Selections selections;
    private final Map<AiRequest.Provider, ImageProvider> providers;
    private final AiGateway.KeyGate keys;
    private final AttemptLedger ledger;
    private final ImageStore store;
    private final TemplateRenderer renderer;
    private final ImageResizer resizer;
    private final RevisionCheck revisions;
    private final Executor workers;
    private final AiGateway.Clock clock;
    private final Set<Job> jobs = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Set<Job> budgetJobs = Collections.newSetFromMap(new ConcurrentHashMap<>());

    public ImageService(AiGateway.Selections selections, Map<AiRequest.Provider, ImageProvider> providers,
                        AiGateway.KeyGate keys, AttemptLedger ledger, ImageStore store, TemplateRenderer renderer,
                        RevisionCheck revisions, Executor workers, AiGateway.Clock clock) {
        this(selections, providers, keys, ledger, store, renderer, new BitmapImageResizer(), revisions, workers, clock);
    }

    ImageService(AiGateway.Selections selections, Map<AiRequest.Provider, ImageProvider> providers,
                 AiGateway.KeyGate keys, AttemptLedger ledger, ImageStore store, TemplateRenderer renderer,
                 ImageResizer resizer, RevisionCheck revisions, Executor workers, AiGateway.Clock clock) {
        this.selections = Objects.requireNonNull(selections);
        this.providers = providers.isEmpty() ? new EnumMap<>(AiRequest.Provider.class) : new EnumMap<>(providers);
        this.keys = Objects.requireNonNull(keys);
        this.ledger = ledger;
        this.store = Objects.requireNonNull(store);
        this.renderer = Objects.requireNonNull(renderer);
        this.resizer = Objects.requireNonNull(resizer);
        this.revisions = Objects.requireNonNull(revisions);
        this.workers = Objects.requireNonNull(workers);
        this.clock = Objects.requireNonNull(clock);
        if (ledger != null) {
            ledger.addExhaustionListener(() -> {
                for (Job job : budgetJobs) job.stopForBudget();
            });
        }
    }

    /** Generated image, or the template when generation cannot start. */
    public Job generate(Request request, Callback callback) {
        return prepareGeneration(request, callback).enqueue();
    }

    /** Lets a pipeline register the cancellation handle before the worker can dispatch. */
    public Job prepareGeneration(Request request, Callback callback) {
        return new Job(request, callback, true);
    }

    /** Local template only; no provider call and no budget use. */
    public Job template(Request request, Callback callback) {
        return new Job(request, callback, false).enqueue();
    }

    /** A failed scope lookup cannot authorize use of the image. Call from a worker. */
    public boolean isCurrent(ChannelTarget target) {
        try {
            return revisions.current(target.channelId, target.connectionRevision);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    /** Releases a newly returned result that the caller has never published or shared. */
    public void discardUnclaimed(Result result) {
        if (result.asset != null) store.delete(result.asset.ref);
    }

    public void cancelChannel(String channelId, long retiredRevision) {
        for (Job job : jobs) {
            if (channelId.equals(job.request.target.channelId)
                    && job.request.target.connectionRevision <= retiredRevision) {
                job.cancel();
            }
        }
    }

    private Job start(Job job) {
        jobs.add(job);
        try {
            workers.execute(() -> {
                try {
                    job.run();
                } finally {
                    jobs.remove(job);
                }
            });
        } catch (RejectedExecutionException full) {
            try {
                job.finish(new Result(Result.Status.FAILED, null, null, null, "WORKER_UNAVAILABLE", null, null, false));
            } finally {
                jobs.remove(job);
            }
        }
        return job;
    }

    public final class Job implements Cancelable {
        private final Request request;
        private final Callback callback;
        private final boolean generate;
        private volatile boolean cancelled;
        private volatile boolean budgetStopped;
        private volatile ImageProvider.Attempt attempt;
        private volatile boolean ledgerWriteFailed;
        private boolean enqueued;
        private boolean finished;

        Job(Request request, Callback callback, boolean generate) {
            this.request = request;
            this.callback = Objects.requireNonNull(callback);
            this.generate = generate;
        }

        public Job enqueue() {
            synchronized (this) {
                if (enqueued) throw new IllegalStateException("Image job already enqueued");
                enqueued = true;
            }
            return start(this);
        }

        @Override
        public void cancel() {
            cancel(false);
        }

        void stopForBudget() {
            cancel(true);
        }

        private void cancel(boolean forBudget) {
            ImageProvider.Attempt current;
            synchronized (this) {
                if (finished) return;
                budgetStopped |= forBudget;
                cancelled = true;
                current = attempt;
            }
            if (current != null) current.cancel();
        }

        void run() {
            if (cancelled) {
                finish(new Result(Result.Status.CANCELLED, null, null, null, null, null, null, false));
                return;
            }
            if (!requireCurrentRevision(null, "STALE_CHANNEL", null, null)) return;
            if (!generate) {
                renderTemplate(null);
                return;
            }
            ModelEntry entry = selections.selected(AiTaskType.IMAGE);
            String reason = unavailable(entry);
            if (reason != null) {
                renderTemplate(reason);
                return;
            }
            AiRequest ai = new AiRequest(request.sessionId, request.target.channelId, request.target.connectionRevision,
                    request.stepId, UUID.randomUUID().toString(), entry.provider(), entry.model(),
                    AiRequest.Task.IMAGE, prompt(), 1);
            AiCostEstimate bound = entry.price.imageUpperBound(ai, request.spec.providerSize);
            if (bound == null) {
                renderTemplate("IMAGE_SIZE_UNPRICED");
                return;
            }
            // Registered before reserve: a cap lowered right after the reservation commits must stop this job.
            budgetJobs.add(this);
            BudgetManager.Admission admission;
            try {
                admission = ledger.reserve(ai, AiTaskType.IMAGE, bound);
            } catch (RuntimeException failure) {
                budgetJobs.remove(this);
                finish(new Result(Result.Status.FAILED, null, null, null, "LEDGER_WRITE_FAILED", null, null, false));
                return;
            }
            if (admission != BudgetManager.Admission.RESERVED) {
                budgetJobs.remove(this);
                if (admission == BudgetManager.Admission.STALE_CHANNEL) {
                    finish(new Result(Result.Status.STALE, null, null, null, "STALE_CHANNEL", null, null, false));
                    return;
                }
                renderTemplate(admission == BudgetManager.Admission.LIMIT_REACHED
                        ? AiGateway.Rejection.BUDGET_LIMIT_REACHED.name() : AiGateway.Rejection.DUPLICATE_REQUEST.name());
                return;
            }
            ImageProvider.Response response;
            try {
                response = invokeProvider(ai, entry.price.imageTokens);
            } finally {
                budgetJobs.remove(this);
                attempt = null;
            }
            boolean succeeded = response.outcome == ImageProvider.Response.Outcome.SUCCEEDED;
            // A produced image is charged even if the user cancelled meanwhile.
            UsageRecord record = complete(ai, succeeded || response.mayHaveDispatched,
                    succeeded ? cost(entry.price, bound, response.breakdown) : null,
                    response.usage == null ? AiUsage.MISSING : response.usage);
            UsageRecord.Settlement settlement = record == null ? null : record.settlement;
            Long micros = record == null ? null : record.estimateMicros;
            if (cancelled || response.outcome == ImageProvider.Response.Outcome.CANCELLED) {
                finish(new Result(Result.Status.CANCELLED, null, ai.requestId, response.error,
                        null, settlement, micros, false));
                return;
            }
            if (!succeeded) {
                if (!response.mayHaveDispatched) {
                    String fallback = response.error != null && response.error.code == AiError.Code.INVALID_CREDENTIAL
                            ? AiGateway.Rejection.KEY_NOT_USABLE.name() : "PROVIDER_PRE_DISPATCH_FAILED";
                    renderTemplate(fallback, ai.requestId, record);
                } else {
                    finish(new Result(Result.Status.FAILED, null, ai.requestId, response.error,
                            null, settlement, micros, false));
                }
                return;
            }
            PngInfo info = PngInfo.read(response.image);
            if (info == null) {
                finish(new Result(Result.Status.FAILED, null, ai.requestId, new AiError(AiError.Code.PROTOCOL_ERROR, null),
                        "INVALID_IMAGE", settlement, micros, false));
                return;
            }
            byte[] png = response.image;
            if (!matchesSpec(info)) {
                png = fitToSpec(png);
                info = PngInfo.read(png);
                if (info == null || !matchesSpec(info)) {
                    finish(new Result(Result.Status.FAILED, null, ai.requestId, null,
                            "IMAGE_RESIZE_FAILED", settlement, micros, false));
                    return;
                }
            }
            commit(png, info, ImageAsset.Kind.GENERATED, ai.requestId, null, null, settlement, micros);
        }

        private boolean matchesSpec(PngInfo info) {
            return info.width == request.spec.widthPx && info.height == request.spec.heightPx;
        }

        /** The provider already charged for this image, so a local failure must not change the settlement. */
        private byte[] fitToSpec(byte[] png) {
            try {
                return resizer.fit(png, request.spec);
            } catch (RuntimeException | OutOfMemoryError failed) {
                return null;
            }
        }

        /** Token-priced images without a complete breakdown keep the reservation as UNCERTAIN. */
        private AiCostEstimate cost(PriceSheet price, AiCostEstimate bound, ImageTokenUsage tokens) {
            if (price.imageTokens == null) return bound;
            return tokens == null ? null : price.imageTokenCost(tokens.textIn, tokens.imageIn, tokens.imageOut);
        }

        private ImageProvider.Response invokeProvider(AiRequest ai, ImageTokenPrice tokenPrice) {
            if (cancelled) return ImageProvider.Response.cancelled(false);
            ImageProvider.Attempt prepared;
            try {
                prepared = Objects.requireNonNull(providers.get(ai.provider).prepare(ai, request.spec.providerSize,
                        tokenPrice == null ? null : tokenPrice.quality));
            } catch (RuntimeException failure) {
                // prepare() cannot perform network I/O.
                return ImageProvider.Response.failed(new AiError(AiError.Code.PROVIDER_UNAVAILABLE, null), false);
            }
            attempt = prepared;
            if (cancelled) return ImageProvider.Response.cancelled(false);
            final boolean permitted;
            try {
                permitted = ledger.claimDispatch(ai.requestId);
            } catch (RuntimeException failure) {
                return ImageProvider.Response.failed(new AiError(AiError.Code.PROVIDER_UNAVAILABLE, null), false);
            }
            if (!permitted) {
                stopForBudget();
                return ImageProvider.Response.cancelled(false);
            }
            if (cancelled) return ImageProvider.Response.cancelled(false);
            try {
                return Objects.requireNonNull(prepared.run());
            } catch (RuntimeException failure) {
                // Once run() began, an exception cannot prove the request did not leave the device.
                return ImageProvider.Response.failed(new AiError(AiError.Code.PROVIDER_UNAVAILABLE, null), true);
            }
        }

        private String unavailable(ModelEntry entry) {
            if (entry == null) return AiGateway.Rejection.NO_MODEL_SELECTED.name();
            ModelEntry.Block block = entry.blockFor(AiTaskType.IMAGE, 1);
            if (block != ModelEntry.Block.NONE) return AiGateway.Rejection.MODEL_BLOCKED.name() + ":" + block.name();
            if (!providers.containsKey(entry.provider())) return AiGateway.Rejection.PROVIDER_NOT_REGISTERED.name();
            if (!keys.usable(entry.provider())) return AiGateway.Rejection.KEY_NOT_USABLE.name();
            if (request.spec.providerSize == null) return "IMAGE_SIZE_UNVERIFIED";
            if (ledger == null) return AiGateway.Rejection.BUDGET_NOT_CONFIGURED.name();
            if (ledger.limits() == null) return AiGateway.Rejection.BUDGET_NOT_SET.name();
            return null;
        }

        private String prompt() {
            String description = request.prompt.trim().isEmpty() ? request.headline : request.prompt;
            return description.trim() + "\nStyle: " + request.spec.style;
        }

        private void renderTemplate(String fallbackReason) {
            renderTemplate(fallbackReason, null, null);
        }

        private void renderTemplate(String fallbackReason, String requestId, UsageRecord priorAttempt) {
            UsageRecord.Settlement settlement = priorAttempt == null ? null : priorAttempt.settlement;
            Long micros = priorAttempt == null ? null : priorAttempt.estimateMicros;
            if (cancelled) {
                finish(new Result(Result.Status.CANCELLED, null, requestId, null,
                        fallbackReason, settlement, micros, false));
                return;
            }
            byte[] png;
            try {
                png = renderer.render(request.spec, request.headline, request.footer);
            } catch (RuntimeException failed) {
                finish(new Result(Result.Status.FAILED, null, requestId, null, "TEMPLATE_FAILED", settlement, micros, false));
                return;
            }
            PngInfo info = PngInfo.read(png);
            if (info == null) {
                finish(new Result(Result.Status.FAILED, null, requestId, null, "INVALID_IMAGE", settlement, micros, false));
                return;
            }
            commit(png, info, ImageAsset.Kind.TEMPLATE, requestId, TemplateLayout.TEMPLATE_ID,
                    fallbackReason, settlement, micros);
        }

        /** Check before writing, then claim delivery against the current revision after writing. */
        private void commit(byte[] png, PngInfo info, ImageAsset.Kind kind, String requestId, String templateId,
                            String fallbackReason, UsageRecord.Settlement settlement, Long micros) {
            if (cancelled) {
                finish(new Result(Result.Status.CANCELLED, null, requestId, null,
                        fallbackReason, settlement, micros, false));
                return;
            }
            ChannelTarget target = request.target;
            if (!requireCurrentRevision(requestId, fallbackReason, settlement, micros)) return;
            ImageStore.Stored stored;
            try {
                stored = store.save(png);
            } catch (IOException failed) {
                finish(new Result(Result.Status.FAILED, null, requestId, null, "STORAGE_FAILED", settlement, micros, false));
                return;
            }
            ImageAsset asset = new ImageAsset(target.channelId, target.connectionRevision, kind, stored.ref,
                    "image/png", info.width, info.height, stored.byteSize, stored.sha256,
                    request.spec.verification == ImageSpec.Verification.VERIFIED,
                    kind == ImageAsset.Kind.GENERATED ? requestId : null, templateId, fallbackReason);
            finish(new Result(Result.Status.READY, asset, requestId, null, fallbackReason, settlement, micros, false));
        }

        private boolean requireCurrentRevision(String requestId, String staleReason,
                                               UsageRecord.Settlement settlement, Long micros) {
            ChannelTarget target = request.target;
            boolean current;
            try {
                current = revisions.current(target.channelId, target.connectionRevision);
            } catch (RuntimeException unavailable) {
                finish(new Result(Result.Status.FAILED, null, requestId, null,
                        REVISION_CHECK_FAILED, settlement, micros, false));
                return false;
            }
            if (!current) {
                finish(new Result(Result.Status.STALE, null, requestId, null, staleReason, settlement, micros, false));
            }
            return current;
        }

        /**
         * Settlement and usage in one ledger transaction; the record carries the period pinned at
         * reserve. Null when the write failed: the hold stays and the result says so.
         */
        private UsageRecord complete(AiRequest ai, boolean mayHaveDispatched, AiCostEstimate estimate, AiUsage usage) {
            try {
                UsageRecord record = ledger.complete(ai.requestId, mayHaveDispatched, estimate, usage);
                if (record == null) ledgerWriteFailed = true;
                return record;
            } catch (RuntimeException failure) {
                ledgerWriteFailed = true;
                return null;
            }
        }

        void finish(Result result) {
            Result delivery;
            if (result.asset == null) {
                delivery = claimDelivery(result);
            } else {
                ChannelTarget target = request.target;
                try {
                    delivery = revisions.claimIfCurrent(target.channelId, target.connectionRevision,
                            () -> claimDelivery(result));
                    if (delivery == null) {
                        delivery = claimDelivery(new Result(Result.Status.STALE, null, result.requestId,
                                null, "STALE_CHANNEL", result.settlement, result.estimateMicros, false));
                    }
                } catch (RuntimeException unavailable) {
                    delivery = claimDelivery(new Result(Result.Status.FAILED, null, result.requestId,
                            null, REVISION_CHECK_FAILED, result.settlement, result.estimateMicros, false));
                }
                if (delivery != null && delivery.asset == null) store.delete(result.asset.ref);
            }
            if (delivery != null) {
                callback.onFinished(ledgerWriteFailed ? delivery.withLedgerWriteFailed() : delivery);
            }
        }

        private synchronized Result claimDelivery(Result result) {
            if (finished) return null;
            finished = true;
            if (!cancelled) return result;
            return new Result(budgetStopped ? Result.Status.FAILED : Result.Status.CANCELLED, null,
                    result.requestId, result.error,
                    budgetStopped ? AiGateway.Rejection.BUDGET_LIMIT_REACHED.name() : result.reason,
                    result.settlement, result.estimateMicros, budgetStopped);
        }
    }
}
