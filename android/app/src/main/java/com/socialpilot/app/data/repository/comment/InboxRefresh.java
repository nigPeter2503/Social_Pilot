package com.socialpilot.app.data.repository.comment;

import com.socialpilot.app.data.remote.social.CommentPageRequest;
import com.socialpilot.app.domain.contract.Cancelable;
import java.util.*;

/** Owns only these listeners. Cancelling does not cancel another consumer of the shared flight. */
public final class InboxRefresh implements Cancelable {
    public interface Port { Cancelable refresh(CommentPageRequest query, CommentSyncCoordinator.Callback callback); }
    private final List<Cancelable> listeners = new ArrayList<>();
    private boolean cancelled;
    public static InboxRefresh start(List<CommentPageRequest> queries, Port port, Runnable changed) {
        InboxRefresh batch = new InboxRefresh();
        Set<String> seen = new HashSet<>();
        try {
            for (CommentPageRequest query : queries) {
                if (!seen.add(query.queryFingerprint)) continue;
                Cancelable handle = port.refresh(query, result -> {
                    synchronized (batch) { if (!batch.cancelled) changed.run(); }
                });
                boolean cancelHandle;
                synchronized (batch) {
                    cancelHandle = batch.cancelled;
                    if (!cancelHandle) batch.listeners.add(handle);
                }
                if (cancelHandle) handle.cancel();
            }
            return batch;
        } catch (RuntimeException failure) { batch.cancel(); throw failure; }
    }
    @Override public void cancel() {
        List<Cancelable> detached;
        synchronized (this) {
            cancelled = true;
            detached = new ArrayList<>(listeners);
            listeners.clear();
        }
        // Coordinator completion owns a listener monitor before entering the batch callback.
        // Never wait for that monitor while holding the batch monitor (inverse lock order).
        for (Cancelable listener : detached) listener.cancel();
    }
}
