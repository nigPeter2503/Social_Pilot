package com.socialpilot.app.data.repository;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import com.socialpilot.app.data.repository.ChannelDirectory.Channel;
import com.socialpilot.app.data.repository.ChannelRepository.Snapshot;
import com.socialpilot.app.data.security.EncryptedOAuthStore;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executor;

public final class ChannelDirectoryRepository {
    public interface Callback {
        void onLoaded(List<Channel> channels, boolean online);
        void onFailure();
    }

    private final ConnectivityManager connectivity;
    private final ChannelRepository channels;
    private final EncryptedOAuthStore connections;
    private final Executor io;
    private final Handler main = new Handler(Looper.getMainLooper());

    public ChannelDirectoryRepository(Context context, ChannelRepository channels,
            EncryptedOAuthStore connections, Executor io) {
        connectivity = context.getSystemService(ConnectivityManager.class);
        this.channels = channels;
        this.connections = connections;
        this.io = io;
    }

    public void load(Callback callback) {
        io.execute(() -> {
            try {
                connections.restoreChannels();
                List<Channel> rows = new ArrayList<>();
                for (Snapshot snapshot : channels.list()) {
                    rows.add(new Channel(snapshot.info, snapshot.capabilities));
                }
                NetworkCapabilities network = connectivity == null ? null
                        : connectivity.getNetworkCapabilities(connectivity.getActiveNetwork());
                boolean online = network != null && network.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                main.post(() -> callback.onLoaded(Collections.unmodifiableList(rows), online));
            } catch (RuntimeException error) {
                main.post(callback::onFailure);
            }
        });
    }
}
