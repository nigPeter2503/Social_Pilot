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
                synchronized (batch) {
                    if (batch.cancelled) handle.cancel(); else batch.listeners.add(handle);
                }
            }
            return batch;
        } catch (RuntimeException failure) { batch.cancel(); throw failure; }
    }
    @Override public synchronized void cancel() {
        cancelled = true;
        for (Cancelable listener : listeners) listener.cancel();
        listeners.clear();
    }
}
