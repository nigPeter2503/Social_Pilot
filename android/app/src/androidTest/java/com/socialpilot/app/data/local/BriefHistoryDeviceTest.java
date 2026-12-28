package com.socialpilot.app.data.local;

import static org.junit.Assert.*;
import android.content.Context;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;

/** Exercises the draft list's actual Room/LiveData queries, including a database reopen. */
public final class BriefHistoryDeviceTest {
    @Test public void allTwentyTwoBriefsRemainReachableAfterReopen() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "thien-brief-history-regression.db";
        context.deleteDatabase(name);
        AppDatabase db = AppDatabase.builder(context, name).build();
        try {
            for (int i = 0; i < 22; i++) {
                db.briefs().insert(new BriefEntity("brief-" + i, null, "Topic " + i,
                        "Goal", "Audience", "Tone", "vi", i, i),
                        Collections.emptyList(), Collections.emptyList());
            }
            assertHistory(db);
            db.close();
            db = AppDatabase.builder(context, name).build();
            assertHistory(db);
            assertNotNull(db.briefs().snapshot("brief-0"));
            assertNotNull(db.briefs().snapshot("brief-1"));
        } finally {
            db.close();
            context.deleteDatabase(name);
        }
    }
    private static void assertHistory(AppDatabase db) throws Exception {
        List<BriefEntity> rows = await(db.briefs().observeRecent());
        assertEquals(22, rows.size());
        assertEquals("brief-21", rows.get(0).briefId);
        assertEquals("brief-0", rows.get(21).briefId);
        List<BriefDao.BriefListItem> details = await(db.briefs().observeRecentDetails());
        assertEquals(22, details.size());
        assertEquals("brief-0", details.get(21).brief.briefId);
    }
    private static <T> T await(LiveData<T> source) throws Exception {
        AtomicReference<T> result = new AtomicReference<>();
        CountDownLatch loaded = new CountDownLatch(1);
        Observer<T> observer = value -> {
            if (value != null) { result.set(value); loaded.countDown(); }
        };
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> source.observeForever(observer));
        try {
            assertTrue("Room must deliver the history", loaded.await(10, TimeUnit.SECONDS));
            return result.get();
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> source.removeObserver(observer));
        }
    }
}
