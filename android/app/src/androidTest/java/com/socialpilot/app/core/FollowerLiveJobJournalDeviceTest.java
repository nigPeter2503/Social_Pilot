package com.socialpilot.app.core;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.local.snapshot.Snapshot;
import com.socialpilot.app.data.remote.social.FollowerRequest;
import com.socialpilot.app.data.repository.metrics.MetricJob;
import com.socialpilot.app.domain.contract.social.Platform;
import java.util.concurrent.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** No provider, app startup, collection, or wire access. */
public class FollowerLiveJobJournalDeviceTest {
    private static final Snapshot.Scope SCOPE = new Snapshot.Scope(Platform.INSTAGRAM,
            FollowerRequest.Account.INSTAGRAM_PROFESSIONAL, "fake-channel", "999000000000001", 7);

    @Test public void oldReadThenWriteSequenceCanOrphanOneSameLabelIdentity() throws Exception {
        SharedPreferences preferences = fresh();
        String key = new com.google.gson.Gson().toJson(new Object[] {SCOPE.channelId(), SCOPE.connectionRevision(), "T1"});
        CountDownLatch bothReadMissing = new CountDownLatch(2), write = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            Callable<String> oldWriter = () -> {
                assertNull(preferences.getString(key, null));
                bothReadMissing.countDown();
                assertTrue(write.await(10, TimeUnit.SECONDS));
                MetricJob created = MetricJob.fresh(100, SCOPE, "v27.0", true, java.util.Collections.emptyList());
                assertTrue(preferences.edit().putString(key, new com.google.gson.Gson().toJson(created)).commit());
                return created.collectionId();
            };
            Future<String> a = threads.submit(oldWriter), b = threads.submit(oldWriter);
            assertTrue(bothReadMissing.await(10, TimeUnit.SECONDS));
            write.countDown();
            String first = a.get(10, TimeUnit.SECONDS), second = b.get(10, TimeUnit.SECONDS);
            assertNotEquals(first, second);
            String retained = preferences.getString(key, null);
            assertTrue(retained.contains(first) ^ retained.contains(second));
        } finally { write.countDown(); threads.shutdownNow(); }
    }

    @Test public void concurrentSameLabelBeforeFirstCommitKeepsOneIdentityAndRestartReplay() throws Exception {
        SharedPreferences preferences = fresh();
        FollowerLiveJobJournal first = new FollowerLiveJobJournal(preferences);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            Future<MetricJob> a = threads.submit(() -> { start.await(); return first.job("collect", "T1", SCOPE, "v27.0", "grant-A", 100); });
            Future<MetricJob> b = threads.submit(() -> { start.await(); return first.job("collect", "T1", SCOPE, "v27.0", "grant-A", 200); });
            start.countDown();
            MetricJob left = a.get(10, TimeUnit.SECONDS), right = b.get(10, TimeUnit.SECONDS);
            assertEquals(left.collectionId(), right.collectionId());
            assertEquals(left.collectionStartedAt(), right.collectionStartedAt());
            assertEquals(left.collectionId(), new FollowerLiveJobJournal(preferences)
                    .job("readback", "T1", SCOPE, "v27.0", "grant-A", 300).collectionId());
            assertNotEquals(left.collectionId(), first.job("collect", "T2", SCOPE, "v27.0", "grant-A", 400).collectionId());
            assertEquals(2, preferences.getAll().size());
        } finally { threads.shutdownNow(); }
    }

    @Test public void verificationWritesNoReceiptAndStaleIdentityFailsClosed() {
        SharedPreferences preferences = fresh();
        FollowerLiveJobJournal journal = new FollowerLiveJobJournal(preferences);
        journal.job("verify", "T1", SCOPE, "v27.0", "grant-A", 100);
        assertTrue(preferences.getAll().isEmpty());
        MetricJob committed = journal.job("collect", "T1", SCOPE, "v27.0", "grant-A", 200);
        assertThrows(IllegalStateException.class, () -> journal.job("collect", "T1", SCOPE, "v28.0", "grant-A", 300));
        assertThrows(IllegalStateException.class, () -> journal.job("collect", "T1", SCOPE, "v27.0", "grant-B", 300));
        Snapshot.Scope otherAccount = new Snapshot.Scope(Platform.INSTAGRAM,
                FollowerRequest.Account.INSTAGRAM_PROFESSIONAL, SCOPE.channelId(), "999000000000002", 7);
        assertThrows(IllegalStateException.class, () -> journal.job("collect", "T1", otherAccount, "v27.0", "grant-A", 300));
        Snapshot.Scope otherRevision = new Snapshot.Scope(Platform.INSTAGRAM,
                FollowerRequest.Account.INSTAGRAM_PROFESSIONAL, SCOPE.channelId(), SCOPE.externalAccountId(), 8);
        assertThrows(IllegalStateException.class, () -> journal.job("readback", "T1", otherRevision, "v27.0", "grant-A", 300));
        assertEquals(committed.collectionId(), journal.job("collect", "T1", SCOPE, "v27.0", "grant-A", 400).collectionId());
        assertEquals(1, preferences.getAll().size());
    }

    private static SharedPreferences fresh() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences preferences = context.getSharedPreferences("sp045-follower-journal-test", Context.MODE_PRIVATE);
        assertTrue(preferences.edit().clear().commit());
        return preferences;
    }
}
