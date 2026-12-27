package com.socialpilot.app.data.repository.commentai;

import java.util.concurrent.CountDownLatch;
import java.util.function.Consumer;

/** API23-compatible, single completion. Observers are installed only after releasing scopeLock. */
public final class ReplyCompletion implements CandidateReplyDispatcher.Completion {
    private final CountDownLatch ready = new CountDownLatch(1);
    private boolean completed;
    private boolean observed;
    private String replyId;
    private Consumer<String> observer;

    @Override public void complete(String id) {
        Consumer<String> notify;
        synchronized(this) {
            if(completed)return;
            completed=true;
            replyId=id;
            notify=observer;
        }
        ready.countDown();
        if(notify!=null)notify.accept(id);
    }

    public String await() throws InterruptedException {
        ready.await();
        synchronized(this){return replyId;}
    }

    public void observe(Consumer<String> listener) {
        boolean notify;
        String id;
        synchronized(this) {
            if(observed)throw new IllegalStateException("One result observer required");
            observed=true;
            observer=listener;
            notify=completed;
            id=replyId;
        }
        if(notify)listener.accept(id);
    }
}
