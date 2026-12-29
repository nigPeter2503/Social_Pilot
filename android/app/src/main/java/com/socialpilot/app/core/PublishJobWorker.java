package com.socialpilot.app.core;

import android.content.Context;
import android.graphics.BitmapFactory;
import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.Data;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.local.ContentVersionEntity;
import com.socialpilot.app.data.local.PublishJobDao;
import com.socialpilot.app.data.local.PublishJobEntity;
import com.socialpilot.app.data.local.publishedpost.PublishedPostInput;
import com.socialpilot.app.data.local.publishedpost.PublishedPostScope;
import com.socialpilot.app.data.remote.instagram.InstagramGraphClient;
import com.socialpilot.app.data.remote.instagram.MetaPublishAdapter;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.social.CapabilityAvailability;
import com.socialpilot.app.domain.contract.social.Platform;
import com.socialpilot.app.domain.contract.social.PublishRequest;
import com.socialpilot.app.domain.contract.social.PublishResult;
import com.socialpilot.app.domain.contract.social.SocialError;
import com.socialpilot.app.domain.contract.social.SocialOperation;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;

/** Sends one approved photo and retries only reads or failures before the publish call. */
public final class PublishJobWorker extends Worker {
    private static final String JOB_ID = "jobId";
    private static final int MAX_WORK_ATTEMPTS = 4;

    public PublishJobWorker(@NonNull Context context, @NonNull WorkerParameters parameters) {
        super(context, parameters);
    }

    public static void enqueue(Context context, String id) {
        OneTimeWorkRequest work = new OneTimeWorkRequest.Builder(PublishJobWorker.class)
                .setInputData(new Data.Builder().putString(JOB_ID, id).build())
                .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build();
        WorkManager.getInstance(context).enqueueUniqueWork("sp026-publish-" + id, ExistingWorkPolicy.KEEP, work);
    }

    @NonNull @Override public Result doWork() {
        AppContainer app = ((SocialPilotApplication) getApplicationContext()).container();
        return runJob(app, app.metaPublish);
    }

    Result runJob(AppContainer app, MetaPublishAdapter publisher) {
        String id = getInputData().getString(JOB_ID);
        if (id == null) return Result.failure();
        PublishJobDao dao = app.database.publishJobs();
        PublishJobEntity job = dao.job(id);
        if (job == null) return Result.success();
        if ("SUCCESS".equals(job.state)) {
            ChannelRepository.Snapshot current = app.channels.find(job.channelId);
            if (current != null && current.scope.connectionRevision == job.connectionRevision)
                app.afterPublishedPost(com.socialpilot.app.data.local.publishedpost.PublishedPostScope.from(current.info), job.postId);
            return Result.success();
        }
        if ("DISPATCHING".equals(job.state)) {
            dao.markInterrupted(id, job.dispatchId);
            return Result.success();
        }
        if (!"QUEUED".equals(job.state) && !"PUBLISHED_URL_PENDING".equals(job.state)) return Result.success();
        ChannelRepository.Snapshot channel = app.channels.find(job.channelId);
        if (channel == null || !channel.connected() || channel.scope.connectionRevision != job.connectionRevision) {
            return reject(dao, id, SocialError.Code.AUTH_REQUIRED);
        }
        OAuthExchangeResponse credential = app.channels.credential(channel.scope);
        if (credential == null) return reject(dao, id, SocialError.Code.AUTH_REQUIRED);
        if ("QUEUED".equals(job.state)) return sendPhoto(app, publisher, dao, job, channel, credential);
        return readCompletion(app, publisher, dao, job, channel, credential);
    }

    private Result sendPhoto(AppContainer app, MetaPublishAdapter publisher, PublishJobDao dao, PublishJobEntity job,
            ChannelRepository.Snapshot channel, OAuthExchangeResponse credential) {
        if (channel.info.platform != Platform.FACEBOOK) return reject(dao, job.jobId, SocialError.Code.UNSUPPORTED_OPERATION);
        CapabilityAvailability capability = channel.capability(SocialOperation.PUBLISH_IMAGE).availability;
        if (capability == CapabilityAvailability.UNSUPPORTED || capability == CapabilityAvailability.PERMISSION_REQUIRED
                || !channel.grantedScopes.containsAll(Arrays.asList("pages_manage_posts", "pages_read_engagement",
                        "pages_show_list"))) return reject(dao, job.jobId, SocialError.Code.PERMISSION_REQUIRED);

        ContentVersionEntity version;
        try {
            version = app.database.editor().requireEnqueueable(job.briefId, job.channelId, job.approvedVersionId);
        } catch (IllegalArgumentException | IllegalStateException stale) {
            return reject(dao, job.jobId, SocialError.Code.APPROVAL_REQUIRED);
        }
        File image = app.imageStore.file(version.imageReference);
        if (image == null || image.length() == 0 || image.length() > 10_000_000L) {
            return reject(dao, job.jobId, SocialError.Code.INVALID_CONTENT);
        }
        // ImageStore references end in .png even when the approved bytes encode a JPEG.
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(image.getAbsolutePath(), bounds);
        String mimeType = bounds.outMimeType;
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0
                || !("image/jpeg".equals(mimeType) || "image/png".equals(mimeType))) {
            return reject(dao, job.jobId, SocialError.Code.INVALID_CONTENT);
        }
        try {
            publisher.verifyFacebookPage(credential);
        } catch (InstagramGraphClient.AuthorizationExpired expired) {
            app.channels.requireReconnect(channel.scope);
            return reject(dao, job.jobId, SocialError.Code.AUTH_REQUIRED);
        } catch (InstagramGraphClient.PermissionDenied denied) {
            return reject(dao, job.jobId, SocialError.Code.PERMISSION_REQUIRED);
        } catch (IOException readFailed) {
            if (canRetry()) return Result.retry();
            return reject(dao, job.jobId, SocialError.Code.NETWORK_ERROR);
        }
        if (isStopped()) return Result.success();
        PublishRequest dispatch = dao.claimForDispatch(job.jobId, null, System.currentTimeMillis());
        if (dispatch == null) return reject(dao, job.jobId, SocialError.Code.APPROVAL_REQUIRED);
        if (isStopped()) return Result.success();
        // The claim is durable. A restart in the following window goes to UNKNOWN.
        PublishResult sent = publisher.publishFacebook(dispatch, credential, image, mimeType, version.text);
        if (!dao.recordResult(job.jobId, sent)) return Result.success();
        if (sent.outcome != PublishResult.Outcome.PUBLISHED_URL_PENDING) return Result.success();
        return readCompletion(app, publisher, dao, dao.job(job.jobId), channel, credential);
    }

    private Result readCompletion(AppContainer app, MetaPublishAdapter publisher, PublishJobDao dao, PublishJobEntity job,
            ChannelRepository.Snapshot channel, OAuthExchangeResponse credential) {
        if (job == null || isStopped()) return Result.success();
        PublishRequest dispatch = new PublishRequest(job.dispatchId, job.channelId,
                job.connectionRevision, job.approvedVersionId);
        PublishResult result = publisher.readPermalink(dispatch, credential, job.postId);
        if (result.outcome != PublishResult.Outcome.SUCCESS) return retryRead();
        try {
            PublishedPostInput post = publisher.verifyPublishedPost(result,
                    PublishedPostScope.from(channel.info), credential, System.currentTimeMillis());
            if (dao.complete(job.jobId, result, post, app.publishedPosts) == null) return retryRead();
            app.afterPublishedPost(post.scope, post.externalPostId);
            return Result.success();
        } catch (IOException readFailed) {
            return retryRead();
        }
    }

    private boolean canRetry() {
        return !isStopped() && getRunAttemptCount() + 1 < MAX_WORK_ATTEMPTS;
    }

    private Result retryRead() {
        return canRetry() ? Result.retry() : Result.success();
    }

    private static Result reject(PublishJobDao dao, String jobId, SocialError.Code reason) {
        // A missing grant on a posted item must not erase the already known post ID.
        dao.rejectBeforeSend(jobId, reason.name());
        return Result.success();
    }
}
