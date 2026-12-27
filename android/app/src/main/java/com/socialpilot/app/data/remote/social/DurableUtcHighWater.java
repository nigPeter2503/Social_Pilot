package com.socialpilot.app.data.remote.social;

import java.time.Instant;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/** Durable adapter for the existing clock. Missing/WRITING/restored state is unavailable. */
public final class DurableUtcHighWater implements BackendReplyClock.HighWater {
    public enum Phase { EMPTY_ATTESTED, WRITING, READY }
    public record State(Phase phase,Instant utc) {}
    public interface Store {
        /** Null means absent storage, never proof of first installation. */
        State read();
        /** Must durably commit or throw. No asynchronous apply. */
        void commit(State state);
    }
    private final Store store;
    private final BooleanSupplier continuity;
    private boolean poisoned;

    public DurableUtcHighWater(Store store,BooleanSupplier independentlyVerifiedContinuity) {
        this.store=Objects.requireNonNull(store);
        continuity=Objects.requireNonNull(independentlyVerifiedContinuity);
    }

    /** Explicit owner-attested action, never called by load/save/factory as a fallback.
     * The external proof includes DB/history/restore evidence, not merely empty preferences. */
    public synchronized void initializeFirstInstall(BooleanSupplier independentFirstInstallProof) {
        requireContinuity();
        if(!Objects.requireNonNull(independentFirstInstallProof).getAsBoolean()||store.read()!=null)
            throw new IllegalStateException("Independent first-install proof required");
        commit(new State(Phase.EMPTY_ATTESTED,null));
    }

    @Override public synchronized Instant load() {
        requireContinuity();
        State state=store.read();
        if(state==null||state.phase()==null||state.phase()==Phase.WRITING)
            throw new IllegalStateException("UTC continuity/reconciliation required");
        if(state.phase()==Phase.EMPTY_ATTESTED&&state.utc()==null)return null;
        if(state.phase()!=Phase.READY||state.utc()==null||state.utc().isBefore(Instant.EPOCH))
            throw new IllegalStateException("Invalid high-water state");
        state.utc().toEpochMilli();
        return state.utc();
    }

    @Override public synchronized void save(Instant utc) {
        Instant previous=load();
        if(utc==null||utc.isBefore(Instant.EPOCH)||previous!=null&&utc.isBefore(previous))
            throw new IllegalStateException("High-water rollback");
        utc.toEpochMilli();
        // A crash between these commits rejects restore, rather than reusing the old watermark.
        commit(new State(Phase.WRITING,utc));
        commit(new State(Phase.READY,utc));
    }

    private void requireContinuity() {
        if(poisoned||!continuity.getAsBoolean())throw new IllegalStateException("UTC continuity unavailable");
    }
    private void commit(State state) {
        try { store.commit(state); }
        catch(RuntimeException failed) { poisoned=true;throw failed; }
    }
}
