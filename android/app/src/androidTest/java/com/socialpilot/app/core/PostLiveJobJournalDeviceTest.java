package com.socialpilot.app.core;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.local.snapshot.Snapshot;
import com.socialpilot.app.data.remote.social.FollowerRequest;
import com.socialpilot.app.data.repository.metrics.MetricJob;
import com.socialpilot.app.data.repository.metrics.PublishedPostMetricBindings.MediaType;
import com.socialpilot.app.domain.contract.social.Platform;
import java.util.concurrent.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PostLiveJobJournalDeviceTest {
    private static final Snapshot.Scope SCOPE = new Snapshot.Scope(Platform.INSTAGRAM,
            FollowerRequest.Account.INSTAGRAM_PROFESSIONAL, "fake-channel", "999000000000001", 7);

    @Test public void sameLabelIsAtomicAndReadbackKeepsFrozenPostIdentity() throws Exception {
        SharedPreferences preferences = fresh();
        PostLiveJobJournal journal = new PostLiveJobJournal(preferences);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            Future<MetricJob> a = threads.submit(() -> { start.await(); return journal.job("postCollect", "T1", SCOPE,
                    "v27.0", "999000000000101", "local-1", "ownership-1", MediaType.IMAGE, "grant-A", 100); });
            Future<MetricJob> b = threads.submit(() -> { start.await(); return journal.job("postCollect", "T1", SCOPE,
                    "v27.0", "999000000000101", "local-1", "ownership-1", MediaType.IMAGE, "grant-A", 200); });
            start.countDown();
            MetricJob left = a.get(10, TimeUnit.SECONDS), right = b.get(10, TimeUnit.SECONDS);
            assertEquals(left.collectionId(), right.collectionId());
            assertEquals(left.collectionStartedAt(), right.collectionStartedAt());
            assertEquals(left.collectionId(), new PostLiveJobJournal(preferences).job("postReadback", "T1", SCOPE,
                    "v27.0", "999000000000101", "local-1", "ownership-1", MediaType.IMAGE, "grant-A", 300).collectionId());
            assertNotEquals(left.collectionId(), journal.job("postCollect", "T2", SCOPE,
                    "v27.0", "999000000000101", "local-1", "ownership-1", MediaType.IMAGE, "grant-A", 400).collectionId());
            assertThrows(IllegalStateException.class, () -> journal.job("postCollect", "T1", SCOPE,
                    "v27.0", "999000000000102", "local-1", "ownership-1", MediaType.IMAGE, "grant-A", 500));
            assertThrows(IllegalStateException.class, () -> journal.job("postCollect", "T1", SCOPE,
                    "v27.0", "999000000000101", "local-1", "ownership-1", MediaType.VIDEO, "grant-A", 500));
            assertThrows(IllegalStateException.class, () -> journal.job("postCollect", "T1", SCOPE,
                    "v28.0", "999000000000101", "local-1", "ownership-1", MediaType.IMAGE, "grant-A", 500));
            assertThrows(IllegalStateException.class, () -> journal.job("postCollect", "T1", SCOPE,
                    "v27.0", "999000000000101", "local-1", "ownership-1", MediaType.IMAGE, "grant-B", 500));
            assertThrows(IllegalStateException.class, () -> journal.job("postCollect", "T1", SCOPE,
                    "v27.0", "999000000000101", "local-2", "ownership-1", MediaType.IMAGE, "grant-A", 500));
            assertThrows(IllegalStateException.class, () -> journal.job("postCollect", "T1", SCOPE,
                    "v27.0", "999000000000101", "local-1", "ownership-2", MediaType.IMAGE, "grant-A", 500));
            assertEquals(2, preferences.getAll().size());
        } finally { threads.shutdownNow(); }
    }

    @Test public void probeDoesNotCreateCollectionReceipt() {
        SharedPreferences preferences = fresh();
        PostLiveJobJournal journal = new PostLiveJobJournal(preferences);
        journal.job("postVerify", "T1", SCOPE, "v27.0", "999000000000101", "local-1", "ownership-1", MediaType.IMAGE, "grant-A", 100);
        assertTrue(preferences.getAll().isEmpty());
        assertThrows(IllegalStateException.class, () -> journal.job("postReadback", "T1", SCOPE,
                "v27.0", "999000000000101", "local-1", "ownership-1", MediaType.IMAGE, "grant-A", 200));
    }

    private static SharedPreferences fresh() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences preferences = context.getSharedPreferences("sp045-post-journal-test", Context.MODE_PRIVATE);
        assertTrue(preferences.edit().clear().commit());
        return preferences;
    }
}
