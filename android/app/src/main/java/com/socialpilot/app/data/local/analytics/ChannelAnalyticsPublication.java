package com.socialpilot.app.data.local.analytics;

import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope;
import java.util.List;

/** ChannelRepository mutations hold this exact monitor. Callback runs without a Room transaction. */
public final class ChannelAnalyticsPublication implements RoomAnalyticsSource.Publication {
    private final AppDatabase db;
    private final ChannelRepository channels;
    public ChannelAnalyticsPublication(AppDatabase db, ChannelRepository channels) {
        this.db = db; this.channels = channels;
    }
    @Override public boolean run(List<ChannelScope> scopes, Runnable action) {
        synchronized (channels) {
            boolean current = db.runInTransaction(() -> {
                for (ChannelScope scope : scopes) {
                    ChannelEntity row = db.channels().find(scope.channelId());
                    if (row == null || !row.platform.equals(scope.platform().name())
                            || row.connectionRevision != scope.connectionRevision()
                            || !row.status.equals("CONNECTED") || row.credentialRef == null
                            || row.credentialRevision == null || row.effectiveExpiresAtMillis != null
                            && row.effectiveExpiresAtMillis <= System.currentTimeMillis()) return false;
                }
                return true;
            });
            if (current) action.run();
            return current;
        }
    }
}
