package com.socialpilot.app.data.security;

import static org.junit.Assert.*;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.junit.Test;

public class ReplyKeyLifecycleTest {
    static final class Store implements ReplyKeyLifecycle.Store {
        ReplyKeyLifecycle.Journal journal = ReplyKeyLifecycle.Journal.EMPTY;
        SecretKey key;
        int creates;
        boolean unavailable;
        boolean failReady;
        public ReplyKeyLifecycle.Journal journal() { return journal; }
        public void journal(ReplyKeyLifecycle.Journal state) {
            if (failReady && state == ReplyKeyLifecycle.Journal.READY) throw new IllegalStateException();
            journal = state;
        }
        public SecretKey existing() {
            if (unavailable) throw new IllegalStateException();
            return key;
        }
        public SecretKey create() {
            creates++;
            return key = new SecretKeySpec(new byte[32], "HmacSHA256"); // Test-only key.
        }
    }

    @Test public void lookupOnFirstInstallNeverCreates() {
        Store store = new Store();
        assertEquals(ReplyKeyLifecycle.Status.MISSING, new ReplyKeyLifecycle(store).lookupExisting(false).status());
        assertEquals(0, store.creates);
    }

    @Test public void explicitProvisionSurvivesRestartWithoutRotation() {
        Store store = new Store();
        SecretKey key = new ReplyKeyLifecycle(store).provisionFirstInstall().key();
        assertNotNull(key);
        assertSame(key, new ReplyKeyLifecycle(store).lookupExisting(true).key());
        assertSame(key, new ReplyKeyLifecycle(store).provisionFirstInstall().key());
        assertEquals(1, store.creates);
    }

    @Test public void deletedKeyIsContinuityLostAndNeverRecreated() {
        Store store = new Store();
        ReplyKeyLifecycle lifecycle = new ReplyKeyLifecycle(store);
        lifecycle.provisionFirstInstall();
        store.key = null;
        assertEquals(ReplyKeyLifecycle.Status.CONTINUITY_LOST, lifecycle.lookupExisting(true).status());
        assertEquals(ReplyKeyLifecycle.Status.CONTINUITY_LOST, lifecycle.provisionFirstInstall().status());
        assertEquals(1, store.creates);
    }

    @Test public void restoredDatabaseWithNoJournalStillRequiresContinuity() {
        Store store = new Store();
        assertEquals(ReplyKeyLifecycle.Status.CONTINUITY_LOST, new ReplyKeyLifecycle(store).lookupExisting(true).status());
        assertEquals(0, store.creates);
    }

    @Test public void unavailableKeyDoesNotCreateOrExposeKey() {
        Store store = new Store();
        store.unavailable = true;
        var result = new ReplyKeyLifecycle(store).lookupExisting(true);
        assertEquals(ReplyKeyLifecycle.Status.UNAVAILABLE, result.status());
        assertNull(result.key());
        assertEquals(0, store.creates);
    }

    @Test public void interruptedProvisionBeforeCreationDoesNotRetryGeneration() {
        Store store = new Store();
        store.journal = ReplyKeyLifecycle.Journal.PROVISIONING;
        assertEquals(ReplyKeyLifecycle.Status.CONTINUITY_LOST, new ReplyKeyLifecycle(store).provisionFirstInstall().status());
        assertEquals(0, store.creates);
    }

    @Test public void interruptedJournalAfterCreationCanExplicitlyFinishSameKey() {
        Store store = new Store();
        store.failReady = true;
        assertEquals(ReplyKeyLifecycle.Status.UNAVAILABLE, new ReplyKeyLifecycle(store).provisionFirstInstall().status());
        SecretKey key = store.key;
        assertEquals(ReplyKeyLifecycle.Status.UNAVAILABLE, new ReplyKeyLifecycle(store).lookupExisting(true).status());
        store.failReady = false;
        assertSame(key, new ReplyKeyLifecycle(store).provisionFirstInstall().key());
        assertEquals(1, store.creates);
    }

    @Test public void unjournaledExistingAliasIsNotAdopted() {
        Store store = new Store();
        store.key = new SecretKeySpec(new byte[32], "HmacSHA256");
        assertEquals(ReplyKeyLifecycle.Status.UNAVAILABLE, new ReplyKeyLifecycle(store).provisionFirstInstall().status());
        assertEquals(0, store.creates);
    }
}
