package com.socialpilot.app.core;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.repository.metrics.MetricJob;

/** Daily trigger enqueues the common serial collection chain, giving each actual run a fresh identity. */
public final class MetricDailyWorker extends Worker {
    public MetricDailyWorker(@NonNull Context context, @NonNull WorkerParameters parameters) { super(context, parameters); }

    @NonNull @Override public Result doWork() {
        AppContainer container = ((SocialPilotApplication) getApplicationContext()).container();
        MetricCollectionWork work = container.metrics;
        if (work.coordinator == null) return Result.failure();
        MetricJob template = MetricCollectionWork.decode(getInputData());
        try {
            // Share Channel's lock with invalidation while allocating/enqueueing a schedule slot.
            Result result = container.channels.claimIfConnectedRevision(template.scope().channelId(),
                    template.scope().connectionRevision(), () -> {
                        try {
                            work.dispatchDaily(template, getInputData().getLong("dailyAnchor", template.collectionStartedAt()));
                            return Result.success();
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt(); return Result.failure();
                        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException pending) {
                            return getRunAttemptCount() < 2 ? Result.retry() : Result.failure();
                        }
                    });
            return result == null ? Result.failure() : result;
        } catch (IllegalStateException storageFailure) { return Result.failure(); }
    }
}
