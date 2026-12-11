package com.socialpilot.app.core;

import android.content.SharedPreferences;
import com.google.gson.Gson;
import com.socialpilot.app.data.local.snapshot.Snapshot;
import com.socialpilot.app.data.remote.social.PostRequest;
import com.socialpilot.app.data.repository.metrics.MetricJob;
import com.socialpilot.app.data.repository.metrics.PublishedPostMetricBindings.MediaType;
import java.util.Collections;

/** Frozen, restart-safe identity for one explicitly approved POST collection label. */
final class PostLiveJobJournal {
    private static final Object WRITER = new Object();
    private final SharedPreferences preferences;
    private final Gson json = new Gson();

    PostLiveJobJournal(SharedPreferences preferences) { this.preferences = preferences; }

    MetricJob job(String phase, String label, Snapshot.Scope scope, String version, String postId,
            String localPostId, String ownershipEvidenceRef, MediaType media, String grantIdentity, long now) {
        String key = json.toJson(new Object[] {scope.channelId(), scope.connectionRevision(), label});
        synchronized (WRITER) {
            String saved = preferences.getString(key, null);
            if (saved != null) {
                Receipt receipt = json.fromJson(saved, Receipt.class);
                if (receipt == null || receipt.job == null || !grantIdentity.equals(receipt.grantIdentity)
                        || receipt.media != media || !localPostId.equals(receipt.localPostId)
                        || !ownershipEvidenceRef.equals(receipt.ownershipEvidenceRef)
                        || !scope.equals(receipt.job.scope())
                        || !version.equals(receipt.job.apiVersion()) || receipt.job.follower()
                        || receipt.job.posts().size() != 1
                        || !postId.equals(receipt.job.posts().get(0).postId())
                        || receipt.job.posts().get(0).query() != PostRequest.Query.IG_REACH
                        || receipt.job.posts().get(0).period() != null)
                    throw new IllegalStateException("Stale or malformed POST collection receipt");
                return receipt.job;
            }
            if ("postReadback".equals(phase)) throw new IllegalStateException("No POST collection receipt");
            MetricJob created = MetricJob.fresh(now, scope, version, false,
                    Collections.singletonList(new MetricJob.PostTarget(postId, PostRequest.Query.IG_REACH, null)));
            if ("postCollect".equals(phase) && !preferences.edit()
                    .putString(key, json.toJson(new Receipt(created, localPostId,
                            ownershipEvidenceRef, media, grantIdentity))).commit())
                throw new IllegalStateException("POST collection receipt was not committed");
            return created;
        }
    }

    private static final class Receipt {
        final MetricJob job;
        final String localPostId;
        final String ownershipEvidenceRef;
        final MediaType media;
        final String grantIdentity;
        Receipt(MetricJob job, String localPostId, String ownershipEvidenceRef, MediaType media,
                String grantIdentity) {
            this.job = job; this.localPostId = localPostId; this.ownershipEvidenceRef = ownershipEvidenceRef;
            this.media = media; this.grantIdentity = grantIdentity;
        }
    }
}
