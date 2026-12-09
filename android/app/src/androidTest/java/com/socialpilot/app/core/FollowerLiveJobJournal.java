package com.socialpilot.app.core;

import android.content.SharedPreferences;
import com.google.gson.Gson;
import com.socialpilot.app.data.local.snapshot.Snapshot;
import com.socialpilot.app.data.repository.metrics.MetricJob;
import java.util.Collections;

/** Isolated live harness receipt. One label has one frozen collection identity per process/restart. */
final class FollowerLiveJobJournal {
    private static final Object WRITER = new Object();
    private final SharedPreferences preferences;
    private final Gson json = new Gson();

    FollowerLiveJobJournal(SharedPreferences preferences) { this.preferences = preferences; }

    MetricJob job(String phase, String label, Snapshot.Scope scope, String version,
            String grantIdentity, long now) {
        String key = json.toJson(new Object[] {scope.channelId(), scope.connectionRevision(), label});
        synchronized (WRITER) {
            String saved = preferences.getString(key, null);
            if (saved != null) {
                Receipt receipt = json.fromJson(saved, Receipt.class);
                if (receipt == null || receipt.job == null || receipt.grantIdentity == null
                        || !receipt.grantIdentity.equals(grantIdentity)
                        || !scope.equals(receipt.job.scope()) || !version.equals(receipt.job.apiVersion())
                        || !receipt.job.follower() || !receipt.job.posts().isEmpty())
                    throw new IllegalStateException("Stale or malformed follower collection receipt");
                return receipt.job;
            }
            if ("readback".equals(phase)) throw new IllegalStateException("No persisted collection for readback");
            MetricJob created = MetricJob.fresh(now, scope, version, true, Collections.emptyList());
            // A verify has no collection receipt and cannot create T1/T2.
            if ("collect".equals(phase) && !preferences.edit()
                    .putString(key, json.toJson(new Receipt(created, grantIdentity))).commit())
                throw new IllegalStateException("Follower collection receipt was not committed");
            return created;
        }
    }

    private static final class Receipt {
        final MetricJob job;
        final String grantIdentity;
        Receipt(MetricJob job, String grantIdentity) { this.job = job; this.grantIdentity = grantIdentity; }
    }
}
